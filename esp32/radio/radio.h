// radio.h - parle au compteur W203 comme la boite CAN le faisait (page AUDIO).
// Logique pure, sans Arduino, pour pouvoir la tester sur PC.
// Echange releve sur la voiture : 24 -> (25) -> 26, ids 0x1A4 / 0x1D0.
#pragma once
#include <stdint.h>
#include <string.h>
#include <stdio.h>

class Radio {
 public:
  typedef bool (*SendFn)(const uint8_t d[8], bool once);   // once : pas de reemission en cas de collision
  explicit Radio(SendFn s) : send_(s) { setText("NYX"); }

  void start(uint32_t now) { on_ = true; busy_ = false; ackHead_ = ackTail_ = 0; want26_ = false; last24_ = now - 1000; last26_ = now; lastOk_ = 0; okCount = 0; nokCount = 0; blocked = passed = passed24 = 0; pass24_ = 2; want29_ = heads(); open_ = 0; stage_ = 0; redraw(true); preDone_ = false; for (Page &p : page_) { p.up = p.want24 = false; p.at20 = 0; p.ack = 0; } }
  void stop() { on_ = false; busy_ = false; ackHead_ = ackTail_ = 0; }
  bool on() const { return on_; }
  uint32_t lastOk() const { return lastOk_; }
  uint32_t okCount = 0, nokCount = 0;

  // Texte UTF-8 -> caracteres surs pour le compteur (0x7E le fait planter : liste blanche stricte)
  void setText(const char *u) { put(line_[0], u, mode_ != 1); }
  void setArtist(const char *u) { put(line_[1], u, mode_ == 1 || mode_ >= 3); }
  // 0 : titre seul ; 1 : titre en haut, artiste dessous ; 2 : artiste en haut, titre dessous ; 3 : deux lignes de texte, 4 : page a quatre lignes (essais)
  void setMode(uint8_t m) {
    if (m > 4) return;
    mode_ = m; want26_ = true; want29_ = heads(); pass24_ = 2; line_[0].reset(); line_[1].reset();
  }
  void setFmt(uint8_t f) { fmt_ = f; want26_ = true; }   // essai : bits de mise en forme de la ligne de l'artiste
  uint8_t mode() const { return mode_; }

  // Essai : ligne du bas (ou du haut) envoyee telle quelle, avec les sequences du compteur (~L a la ligne, ~G taille, ~P position, ~N image). Vide : retour au titre.
  void setRaw(const char *t, bool top) {
    char *w = raw_[top];
    uint8_t n = 0; while (*t && n < sizeof(raw_[0]) - 1) { if (*t >= 0x20 && *t < 0x7F) w[n++] = *t; t++; }
    while (n && w[n - 1] == '~') n--;             // une sequence coupee peut planter l'ecran
    w[n] = 0; rawAt_ = 0; rawFmt_[top] = 0x10; fresh();
  }
  // Essai precis : octet de mise en forme au choix, avec ou sans effacement de l'ecran avant
  void setTry(const char *t, bool top, uint8_t fmt, bool clear) {
    bool w24 = want24_; setRaw(t, top); rawFmt_[top] = fmt; if (!clear) want24_ = w24;
  }
  // Lignes sous le titre : "xxyytexte|xxyytexte..." (position en hexa, dans l'ordre du dessin). Vide : retour a la ligne du haut.
  void setPieces(const char *t) {
    char s[8][24]; uint8_t n = 0; memset(s, 0, sizeof(s));
    while (*t && n < 8) {
      uint8_t k = 2; s[n][0] = '~'; s[n][1] = 'P';
      while (*t && *t != '|') { char c = *t++; if (k < 23 && (safe(c) || c == ' ')) s[n][k++] = c; }
      if (*t) t++;
      if (k > 6) n++; else memset(s[n], 0, 24);
    }
    if (n == segN_ && !memcmp(s, seg_, sizeof(s))) return;
    memcpy(seg_, s, sizeof(s)); segN_ = n; stage_ = 0;
    if (n) { want29_ = want24_ = false; redraw(true); } else fresh();
  }
  bool drawing() const { return stage_; }
  // Pages NAV et TEL. Echange releve sur des voitures avec GPS et telephone d'origine : 20 -> (21) -> 24 -> (25) -> 26.
  // b : contenu du 26 a partir du nombre de textes, sans le zero final ni la somme de controle.
  bool setPage(bool tel, const uint8_t *b, uint8_t n) {
    Page &p = page_[tel];
    if (n < 4 || n > sizeof(p.t)) return false;
    if (n == p.len && !memcmp(p.t, b, n)) return true;
    memcpy(p.t, b, n); p.len = n; p.want26 = true; p.bad = 0; return true;
  }
  void pageOff(bool tel) { Page &p = page_[tel]; p.len = 0; p.up = p.want24 = p.want26 = false; p.ack = 0; p.at20 = 0; p.pend = p.miss = p.ilen = p.xlen = p.t24 = 0; }
  // Essais de mise en page (NAV) : contenu du 24 a partir de l'octet qui suit "24", sans la somme de controle ; vide = celui d'origine
  bool setInit(const uint8_t *b, uint8_t n) {
    Page &p = page_[0];
    if (n > sizeof(p.i)) return false;
    if (n == p.ilen && !memcmp(p.i, b, n)) return true;
    memcpy(p.i, b, n); p.ilen = n; if (p.len) { p.want24 = p.want26 = true; p.bad = 0; } p.t24 = 4; return true;
  }
  // Un message isole de la page NAV (28 symboles ou 29 ligne du haut), envoye une fois apres le 26
  bool setExtra(const uint8_t *b, uint8_t n) {
    Page &p = page_[0];
    if (n < 6 || n > sizeof(p.x) || (b[0] != 0x28 && b[0] != 0x29)) return false;
    memcpy(p.x, b, n); p.xlen = n; p.tx = 4; return true;
  }
  bool setNav(const uint8_t *b, uint8_t n) { return setPage(false, b, n); }
  void navOff() { pageOff(false); }
  bool navUp() const { return page_[0].up; }
  uint32_t navOk = 0, navNok = 0, navMute = 0;    // messages de la page NAV acceptes, refuses, sans reponse
  uint32_t telOk() const { return page_[1].ok; } uint32_t telNok() const { return page_[1].nok; } uint32_t telMute() const { return page_[1].mute; }

