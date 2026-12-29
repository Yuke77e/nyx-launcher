// maj.h - mise a jour du programme par la liaison serie, sans bouton BOOT ni debranchement.
// Le poste envoie "U:<taille> <md5>", attend "U:pret", puis le programme par blocs de 1024 octets, chacun confirme par "U:<recus>".
// Le nouveau programme va dans l'autre moitie de la memoire ; l'ancien reste en place si quoi que ce soit echoue.
// Logique sans Arduino (flux, ecriture et horloge en parametres), testable sur PC.
#pragma once
#include <stdint.h>
#include <stdio.h>
#include <string.h>

template <class In, class Up, class Say, class Ms, class Nap>
bool miseAJour(const char *cmd, In &in, Up &up, Say say, Ms ms, Nap nap) {
  unsigned long size = 0; char md5[33] = "", l[48];
  if (sscanf(cmd, "%lu %32s", &size, md5) != 2 || strlen(md5) != 32 || size < 100000 || size > 0x140000) { say("U:erreur demande invalide"); return false; }
  if (!up.begin(size) || !up.setMD5(md5)) { up.abort(); say("U:erreur memoire refusee"); return false; }
  say("U:pret");
  static uint8_t b[1024];
  unsigned long got = 0;
  while (got < size) {
    size_t want = size - got < sizeof(b) ? size - got : sizeof(b), n = 0;
    uint32_t last = ms();
    while (n < want) {
      int c = in.available() ? in.read() : -1;
      if (c >= 0) { b[n++] = (uint8_t)c; last = ms(); }
      else if (ms() - last > 4000) { up.abort(); say("U:erreur plus rien recu"); return false; }
      else nap();
    }
    if (got == 0 && b[0] != 0xE9) { up.abort(); say("U:erreur ce n'est pas un programme"); return false; }
    if (up.write(b, n) != n) { up.abort(); say("U:erreur ecriture"); return false; }
    got += n;
    snprintf(l, sizeof(l), "U:%lu", got); say(l);
  }
  if (!up.end()) { say("U:erreur verification"); return false; }
  say("U:ok");
  return true;
}
