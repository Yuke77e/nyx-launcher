// radio.ino - ESP32-S3 + SN65HVD230 : ecoute du CAN B W203 + texte sur la page AUDIO du compteur.
// Demarre TOUJOURS en ecoute seule. N'emet que sur commande R1 : 0x1A4, et l'heure GPS (0x339, 0x33A) si on l'a donnee.
// Cohabite avec la boite CAN du poste (elle continue d'envoyer AUDIO OFF, on reecrit juste apres).
// Retour automatique en ecoute seule si le bus dort ou en cas d'erreurs.
//
// Cablage : module TX -> GPIO5, module RX -> GPIO6, 3.3V -> 3V3, GND -> GND.
// Resistance de 120 ohm du module RETIREE (mesurer > 20 kohm entre CANH et CANL).
//
// Sortie USB serie 115200, une ligne par evenement :
//   F:<ms> <id hex> <dlc> <octets hex>   trame recue
//   S:can=<0|1>,rx=<total>,fps=<trames/s>,err=<compteur erreurs rx>,perdu=<trames perdues>,bus=<etat>
//      + diagnostic de la broche RX : fronts=<changements/s>,haut=<% du temps a 1>,bit=<duree la plus courante en us>
//        (CAN 83,3k sain : fronts en milliers, haut > 50, bit = 12)
//      (toutes les secondes ; can=1 si une trame recue depuis moins d'1 s)
//   R:on=<0|1>,ok=<accuses du compteur>,nok=<refus>,txerr=<compteur>,txt=<texte affiche>
//   X:<ms> 1A4 8 <octets>                  trame emise
//   I:<texte>                              information
// Commande (envoyer une ligne) :
//   d  -> mode "differences" : n'affiche une trame que si son contenu change (defaut)
//   a  -> mode "tout"        : affiche chaque trame recue
//   R1 / R0 -> demarre / arrete l'affichage au compteur ; T:<texte UTF-8> -> texte a afficher
//   A:<texte> -> artiste ; M0 titre seul, M1 titre en haut, M2 artiste en haut, M3 deux lignes (essai) ; le choix reste en memoire
//   P<hex> -> essai de mise en forme de la ligne de l'artiste (M3, M4)
//   C:2026-01-31 16:10:05 -> heure UTC a envoyer au compteur chaque seconde ; C: seul = arrete
//   D:<xxyytexte|...> -> lignes en petit sous le titre, a la place de la ligne du haut ; D: seul = retour a la ligne du haut
//   E:<texte> -> essai : ligne du bas telle quelle, avec les sequences ~ du compteur ; E: seul = retour au titre
//   H:<texte> -> pareil pour la ligne du haut
//   X<h|b><forme><0|1>:<texte> -> essai avec la mise en forme au choix
//   N:<hex> -> page NAV : contenu du message 26 a partir du nombre de textes ; N: seul = arrete
//   K:<2 octets hexa> -> question de lecture au module des radars (diag.h) ; reponse K:<hexa> ou K:- <raison>
//   G:<1092|3E02> -> ouvre ou garde ouverte la session de diagnostic (trame 0x01C, tous les modules) ; rien d'autre n'est accepte
//   U:<taille> <md5> -> mise a jour du programme par cette liaison (maj.h)
//   Y:<hex> -> page TEL (essai) : contenu du message 26, comme N: ; Y: seul = arrete
//   B:<1|0|r|o> -> lien Bluetooth avec l'iPhone (bt.h) ; ses notifications sortent en lignes N: (ancs.h), rien n'est garde
//   f<id hex> -> filtre sur un seul identifiant (ex: f1A4), "f" seul = pas de filtre

#include <Arduino.h>
#include <string.h>
#include "driver/twai.h"
#include "esp_idf_version.h"
#include <Preferences.h>
#include "radio.h"
#include "envoi.h"
#include "maj.h"
#include "diag.h"
#include <Update.h>
#include "bt.h"