 private:
  struct Line {
    char t[128] = {0}; size_t pos = 0; uint32_t since = 0;
    void reset() { pos = 0; since = 0; }
  };
  void put(Line &l, const char *u, bool body) {
    char t[128]; size_t n = 0;
    const uint8_t *p = (const uint8_t *)u;
    while (*p && n < sizeof(t) - 3) {
      if (*p < 0x80) { char c = (char)*p++; if (safe(c)) t[n++] = c; else if (c == '_' || c == '\t') t[n++] = ' '; continue; }
      if (*p == 0xC3 && p[1]) {
        uint8_t c = p[1]; p += 2;
        // U+00C0..U+00FF
        static const char map[] = "AAAAAAACEEEEIIIIDNOOOOOxOUUUUYTsaaaaaaaceeeeiiiidnooooo/ouuuuyty";
        t[n++] = map[c & 0x3F]; continue;
      }
      if (*p == 0xC5 && (p[1] == 0x92 || p[1] == 0x93)) { bool up = p[1] == 0x92; p += 2; t[n++] = up ? 'O' : 'o'; t[n++] = up ? 'E' : 'e'; continue; }
      if (*p == 0xE2 && p[1] == 0x80 && (p[2] == 0x98 || p[2] == 0x99)) { p += 3; t[n++] = '\''; continue; }
      if (*p == 0xE2 && p[1] == 0x80 && (p[2] == 0x93 || p[2] == 0x94)) { p += 3; t[n++] = '-'; continue; }
      p++; while ((*p & 0xC0) == 0x80) p++;   // caractere inconnu : ignore
    }
    t[n] = 0;
    if (n == 0) strcpy(t, " ");
    if (strcmp(t, l.t) == 0) return;
    strcpy(l.t, t); l.reset();
    if (body) want26_ = true; else if (mode_ && !segN_) want29_ = true;
  }

 public:
  const char *text() const { return line_[0].t; }

