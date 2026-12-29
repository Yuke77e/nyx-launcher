// envoi.h - emission d'une trame a la fois, sans reemission automatique du controleur.
// La boite CAN emet le meme identifiant que nous : si les deux partent ensemble, les deux controleurs se
// reessaient au meme instant et se heurtent en boucle, jusqu'a la mise en securite (vu sur la voiture).
// Ici, apres un choc, on laisse passer la boite et on reessaie un peu plus tard, a un moment tire au hasard.
// Logique pure, sans Arduino, testable sur PC.
#pragma once
#include <stdint.h>
#include <string.h>

class Envoi {
 public:
  typedef bool (*Hw)(const uint8_t d[8]);        // met la trame dans le controleur, un seul essai
  typedef uint32_t (*Rnd)();
  Envoi(Hw h, Rnd r) : hw_(h), rnd_(r) {}
  uint32_t chocs = 0, perdues = 0, reessais = 0;   // reessais : trames de coupe ratees puis relancees

  // once : remplace ce qui attendait ; reessayee des que la boite a fini sa trame (0,7 ms :
  // plus tot on la heurte encore), pendant 14 ms : meme juste apres sa derniere trame, la coupe annule son message (vu sur la voiture)
  bool send(const uint8_t d[8], bool once, uint32_t us) {
    if (st_ != LIBRE && !once) return false;
    if (!hw_(d)) return false;
    memcpy(d_, d, 8); once_ = once; st_ = PARTI; first_ = at_ = us;
    return true;
  }
  bool idle() const { return st_ == LIBRE; }
  void reset() { st_ = LIBRE; }
  void done(bool ok, bool choc, uint32_t us) {
    if (choc) chocs++;
    if (st_ != PARTI) return;
    if (ok) { st_ = LIBRE; return; }
    if (once_) reessais++;
    st_ = ATTEND; at_ = us + (!choc ? 0 : once_ ? 700 : 2000 + rnd_() % 4000);
  }
  void tick(uint32_t us) {
    if (st_ == PARTI && us - at_ > 30000) { st_ = LIBRE; perdues++; }
    if (st_ != ATTEND) return;
    if (us - first_ > (once_ ? 14000u : 25000u)) { st_ = LIBRE; perdues++; return; }
    if ((int32_t)(us - at_) >= 0 && hw_(d_)) { st_ = PARTI; at_ = us; }
  }

 private:
  enum Etat { LIBRE, PARTI, ATTEND } st_ = LIBRE;
  Hw hw_; Rnd rnd_;
  uint8_t d_[8]; bool once_ = false; uint32_t first_ = 0, at_ = 0;
};
