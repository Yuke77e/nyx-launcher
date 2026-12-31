// bt.h - lien Bluetooth basse consommation avec l'iPhone, pour lire ses notifications (ancs.h). Eteint tant qu'on ne l'a pas demande.
// Commandes : B:1 allume, B:0 eteint, B:r autorise un nouvel iPhone pendant 2 minutes, B:o oublie les iPhone connus.
// Etat, chaque seconde : B:on=<0|1>,lien=<0 aucun|1 connecte|2 chiffre|3 notifications lues>,paires=<n>,fen=<secondes>,bat=<%|-1>
// Tout le travail se fait sur le coeur 0 ; le CAN et le compteur restent seuls sur l'autre. Les lignes passent par une file.
#pragma once
#include <NimBLEDevice.h>        // NimBLE-Arduino 2.5.0 ; avant 2.3.7, les notifications de l'iPhone se perdent
#include <Preferences.h>
#include "freertos/stream_buffer.h"
#include "ancs.h"

class Bt : public NimBLEServerCallbacks {
 public:
  void begin() {
    Preferences p; bool on = false;
    if (p.begin("bt", true)) { on = p.getBool("on", false); p.end(); }
    if (on) start();
  }
  void command(const char *c) {
    if (*c == '1') { save(true); start(); }
    else if (*c == '0') { save(false); on_ = false; todo_ = DROP; }
    else if (*c == 'r') { save(true); start(); windowAt_ = millis() | 1; todo_ = ADV; }
    else if (*c == 'o' && ready_) todo_ = FORGET;
  }
  void pause() { on_ = false; todo_ = DROP; for (int i = 0; ready_ && i < 100 && todo_; i++) delay(20); }   // avant une mise a jour
  void resume() { if (saved_) { on_ = true; todo_ = ADV; } }
  // A appeler par loop() : une ligne prete, a liberer avec free(). nullptr s'il n'y en a pas.
  char *line() { char *l = nullptr; return lines_ && xQueueReceive(lines_, &l, 0) == pdTRUE ? l : nullptr; }
  void state(char *o, size_t n) const { snprintf(o, n, "B:on=%d,lien=%d,paires=%d,fen=%lu,bat=%d", on_ ? 1 : 0, link_, bonds_, (unsigned long)window(), battery_); }

  void onConnect(NimBLEServer *, NimBLEConnInfo &i) override {
    if (conn_ != NONE) { NimBLEDevice::getServer()->disconnect(i.getConnHandle()); return; }
    known(); connAt_ = millis(); asked_ = false; link_ = 1; conn_ = i.getConnHandle();
  }
  void onDisconnect(NimBLEServer *, NimBLEConnInfo &i, int) override {
    if (i.getConnHandle() != conn_) return;
    conn_ = NONE; link_ = 0; battery_ = -1; if (todo_ == NOTHING) todo_ = ADV;
  }
  void onAuthenticationComplete(NimBLEConnInfo &i) override {
    if (i.getConnHandle() != conn_ || !i.isEncrypted()) return;
    // un appareil nouveau, alors que personne n'a ouvert la fenetre : refuse et oublie
    bool mine = false; for (int k = 0; k < known_; k++) mine |= who_[k] == i.getIdAddress();
    if (!window() && !mine) { stranger_ = i.getIdAddress(); todo_ = REFUSE; return; }
    known(); link_ = 2;
  }

 private:
  void known() { known_ = 0; for (int k = 0; k < NimBLEDevice::getNumBonds() && k < 8; k++) who_[known_++] = NimBLEDevice::getBondedAddress(k); }
  enum { NOTHING, ADV, DROP, FORGET, REFUSE };
  static const uint16_t NONE = BLE_HS_CONN_HANDLE_NONE;
  static const uint32_t WINDOW = 120000;