  // Trame 0x1A4 emise par la boite CAN du poste : on cohabite.
  // Elle envoie 24 (a t) puis 26 "AUDIO OFF" (a t+500 ms) chaque seconde, a 1 ou 2 ms pres.
  // 1) On finit d'envoyer notre texte juste AVANT son 26 : le compteur, occupe ~20 ms, ignore le sien.
  // 2) Des que son 26 commence, on glisse un debut de message plus long : ses suites (envoyees a l'aveugle
  //    5 et 10 ms apres) s'y rattachent, le message reste incomplet et n'est jamais affiche.
  // 3) S'il est affiche quand meme, on reecrit des que leur echange est termine.
  void onBox(const uint8_t *d, uint32_t now) {
    if (!withBox(now)) phases_ = 0;
    boxHeard_ = true; boxLast_ = now;
    ackHead_ = ackTail_ = 0;
    if (d[0] == 0x10) {
      if (busy_) { busy_ = false; want26_ = true; }
      closeBox();
      uint8_t slot = d[3] == 0x26 ? 1 : 0;
      boxAt_[slot] = now; phases_ |= (uint8_t)(1 << slot);
      open_ = slot + 1; openAt_ = now; boxFC_ = false; boxOk_ = false; preDone_ = false;
      if (slot == 1 && on_) {
        static const uint8_t cut[8] = {0x10, 0x19, PAGE, 0x26, 0x01, 0x00, 0x01, 0x12};
        send_(cut, true);
      }
      cut24_ = false;
      if (slot == 0 && on_ && mode_) {             // son 24 effacerait la ligne du haut
        if (pass24_) pass24_--;
        else {
          static const uint8_t cut[8] = {0x10, 0x22, PAGE, 0x24, 0x02, 0x00, 0x01, 0x01};
          cut24_ = send_(cut, true);
        }
      }
    } else if ((d[0] == 0xB4 && open_ == 2) || d[0] == 0xB7) closeBox();
  }
  uint32_t passed24 = 0;
  uint32_t blocked = 0, passed = 0;            // "AUDIO OFF" ignores / acceptes par le compteur
  bool withBox(uint32_t now) const { return boxHeard_ && now - boxLast_ < 3000; }

  // Trame 0x1D0 recue du compteur
  void onCluster(const uint8_t *d, uint8_t dlc, uint32_t now) {
    if (!on_ || dlc < 4) return;
    if (d[0] == 0x30) {
      if (open_ && !busy_) boxFC_ = true;
      if (busy_ && waitFC_) { waitFC_ = false; stMin_ = 5; nextCf_ = now + 4; }
      return;
    }
    if (d[0] < 0x10 && (d[1] == NAV || d[1] == TEL)) { onPage(page_[d[1] == TEL], d, now); return; }
    if (d[0] >= 0x10 || d[1] != PAGE) return;     // autres pages : pas encore gerees
    uint8_t len = d[0], pkg = d[2];
    if (len == 3 && (d[3] == 0x06 || d[3] == 0x15)) {   // accuse de reception du compteur
      if (d[3] == 0x06) { okCount++; lastOk_ = now; } else { nokCount++; want26_ = true; if (heads()) want29_ = true; }
      lastAck_ = now;
      if (stageAt_ && d[3] == 0x06 && !open_ && pkg == (stage_ == 1 ? 0x24 : stage_ == 3 ? 0x26 : 0x29)) stageNext();
      if (open_ == 2 && boxFC_ && pkg == 0x26 && now - openAt_ >= 30) boxOk_ = true;
      if (open_ == 1 && boxFC_ && pkg == 0x24 && now - openAt_ >= 30) boxOk_ = true;
      if (!withBox(now)) pushAck(0xB0 | (len + 1), 0, 0, 0);
      return;
    }
    if (pkg == 0x21 || pkg == 0x22 || (pkg == 0x27 && d[len] == 0xC4)) redraw(true);
    if (pkg == 0x21 || pkg == 0x22) pass24_ = 2;   // la page s'ouvre : laisse passer l'initialisation de la boite
    if (withBox(now)) return;                     // c'est la boite qui repond
    if (pkg == 0x21 || pkg == 0x22 || pkg == 0x25 || pkg == 0x27) {
      pushAck(0x03, PAGE, pkg, 0x06);
      pushAck(0xB0 | (len + 1), 0, 0, 0);
      if (pkg == 0x21 || pkg == 0x22) last24_ = now - 1000;  // le compteur (re)demande la page
      if (pkg == 0x25) want26_ = true;
    }
  }

