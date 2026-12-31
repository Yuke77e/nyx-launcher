// ancs.h - notifications de l'iPhone (service public d'Apple "ANCS") : lecture des messages recus, sans Arduino, testable sur PC.
// Rien n'est garde : chaque notification part en une ligne sur la liaison serie, puis est oubliee.
//   N:+ <uid> <categorie> <drapeaux> <appli> <titre> <sous-titre> <texte>   les quatre derniers en hexa (UTF-8), - si vide
//   envoyee en morceaux de 120 caracteres (bt.h) : N:<debut, N:<suite, N:>longueur:fin
//   N:- <uid> <categorie>                                                   notification retiree (appel decroche ou termine, message lu)
#pragma once
#include <stdint.h>
#include <string.h>
#include <stdio.h>

struct AncsEvent {
  uint8_t what, flags, cat; uint32_t uid;                       // what : 0 ajoutee, 1 modifiee, 2 retiree
  static bool read(const uint8_t *d, size_t n, AncsEvent &e) {
    if (n < 8) return false;
    e.what = d[0]; e.flags = d[1]; e.cat = d[2]; e.uid = d[4] | d[5] << 8 | (uint32_t)d[6] << 16 | (uint32_t)d[7] << 24;
    return e.what <= 2;
  }
  bool call() const { return cat == 1 || cat == 12; }           // appel entrant, appel en cours
  // A lire ? Tout ce qui etait deja la avant la connexion est ignore, sauf un appel.
  bool wanted() const {
    if (cat > 12) return false;
    if (what == 0) return call() || !(flags & 4);
    return what == 1 && call();
  }
};

class AncsReply {
 public:
  static const int PARTS = 4;
  // Demande : appli, titre, sous-titre, texte. Renvoie la longueur.
  uint8_t ask(uint32_t uid, uint8_t *b) {
    static const uint16_t max[PARTS] = {0, 64, 48, 200};
    uid_ = uid; got_ = 0; done_ = bad_ = false; attr_ = -1; seen_ = 0;
    for (int i = 0; i < PARTS; i++) len_[i] = 0;
    uint8_t n = 0; b[n++] = 0; put(b + n, uid); n += 4;
    for (int i = 0; i < PARTS; i++) { b[n++] = i; if (max[i]) { b[n++] = max[i] & 255; b[n++] = max[i] >> 8; } }
    return n;
  }
  // Morceaux de la reponse, coupes n'importe ou. Vrai quand tout est la.
  bool feed(const uint8_t *d, size_t n) {
    while (n-- && !done_ && !bad_) {
      uint8_t c = *d++;
      if (got_ < 5) { head_[got_++] = c; if (got_ == 5) { uint8_t u[4]; put(u, uid_); bad_ = head_[0] || memcmp(head_ + 1, u, 4); } continue; }
      if (attr_ < 0) { attr_ = c; step_ = 0; if (attr_ >= PARTS) bad_ = true; continue; }
      if (step_ == 0) { want_ = c; step_ = 1; continue; }
      if (step_ == 1) { want_ |= c << 8; step_ = 2; if (!want_) next(); continue; }
      if (len_[attr_] < sizeof(t_[0])) t_[attr_][len_[attr_]++] = c;
      if (!--want_) next();
    }
    return done_;
  }
  bool bad() const { return bad_; }
  int line(const AncsEvent &e, char *o, size_t size) const {
    int p = snprintf(o, size, "N:+ %lX %u %X", (unsigned long)e.uid, e.cat, e.flags);
    for (int i = 0; i < PARTS; i++) {
      if (p + 2 + 2 * len_[i] + 1 > (int)size) return 0;
      o[p++] = ' '; if (!len_[i]) o[p++] = '-';
      for (int k = 0; k < len_[i]; k++) p += snprintf(o + p, size - p, "%02X", t_[i][k]);
    }
    o[p] = 0; return p;
  }
  static const size_t LINE = 1024;

 private:
  static void put(uint8_t *b, uint32_t v) { for (int i = 0; i < 4; i++) b[i] = v >> (8 * i); }
  void next() { seen_ |= 1 << attr_; attr_ = -1; if (seen_ == (1 << PARTS) - 1) done_ = true; }
  uint32_t uid_ = 0; uint8_t head_[5], got_ = 0, step_ = 0, seen_ = 0; int attr_ = -1; uint16_t want_ = 0;
  uint8_t t_[PARTS][208]; uint16_t len_[PARTS] = {0, 0, 0, 0}; bool done_ = false, bad_ = false;
};