#define CAN_TX GPIO_NUM_5
#define CAN_RX GPIO_NUM_6

static bool modeAll = false;
static int32_t filterId = -1;
static uint32_t lastRxMs = 0, rxTotal = 0, rxSec = 0, lastStat = 0;

// Dernier contenu vu par identifiant (11 bits = 2048 ids)
static uint8_t lastData[2048][8];
static uint8_t lastDlc[2048];
static bool seen[2048];

// Sortie sur les deux ports USB-C a la fois (natif "USB" et "UART"/CH343)
static void out(const char *l) {
  Serial.println(l);
#if ARDUINO_USB_CDC_ON_BOOT
  Serial0.println(l);
#endif
}

// Diagnostic : mesure des impulsions sur la broche RX, independante du decodeur CAN
static volatile uint32_t edges = 0, highCyc = 0, lowCyc = 0, lastCyc = 0;
static volatile uint32_t hist[40];
static void IRAM_ATTR onEdge() {
  uint32_t c = ESP.getCycleCount(), d = c - lastCyc;
  lastCyc = c;
  edges++;
  bool level = (GPIO.in >> CAN_RX) & 1;   // niveau APRES le front
  if (level) lowCyc += d >> 8; else highCyc += d >> 8;
  uint32_t us = (d + 120) / 240;
  if (us < 40) hist[us]++;
}

static bool startCan(twai_mode_t mode) {
  twai_general_config_t g = TWAI_GENERAL_CONFIG_DEFAULT(CAN_TX, CAN_RX, mode);
  g.tx_queue_len = 8;
  g.alerts_enabled = TWAI_ALERT_TX_SUCCESS | TWAI_ALERT_TX_FAILED | TWAI_ALERT_BUS_ERROR;
  g.rx_queue_len = 512;  // absorbe les rafales pendant l'ecriture serie
  twai_timing_config_t t;
  memset(&t, 0, sizeof(t));
#if ESP_IDF_VERSION_MAJOR >= 5
  t.clk_src = TWAI_CLK_SRC_DEFAULT;
#endif
  // 80 MHz / 48 = 1,667 MHz ; 1 + 15 + 4 = 20 quanta -> 83 333 bit/s
  t.brp = 48;
  t.tseg_1 = 15;
  t.tseg_2 = 4;
  t.sjw = 3;
  t.triple_sampling = false;
  twai_filter_config_t f = TWAI_FILTER_CONFIG_ACCEPT_ALL();
  if (twai_driver_install(&g, &t, &f) != ESP_OK) return false;
  return twai_start() == ESP_OK;
}

static uint32_t lastFps = 0;

static bool sendHw(const uint8_t d[8]) {
  twai_message_t m; memset(&m, 0, sizeof(m));
  m.identifier = 0x1A4; m.data_length_code = 8; memcpy(m.data, d, 8);
  m.flags = TWAI_MSG_FLAG_SS;
  return twai_transmit(&m, 0) == ESP_OK;
}
static uint32_t rnd() { return esp_random(); }
static Envoi envoi(sendHw, rnd);
static bool sendFrame(const uint8_t d[8], bool once) {
  if (!envoi.send(d, once, micros())) return false;
  char l[48]; int p = snprintf(l, sizeof(l), "X:%lu 1A4 8", (unsigned long)millis());
  for (int i = 0; i < 8; i++) p += snprintf(l + p, sizeof(l) - p, " %02X", d[i]);
  out(l);
  return true;
}
static void pollTx() {
  uint32_t a = 0;
  if (twai_read_alerts(&a, 0) == ESP_OK && (a & (TWAI_ALERT_TX_SUCCESS | TWAI_ALERT_TX_FAILED)))
    envoi.done(a & TWAI_ALERT_TX_SUCCESS, a & TWAI_ALERT_BUS_ERROR, micros());
  envoi.tick(micros());
}
static Radio radio(sendFrame);
static Bt bt;