  // Moment libre pour une autre trame : ni echange en cours, ni message attendu dans les 100 ms
  bool quiet(uint32_t now) const {
    if (!on_ || busy_ || open_ || stage_ || want26_ || want29_ || ackHead_ != ackTail_) return false;
    if (!withBox(now)) return now - last24_ > 100 && now - last24_ < 900 && now - last26_ > 60 && now - last26_ < 350;
    if (phases_ != 3) return false;
    uint32_t to24 = 1000 - (now - boxAt_[0]) % 1000, to26 = 1000 - (now - boxAt_[1]) % 1000;
    return to24 > 100 && to26 > 150 && now - boxLast_ > 40;
  }

  // A appeler souvent (toutes les ms)
  void tick(uint32_t now) {
    if (!on_) return;
    if (raw_[0][0] || raw_[1][0]) {               // un essai s'arrete tout seul au bout de 20 s
      if (!rawAt_) rawAt_ = now | 1;
      else if (now - rawAt_ > 20000) { raw_[0][0] = raw_[1][0] = 0; fresh(); }
    }
    if (open_ && now - openAt_ > (open_ == 2 || cut24_ ? 48u : 90u)) closeBox();
    if (busy_) {
      if (now - started_ > (withBox(now) ? 60u : 300u)) { busy_ = false; return; }
      if (waitFC_ || (int32_t)(now - nextCf_) < 0) return;
      uint8_t f[8] = {0}; f[0] = 0x20 | (seq_ & 0x0F);
      uint8_t k = len_ - off_ > 7 ? 7 : len_ - off_;
      memset(f + 1, 0x20, 7);
      memcpy(f + 1, buf_ + off_, k);
      if (!send_(f, false)) return;
      off_ += k; seq_++; nextCf_ = now + stMin_;
      if (off_ >= len_) busy_ = false;
      return;
    }
    if (ackHead_ != ackTail_) {
      uint8_t f[8] = {0}; memcpy(f, acks_[ackTail_], 4);
      if (send_(f, false)) ackTail_ = (ackTail_ + 1) % 8;
      return;
    }
    for (Page &p : page_) if (p.ack && !open_) {
      const uint8_t f[8] = {0x03, p.id, p.ack, 0x06, 0, 0, 0, 0};
      if (send_(f, false)) p.ack = 0;
      return;
    }
    if (withBox(now)) {
      if (phases_ != 3 || open_ || now - boxLast_ < 4 || now - lastAck_ < 10) return;
      uint32_t to24 = 1000 - (now - boxAt_[0]) % 1000, to26 = 1000 - (now - boxAt_[1]) % 1000;
      if (to26 <= 70) {                          // juste avant son "AUDIO OFF"
        if (!preDone_ && fits(to26, body())) { if (pkg26(now)) { preDone_ = true; last26_ = now; want26_ = false; } }
        return;
      }
      if (mode_ && !pass24_ && to24 <= 70) {     // juste avant son 24 : notre ligne du haut
        if (!preDone_ && fits(to24, mode_ >= 3 ? multi24() : segN_ ? body() : top())) {
          if (begin(len_, now)) { preDone_ = true; last29_ = now; want29_ = false; }
        }
        return;
      }
      if (to24 < 80 || to26 < 120) return;
      free(now, 300);
      return;
    }
    if (now - last24_ >= 1000) { if (pkg24(now)) last24_ = now; return; }
    // ne coupe pas l'echange 24 -> 25 en cours
    if (now - last24_ < 80) return;
    free(now, 450);
  }

  // Largeurs en pixels des caracteres du compteur, espace d'un pixel compris (verifiees sur photo : ecran d'environ 64 px)
  static uint8_t width(char c) {
    if (c >= 'a' && c <= 'z') { static const char w[] = "66676686356397766667579766" "6"; return w[c - 'a'] - '0'; }
    if (c >= 'A' && c <= 'Z') return c == 'I' ? 3 : c == 'W' ? 11 : c == 'M' || c == 'N' ? 8 : 7;
    if (c >= '0' && c <= '9') return 7;
    if (strchr(".,:'!", c)) return 3;
    return 6;
  }
  static bool safe(char c) {
    return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || (c && strchr(" -.,'()!?:/&+", c));
  }

