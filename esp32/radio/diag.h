// diag.h - questions de lecture au module des radars (PTS), au format KWP2000 sur CAN : question 0x733, reponse 0x4F3.
// Identifiants : tables MBUX-Port. Lecture seule : tout autre service (effacement, codage, commande) est refuse ici.
// Logique pure, sans Arduino, testable sur PC.
#pragma once
#include <stdint.h>
#include <string.h>
#include <stdio.h>

class Diag {
 public:
  typedef bool (*Tx)(const uint8_t d[8]);
  typedef void (*Out)(const char *);
  Diag(Tx t, Out o) : tx_(t), out_(o) {}

  static bool allowed(const uint8_t *p, uint8_t n) {
    if (n == 2 && p[0] == 0x10) return p[1] == 0x81 || p[1] == 0x92;     // session normale, session de diagnostic
    if (n == 2 && p[0] == 0x1A) return p[1] == 0x86 || p[1] == 0x87;     // references du module (pas le numero de chassis)
    return n == 2 && p[0] == 0x21;                                       // lecture d'un bloc de valeurs
  }
  // Trame 0x01C, lue par tous les modules : les deux seuls messages qu'une valise envoie avant de lire les radars
  // (enregistrement) : ouvrir la session de diagnostic, la garder ouverte. Sans rappel elle se ferme seule en 2 a 3 s.
  static bool globalFrame(uint8_t a, uint8_t b, uint8_t f[8]) {
    if (!((a == 0x10 && b == 0x92) || (a == 0x3E && b == 0x02))) return false;
    memset(f, 0, 8); f[0] = 2; f[1] = a; f[2] = b; return true;
  }
  bool idle() const { return st_ == REPOS && !fc_; }
  bool ask(const uint8_t *p, uint8_t n) {
    if (st_ != REPOS || !allowed(p, n)) return false;
    memset(f_, 0xFF, 8); f_[0] = n; memcpy(f_ + 1, p, n); st_ = A_ENVOYER; return true;
  }
  void onFrame(const uint8_t *d, uint8_t dlc, uint32_t now) {
    if (st_ != ATTEND || dlc < 2) return;
    uint8_t t = d[0] >> 4;
    if (t == 0 && d[0] >= 1 && d[0] <= 7 && d[0] < dlc) {
      if (d[0] == 3 && d[1] == 0x7F && d[3] == 0x78) { at_ = now; wait_ = 3000; return; }   // "patiente"
      len_ = got_ = d[0]; memcpy(b_, d + 1, len_); finish();
    } else if (t == 1 && dlc == 8) {
      len_ = (d[0] & 15) << 8 | d[1]; if (len_ < 8 || len_ > sizeof(b_)) { fail("trop long"); return; }
      memcpy(b_, d + 2, 6); got_ = 6; seq_ = 1; at_ = now; wait_ = 500; fc_ = true;
    } else if (t == 2 && got_ && got_ < len_) {
      if ((d[0] & 15) != (seq_ & 15)) { fail("suite perdue"); return; }
      uint16_t k = len_ - got_; if (k > 7) k = 7; if (k > dlc - 1) k = dlc - 1;
      memcpy(b_ + got_, d + 1, k); got_ += k; seq_++; at_ = now;
      if (got_ >= len_) finish();
    }
  }
  void tick(uint32_t now) {
    if (fc_) { static const uint8_t c[8] = {0x30, 0, 5, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF}; if (tx_(c)) fc_ = false; return; }
    if (st_ == A_ENVOYER && tx_(f_)) { st_ = ATTEND; at_ = now; wait_ = 250; got_ = len_ = 0; }
    else if (st_ == ATTEND && now - at_ > wait_) fail("pas de reponse");
  }
  void reset() { st_ = REPOS; fc_ = false; }

 private:
  void finish() {
    char l[2 + 3 * sizeof(b_) + 1]; int p = snprintf(l, sizeof(l), "K:");
    for (uint16_t i = 0; i < len_; i++) p += snprintf(l + p, sizeof(l) - p, "%02X", b_[i]);
    reset(); out_(l);
  }
  void fail(const char *w) { char l[40]; snprintf(l, sizeof(l), "K:- %s", w); reset(); out_(l); }
  enum Etat { REPOS, A_ENVOYER, ATTEND } st_ = REPOS;
  Tx tx_; Out out_;
  uint8_t f_[8], b_[128], seq_ = 0; uint16_t len_ = 0, got_ = 0; bool fc_ = false; uint32_t at_ = 0, wait_ = 0;
};