// Questions au module des radars (diag.h), entre deux messages du compteur
static bool sendDiag(const uint8_t d[8]) {
  if (!radio.on() || !envoi.idle()) return false;
  twai_message_t m; memset(&m, 0, sizeof(m));
  m.identifier = 0x733; m.data_length_code = 8; memcpy(m.data, d, 8); m.flags = TWAI_MSG_FLAG_SS;
  return twai_transmit(&m, 0) == ESP_OK;
}
static Diag diag(sendDiag, out);
static uint8_t allFrame[8]; static bool allWait = false;
static void sendAll() {
  if (!allWait || !radio.on() || !envoi.idle()) return;
  twai_message_t m; memset(&m, 0, sizeof(m));
  m.identifier = 0x01C; m.data_length_code = 8; memcpy(m.data, allFrame, 8); m.flags = TWAI_MSG_FLAG_SS;
  if (twai_transmit(&m, 0) == ESP_OK) allWait = false;
}

// Heure : trames que le GPS du COMAND d'origine envoyait (tables GPS_A2 et GPS_A3). Essai : effet sur le compteur a verifier.
static bool clockOn = false;
static uint32_t clockMs = 0, clockSec = 0, clockSent = 0;
static uint16_t clockY = 0; static uint8_t clockMo = 0, clockD = 0;
static void setClock(const char *s) {
  int y, mo, d, h, mi, se;
  if (sscanf(s, "%d-%d-%d %d:%d:%d", &y, &mo, &d, &h, &mi, &se) != 6 || y < 2000 || y > 2099 || mo < 1 || mo > 12 || d < 1 || d > 31 ||
      h < 0 || h > 23 || mi < 0 || mi > 59 || se < 0 || se > 59) { clockOn = false; out("I:heure non envoyee"); return; }
  clockY = y; clockMo = mo; clockD = d; clockSec = h * 3600UL + mi * 60 + se; clockMs = millis(); clockOn = true;
  out("I:heure envoyee au compteur");
}
static void sendClock(uint32_t now) {
  if (!clockOn || now - clockSent < 1000 || !radio.quiet(now) || !envoi.idle()) return;
  uint32_t t = clockSec + (now - clockMs) / 1000;
  if (t >= 86400) { clockOn = false; out("I:heure non envoyee"); return; }   // minuit : la date est a redonner
  clockSent = now;
  const uint8_t a[2][8] = {{(uint8_t)(clockY >> 8), (uint8_t)clockY, clockMo, clockD, (uint8_t)(t / 3600), (uint8_t)(t / 60 % 60), 0, (uint8_t)(t % 60)},
                           {0, 0, 0, 0, 0x04, 0x80, 1, 1}};                    // position 3D trouvee
  for (int k = 0; k < 2; k++) {
    twai_message_t m; memset(&m, 0, sizeof(m));
    m.flags = TWAI_MSG_FLAG_SS; m.identifier = 0x339 + k; m.data_length_code = 8; memcpy(m.data, a[k], 8);
    if (twai_transmit(&m, 0) != ESP_OK) continue;
    char l[48]; int p = snprintf(l, sizeof(l), "X:%lu %03X 8", (unsigned long)now, 0x339 + k);
    for (int i = 0; i < 8; i++) p += snprintf(l + p, sizeof(l) - p, " %02X", a[k][i]);
    out(l);
  }
}