 private:
  // Envoie nous-memes l'initialisation de la page : elle efface l'ecran, sinon les restes de l'essai se superposent
  void fresh() { if (segN_) { want26_ = true; redraw(true); return; } want26_ = true; want29_ = heads(); want24_ = true; }
  bool heads() const { return (mode_ == 1 || mode_ == 2) && !segN_; }   // la ligne du haut sert-elle au texte ?
  // Morceaux places a la main. Chaque morceau efface ce qui est au-dessus et a gauche de lui : ordre de bas en haut
  // et de droite a gauche, puis la ligne du titre. Le suivant part quand le compteur a accepte le precedent.
  // Etapes : 1 initialisation, 3 ligne vide (la premiere
  // ligne apres une initialisation efface tout l'ecran), 2 morceaux, puis le titre. Le titre reste cache jusque-la : rien n'est dessine deux fois.
  void redraw(bool clear) { if (!segN_ || (stage_ && !clear)) return; stage_ = clear ? 1 : 2; segI_ = 0; tries_ = 0; stageAt_ = 0; }
  bool stageTick(uint32_t now) {
    if (!stage_) return false;
    if (stageAt_ && now - stageAt_ < 250) return false;
    if (stageAt_ && ++tries_ > 5) stageNext();
    if (!stage_) return false;
    uint8_t n;
    if (stage_ == 1) n = init24();
    else if (stage_ == 3) n = body();
    else {
      uint8_t *b = buf_, k = strlen(seg_[segI_]);
      b[0] = PAGE; b[1] = 0x29; b[2] = 0x00; memcpy(b + 3, seg_[segI_], k); b[3 + k] = 0; n = k + 5; checksum(b, n);
    }
    if (begin(n, now)) stageAt_ = now | 1;
    return true;
  }
  void stageNext() {
    stageAt_ = 0; tries_ = 0;
    if (stage_ == 1) { stage_ = 3; return; }
    if (stage_ == 3) stage_ = 2; else segI_++;
    if (segI_ >= segN_) { stage_ = 0; want26_ = true; }
  }
  void closeBox() {
    if (open_ == 2) { if (boxOk_) passed++; else blocked++; if (boxFC_) want26_ = true; }
    if (open_ == 1 && mode_) { if (boxOk_) passed24++; if (boxOk_ && segN_) redraw(true); want29_ = want29_ || (boxOk_ && heads()); if (boxOk_ && mode_ >= 3) want26_ = true; }
    open_ = 0;
  }
  static const uint8_t PAGE = 0x03, NAV = 0x04, TEL = 0x05;
  struct Page {
    uint8_t id, t[54], i[32], x[32], len = 0, ilen = 0, xlen = 0, t24 = 0, tx = 0, ack = 0; bool up = false, want24 = false, want26 = false;
    uint32_t at = 0, at20 = 0, pend = 0, ok = 0, nok = 0, mute = 0; uint8_t miss = 0, bad = 0;
    explicit Page(uint8_t i) : id(i) {}
  };
  void onPage(Page &p, const uint8_t *d, uint32_t now) {
    if (!p.len) return;                           // page pas demandee : on laisse le compteur sans reponse, comme avant
    uint8_t pkg = d[2];
    if (d[0] == 3 && (d[3] == 0x06 || d[3] == 0x15)) {
      lastAck_ = now;
      if (pkg == 0x26) p.pend = 0;
      if (pkg == 0x24) p.t24 = 0;
      if (p.xlen && pkg == p.x[0]) p.xlen = 0;
      p.miss = 0;
      if (d[3] == 0x06) { if (pkg == 0x26) { p.ok++; p.up = true; } }
      else { p.nok++; if (pkg == 0x26) p.want26 = ++p.bad < 3; }   // refuse trois fois : on attend le contenu suivant
      count(p); return;
    }
    if (pkg == 0x21 || pkg == 0x22 || pkg == 0x25 || pkg == 0x27) p.ack = pkg;
    if (pkg == 0x21 || pkg == 0x22) p.want24 = true;
    if (pkg == 0x25) p.want26 = true;
  }
  void count(const Page &p) { if (p.id == NAV) { navOk = p.ok; navNok = p.nok; navMute = p.mute; } }
  // Vrai si quelque chose est parti pour cette page
  bool pageTick(Page &p, uint32_t now) {
    if (!p.len) return false;
    if (p.pend && now - p.pend > 400) {           // pas de reponse : on renvoie, puis on rouvre la page
      p.pend = 0; p.mute++; p.want26 = true; count(p);
      if (++p.miss >= 3) { p.miss = 0; p.up = p.want26 = p.want24 = false; p.at20 = 0; }
    }
    if (p.t24 && p.up && !p.pend && !p.want26 && now - p.at >= 150) { p.t24--; p.want24 = p.want26 = true; }   // mise en page d'essai sans reponse : on renvoie
    if (p.want24) {
      static const uint8_t nav[12] = {NAV, 0x24, 0x03, 0x00, 0x01, 0x03, 0, 0, 0, 0, 0, 0};
      static const uint8_t tel[27] = {TEL, 0x24, 0x02, 0x60, 0x01, 0x04, 0, 0, 0, 0x15, 0, 0x01, 0, 0x02, 0, 0x03, 0, 0x04, 0, 0x05, 0,   // quatre lignes, sans symbole
                                      'T', 'E', 'L', ' ', ' ', 0};
      uint8_t n = p.id == NAV ? 12 : 27;
      memcpy(buf_, p.id == NAV ? nav : tel, n); if (p.ilen) { memcpy(buf_ + 2, p.i, p.ilen); n = 2 + p.ilen; } checksum(buf_, n + 1);
      if (begin(n + 1, now)) { p.want24 = false; p.at = now; }
      return true;
    }
    if (p.up || p.want26) {
      if ((p.want26 && now - p.at >= 150) || now - p.at >= 5000) {
        buf_[0] = p.id; buf_[1] = 0x26; buf_[2] = 0x01; buf_[3] = 0x00;
        memcpy(buf_ + 4, p.t, p.len); buf_[4 + p.len] = 0; checksum(buf_, p.len + 6);
        if (begin(p.len + 6, now)) { p.want26 = false; p.at = now; p.pend = now | 1; }
        return true;
      }
    }
    if (p.xlen && p.up && !p.want26 && !p.pend && now - p.at >= 150) {
      buf_[0] = p.id; memcpy(buf_ + 1, p.x, p.xlen); checksum(buf_, p.xlen + 2);
      if (begin(p.xlen + 2, now)) { if (!--p.tx) p.xlen = 0; p.at = now; }
      return true;
    }
    if (!p.up && (!p.at20 || now - p.at20 >= 3000)) {   // s'annoncer jusqu'a ce que la page soit acceptee
      const uint8_t f[8] = {0x05, p.id, 0x20, 0x02, 0x11, (uint8_t)(p.id == NAV ? 0xC2 : 0xC1), 0, 0};
      if (send_(f, false)) p.at20 = now | 1;
      return true;
    }
    return false;
  }
  static const int LINE_PX = 57;

