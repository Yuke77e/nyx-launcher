// ecoute.ino - ESP32-S3 + SN65HVD230 : ecoute seule du CAN B W203 (83,3 kbit/s)
// N'EMET JAMAIS sur le bus (mode TWAI listen-only).
//
// Cablage : module TX -> GPIO5, module RX -> GPIO6, 3.3V -> 3V3, GND -> GND.
// Cavalier 120 ohm du module RETIRE.
//
// Sortie USB serie 115200, une ligne par evenement :
//   F:<ms> <id hex> <dlc> <octets hex>   trame recue
//   S:can=<0|1>,rx=<total>,fps=<trames/s>,err=<compteur erreurs rx>,perdu=<trames perdues>,bus=<etat>
//      + diagnostic de la broche RX : fronts=<changements/s>,haut=<% du temps a 1>,bit=<duree la plus courante en us>
//        (CAN 83,3k sain : fronts en milliers, haut > 50, bit = 12)
//      (toutes les secondes ; can=1 si une trame recue depuis moins d'1 s)
//   I:<texte>                              info de demarrage
// Commande (envoyer une ligne) :
//   d  -> mode "differences" : n'affiche une trame que si son contenu change (defaut)
//   a  -> mode "tout"        : affiche chaque trame recue
//   f<id hex> -> filtre sur un seul identifiant (ex: f1A4), "f" seul = pas de filtre

#include <Arduino.h>
#include <string.h>
#include "driver/twai.h"
#include "esp_idf_version.h"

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

static bool startCan() {
  twai_general_config_t g = TWAI_GENERAL_CONFIG_DEFAULT(CAN_TX, CAN_RX, TWAI_MODE_LISTEN_ONLY);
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

static void handleCommand() {
  static char buf[16];
  static uint8_t n = 0;
  while (true) {
    int c;
    if (Serial.available()) c = Serial.read();
#if ARDUINO_USB_CDC_ON_BOOT
    else if (Serial0.available()) c = Serial0.read();
#endif
    else break;
    if (c == '\r') continue;
    if (c != '\n' && n < sizeof(buf) - 1) { buf[n++] = c; continue; }
    buf[n] = 0; n = 0;
    if (buf[0] == 'a') { modeAll = true;  out("I:mode tout"); }
    else if (buf[0] == 'd') { modeAll = false; memset(seen, 0, sizeof(seen)); out("I:mode differences"); }
    else if (buf[0] == 'f') {
      filterId = buf[1] ? (int32_t)strtol(buf + 1, nullptr, 16) : -1;
      char l[32]; snprintf(l, sizeof(l), "I:filtre %s", filterId < 0 ? "aucun" : buf + 1); out(l);
    }
  }
}

void setup() {
  Serial.begin(115200);
#if ARDUINO_USB_CDC_ON_BOOT
  Serial0.setTxBufferSize(8192);
  Serial0.begin(115200);
#endif
  delay(1500);
  out("I:ecoute CAN B W203 83.3k, listen-only");
  out(startCan() ? "I:CAN demarre" : "I:ERREUR demarrage CAN");
  lastCyc = ESP.getCycleCount();
  attachInterrupt(digitalPinToInterrupt(CAN_RX), onEdge, CHANGE);
}

void loop() {
  handleCommand();

  twai_message_t m;
  while (twai_receive(&m, 0) == ESP_OK) {
    uint32_t now = millis();
    lastRxMs = now; rxTotal++; rxSec++;
    if (m.extd || m.rtr) continue;
    uint16_t id = m.identifier & 0x7FF;
    if (filterId >= 0 && id != filterId) continue;
    uint8_t dlc = m.data_length_code > 8 ? 8 : m.data_length_code;
    if (!modeAll) {
      if (seen[id] && lastDlc[id] == dlc && memcmp(lastData[id], m.data, dlc) == 0) continue;
      seen[id] = true; lastDlc[id] = dlc; memcpy(lastData[id], m.data, dlc);
    }
    char line[64];
    int p = snprintf(line, sizeof(line), "F:%lu %03X %u", (unsigned long)now, id, dlc);
    for (uint8_t i = 0; i < dlc; i++) p += snprintf(line + p, sizeof(line) - p, " %02X", m.data[i]);
    out(line);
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
    rxSec = 0;
  }
  delay(1);
}