static bool setMode(twai_mode_t mode) {
  detachInterrupt(digitalPinToInterrupt(CAN_RX));
  twai_stop(); twai_driver_uninstall(); envoi.reset();
  bool ok = startCan(mode);
  attachInterrupt(digitalPinToInterrupt(CAN_RX), onEdge, CHANGE);
  return ok;
}
static void radioOff(const char *why) {
  if (!radio.on()) return;
  radio.stop(); diag.reset(); allWait = false;
  bool ok = setMode(TWAI_MODE_LISTEN_ONLY);
  char l[120]; snprintf(l, sizeof(l), "I:affichage arrete : %s%s", why, ok ? "" : " (ERREUR CAN)"); out(l);
}
static void radioOn() {
  uint32_t now = millis();
  if (radio.on()) return;
  if (lastFps < 100 || now - lastRxMs > 200) { out("I:refuse : pas de trafic CAN, mets le contact"); return; }
  if (!setMode(TWAI_MODE_NORMAL)) { out("I:ERREUR passage en emission"); setMode(TWAI_MODE_LISTEN_ONLY); return; }
  lastRxMs = millis();
  radio.start(millis());
  out(radio.withBox(millis()) ? "I:affichage demarre, avec la boite CAN" : "I:affichage demarre, sans boite CAN");
}

static void handleCommand() {
  static char buf[200];
  static uint8_t n = 0;
  while (true) {
    int c; Stream *from = &Serial;
    if (Serial.available()) c = Serial.read();
#if ARDUINO_USB_CDC_ON_BOOT
    else if (Serial0.available()) { from = &Serial0; c = Serial0.read(); }
#endif
    else break;
    if (c == '\r') continue;
    if (c != '\n' && n < sizeof(buf) - 1) { buf[n++] = c; continue; }
    buf[n] = 0; n = 0;
    if (buf[0] == 'R') { if (buf[1] == '1') radioOn(); else radioOff("demande"); }
    else if (buf[0] == 'T' && buf[1] == ':') radio.setText(buf + 2);
    else if (buf[0] == 'A' && buf[1] == ':') radio.setArtist(buf + 2);
    else if (buf[0] == 'M' && buf[1] >= '0' && buf[1] <= '4') { radio.setMode(buf[1] - '0'); Preferences p; if (p.begin("radio")) { p.putUChar("mode", buf[1] - '0'); p.end(); } }
    else if (buf[0] == 'P') { radio.setFmt(strtol(buf + 1, nullptr, 16)); out("I:mise en forme changee"); }
    else if (buf[0] == 'D' && buf[1] == ':') radio.setPieces(buf + 2);
    else if (buf[0] == 'E' && buf[1] == ':') radio.setRaw(buf + 2, false);
    else if (buf[0] == 'H' && buf[1] == ':') radio.setRaw(buf + 2, true);
    else if (buf[0] == 'X' && strlen(buf) >= 6 && buf[5] == ':') {   // X<h|b><mise en forme, 2 chiffres hexa><1 : efface avant>:<texte>
      char h[3] = {buf[2], buf[3], 0};
      radio.setTry(buf + 6, buf[1] == 'h', strtol(h, nullptr, 16), buf[4] == '1');
    }
    else if (buf[0] == 'B' && buf[1] == ':') bt.command(buf + 2);
    else if ((buf[0] == 'N' || buf[0] == 'Y') && buf[1] == ':') {
      bool tel = buf[0] == 'Y';
      uint8_t b[60], n = 0; const char *p = buf + 2; unsigned v;
      while (n < sizeof(b) && sscanf(p, "%2x", &v) == 1 && p[1]) { b[n++] = v; p += 2; }
      if (!n) radio.pageOff(tel); else if (*p || !radio.setPage(tel, b, n)) out("I:page NAV ou TEL : contenu refuse");
    }
    else if ((buf[0] == 'Q' || buf[0] == 'Z') && buf[1] == ':') {     // essais de mise en page de la page NAV
      uint8_t b[32], n = 0; const char *p = buf + 2; unsigned v;
      while (n < sizeof(b) && sscanf(p, "%2x", &v) == 1 && p[1]) { b[n++] = v; p += 2; }
      if (*p || !(buf[0] == 'Q' ? radio.setInit(b, n) : radio.setExtra(b, n))) out("I:page NAV : mise en page refusee");
    }
    else if (buf[0] == 'K' && buf[1] == ':') {
      unsigned a, b2; uint8_t q[2];
      bool ok = radio.on() && strlen(buf) == 6 && sscanf(buf + 2, "%2x%2x", &a, &b2) == 2;
      if (ok) { q[0] = a; q[1] = b2; ok = diag.ask(q, 2); }
      if (!ok) out("K:- refuse");
    }
    else if (buf[0] == 'G' && buf[1] == ':') {
      unsigned a, b2;
      if (radio.on() && strlen(buf) == 6 && sscanf(buf + 2, "%2x%2x", &a, &b2) == 2 && Diag::globalFrame(a, b2, allFrame)) allWait = true;
      else out("K:- refuse");
    }
    else if (buf[0] == 'C' && buf[1] == ':') setClock(buf + 2);
    else if (buf[0] == 'U' && buf[1] == ':') {
      radioOff("mise a jour"); bt.pause();
      detachInterrupt(digitalPinToInterrupt(CAN_RX)); twai_stop();     // rien d'autre pendant l'ecriture
      bool ok = miseAJour(buf + 2, *from, Update, out, millis, [] { delay(1); });
      delay(300);
      if (ok) ESP.restart();
      bt.resume(); twai_start(); attachInterrupt(digitalPinToInterrupt(CAN_RX), onEdge, CHANGE);
    }
    else if (buf[0] == 'a') { modeAll = true;  out("I:mode tout"); }
    else if (buf[0] == 'd') { modeAll = false; memset(seen, 0, sizeof(seen)); out("I:mode differences"); }
    else if (buf[0] == 'f') {
      filterId = buf[1] ? (int32_t)strtol(buf + 1, nullptr, 16) : -1;
      char l[220]; snprintf(l, sizeof(l), "I:filtre %s", filterId < 0 ? "aucun" : buf + 1); out(l);
    }
  }
}