  static void checksum(uint8_t *p, uint8_t len) {
    uint8_t cs = 0xFF;
    for (uint8_t i = 0; i < len - 1; i++) cs -= (uint8_t)(i + p[i]);
    p[len - 1] = cs;
  }
  void pushAck(uint8_t a, uint8_t b, uint8_t c, uint8_t d) {
    uint8_t n = (ackHead_ + 1) % 8; if (n == ackTail_) return;
    uint8_t *q = acks_[ackHead_]; q[0] = a; q[1] = b; q[2] = c; q[3] = d; ackHead_ = n;
  }
  bool begin(uint8_t len, uint32_t now) {
    uint8_t f[8]; f[0] = 0x10; f[1] = len; memcpy(f + 2, buf_, 6);
    len_ = len; off_ = 6; seq_ = 1; 
    if (!send_(f, false)) return false;
    busy_ = true; waitFC_ = true; started_ = now;
    return true;
  }
  uint8_t init24() {                             // la meme initialisation que la boite
    static const uint8_t t[27] = {PAGE, 0x24, 0x02, 0x00, 0x01, 0x01, 0, 0, 0, 0x12, 0, 0x01, 0, 0x02, 0,
                                  0x20, 0x20, 0x20, 0x20, 0x20, 0x20, 0x20, 0x20, 0x20, 0x20, 0x00, 0x00};
    memcpy(buf_, t, 27); checksum(buf_, 27); return 27;
  }
  bool pkg24(uint32_t now) {
    if (mode_) want29_ = heads();
    if (mode_ >= 3) return begin(multi24(), now);
    return begin(init24(), now);
  }
  // Un texte trop large defile lettre par lettre (demande de l'utilisateur) ; la ligne du haut passe page par page, coupee entre les mots.
  static const uint32_t PAGE_MS = 1500, SCROLL_MS = 330;
  static uint8_t thin(char c) {                  // police fine de la ligne du haut, mesuree sur la video
    if (strchr("il.,:'!I", c)) return 2;
    if (c == ' ' || c == 'r' || c == 't' || c == 'f' || c == 'j') return 4;
    if (c == 'm' || c == 'w' || c == 'M' || c == 'W') return 8;
    return (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') ? 6 : 5;
  }
  bool isTop(const Line &l) const { return (mode_ == 1 && &l == &line_[0]) || (mode_ == 2 && &l == &line_[1]); }
  int px(const Line &l, size_t from, size_t to) const { int w = 0; bool t = isTop(l); while (from < to) { w += t ? thin(l.t[from]) : width(l.t[from]); from++; } return w; }
  uint8_t cut(const Line &l, size_t &from) const {        // nombre de caracteres de la page qui commence a from
    while (l.t[from] == ' ') from++;
    size_t L = strlen(l.t) - from; const char *p = l.t + from; uint8_t n = 0;
    while (n < L && n < (isTop(l) ? 15 : 18) && px(l, from, from + n + 1) <= LINE_PX) n++;
    if (n == L || p[n] == ' ') return n;
    uint8_t k = n; while (k && p[k] != ' ') k--;
    return k ? k : n;
  }
  uint8_t fill(const Line &l, size_t from) const {        // nombre de caracteres qui tiennent a partir de from
    uint8_t n = 0; while (l.t[from + n] && n < 18 && px(l, from, from + n + 1) <= LINE_PX) n++;
    return n;
  }
  bool moving(const Line &l) const { return px(l, 0, strlen(l.t)) > LINE_PX || strlen(l.t) > (isTop(l) ? 15u : 18u); }
  bool step(Line &l, uint32_t now) const {
    if (!moving(l)) return false;
    if (!l.since) { l.since = now | 1; return false; }
    if (!isTop(l)) {
      bool end = !l.t[l.pos + fill(l, l.pos)];
      if (now - l.since < (!l.pos || end ? PAGE_MS : SCROLL_MS)) return false;
      l.pos = end ? 0 : l.pos + 1; l.since = now | 1;
      while (l.t[l.pos] == ' ') l.pos++;
      return true;
    }
    if (now - l.since < PAGE_MS) return false;
    size_t p = l.pos, start; uint8_t n = cut(l, p); start = p; p += n;
    if (l.t[p] && l.t[p] != ' ') {               // mot plus large que l'ecran : sa fin, calee a droite
      size_t e = p, q; while (l.t[e] && l.t[e] != ' ') e++;
      for (q = e; q > start + 1 && px(l, q - 1, e) <= LINE_PX; q--) {}
      if (q < p) p = q;
    }
    while (l.t[p] == ' ') p++;
    l.pos = l.t[p] ? p : 0; l.since = now | 1;
    return true;
  }
  uint8_t window(const Line &l, char *w) const {
    size_t p = l.pos; uint8_t n = !moving(l) ? strlen(l.t) : isTop(l) ? cut(l, p) : fill(l, p);
    if (n > 20) n = 20;
    memcpy(w, l.t + p, n); return n;
  }
  Line &low() { return line_[mode_ == 1 ? 1 : 0]; }      // ligne du bas (la seule en mode 0)
  Line &high() { return line_[mode_ == 1 ? 0 : 1]; }

  // Fin de notre message 11 a 15 ms avant l'instant vise
  static bool fits(uint32_t to, uint8_t len) {
    uint32_t cfs = (uint32_t)(len - 6 + 6) / 7;
    return to <= 7 + 8 + 5 * (cfs - 1) && to >= 11 + 5 * (cfs - 1);
  }
  // Moment libre : ce qui a change d'abord, sinon on rafraichit la ligne du bas
  void free(uint32_t now, uint32_t every) {
    if (want24_) {
      if (begin(init24(), now)) want24_ = false;
      return;
    }
    if (!want26_ && !want29_ && (pageTick(page_[0], now) || pageTick(page_[1], now))) return;
    if (stageTick(now)) return;
    bool top29 = heads();
    if (top29 && step(high(), now)) want29_ = true;
    if (step(low(), now)) want26_ = true;
    if (mode_ >= 3 && step(line_[1], now)) want26_ = true;
    if (top29 && want29_) { if (begin(top(), now)) { last29_ = now; want29_ = false; } return; }
    if (want26_ || now - last26_ >= every) { if (pkg26(now)) { last26_ = now; want26_ = false; } }
  }
  uint8_t top() {                                // 29 : ligne du haut
    char w[48]; uint8_t n, *b = buf_;
    bool raw = raw_[1][0];
    if (raw) { n = strlen(raw_[1]); memcpy(w, raw_[1], n); } else n = window(high(), w);
    b[0] = PAGE; b[1] = 0x29; b[2] = raw ? rawFmt_[1] : 0x10; memcpy(b + 3, w, n); b[3 + n] = 0x00;
    checksum(b, n + 5); return len_ = n + 5;
  }
  uint8_t multi24() {                            // 24 avec deux ou quatre lignes de texte
    static const uint8_t two[27] = {PAGE, 0x24, 0x02, 0x00, 0x01, 0x02, 0, 0, 0, 0x12, 0, 0x01, 0, 0x02, 0,
                                    0x20, 0x20, 0x20, 0x20, 0x20, 0x20, 0x20, 0x20, 0x20, 0x20, 0x00, 0x00};
    static const uint8_t four[24] = {PAGE, 0x24, 0x02, 0x60, 0x00, 0x04, 0, 0, 0, 0x15, 0, 0x01, 0, 0x02, 0, 0x03, 0, 0x04, 0,
                                     0x01, 0x10, 0x20, 0x00, 0x00};
    len_ = mode_ == 3 ? 27 : 24;
    memcpy(buf_, mode_ == 3 ? two : four, len_); checksum(buf_, len_); return len_;
  }
  uint8_t body() {
    if (raw_[0][0]) {
      uint8_t n = strlen(raw_[0]), *b = buf_;
      b[0] = PAGE; b[1] = 0x26; b[2] = 0x01; b[3] = 0x00; b[4] = 1; b[5] = n + 2; b[6] = rawFmt_[0]; memcpy(b + 7, raw_[0], n); b[7 + n] = 0;
      checksum(b, n + 9); return len_ = n + 9;
    }
    uint8_t *b = buf_, k = 5, lines = mode_ == 4 ? 4 : mode_ == 3 ? 2 : 1;
    b[0] = PAGE; b[1] = 0x26; b[2] = 0x01; b[3] = 0x00; b[4] = lines;
    for (uint8_t i = 0; i < lines; i++) {
      char w[24] = " "; uint8_t n = 1, which = lines == 4 ? i - 1 : i;
      if (segN_ && stage_) n = 0; else if (lines == 1) n = window(low(), w); else if (which < 2) n = window(line_[which], w);
      if (!n) { n = 1; w[0] = ' '; }
      b[k] = n + 2; b[k + 1] = lines > 1 && which == 1 ? fmt_ : 0x10; memcpy(b + k + 2, w, n); k += n + 2;
    }
    b[k] = 0x00; checksum(b, k + 2); return len_ = k + 2;
  }
  bool pkg26(uint32_t now) { return begin(body(), now); }

  SendFn send_;
  Line line_[2];
  char seg_[8][24] = {{0}}; uint8_t segN_ = 0, segI_ = 0, stage_ = 0, tries_ = 0; uint32_t stageAt_ = 0;
  char raw_[2][45] = {{0}, {0}}; uint8_t rawFmt_[2] = {0x10, 0x10}; bool want24_ = false; uint32_t rawAt_ = 0;
  Page page_[2] = {Page(NAV), Page(TEL)};
  uint8_t mode_ = 0, pass24_ = 0; bool want29_ = false, cut24_ = false; uint8_t fmt_ = 0x10; uint32_t last29_ = 0;
  bool on_ = false, busy_ = false, waitFC_ = false, want26_ = false;
  uint8_t buf_[64], len_ = 0, off_ = 0, seq_ = 1, stMin_ = 5;
  uint8_t acks_[8][4]; uint8_t ackHead_ = 0, ackTail_ = 0;
  uint8_t open_ = 0; bool boxFC_ = false, boxOk_ = false, preDone_ = false; uint32_t openAt_ = 0, lastAck_ = 0;
  bool boxHeard_ = false; uint8_t phases_ = 0; uint32_t boxLast_ = 0, boxAt_[2] = {0, 0};
  uint32_t started_ = 0, nextCf_ = 0, last24_ = 0, last26_ = 0, lastOk_ = 0;
};