  uint32_t window() const { uint32_t a = windowAt_; if (!a) return 0; uint32_t d = millis() - a; return d < WINDOW ? (WINDOW - d + 999) / 1000 : 0; }
  void save(bool on) { saved_ = on; Preferences p; if (p.begin("bt")) { p.putBool("on", on); p.end(); } }
  void start() {
    saved_ = on_ = true;
    if (ready_) { todo_ = ADV; return; }
    lines_ = xQueueCreate(24, sizeof(char *)); events_ = xQueueCreate(32, sizeof(AncsEvent)); data_ = xStreamBufferCreate(2048, 1);
    if (!lines_ || !events_ || !data_ || !NimBLEDevice::init("Nyx")) { on_ = false; return; }
    NimBLEDevice::setSecurityAuth(true, false, true);
    NimBLEDevice::setSecurityIOCap(BLE_HS_IO_NO_INPUT_OUTPUT);
    NimBLEDevice::setSecurityInitKey(BLE_SM_PAIR_KEY_DIST_ENC | BLE_SM_PAIR_KEY_DIST_ID);
    NimBLEDevice::setSecurityRespKey(BLE_SM_PAIR_KEY_DIST_ENC | BLE_SM_PAIR_KEY_DIST_ID);
    NimBLEServer *s = NimBLEDevice::createServer(); s->setCallbacks(this, false); s->advertiseOnDisconnect(false); s->start();
    bonds_ = NimBLEDevice::getNumBonds(); todo_ = ADV; ready_ = true;
    xTaskCreatePinnedToCore([](void *b) { ((Bt *)b)->run(); }, "iphone", 6144, this, 1, nullptr, 0);
  }

  void advertise() {
    NimBLEAdvertising *a = NimBLEDevice::getAdvertising();
    a->stop();
    bonds_ = NimBLEDevice::getNumBonds();
    open_ = window() > 0;
    if (!on_ || conn_ != NONE || (!open_ && !bonds_)) return;
    // demande du service d'Apple (champ 0x15) ; pendant la fenetre, le numero 0x1812 et le nom font apparaitre "Nyx" dans les reglages de l'iPhone
    static const uint8_t want[18] = {17, 0x15, 0xD0, 0x00, 0x2D, 0x12, 0x1E, 0x4B, 0x0F, 0xA4, 0x99, 0x4E, 0xCE, 0xB5, 0x31, 0xF4, 0x05, 0x79};
    static const uint8_t hid[4] = {3, 0x03, 0x12, 0x18};
    NimBLEAdvertisementData d, r; d.setFlags(0x06);
    if (open_) d.addData(hid, 4);
    d.addData(want, 18);
    if (open_) d.setName("Nyx");
    r.setName("Nyx"); r.setAppearance(0x00C0);
    a->enableScanResponse(open_); a->setAdvertisementData(d); a->setScanResponseData(r);
    a->setMinInterval(open_ ? 0x30 : 0xF4); a->setMaxInterval(open_ ? 0x60 : 0x120);
    a->start();
  }

  void run() {
    while (true) {
      int t = todo_; todo_ = NOTHING;
      if (t == REFUSE) { drop(); NimBLEDevice::deleteBond(stranger_); say("I:iPhone inconnu refuse"); t = ADV; }
      if (t == FORGET) { drop(); NimBLEDevice::deleteAllBonds(); say("I:iPhone oublies"); t = ADV; }
      if (t == DROP) { NimBLEDevice::getAdvertising()->stop(); drop(); if (todo_ == ADV) todo_ = NOTHING; }
      if (t == ADV || (open_ && !window() && conn_ == NONE)) advertise();
      if (conn_ != NONE && link_ < 3) connecting();
      else if (conn_ != NONE) reading();
      vTaskDelay(pdMS_TO_TICKS(link_ == 3 ? 5 : 50));
    }
  }
  void drop() {
    if (conn_ != NONE) NimBLEDevice::getServer()->disconnect(conn_);
    for (int i = 0; conn_ != NONE && i < 100; i++) vTaskDelay(pdMS_TO_TICKS(20));
  }