void setup() {
  Serial.begin(115200);
#if ARDUINO_USB_CDC_ON_BOOT
  Serial.setTxTimeoutMs(0);   // port USB natif non branche : ne jamais attendre
#endif
#if ARDUINO_USB_CDC_ON_BOOT
  Serial0.setTxBufferSize(8192);
  Serial0.setRxBufferSize(4096);
  Serial0.begin(115200);
#endif
  { Preferences p; if (p.begin("radio", true)) { radio.setMode(p.getUChar("mode", 2)); p.end(); } else radio.setMode(2); }
  delay(1500);
  out("I:radio v20 CAN B W203 83.3k, demarre en ecoute seule");
  out(startCan(TWAI_MODE_LISTEN_ONLY) ? "I:CAN demarre" : "I:ERREUR demarrage CAN");
  lastCyc = ESP.getCycleCount();
  attachInterrupt(digitalPinToInterrupt(CAN_RX), onEdge, CHANGE);
  bt.begin();
}

void loop() {
  handleCommand();
  if (char *l = bt.line()) { out(l); memset(l, 0, strlen(l)); free(l); }

  twai_message_t m;
  while (twai_receive(&m, 0) == ESP_OK) {
    uint32_t now = millis();
    lastRxMs = now; rxTotal++; rxSec++;
    if (m.extd || m.rtr) continue;
    uint16_t id = m.identifier & 0x7FF;
    if (id == 0x1A4) { radio.onBox(m.data, now); }
    if (id == 0x4F3) diag.onFrame(m.data, m.data_length_code, now);
    if (id == 0x1D0) radio.onCluster(m.data, m.data_length_code, now);
    if (filterId >= 0 && id != filterId) continue;
    uint8_t dlc = m.data_length_code > 8 ? 8 : m.data_length_code;
    if (!modeAll && id != 0x1A4 && id != 0x1D0) {
      if (seen[id] && lastDlc[id] == dlc && memcmp(lastData[id], m.data, dlc) == 0) continue;
      seen[id] = true; lastDlc[id] = dlc; memcpy(lastData[id], m.data, dlc);
    }
    char line[64];
    int p = snprintf(line, sizeof(line), "F:%lu %03X %u", (unsigned long)now, id, dlc);
    for (uint8_t i = 0; i < dlc; i++) p += snprintf(line + p, sizeof(line) - p, " %02X", m.data[i]);
    out(line);
  }

  pollTx();
  if (radio.on()) {
    twai_status_info_t s;
    if (twai_get_status_info(&s) != ESP_OK || s.state != TWAI_STATE_RUNNING) radioOff("erreur CAN");
    else if (s.tx_error_counter >= 96 || s.rx_error_counter >= 96) {
      char w[80]; snprintf(w, sizeof(w), "trop d'erreurs d'emission (tx=%lu rx=%lu chocs=%lu)", (unsigned long)s.tx_error_counter, (unsigned long)s.rx_error_counter, (unsigned long)envoi.chocs);
      radioOff(w);
    }
    else if (millis() - lastRxMs > 300) radioOff("bus endormi");
    else { radio.tick(millis()); sendClock(millis()); sendAll(); diag.tick(millis()); }
  }

  uint32_t now = millis();
  if (now - lastStat >= 1000) {
    lastStat = now;
    twai_status_info_t s;
    twai_get_status_info(&s);
    const char *st = s.state == TWAI_STATE_RUNNING ? "ok" :
                     s.state == TWAI_STATE_BUS_OFF ? "busoff" :
                     s.state == TWAI_STATE_RECOVERING ? "recup" : "arret";
    noInterrupts();
    uint32_t e = edges, h = highCyc, lo = lowCyc, best = 0, bit = 0;
    for (int i = 3; i < 40; i++) if (hist[i] > best) { best = hist[i]; bit = i; }
    for (int i = 0; i < 40; i++) hist[i] = 0;
    edges = highCyc = lowCyc = 0;
    interrupts();
    uint32_t pct = e < 2 ? (digitalRead(CAN_RX) ? 100 : 0) : (uint32_t)(100ULL * h / (h + lo ? h + lo : 1));
    char l[160];
    snprintf(l, sizeof(l), "S:can=%d,rx=%lu,fps=%lu,err=%lu,perdu=%lu,bus=%s,fronts=%lu,haut=%lu,bit=%lu",
                  (now - lastRxMs) < 1000 ? 1 : 0, (unsigned long)rxTotal,
                  (unsigned long)rxSec, (unsigned long)s.rx_error_counter,
                  (unsigned long)(s.rx_missed_count + s.rx_overrun_count), st,
                  (unsigned long)e, (unsigned long)pct, (unsigned long)bit);
    out(l);
    if (radio.on()) {
      char q[440]; snprintf(q, sizeof(q), "R:on=1,v=20,mode=%u,chocs=%lu,perdues=%lu,reessais=%lu,passe24=%lu,boite=%d,nav=%d,navok=%lu,navnok=%lu,navmuet=%lu,telok=%lu,telnok=%lu,telmuet=%lu,bloque=%lu,passe=%lu,ok=%lu,nok=%lu,txerr=%lu,txt=%s", radio.mode(), (unsigned long)envoi.chocs, (unsigned long)envoi.perdues, (unsigned long)envoi.reessais, (unsigned long)radio.passed24, radio.withBox(now) ? 1 : 0, radio.navUp() ? 1 : 0, (unsigned long)radio.navOk, (unsigned long)radio.navNok, (unsigned long)radio.navMute, (unsigned long)radio.telOk(), (unsigned long)radio.telNok(), (unsigned long)radio.telMute(), (unsigned long)radio.blocked, (unsigned long)radio.passed, (unsigned long)radio.okCount,
                            (unsigned long)radio.nokCount, (unsigned long)s.tx_error_counter, radio.text());
      out(q);
    } else { char q[24]; snprintf(q, sizeof(q), "R:on=0,mode=%u", radio.mode()); out(q); }
    { char b[80]; bt.state(b, sizeof(b)); out(b); }
    lastFps = rxSec;
    rxSec = 0;
  }
  delay(1);
}