  void connecting() {
    uint32_t t = millis() - connAt_;
    if (link_ == 1) {
      // Un iPhone deja connu chiffre de lui-meme ; demander en meme temps que lui fait echouer les deux
      if (!asked_ && t > 1500) {
        asked_ = true;
        NimBLEConnInfo i = NimBLEDevice::getServer()->getPeerInfoByHandle(conn_);
        if (window() || NimBLEDevice::isBonded(i.getIdAddress())) NimBLEDevice::startSecurity(conn_);
      }
      if (t > (window() ? 60000u : 15000u)) drop();
      return;
    }
    if (tryAt_ && millis() - tryAt_ < 5000 && tryConn_ == conn_ && triedOnce_ == connAt_) return;
    tryAt_ = millis() | 1; tryConn_ = conn_; triedOnce_ = connAt_;
    NimBLEServer *s = NimBLEDevice::getServer();
    bonds_ = NimBLEDevice::getNumBonds();
    if (windowAt_) windowAt_ = 0;                                 // un seul iPhone par fenetre
    NimBLEClient *c = s->getClient((uint16_t)conn_);
    if (!c) return;
    NimBLERemoteService *a = c->getService(NimBLEUUID("7905F431-B5CE-4E99-A40F-4B1E122D00D0"));
    if (!a) return;                                               // notifications pas encore autorisees sur l'iPhone : on repasse
    NimBLERemoteCharacteristic *n = a->getCharacteristic(NimBLEUUID("9FBF120D-6301-42D9-8C58-25E699A21DBD"));
    NimBLERemoteCharacteristic *d = a->getCharacteristic(NimBLEUUID("22EAC6E9-24D6-4BB5-BE44-B36ACE7C7BFB"));
    ask_ = a->getCharacteristic(NimBLEUUID("69D1D8F3-45E1-49A8-9821-9BBDFDAAD9D9"));
    if (!n || !d || !ask_) return;
    xQueueReset(events_); xStreamBufferReset(data_);
    if (!d->subscribe(true, [this](NimBLERemoteCharacteristic *, uint8_t *b, size_t k, bool) { xStreamBufferSend(data_, b, k, 0); })) return;
    if (!n->subscribe(true, [this](NimBLERemoteCharacteristic *, uint8_t *b, size_t k, bool) { AncsEvent e; if (AncsEvent::read(b, k, e) && (e.what == 2 || e.wanted())) xQueueSend(events_, &e, 0); })) return;
    link_ = 3; batteryAt_ = 0; level_ = nullptr;
    if (NimBLERemoteService *b = c->getService(NimBLEUUID((uint16_t)0x180F))) level_ = b->getCharacteristic(NimBLEUUID((uint16_t)0x2A19));
    s->updateConnParams(conn_, 96, 120, 0, 600);                   // 120 a 150 ms : moins de radio, bien assez vite
  }

  void reading() {
    if (level_ && (!batteryAt_ || millis() - batteryAt_ > 120000)) {
      batteryAt_ = millis() | 1;
      NimBLEAttValue v = level_->readValue();
      if (v.size() == 1 && v[0] <= 100) battery_ = v[0];
    }
    AncsEvent e;
    if (xQueueReceive(events_, &e, 0) != pdTRUE) return;
    if (e.what == 2) { char l[40]; snprintf(l, sizeof(l), "N:- %lX %u", (unsigned long)e.uid, e.cat); say(l); return; }
    if (!e.wanted()) return;
    static AncsReply r; static char l[AncsReply::LINE];
    uint8_t q[24]; uint8_t n = r.ask(e.uid, q);
    xStreamBufferReset(data_);
    if (!ask_->writeValue(q, n, true)) return;                    // retiree entre-temps
    uint32_t t = millis(); uint8_t b[128];
    while (millis() - t < 2500 && conn_ != NONE && !r.bad()) {
      size_t k = xStreamBufferReceive(data_, b, sizeof(b), pdMS_TO_TICKS(50));
      if (k && r.feed(b, k)) { if (r.line(e, l, sizeof(l))) cut(l); break; }
    }
    memset(l, 0, sizeof(l)); memset(b, 0, sizeof(b));
  }

  // Lignes courtes : le port USB natif jette ce qui depasse son tampon. N:<morceau ... puis N:>longueur totale:dernier morceau
  void cut(const char *t) {
    size_t n = strlen(t + 2), i = 2; char p[140];
    for (; n - (i - 2) > 120; i += 120) { snprintf(p, sizeof(p), "N:<%.120s", t + i); say(p); }
    snprintf(p, sizeof(p), "N:>%u:%s", (unsigned)n, t + i); say(p); memset(p, 0, sizeof(p));
  }
  void say(const char *t) { char *l = strdup(t); if (l && xQueueSend(lines_, &l, pdMS_TO_TICKS(200)) != pdTRUE) free(l); }

  volatile bool on_ = false, ready_ = false, saved_ = false, asked_ = false, open_ = false;
  volatile int todo_ = NOTHING, link_ = 0, bonds_ = 0, battery_ = -1;
  volatile uint16_t conn_ = NONE; volatile uint32_t windowAt_ = 0, connAt_ = 0;
  uint16_t tryConn_ = NONE; uint32_t tryAt_ = 0, triedOnce_ = 0, batteryAt_ = 0;
  NimBLEAddress who_[8]; int known_ = 0;                          // iPhone connus au moment de la connexion
  NimBLEAddress stranger_{}; NimBLERemoteCharacteristic *ask_ = nullptr, *level_ = nullptr;
  QueueHandle_t lines_ = nullptr, events_ = nullptr; StreamBufferHandle_t data_ = nullptr;
};
