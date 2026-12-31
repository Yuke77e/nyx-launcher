#!/usr/bin/env python3
"""kombi.py - pont ESP32 <-> LIVI <-> Nyx, tourne en root sur le poste (python de Termux).
 - lit le titre et le guidage CarPlay dans LIVI (127.0.0.1:6443) et les affiche au compteur par l'ESP32 ;
 - decode le CAN de la voiture et le donne a Nyx sur 127.0.0.1:3160 (lignes L: E: O: R: W: U: V: S:) ;
 - apprentissage depuis l'ecran du poste : Nyx envoie "learn list | start <cle> | stop | reset [cle]",
   les reponses sont des lignes J:{...} ; valeurs en direct et enregistrement : voir Live. Les reglages appris sont dans kombi-map.json.
Usage : kombi.py            en arriere-plan, journal /data/local/tmp/kombi.log
        kombi.py -f         au premier plan
        kombi.py --flash f  met a jour le programme de l'ESP32 (firmware v10 ou plus), sans le debrancher
        kombi.py --essai nav|bas|rue|tel|audio|radar|ecoute|tout|stop  essais, voiture a l'arret (firmware v16 ou plus)
        kombi.py --install  se lance aussi a chaque demarrage (ajoute une ligne a boot.sh)
"""
import glob, hashlib, json, os, queue, re, select, signal, socket, ssl, struct, sys, termios, threading, time, unicodedata

D = os.environ.get('KOMBI_DIR', '/data/local/tmp')
LIVI = int(os.environ.get('KOMBI_LIVI', '6443'))
PORT = int(os.environ.get('KOMBI_PORT', '3160'))
TTY = os.environ.get('KOMBI_TTY', '/dev/ttyACM*')
GUIDE_METRES = 1000          # le guidage passe devant le titre a partir de cette distance
IDLE = 'NYX'                 # affiche quand rien ne joue


def log(*a):
    print(time.strftime('%H:%M:%S'), *a, flush=True)


# ---------------------------------------------------------------- CAN -> lignes pour Nyx
class Car:
    """Dernier contenu de chaque trame ; bits verifies sur la voiture sauf mention."""
    def __init__(self, learned):
        self.f, self.learned, self.wet, self.wet_at = {}, learned, 0, 0
        self.volt = self.engine_at = 0; self.speed = None

    def on(self, key):
        """Etat d'une commande, avec le reglage appris s'il y en a un. None : pas encore recu."""
        m = self.learned.get(key)
        if key == 'br' and (not m or m[0] == 0x003) and self.f.get(0x003, b'\0')[0] & 3 == 3: return 0      # 3 = pas d'information (contact coupe, vu sur la voiture), pas un appui
        if m: return on_bit(self.f, m)
        if key == 'rev':
            g = self.gear() if 0x003 in self.f else None
            return None if g is None else int(g == 'R')
        got = [x for x in (on_bit(self.f, m) for m in DEFAULT[key]) if x is not None]
        return max(got) if got else None

    def known(self, *keys):
        return ','.join('%s=%d' % (k, v) for k, v in ((k, self.on(k)) for k in keys) if v is not None)

    def feed(self, ident, data):
        self.f[ident] = data

    def bit(self, ident, byte, mask):
        d = self.f.get(ident)
        return 1 if d and len(d) > byte and d[byte] & mask else 0

    def lines(self):
        f, b, out = self.f, self.bit, []
        if 0x00A in f: out.append('L:' + self.known('hb', 'lb', 'pk', 'ff', 'rf', 'br', 'tl', 'tr'))
        rev = self.known('rev')
        if rev: out.append('R:' + rev)
        e = []
        d = f.get(0x017)
        if d and d[0] != 0xFF: e.append('ext=%.1f' % (d[0] * 0.5 - 40))
        d = f.get(0x014)
        if d and len(d) > 1 and d[1] != 0xFF: e.append('int=%.1f' % (d[1] / 4))
        if e: out.append('E:' + ','.join(e))
        d = f.get(0x0D4)
        if d and len(d) > 4:
            km = d[2] << 16 | d[3] << 8 | d[4]
            if 0 < km < 0xFFFF00: out.append('O:km=%d' % (km // 10))
        for k in ('mv', 'ri', 'rw', 'hr'):
            v = self.known(k)
            if v: out.append('W:' + v)
        deg = self.steer()
        if deg is not None: out.append('V:deg=%d' % deg)
        if 0x014 in f: out.append('U:nt=%d,dk=%d,tu=%d' % (b(0x014, 2, 0x40), b(0x014, 2, 0x04), b(0x014, 2, 0x08)))   # nt et tu a verifier
        out.append('W:rs=%d' % self.rain(time.monotonic()))
        return out

    def engine(self, now):
        """Vitesse, regime, eau, batterie, levier, frein a main, autonomie : a la place de l'OBD. Rien sans le contact (000, bit KL15)."""
        d = self.f.get(0x00C); v = d[1] if d and len(d) > 1 else None
        if v == self.speed and now - self.engine_at < .3: return []       # la vitesse part tout de suite, le reste 3 fois par seconde
        self.engine_at, self.speed = now, v
        if not self.bit(0x000, 0, 0x04): self.volt = 0; return []
        o = []
        def get(i, off, n):
            d = self.f.get(i); return field(d, off, n) if d and len(d) * 8 >= off + n else None
        x = get(0x00C, 8, 8)
        if x is not None and x < 255: o.append('v=%d' % x)
        x = get(0x002, 16, 16)
        if x is not None and x < 8000: o.append('rpm=%d' % x)
        x = get(0x002, 32, 8)
        if x is not None and 0 < x < 255: o.append('eau=%d' % (x - 40))
        x = get(0x016, 0, 8)
        if x and 60 < x < 200: self.volt = self.volt + (x - self.volt) * .15 if self.volt else x; o.append('volt=%.1f' % (self.volt / 10))
        g = {'P': 0, 'R': 1, 'N': 2, 'D': 3}.get(self.gear()) if 0x003 in self.f else None
        if g is not None: o.append('g=%d' % g)
        if 0x00A in self.f: o.append('hand=%d' % self.bit(0x00A, 2, 0x20))
        x = get(0x0D4, 40, 16)
        if x and x < 2000: o.append('range=%d' % x)
        return ['M:' + ','.join(o)] if o else []

    def rain(self, now):
        """Niveau demande par le capteur de pluie. Un simple coup d'essuie-glace le fait bouger un instant :
        il ne compte qu'en position auto et apres 4 s sans retomber a zero."""
        d = self.f.get(0x270)
        n = d[1] & 15 if d and len(d) > 1 else 0
        if n != self.wet: log('capteur de pluie :', d.hex()); self.wet = n
        if not n or not self.bit(0x006, 1, 0x20): self.wet_at = now; return 0
        return n if now - self.wet_at >= 4 else 0

    def gear(self):
        """WHC, position du levier. P = 8 vu sur la voiture ; le reste vient des tables."""
        n = field(self.f[0x003], 12, 4)
        return {5: 'D', 6: 'N', 7: 'R', 8: 'P'}.get(n)

    def wheel(self):
        """Angle du volant brut et signe, None si le capteur n'est pas pret."""
        d = self.f.get(0x006)
        if not d or len(d) < 5: return None
        n = field(d, 29, 11)
        return None if n == 0x7FF else -n if field(d, 28, 1) else n

    def steer(self):
        m, n = self.learned.get('st'), self.wheel()
        return None if not m or n is None else round(n * m['scale'])       # rien tant que l'echelle n'est pas apprise


def field(d, off, n):
    return int.from_bytes(d, 'big') >> (len(d) * 8 - off - n) & ((1 << n) - 1)


def on_bit(f, m):
    d = f.get(m[0])
    return None if not d or len(d) <= m[1] else int(bool(d[m[1]] & m[2]) != bool(m[3]))


# trame, octet, masque, inverse. Verifies sur la voiture, sauf hr (dégivrage).
DEFAULT = {
    'pk': [(0x00A, 1, 0x10, 0)], 'lb': [(0x00A, 1, 0x20, 0)], 'hb': [(0x00A, 0, 0x04, 0)],
    'ff': [(0x00A, 0, 0x02, 0)], 'rf': [(0x00A, 1, 0x80, 0)],
    'tl': [(0x00E, 0, 0x40, 0)], 'tr': [(0x00E, 0, 0x80, 0)],
    'br': [(0x003, 0, 0x01, 0)], 'mv': [(0x070, 0, 0x02, 0)],
    'ri': [(0x004, 6, 0x80, 0)], 'rw': [(0x006, 1, 0x02, 0)], 'hr': [(0x004, 1, 0x08, 0)],
}


# ---------------------------------------------------------------- apprentissage
ITEMS = [   # cle, nom, preparation, consigne au repos, consigne en marche
    ('tl', 'Clignotant gauche', '', "Comodo au milieu", 'Mettre le clignotant gauche'),
    ('tr', 'Clignotant droit', '', "Comodo au milieu", 'Mettre le clignotant droit'),
    ('pk', 'Veilleuses', '', 'Feux sur 0', 'Allumer les veilleuses'),
    ('lb', 'Feux de croisement', '', 'Feux sur 0', 'Allumer les feux de croisement'),
    ('hb', 'Pleins phares', 'Allumer les feux de croisement', 'Couper les pleins phares', 'Mettre les pleins phares'),
    ('ff', 'Antibrouillards avant', 'Allumer les feux de croisement', 'Couper les antibrouillards', 'Allumer les antibrouillards avant'),
    ('rf', 'Antibrouillard arri\u00e8re', 'Allumer les feux de croisement', "Couper l'antibrouillard arri\u00e8re", "Allumer l'antibrouillard arri\u00e8re"),
    ('br', 'Frein', '', 'L\u00e2cher le frein', 'Appuyer sur le frein'),
    ('rev', 'Marche arri\u00e8re', 'Moteur coup\u00e9, frein \u00e0 main serr\u00e9, garder le pied sur le frein', 'P', 'R'),
    ('mv', 'Essuie-glaces', '', 'Arr\u00eater les essuie-glaces', 'Essuie-glaces en vitesse 1'),
    ('ri', 'Essuie-glace arri\u00e8re', '', "Arr\u00eater l'essuie-glace arri\u00e8re", "Mettre l'essuie-glace arri\u00e8re"),
    ('rw', 'Lave-glace arri\u00e8re', '', 'L\u00e2cher le lave-glace', 'Maintenir le lave-glace arri\u00e8re'),
    ('hr', 'Lunette chauffante', 'Moteur tournant, frein \u00e0 main serr\u00e9', 'Couper la lunette chauffante', 'Allumer la lunette chauffante'),
    ('st', 'Angle du volant', '\u00c0 l\u2019arr\u00eat, roues droites', 'Volant droit', ''),
]
BLINK = ('tl', 'tr', 'mv')                              # le bit bat pendant la marche
SKIP = {0x1A4, 0x1D0, 0x0B2, 0x090, 0x0D4, 0x017}       # radio, compteur, VIN, kilometres, temperature
FIRST = (0x00A, 0x00E, 0x003, 0x004, 0x070)             # etats plutot que position du comodo
PHASE, REACT = 5.0, 2.0                                 # duree d'une consigne ; debut ignore, le temps de bouger


class Learn:
    def __init__(self, say):
        self.path, self.say, self.run, self.now_on = D + '/kombi-map.json', say, None, None
        self.map, self.state, self.alts = {}, {}, {}      # alts : tous les signaux qui ont suivi, celui retenu compris
        try:
            j = json.load(open(self.path)); self.state = {k: v for k, v in j['state'].items() if v in ('ok', 'new')}
            self.map = {k: v for k, v in j['map'].items() if (k == 'st' and v['scale']) or (k != 'st' and len(v) == 4)}
            self.alts = {k: v for k, v in j.get('alts', {}).items() if k in self.map and self.map[k] in v}
        except FileNotFoundError: pass
        except (ValueError, KeyError, TypeError) as e: log('reglages appris illisibles :', e)

    def save(self):
        with open(self.path + '.new', 'w') as f: json.dump({'map': self.map, 'state': self.state, 'alts': self.alts}, f)
        os.replace(self.path + '.new', self.path)

    def list(self, can):
        self.now_on = None
        self.say({'t': 'list', 'can': int(can), 'items': [{'k': i[0], 'n': i[1], 's': self.state.get(i[0], ''), **self.rank(i[0])} for i in ITEMS]})

    def rank(self, k):
        l = self.alts.get(k)
        return {'p': l.index(self.map[k]) + 1, 'c': len(l)} if l and len(l) > 1 else {}

    def command(self, words, can):
        w = words.split()
        if len(w) < 2 or w[0] != 'learn': return
        item = next((i for i in ITEMS if len(w) > 2 and i[0] == w[2]), None)
        if w[1] == 'list': self.list(can)
        elif w[1] == 'stop': self.run = None; self.say({'t': 'stop'})
        elif w[1] == 'reset':
            for k in [item[0]] if item else [i[0] for i in ITEMS]: self.map.pop(k, None); self.state.pop(k, None); self.alts.pop(k, None)
            self.save(); self.list(can)
        elif w[1] == 'next' and item and len(self.alts.get(item[0], ())) > 1:      # ce n'etait pas le bon : le suivant
            l = self.alts[item[0]]; self.map[item[0]] = l[(l.index(self.map[item[0]]) + 1) % len(l)]
            log('signal suivant', item[0], self.map[item[0]]); self.save(); self.list(can)
        elif w[1] == 'start' and item:
            if not can: self.say({'t': 'err', 'm': 'Le CAN est silencieux : mets le contact'}); return
            k, _, prep, off, on = item
            if k == 'st': steps = [(0, off), (1, "Un quart de tour \u00e0 gauche"), (0, off), (2, "Un quart de tour \u00e0 droite")]
            elif k == 'rev': steps = [(0, 'Levier sur P'), (1, 'Levier sur R'), (0, 'Levier sur N'), (1, 'Levier sur R'), (0, 'Levier sur D'), (0, 'Levier sur P')]
            else: steps = [(0, off), (1, on), (0, off), (1, on), (0, off)]
            if prep: steps.insert(0, (-1, prep))
            t = time.monotonic()
            self.run = {'k': k, 'steps': steps, 'n': 0, 'at': t, 'shots': [], 'told': -1, 'shot': 0}
            log('apprentissage :', k)

    def tick(self, car, now):
        if not self.run:
            live = [i[0] for i in ITEMS if i[0] != 'st' and car.on(i[0])]
            deg = car.steer()
            if (live, deg) != self.now_on: self.now_on = (live, deg); self.say(dict({'t': 'now', 'on': live}, **({} if deg is None else {'deg': deg})))
            return
        r = self.run
        if now - r['at'] >= PHASE:
            r['n'] += 1; r['at'] = now
            if r['n'] >= len(r['steps']): self.end(car); return
        kind, text = r['steps'][r['n']]
        if r['told'] != r['n']:
            r['told'] = r['n']
            self.say({'t': 'step', 'k': r['k'], 'i': r['n'] + 1, 'of': len(r['steps']), 'on': int(kind > 0), 'm': text, 'ms': int(PHASE * 1000)})
        if kind >= 0 and now - r['shot'] >= 0.05:
            r['shot'] = now
            r['shots'].append((r['n'], kind, dict(car.f), car.wheel(), (now - r['at']) / PHASE))

    def end(self, car):
        r, self.run = self.run, None
        k = r['k']
        try: state, m, note = self.steering(r) if k == 'st' else self.find(k, r, car)
        except Exception as e: state, m, note = 'no', None, 'Calcul impossible'; log('apprentissage', k, repr(e))
        if state != 'no':
            self.state[k] = state
            if m: self.map[k] = m; self.alts.pop(k, None)
            if m and k != 'st' and len(r.get('all', ())) > 1: self.alts[k] = r['all']
            try: self.save()
            except OSError as e: note = 'Enregistrement impossible'; log(e)
        log('resultat', k, state, m or '', note)
        self.say({'t': 'res', 'k': k, 's': state, 'm': note, **(self.rank(k) if state != 'no' else {})})

    @staticmethod
    def score(k, r, value):
        """Nombre de consignes suivies. On juge la fin de chaque consigne : le geste peut venir avec 3 s de retard.
        Avant cela, le signal ne doit changer qu'une fois, sinon il bouge tout seul. value(trames) donne 0, 1 ou None."""
        by = {}
        for n, kind, f, _, at in r['shots']: by.setdefault((n, kind), []).append((at, value(f)))
        good = 0
        for (n, kind), l in by.items():
            v = [x for _, x in l]
            if None in v: return 0
            beat = k in BLINK
            end = [x for at, x in l if at >= (0.4 if beat and kind else 0.65)] or v[-1:]
            p = sum(end) / len(end)
            if beat and kind: good += 0.15 <= p
            else: good += (p >= 0.95 if kind else p <= 0.05) and (beat or sum(x != y for x, y in zip(v, v[1:])) <= 1)
        return good

    def find(self, k, r, car):
        total = sum(1 for s in r['steps'] if s[0] >= 0)
        shadow = Car(self.map)
        def current(f): shadow.f = f; return shadow.on(k)
        if self.score(k, r, current) == total: return self.state.get(k) if k in self.map else 'ok', None, 'Confirm\u00e9'
        best, near = [], 0
        first, last = r['shots'][0][2], r['shots'][-1][2]
        for i, d in last.items():
            if i in SKIP or i >= 0x400 or i not in first: continue
            for b in range(len(d)):
                vals = {s[2][i][b] if i in s[2] and len(s[2][i]) > b else -1 for s in r['shots']}
                if len(vals) < 2 or -1 in vals: continue
                for bit in range(8):
                    if len({v & 1 << bit for v in vals}) < 2: continue
                    for inv in (0, 1):
                        m = (i, b, 1 << bit, inv)
                        n = self.score(k, r, lambda f: on_bit(f, m))
                        near = max(near, n)
                        if n == total: best.append((m not in DEFAULT.get(k, ()), i not in FIRST, FIRST.index(i) if i in FIRST else 9, inv, m))
        if not best:
            if near >= total - 1 and total > 3: return 'no', None, 'Presque : un signal a suivi %d consignes sur %d. Recommence' % (near, total)
            return 'no', None, 'Aucun signal ne suit la commande'
        r['all'] = [list(x[-1]) for x in sorted(best)[:6]]
        m, more = r['all'][0], len(best[:6]) - 1
        return 'new', m, 'Signal trouv\u00e9 : %03X, octet %d, bit %02X' % tuple(m[:3]) + ('' if not more else ', et un autre possible' if more == 1 else ', et %d autres possibles' % more)

    @staticmethod
    def steering(r):
        by = {}
        for n, kind, f, w, at in r['shots']:
            if at < REACT / PHASE: continue
            if w is None: return 'no', None, "Le capteur d'angle n'est pas pr\u00eat"
            by.setdefault(kind, []).append(w)
        mid = {k: sorted(v)[len(v) // 2] for k, v in by.items()}
        left, right = mid[1] - mid[0], mid[2] - mid[0]
        if left * right >= 0 or min(abs(left), abs(right)) * 2 < max(abs(left), abs(right)) or abs(left) < 20:
            return 'no', None, "L'angle ne suit pas le volant"
        size = 180 / (abs(left) + abs(right))
        scale = min((0.1, 0.125, 0.2, 0.25, 0.5, 1.0), key=lambda s: abs(s / size - 1))
        if abs(scale / size - 1) > 0.35: return 'no', None, '\u00c9chelle inconnue'
        return 'new', {'scale': scale if left > 0 else -scale}, '%s\u00b0 par pas' % str(scale).replace('.', ',')


# ---------------------------------------------------------------- toutes les valeurs en direct (page "Valeurs en direct" de Nyx)
def table():
    """(cle, groupe, nom, trame, bit de depart, longueur, affichage). Positions : tables du projet W203-canbus (MIT, Ashcon Mohseninia).
    affichage : (facteur, decalage, unite, decimales) pour un nombre, ('mot si 0', 'mot si 1') pour un etat, {valeur: mot} pour un choix."""
    yn, door, fault, okk = ('Non', 'Oui'), ('Ferm\u00e9e', 'Ouverte'), ('OK', 'D\u00e9faut'), ('OK', 'Alerte')
    pc, deg = (1, 0, ' %', 0), (1, -40, ' \u00b0C', 0)
    way = {0: 'Inconnu', 1: 'Avant', 2: 'Arri\u00e8re'}
    rows = [
     ('Moteur', [
      ('rpm', 'R\u00e9gime', 0x002, 16, 16, (1, 0, ' tr/min', 0)), ('cool', 'Eau moteur', 0x002, 32, 8, deg),
      ('alt', 'Alternateur en charge', 0x00A, 0, 1, yn), ('volt', 'Batterie', 0x016, 0, 8, (.1, 0, ' V', 1)),
      ('idle', 'Ralenti stable', 0x003, 0, 1, yn), ('oil', 'Voyant huile', 0x003, 32, 1, okk), ('oilhot', 'Huile trop chaude', 0x003, 38, 1, okk),
      ('mil', 'Voyant moteur', 0x003, 33, 1, okk), ('fan', 'Ventilateur moteur', 0x030, 8, 8, pc), ('fanbad', 'Ventilateur, voyant', 0x003, 3, 1, okk),
      ('coollow', 'Niveau d\u2019eau', 0x00A, 26, 1, ('OK', 'Bas')), ('start', 'D\u00e9marreur', 0x000, 3, 1, yn), ('key', 'Contact', 0x000, 5, 1, yn)]),
     ('Route', [
      ('fuel', 'Carburant', 0x090, 0, 8, (.5, 0, ' %', 0)), ('fuelr', 'Jauge c\u00f4t\u00e9 droit', 0x090, 8, 8, (.5, 0, ' %', 0)), ('fuell', 'Jauge c\u00f4t\u00e9 gauche', 0x090, 16, 8, (.5, 0, ' %', 0)),
      ('low', 'R\u00e9serve', 0x00C, 17, 1, yn), ('range', 'Autonomie', 0x0D4, 40, 16, (1, 0, ' km', 0)), ('km', 'Kilom\u00e9trage', 0x0D4, 16, 24, (.1, 0, ' km', 1)),
      ('speed', 'Vitesse', 0x00C, 8, 8, (1, 0, ' km/h', 0)), ('wfl', 'Roue avant gauche', 0x003, 18, 14, (1, 0, '', 0)), ('wfr', 'Roue avant droite', 0x005, 34, 14, (1, 0, '', 0)),
      ('wrl', 'Roue arri\u00e8re gauche', 0x10A, 34, 14, (1, 0, '', 0)), ('wrr', 'Roue arri\u00e8re droite', 0x10A, 18, 14, (1, 0, '', 0)), ('dir', 'Sens des roues', 0x003, 16, 2, way),
      ('gear', 'Levier', 0x003, 12, 4, {5: 'D', 6: 'N', 7: 'R', 8: 'P'}), ('back', 'Marche arri\u00e8re', 0x003, 8, 1, yn), ('hand', 'Frein \u00e0 main', 0x00A, 18, 1, ('Desserr\u00e9', 'Serr\u00e9')),
      ('steer', 'Volant, brut', 0x006, 29, 11, (1, 0, '', 0)), ('ext', 'Dehors', 0x017, 0, 8, (.5, -40, ' \u00b0C', 1))]),
     ('Radar', [
      ('ptshas', 'Radar install\u00e9', 0x01F, 56, 1, yn), ('ptsoff', 'Radar', 0x2B0, 0, 1, ('En service', '\u00c9teint'))]),
     ('Portes', [
      ('dfl', 'Porte avant gauche', 0x004, 7, 1, door), ('dfr', 'Porte avant droite', 0x004, 6, 1, door), ('drl', 'Porte arri\u00e8re gauche', 0x004, 5, 1, door), ('drr', 'Porte arri\u00e8re droite', 0x004, 4, 1, door),
      ('boot', 'Hayon', 0x004, 3, 1, ('Ferm\u00e9', 'Ouvert')), ('hood', 'Capot', 0x004, 8, 1, ('Ferm\u00e9', 'Ouvert')), ('alarm', 'Alarme arm\u00e9e', 0x004, 17, 1, yn),
      ('gfl', 'Vitre avant gauche', 0x018, 10, 1, door), ('gfr', 'Vitre avant droite', 0x019, 10, 1, door), ('grl', 'Vitre arri\u00e8re gauche', 0x09A, 2, 1, door), ('grr', 'Vitre arri\u00e8re droite', 0x09C, 2, 1, door),
      ('roof', 'Toit ouvrant, brut', 0x014, 29, 3, (1, 0, '', 0)), ('belt', 'Ceinture conducteur, brut', 0x012, 24, 2, (1, 0, '', 0)), ('beltp', 'Ceinture passager, brut', 0x012, 16, 2, (1, 0, '', 0)),
      ('seat', 'Passager assis, brut', 0x012, 21, 3, (1, 0, '', 0))]),
     ('Lumi\u00e8res', [
      ('lpk', 'Veilleuses', 0x00A, 11, 1, yn), ('llb', 'Croisement', 0x00A, 10, 1, yn), ('lhb', 'Pleins phares', 0x00A, 5, 1, yn), ('lff', 'Antibrouillards avant', 0x00A, 6, 1, yn), ('lrf', 'Antibrouillard arri\u00e8re', 0x00A, 8, 1, yn),
      ('ltl', 'Clignotant gauche', 0x00E, 1, 1, yn), ('ltr', 'Clignotant droit', 0x00E, 0, 1, yn), ('haz', 'Warnings', 0x00E, 2, 1, yn), ('lbr', 'Frein', 0x003, 6, 2, {0: 'Non', 1: 'Oui', 2: 'Non'}),
      ('night', 'Capteur : nuit', 0x014, 17, 1, yn), ('dusk', 'Capteur : p\u00e9nombre', 0x014, 21, 1, yn), ('tunnel', 'Capteur : tunnel', 0x014, 20, 1, yn), ('auto', 'Feux auto demand\u00e9s', 0x014, 16, 1, yn),
      ('dim', 'Luminosit\u00e9 du compteur', 0x00C, 0, 8, pc), ('foot', '\u00c9clairage des pieds', 0x014, 56, 8, pc)]),
     ('Confort', [
      ('int', 'Dedans', 0x014, 8, 8, (.25, 0, ' \u00b0C', 1)), ('comp', 'Compresseur de clim', 0x00A, 17, 1, ('Arr\u00eat', 'Marche')), ('compk', 'Compresseur, commande', 0x030, 24, 8, pc), ('compn', 'Compresseur, couple', 0x030, 16, 8, (1, 0, ' Nm', 0)),
      ('blow', 'Ventilation', 0x030, 40, 8, pc), ('recirc', 'Air recycl\u00e9', 0x030, 48, 1, yn), ('eco', 'Clim coup\u00e9e (EC)', 0x030, 1, 1, yn), ('rest', 'Chaleur r\u00e9siduelle', 0x030, 6, 1, yn),
      ('heat', 'Chauffage demand\u00e9', 0x0F1, 0, 8, pc), ('boost', 'Chauffage d\u2019appoint autoris\u00e9', 0x030, 4, 1, yn), ('hold', 'Bo\u00eete : rapports tenus pour chauffer', 0x030, 49, 1, yn),
      ('rear', 'Lunette chauffante', 0x004, 12, 1, yn), ('refp', 'Pression du gaz, brut', 0x017, 8, 16, (1, 0, '', 0)),
      ('wip', 'Essuie-glaces en mouvement', 0x070, 6, 1, yn), ('wipi', 'Essuie-glaces sur auto', 0x006, 10, 1, yn), ('wip1', 'Essuie-glaces vitesse 1', 0x006, 9, 1, yn), ('wip2', 'Essuie-glaces vitesse 2', 0x006, 8, 1, yn),
      ('wash', 'Lave-glace', 0x070, 5, 1, yn), ('washlow', 'Niveau lave-glace', 0x00A, 25, 1, ('OK', 'Bas')), ('rain', 'Capteur de pluie, niveau', 0x270, 12, 4, (1, 0, '', 0)), ('horn', 'Klaxon', 0x00A, 4, 1, yn)]),
     ('Volant', [
      ('bup', 'Page suivante', 0x1CA, 15, 1, yn), ('bdn', 'Page pr\u00e9c\u00e9dente', 0x1CA, 14, 1, yn), ('bpl', 'Plus', 0x1CA, 11, 1, yn), ('bmi', 'Moins', 0x1CA, 10, 1, yn),
      ('bsend', 'D\u00e9crocher', 0x1CA, 9, 1, yn), ('bend', 'Raccrocher', 0x1CA, 8, 1, yn), ('bgau', 'Gauche haut', 0x1A8, 7, 1, yn), ('bgab', 'Gauche bas', 0x1A8, 6, 1, yn),
      ('bdru', 'Droite haut', 0x1A8, 3, 1, yn), ('bdrb', 'Droite bas', 0x1A8, 2, 1, yn)]),
     ('D\u00e9fauts', [
      ('abs', 'Voyant ABS', 0x003, 36, 1, okk), ('esp', 'Voyant ESP', 0x003, 35, 1, okk), ('bas', 'Voyant BAS', 0x003, 34, 1, okk), ('pads', 'Plaquettes', 0x003, 37, 1, ('OK', 'Us\u00e9es')), ('bfluid', 'Liquide de frein', 0x00A, 24, 1, ('OK', 'Bas')),
      ('srs', 'Voyant airbag', 0x012, 4, 1, okk), ('ps', 'Huile de direction', 0x00A, 47, 1, ('OK', 'Bas')),
      ('blbl', 'Croisement gauche', 0x00A, 34, 1, fault), ('blbr', 'Croisement droit', 0x00A, 42, 1, fault), ('bhbl', 'Plein phare gauche', 0x00A, 33, 1, fault), ('bhbr', 'Plein phare droit', 0x00A, 41, 1, fault),
      ('bfl', 'Antibrouillard gauche', 0x00A, 32, 1, fault), ('bfr', 'Antibrouillard droit', 0x00A, 40, 1, fault), ('btfl', 'Clignotant avant gauche', 0x00A, 36, 1, fault), ('btfr', 'Clignotant avant droit', 0x00A, 44, 1, fault),
      ('btrl', 'Clignotant arri\u00e8re gauche', 0x004, 28, 1, fault), ('btrr', 'Clignotant arri\u00e8re droit', 0x004, 36, 1, fault), ('bsl', 'Stop gauche', 0x004, 26, 1, fault), ('bsr', 'Stop droit', 0x004, 34, 1, fault), ('bs3', 'Troisi\u00e8me stop', 0x004, 30, 1, fault),
      ('brl', 'Feu arri\u00e8re gauche', 0x004, 27, 1, fault), ('brr', 'Feu arri\u00e8re droit', 0x004, 35, 1, fault), ('bpl1', 'Plaque gauche', 0x004, 24, 1, fault), ('bpl2', 'Plaque droite', 0x004, 32, 1, fault),
      ('light', 'Capteur de lumi\u00e8re', 0x014, 18, 1, fault), ('rains', 'Capteur de pluie', 0x270, 9, 1, fault)])]
    return [(k, g, n, i, off, ln, how) for g, l in rows for k, n, i, off, ln, how in l]


VALUES = table()
FRAMES = {0x000: 'Cl\u00e9, verrouillage', 0x002: 'Moteur', 0x003: 'Bo\u00eete, freins, voyants', 0x004: 'Portes, feux arri\u00e8re', 0x005: 'Roue avant droite', 0x006: 'Volant, comodo', 0x00A: 'Feux avant, niveaux', 0x00C: 'Compteur',
          0x00E: 'Clignotants', 0x012: 'Airbag, ceintures', 0x014: 'Plafonnier, capteurs', 0x016: 'Batterie', 0x017: 'Temp\u00e9rature dehors, clim', 0x018: 'Porte avant gauche', 0x019: 'Porte avant droite', 0x01E: 'Configuration', 0x01F: '\u00c9quipements',
          0x030: 'Climatisation', 0x070: 'Essuie-glaces', 0x090: 'Essence', 0x09A: 'Porte arri\u00e8re gauche', 0x09C: 'Porte arri\u00e8re droite', 0x0D4: 'Kilom\u00e8tres, autonomie', 0x0F1: 'Chauffage', 0x10A: 'Roues arri\u00e8re',
          0x130: 'Remorque', 0x194: '\u00c9cran du compteur', 0x1A4: 'Radio vers compteur', 0x1A8: 'Boutons du volant', 0x1CA: 'Boutons, compteur', 0x1D0: 'Compteur vers radio', 0x270: 'Capteur de pluie', 0x2B0: 'Radar', 0x390: 'Clim, r\u00e9glages', 0x413: 'Radar, pr\u00e9sence'}
PRIVATE = {0x0B2, 0x058, 0x09E}        # numero de serie et identifiant de cle : ni affiches, ni enregistres


def show(f, v):
    """Texte d'une valeur, None si la trame n'est pas arrivee, tiret si le calculateur dit "non disponible"."""
    _, _, _, i, off, n, how = v
    d = f.get(i)
    if d is None or off + n > len(d) * 8: return None
    x = field(d, off, n)
    if isinstance(how, dict): return how.get(x, '%d' % x)
    if len(how) == 2: return '\u2013' if set(d) == {255} else how[x]
    if n > 1 and x == (1 << n) - 1: return '\u2013'
    return ('%.*f' % (how[3], x * how[0] + how[1])).replace('.', ',') + how[2]


class Live:
    """Commandes de Nyx : live on | raw (a redire toutes les 4 s, sinon tout s'arrete), live off, live set <cle> ok|no|-, rec on|off|mark."""
    MAX = 200000                        # lignes par enregistrement

    def __init__(self, say):
        self.say, self.path = say, D + '/kombi-vus.json'
        self.until, self.raw, self.last, self.at = 0, False, {}, 0
        self.file, self.name, self.count, self.marks, self.since = None, '', 0, 0, 0
        try: self.seen = {k: v for k, v in json.load(open(self.path)).items() if v in ('ok', 'no')}
        except FileNotFoundError: self.seen = {}
        except (ValueError, AttributeError) as e: self.seen = {}; log('verifications illisibles :', e)
        self.own, self.mine, self.fixed = D + '/kombi-signaux.json', {}, {}      # signaux nommes par l'utilisateur ; valeurs du tableau deplacees
        try:
            j = json.load(open(self.own))
            self.mine = {k: (str(n), [int(x) for x in m]) for k, (n, m) in j['mine'].items() if len(m) == 4}
            self.fixed = {k: [int(x) for x in m] for k, m in j['fixed'].items() if len(m) == 4}
        except FileNotFoundError: pass
        except (ValueError, KeyError, TypeError, AttributeError) as e: log('signaux illisibles :', e)
        self.build()

    def build(self):
        def at(m): return m[0], m[1] * 8 + (0 if m[2] == 255 else 8 - m[2].bit_length()), 8 if m[2] == 255 else 1
        self.values = []
        for v in VALUES:
            m = self.fixed.get(v[0])
            self.values.append(v if not m else v[:3] + at(m) + (v[6][::-1] if m[3] else v[6],))
        for k, (n, m) in self.mine.items():
            self.values.append((k, 'Mes signaux', n) + at(m) + ((1, 0, '', 0) if m[2] == 255 else ('Oui', 'Non') if m[3] else ('Non', 'Oui'),))

    def store(self):
        self.build(); self.last = {}
        with open(self.own + '.new', 'w') as f: json.dump({'mine': self.mine, 'fixed': self.fixed}, f)
        os.replace(self.own + '.new', self.own)
        self.define()

    def define(self): self.say({'t': 'def', 'v': [[k, g, n, self.seen.get(k, '')] for k, g, n, *_ in self.values]})

    def label(self, m, text):
        k = next((k for k, (_, x) in self.mine.items() if x == m), None) or next('m%d' % i for i in range(999) if 'm%d' % i not in self.mine)
        self.mine[k] = (text[:40], m); self.store(); log('signal nomme :', text, m)

    def move(self, m, key):
        if m[2] == 255 or not any(v[0] == key and v[5] == 1 for v in VALUES): return False
        self.fixed[key] = m; self.seen.pop(key, None); self.store(); log('valeur deplacee :', key, m)
        return True

    def drop(self, key):
        if self.mine.pop(key, None) or self.fixed.pop(key, None): self.seen.pop(key, None); self.store()

    def command(self, words, car):
        w, now = words.split(), time.monotonic()
        if len(w) < 2: return
        if w[0] == 'live':
            if w[1] in ('on', 'raw'):
                raw = w[1] == 'raw'
                if now > self.until or raw != self.raw or 'new' in w:
                    self.last = {}
                    self.define()
                    self.status()
                self.until, self.raw = now + 10, raw
            elif w[1] == 'off': self.until = 0
            elif w[1] == 'set' and len(w) == 4 and any(v[0] == w[2] for v in self.values):
                if w[3] in ('ok', 'no'): self.seen[w[2]] = w[3]
                else: self.seen.pop(w[2], None)
                try:
                    with open(self.path + '.new', 'w') as f: json.dump(self.seen, f)
                    os.replace(self.path + '.new', self.path)
                except OSError as e: log(e)
        elif w[0] == 'rec':
            if w[1] == 'on' and not self.file: self.start(car)
            elif w[1] == 'off': self.stop()
            elif w[1] == 'mark' and self.file: self.marks += 1; self.put('# REPERE %d' % self.marks)
            self.status()

    def start(self, car):
        n = time.strftime('nyx-can-%Y%m%d-%H%M%S.txt')
        for folder in (os.environ.get('KOMBI_REC', '/sdcard/Download'), D):
            try: self.file = open(folder + '/' + n, 'w'); self.name = folder + '/' + n; break
            except OSError as e: log('enregistrement :', e)
        if not self.file: self.name = ''; return
        self.count = self.marks = 0; self.since = time.monotonic()
        for i, d in sorted(car.f.items()): self.frame(i, d)
        self.put('# DEBUT'); log('enregistrement :', self.name)

    def stop(self):
        if not self.file: return
        try: self.file.close()
        except OSError as e: log(e)
        self.file = None; log('enregistrement fini, lignes :', self.count)

    def put(self, line):
        try: self.file.write(line + '\n'); self.count += 1
        except OSError as e: log('enregistrement :', e); self.stop(); return
        if self.count >= self.MAX: self.stop()

    def frame(self, i, d):
        if self.file and i not in PRIVATE: self.put('F:%d %03X %d %s' % (time.monotonic() * 1000, i, len(d), d.hex(' ').upper()))

    def status(self):
        s = {'t': 'rec', 'on': int(bool(self.file)), 'n': self.count, 'm': self.marks, 'f': self.name}
        if self.file: s['s'] = int(time.monotonic() - self.since)
        self.say(s)

    def tick(self, car, now):
        if now > self.until or now - self.at < 0.4: return
        self.at = now
        if self.raw: new = {'%03X' % i: [d.hex(' ').upper(), FRAMES.get(i, '')] for i, d in list(car.f.items()) if i not in PRIVATE}
        else: new = {v[0]: x for v in self.values for x in [show(car.f, v)] if x is not None}
        diff = {k: v for k, v in new.items() if self.last.get(k) != v}
        gone = [k for k in self.last if k not in new]
        self.last = new
        if diff or gone: self.say({'t': 'raw' if self.raw else 'val', 'v': diff, 'gone': gone})
        if self.file: self.status()

    # ampoules, plaquettes, niveaux : positions des tables, jamais vues a 1 sur la voiture
    FAULTS = ('pads', 'bfluid', 'ps', 'coollow', 'washlow', 'blbl', 'blbr', 'bhbl', 'bhbr', 'bfl', 'bfr', 'btfl', 'btfr', 'btrl', 'btrr', 'bsl', 'bsr', 'bs3', 'brl', 'brr', 'bpl1', 'bpl2')
    GLASS = (('fl', 'gfl'), ('fr', 'gfr'), ('rl', 'grl'), ('rr', 'grr'))

    def state(self, car):
        """Contact et vitres, puis defauts presents (contact mis). Une valeur marquee fausse par l'utilisateur ne part pas."""
        if 0x000 not in car.f: return []
        if not hasattr(self, 'where'): self.where = {v[0]: v for v in table()}
        def on(k):
            if self.seen.get(k) == 'no': return 0
            _, _, _, i, off, n, _ = self.where[k]; d = car.f.get(i)
            return int(bool(d and len(d) * 8 >= off + n and field(d, off, n)))
        key = car.bit(0x000, 0, 0x04)
        out = ['G:key=%d,' % key + ','.join('%s=%d' % (z, on(k)) for z, k in self.GLASS)]
        if key: out.append('D:' + (','.join(k + '=1' for k in self.FAULTS if on(k)) or 'none=0'))
        return out

    def fuel(self, car):
        """Donnee a Nyx sauf si l'utilisateur l'a marquee fausse. Jauge a 1/2 pour 43 a 45 %."""
        d = car.f.get(0x090)
        return ['F:fuel=%d' % round(d[0] * .5)] if self.seen.get('fuel') != 'no' and d and d[0] <= 200 else []


class Hunt:
    """Page "Chercher" : retient d'abord ce qui bouge tout seul, puis montre ce que l'utilisateur fait bouger. N'emet rien.
    hunt on (a redire toutes les 4 s), hunt again, hunt ignore, hunt off, hunt name <signal> <nom>, hunt is <signal> <cle>, hunt drop <cle>.
    Un signal s'ecrit trame.octet.masque.inverse en hexa ; masque FF = l'octet entier, comme nombre."""
    QUIET = 6.0
    DEAF = {0x1A4, 0x1D0, 0x01C, 0x733, 0x4F3, 0x72C, 0x773} | PRIVATE

    def __init__(self, say, live): self.say, self.live, self.until, self.on = say, live, 0, False

    def command(self, words, car):
        w = words.split(None, 3)
        if len(w) < 2 or w[0] != 'hunt': return
        now = time.monotonic()
        if w[1] == 'on':
            self.until = now + 10
            if not self.on: self.begin(car, now)
        elif w[1] == 'again': self.until = now + 10; self.begin(car, now)
        elif w[1] == 'off': self.on = False
        elif w[1] == 'ignore' and self.on:
            for k, x in self.moved.items(): self.noise[k] = self.noise.get(k, 0) | x[0]
            self.moved, self.sent = {}, None; self.ref = dict(car.f)
        elif w[1] == 'drop' and len(w) > 2: self.live.drop(w[2])
        elif w[1] in ('name', 'is') and len(w) == 4:
            try: m = [int(x, 16) for x in w[2].split('.')]
            except ValueError: return
            if len(m) != 4 or not 0 < m[2] < 256 or not 0 <= m[1] < 8 or m[0] in self.DEAF or (m[2] != 255 and m[2] & m[2] - 1): return
            ok = True
            try:
                if w[1] == 'name': self.live.label(m, w[3].strip())
                else: ok = self.live.move(m, w[3])
            except OSError as e: ok = False; log(e)
            self.say({'t': 'named', 'ok': int(ok)}); self.sent = None

    def begin(self, car, now):
        self.on, self.t0, self.at, self.sent = True, now, 0, None
        self.noise, self.moved, self.ref = {}, {}, dict(car.f)      # moved : (trame, octet) -> [bits, valeurs vues, changements, quand]

    def frame(self, i, d, old):
        if not self.on or i in self.DEAF or i >= 0x400 or old is None or len(old) != len(d): return
        self.ref.setdefault(i, old)
        quiet = time.monotonic() - self.t0 < self.QUIET
        for b in range(len(d)):
            x = d[b] ^ old[b]
            if not x: continue
            if quiet: self.noise[i, b] = self.noise.get((i, b), 0) | x; continue
            x &= ~self.noise.get((i, b), 0)
            if not x: continue
            m = self.moved.setdefault((i, b), [0, {old[b]}, {}, 0])
            m[0] |= x; m[3] = time.monotonic()
            if len(m[1]) < 40: m[1].add(d[b])
            for bit in range(8):
                if x >> bit & 1: m[2][bit] = m[2].get(bit, 0) + 1

    def signals(self, car):
        out, told = [], set()
        for (i, b), (bits, vals, count, at) in self.moved.items():
            d = car.f.get(i)
            if not d or len(d) <= b: continue
            left = bits
            for v in self.live.values:                              # deja connu : son nom et sa valeur
                if v[3] != i: continue
                own = sum(1 << 7 - (p - b * 8) for p in range(v[4], v[4] + v[5]) if p // 8 == b)
                if not own & bits: continue
                left &= ~own
                if v[0] in told: continue
                told.add(v[0]); n = max(count.get(x, 0) for x in range(8) if own >> x & 1)
                m = [i, b, own if v[5] == 1 else 255, 0]
                if v[5] == 1: m[3] = int(bool(self.ref[i][b] & own))
                out.append((at, n, m, v[2], show(car.f, v) or ''))
            many = bin(left).count('1') > 2 and len(vals) > 4       # un nombre plutot que des interrupteurs
            if many: out.append((at, max(count.values()), [i, b, 255, 0], '', str(d[b])))
            else:
                for x in range(8):
                    if left >> x & 1:
                        m = [i, b, 1 << x, int(bool(self.ref[i][b] >> x & 1))]
                        out.append((at, count[x], m, '', ('Repos', 'Actif')[on_bit(car.f, m)]))
        out.sort(key=lambda s: (s[1] > 24, s[3] != '', -s[0]))      # ce qui s'agite trop en dernier, l'inconnu et le recent d'abord
        return [['%03X.%X.%02X.%X' % tuple(m), n, FRAMES.get(m[0], ''), v, c] for _, c, m, n, v in out[:24]]

    def tick(self, car, now):
        if not self.on: return
        if now > self.until: self.on = False; return
        if now - self.at < 0.4: return
        self.at = now
        wait = max(0, self.QUIET - (now - self.t0))
        o = {'t': 'hunt', 'wait': int(wait + 0.99), 'v': self.signals(car)}
        if o != self.sent: self.sent = o; self.say(o)


class Nyx(threading.Thread):
    """Serveur 3160 : chaque client recoit tout, une fois par seconde et a chaque changement."""
    def __init__(self):
        super().__init__(daemon=True)
        self.clients, self.last, self.lock, self.asked = [], {}, threading.Lock(), queue.Queue()
        self.s = socket.socket()
        self.s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        self.s.bind(('127.0.0.1', PORT)); self.s.listen(4)

    def run(self):
        while True:
            c, _ = self.s.accept()
            c.settimeout(1)
            with self.lock: self.clients.append(c)
            threading.Thread(target=self.hear, args=(c,), daemon=True).start()
            log('Nyx connecte')

    def hear(self, c):
        buf = b''
        while True:
            try: b = c.recv(256)
            except socket.timeout: continue
            except OSError: return
            if not b: return
            buf = (buf + b)[-1024:]
            *l, buf = buf.split(b'\n')
            for x in l: self.asked.put(x.decode('utf-8', 'replace').strip())

    def commands(self):
        while not self.asked.empty(): yield self.asked.get()

    def say(self, o): self.write('J:' + json.dumps(o, separators=(',', ':')) + '\n')

    def push(self, lines, force):
        new = [l for l in lines if force or self.last.get(l.split('=')[0]) != l]
        for l in new: self.last[l.split('=')[0]] = l
        if not new: return
        self.write('\n'.join(new) + '\n')

    def write(self, text):
        data = text.encode()
        with self.lock:
            for c in self.clients[:]:
                try: c.sendall(data)
                except OSError:
                    self.clients.remove(c); c.close(); log('Nyx deconnecte')


# ---------------------------------------------------------------- LIVI
class Livi(threading.Thread):
    BRANCHES = ('Media', 'SmartphoneProjection', 'Navigation.Guidance')

    def __init__(self):
        super().__init__(daemon=True)
        self.v, self.ok = {}, False

    def run(self):
        told = None
        while True:
            try: self.listen()
            except Exception as e:
                why = '%s %s' % (type(e).__name__, e)
                if self.ok or why != told: log('LIVI absent :', why)
                told = why
            self.v, self.ok = {}, False
            time.sleep(5)

    def listen(self):
        ctx = ssl.create_default_context(); ctx.check_hostname = False; ctx.verify_mode = ssl.CERT_NONE   # boucle locale seulement
        raw = socket.create_connection(('127.0.0.1', LIVI), 3)
        with ctx.wrap_socket(raw) as s:
            s.settimeout(5)
            s.sendall(b'GET / HTTP/1.1\r\nHost: 127.0.0.1\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n'
                      b'Sec-WebSocket-Key: bnl4LWtvbWJpLXczMDMhIQ==\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Protocol: VISSv3\r\n\r\n')
            r = s.makefile('rb')
            if b' 101' not in r.readline(): raise OSError('pas de WebSocket')
            while r.readline().strip(): pass
            s.settimeout(30)
            for i, b in enumerate(self.BRANCHES):
                self.frame(s, 1, json.dumps({'action': 'subscribe', 'path': 'Vehicle.Cabin.Infotainment.' + b, 'requestId': str(i + 1),
                                             'filter': {'variant': 'timebased', 'parameter': {'period': '1000'}}}).encode())
            whole = b''
            while True:
                h = self.need(r, 2); n = h[1] & 127
                if n == 126: n = struct.unpack('>H', self.need(r, 2))[0]
                elif n == 127: n = struct.unpack('>Q', self.need(r, 8))[0]
                if n > 1000000: raise OSError('message trop long')
                p, op = self.need(r, n), h[0] & 15
                if op == 8: raise OSError('ferme')
                if op == 9: self.frame(s, 10, p)
                if op > 2: continue
                whole += p
                if h[0] & 128:
                    self.merge(whole.decode('utf-8', 'replace')); whole = b''

    @staticmethod
    def need(r, n):
        b = r.read(n)
        if len(b) < n: raise OSError('ferme')
        return b

    @staticmethod
    def frame(s, op, b):
        m = os.urandom(4)
        head = bytes([0x80 | op]) + (bytes([0x80 | len(b)]) if len(b) < 126 else b'\xfe' + struct.pack('>H', len(b)))
        s.sendall(head + m + bytes(c ^ m[i & 3] for i, c in enumerate(b)))

    def merge(self, body):
        data = json.loads(body).get('data')
        if data is None: return
        if not self.ok: log('LIVI connecte')
        self.ok, v = True, dict(self.v)
        for o in data if isinstance(data, list) else [data]:
            k, x = o['path'].split('.Infotainment.')[-1], o['dp'].get('value')
            if isinstance(x, str) and x != 'viss-inline:Data-not-available': v[k] = x
            else: v.pop(k, None)
        self.v = v


def num(s):
    try: return float(s)
    except (TypeError, ValueError): return -1


def metres(m):
    if m >= 1000: return ('%.1f km' % (m / 1000)).replace('.', ',')
    step = 50 if m > 200 else 10
    return '%d m' % (round(m / step) * step)


def guiding(v):
    return v.get('Navigation.Guidance.IsActive') == 'true' and 0 <= num(v.get('Navigation.Guidance.ManeuverDistance')) <= GUIDE_METRES


def routed(v): return v.get('Navigation.Guidance.IsActive') == 'true' and num(v.get('Navigation.Guidance.ManeuverDistance')) >= 0


def turning(v, car):
    """Une manoeuvre a moins de 300 m, ou de 10 s a cette vitesse : la page NAV garde le nom de la rue."""
    far = num(v.get('Navigation.Guidance.ManeuverDistance')); d = car.f.get(0x00C); kmh = d[1] if d and len(d) > 1 and d[1] < 255 else 0
    return v.get('Navigation.Guidance.IsActive') == 'true' and 0 <= far <= max(300, kmh / .36)


class Song:
    """Musique en cours sur la page NAV sans guidage : deux lignes au plus, page par page."""
    EVERY = 4
    def __init__(self): self.key = self.wait = None; self.since = self.at = 0

    def text(self, v, now):
        k = tuple(v.get('Media.Played.' + x, '').strip() for x in ('Track', 'Artist'))
        if k != self.wait: self.wait, self.since = k, now
        if k != self.key and now - self.since >= 1: self.key, self.at = k, now      # entre deux chansons, CarPlay donne le titre puis l'artiste
        if not self.key or not self.key[0]: return None
        title, artist = self.key; artist = '' if artist in title else artist
        l = [title + ' ' + artist] if len(rows(title)) == len(rows(artist)) == 1 and rows(title + ' ' + artist) == rows(title) + rows(artist) else sheets(title) + sheets(artist)
        l = [x for x in l if x.strip()]                                             # titre et artiste ensemble si le compteur coupe juste entre les deux
        return l[int((now - self.at) / self.EVERY) % len(l)] if l else None


class Screen:
    """Choisit le texte. L'ESP32 fait defiler ; un texte qui change sans cesse ne defilerait jamais,
    donc distance et consigne passent l'une apres l'autre."""
    def __init__(self):
        self.until, self.step, self.key = 0, 0, None; self.idle = False

    def text(self, v, now, two, rest=(IDLE, '')):
        """Une ligne, ou (titre, artiste) si l'ESP32 sait afficher deux lignes (firmware v6)."""
        g = lambda k: v.get('Navigation.Guidance.' + k, '').strip()
        far = num(g('ManeuverDistance')); self.idle = False
        if g('IsActive') == 'true' and 0 <= far <= GUIDE_METRES:
            what = g('ManeuverText') or g('ManeuverRoad')
            if g('ManeuverRoad') and g('ManeuverRoad') not in what: what += ' ' + g('ManeuverRoad')
            if two: return metres(far), what
            if self.key != what: self.key, self.step, self.until = what, 0, now + 2.5
            elif now >= self.until and what:
                self.step ^= 1
                self.until = now + (2.5 if not self.step else 2.5 if len(what) <= 8 else 2 + 0.33 * len(what))
            return what if self.step and what else metres(far)
        self.key = None
        title, artist = v.get('Media.Played.Track', '').strip(), v.get('Media.Played.Artist', '').strip()
        self.idle = not title
        if two: return (title, artist) if title else rest
        if title: return title + (' - ' + artist if artist and artist not in title else '')
        return ' '.join(rest).strip()


class Idle:
    """Ce que montre le compteur quand rien ne joue : une ou deux valeurs de la voiture, au choix dans Nyx.
    repos eau,volt | repos - (seulement NYX) ; conso 6.4 (moyenne du trajet, calculee par Nyx)."""
    KEYS = ('eau', 'volt', 'ext', 'auto', 'conso')
    EVERY = 5                           # le compteur redessine a chaque changement : pas trop souvent

    def __init__(self):
        self.path = os.path.join(D, 'kombi-repos'); self.keys = ['eau', 'volt']; self.l100 = self.l100_at = self.at = 0; self.now = None; self.volt = None
        try: self.keys = [k for k in open(self.path).read().strip().split(',') if k in self.KEYS][:2]
        except OSError: pass

    def command(self, words):
        w = words.split()
        if len(w) != 2: return
        if w[0] == 'conso':
            self.l100, self.l100_at = num(w[1]), time.monotonic()
        elif w[0] == 'repos':
            k = [x for x in w[1].split(',') if x in self.KEYS][:2]
            if k == self.keys: return
            self.keys, self.now = k, None
            try:
                with open(self.path, 'w') as f: f.write(','.join(k) or '-')
            except OSError as e: log('choix du compteur non garde :', e)

    def value(self, k, car, now):
        f = car.f
        def get(i, off, n): d = f.get(i); return field(d, off, n) if d and len(d) * 8 >= off + n else None
        if k == 'eau': x = get(0x002, 32, 8); return 'Eau %d C' % (x - 40) if x and x < 255 else ''
        if k == 'volt':
            if not car.volt: return ''
            if self.volt is None or abs(car.volt - self.volt) >= 1.5: self.volt = car.volt      # sans danser entre deux dixiemes
            return '%.1f V' % (self.volt / 10)
        if k == 'ext': x = get(0x017, 0, 8); return 'Dehors %d C' % round(x * .5 - 40) if x is not None and x < 255 else ''
        if k == 'auto': x = get(0x0D4, 40, 16); return '%d km' % x if x and x < 2000 else ''
        return '%.1f L/100' % self.l100 if 0 < self.l100 < 40 and now - self.l100_at < 60 else ''

    def text(self, car, now):
        """(titre, petite ligne). NYX quand le contact est coupe ou qu'aucune valeur n'est recue."""
        if not car.bit(0x000, 0, 0x04): self.now = self.volt = None; return IDLE, ''
        if self.now is None or now - self.at >= self.EVERY:
            v = [x for x in (self.value(k, car, now) for k in self.keys) if x]
            self.at, self.now = now, (v + ['', ''])[:2] if v else (IDLE, '')
        return tuple(self.now)


class Phone:
    """Notifications de l'iPhone (ESP32, firmware v19, lignes N: et B:) vers le compteur. Rien n'est ecrit nulle part, ni journal ni fichier :
    seuls les reglages et les applis choisies sont gardes (kombi-tel). Le texte d'un message n'apparait qu'a l'arret, sauf choix contraire.
    tel on | off | relier | oublier | etat | essai ; tel regle appels|manques|agenda|nav|musique 0|1, arret|roule texte|nom|non, sec 4..15, page audio|tel|deux ; tel appli <id> 0|1"""
    APPS = {'com.apple.MobileSMS': 'Message', 'net.whatsapp.WhatsApp': 'WhatsApp', 'net.whatsapp.WhatsAppSMB': 'WhatsApp Business', 'com.facebook.Messenger': 'Messenger', 'ph.telegra.Telegraph': 'Telegram',
            'org.whispersystems.signal': 'Signal', 'com.burbn.instagram': 'Instagram', 'com.toyopagroup.picaboo': 'Snapchat', 'com.hammerandchisel.discord': 'Discord', 'com.apple.mobilemail': 'Mail', 'com.google.Gmail': 'Gmail',
            'com.apple.facetime': 'FaceTime', 'com.apple.mobilecal': 'Calendrier', 'com.apple.reminders': 'Rappels'}
    FIRST = ('com.apple.MobileSMS', 'net.whatsapp.WhatsApp')           # celles qui passent d'office
    CALL, ACTIVE, MISSED, AGENDA = 1, 12, 2, 5
    BASE = {'appels': 1, 'manques': 1, 'agenda': 1, 'arret': 'texte', 'roule': 'nom', 'sec': 6, 'page': 'deux', 'nav': 0, 'musique': 1}      # nav : a la place du nom de la rue ; coupe d'office ; musique : titre et notifications sur la page NAV quand il n'y a pas de guidage

    def __init__(self, say):
        self.say, self.path = say, os.path.join(D, 'kombi-tel')
        self.set, self.apps, self.seen = dict(self.BASE), {}, []
        try:
            j = json.load(open(self.path)); self.apps = {str(k): int(bool(v)) for k, v in j['applis'].items()}
            for k, v in j['regle'].items(): self.rule(k, str(v))
        except FileNotFoundError: pass
        except (ValueError, KeyError, TypeError, AttributeError) as e: log('reglages du telephone illisibles :', type(e).__name__)
        self.told = None; self.reset()

    def reset(self):
        """ESP32 (re)branche ou iPhone parti : on oublie tout ce qui etait a montrer."""
        self.call, self.wait, self.now, self.part, self.state, self.stop_at = None, [], None, '', {}, None
        self.told_nav = self.nav_end = None         # page NAV : notification deja montree, fin de celle qui l'est
        self.last = None                # la page TEL garde la derniere notification, en memoire seulement, jusqu'a ce qu'elle soit lue

    def rule(self, k, v):
        if k in ('appels', 'manques', 'agenda', 'nav', 'musique') and v in ('0', '1'): self.set[k] = int(v)
        elif k in ('arret', 'roule') and v in ('texte', 'nom', 'non'): self.set[k] = v
        elif k == 'page' and v in ('audio', 'tel', 'deux'): self.set[k] = v
        elif k == 'sec' and v.isdigit() and 4 <= int(v) <= 15: self.set[k] = int(v)
        else: return False
        return True

    def save(self):
        try:
            with open(self.path + '.new', 'w') as f: json.dump({'regle': self.set, 'applis': self.apps}, f)
            os.replace(self.path + '.new', self.path)
        except OSError as e: log('reglages du telephone non gardes :', e)

    def allowed(self, app): return bool(self.apps.get(app, app in self.FIRST))

    def name(self, app): return self.APPS.get(app) or app.split('.')[-1][:20] or 'Message'

    def command(self, words, esp=None):
        w = words.split()
        if len(w) < 2 or w[0] != 'tel': return
        go = {'on': 'B:1', 'off': 'B:0', 'relier': 'B:r', 'oublier': 'B:o'}.get(w[1])
        if go:
            if esp: esp.send(go)
            if w[1] == 'off': self.call, self.wait, self.now, self.last = None, [], None, None
        elif w[1] == 'regle' and len(w) == 4:
            if self.rule(w[2], w[3]): self.save()
        elif w[1] == 'appli' and len(w) == 4 and w[3] in '01' and re.fullmatch(r'[\w.-]{3,100}', w[2]): self.apps[w[2]] = int(w[3]); self.save()
        elif w[1] == 'essai' and esp:
            t = time.monotonic(); self.wait = []; self.now = self.last = None
            self.call = {'uid': -1, 'cat': self.CALL, 'who': 'Marie Dupont', 'until': t + 8, 'from': t}
            self.wait.append({'uid': -2, 'who': 'Marie Dupont', 'what': 'Message', 'text': 'Ceci est un essai, je pars dans dix minutes', 'at': t + 8})
            self.last = dict(self.wait[0], end=t + 30)
        self.told = None

    def tick(self, now):
        if self.call and now >= self.call['until']: self.call = None
        ids = list(dict.fromkeys(list(self.FIRST) + list(self.apps) + self.seen))
        o = {'t': 'tel', 'fw': int(bool(self.state)), 'on': self.state.get('on', 0), 'lien': self.state.get('lien', 0), 'paires': self.state.get('paires', 0), 'fen': int(self.state.get('fen', 0) > 0),
             'bat': self.state.get('bat', -1), **self.set, 'applis': [[i, self.name(i), int(self.allowed(i))] for i in ids]}
        if o != self.told: self.told = o; self.say(o)

    def line(self, l, now):
        if l.startswith('B:'):
            was = self.state.get('lien')
            self.state = {k: int(v) for k, v in re.findall(r'(\w+)=(-?\d+)', l)}
            n = self.state.get('lien')
            if n != was: log('iPhone :', {0: 'pas de lien', 1: 'connexion', 2: 'relie, notifications pas encore autorisees', 3: 'relie'}.get(n, n))
            if was == 3 and n != 3: self.call, self.wait, self.last = None, [], None
        elif l.startswith('N:<'): self.part = (self.part + l[3:])[-1200:]
        elif l.startswith('N:>'):
            t, self.part = self.part, ''; n, _, end = l[3:].partition(':')
            if n.isdigit() and len(t + end) == int(n): self.event(t + end, now)
        elif l.startswith('N:-'):
            w = l[3:].split(); self.part = ''
            try: uid = int(w[0], 16)
            except (ValueError, IndexError): return
            if self.call and self.call['uid'] == uid: self.call = None
            self.wait = [m for m in self.wait if m['uid'] != uid]
            if self.now and self.now['uid'] == uid: self.now = None
            if self.last and self.last['uid'] == uid: self.last = None

    def event(self, t, now):
        w = t.split()
        if len(w) != 8 or w[0] != '+': return
        try: uid, cat = int(w[1], 16), int(w[2]); app, who, sub, text = ('' if x == '-' else bytes.fromhex(x).decode('utf-8', 'ignore') for x in w[4:])
        except ValueError: return
        who = re.sub(r'[\u2000-\u200f\u2028-\u202f\u2066-\u2069\ufeff]', ' ', who).strip()        # iOS entoure les numeros de marques invisibles
        if cat in (self.CALL, self.ACTIVE):
            if self.set['appels']: self.call = {'uid': uid, 'cat': cat, 'who': who or 'Inconnu', 'until': now + (90 if cat == self.CALL else 14400), 'from': now}
            return
        if cat == self.MISSED:
            if self.set['manques']: self.add(uid, who or 'Inconnu', 'Appel manque', '', now)
            return
        if cat == self.AGENDA or app in ('com.apple.mobilecal', 'com.apple.reminders'):
            if self.set['agenda']: self.add(uid, who or text, self.name(app) if app else 'Calendrier', '', now)
            return
        if not re.fullmatch(r'[\w.-]{3,100}', app): return
        if app not in self.seen and app not in self.apps: self.seen = (self.seen + [app])[-20:]
        if self.allowed(app): self.add(uid, who or self.name(app), self.name(app), text, now)

    def add(self, uid, who, what, text, now):
        m = {'uid': uid, 'who': who, 'what': what, 'text': text, 'at': now}
        self.wait = (self.wait + [m])[-5:]; self.last = dict(m, end=now + 1800)

    def still(self, car, now):
        d = car.f.get(0x00C); v = d[1] if d and len(d) > 1 else 255
        if v: self.stop_at = None
        elif self.stop_at is None: self.stop_at = now
        return self.stop_at is not None and now - self.stop_at >= 1.5

    def page(self, car, now):
        """Les deux zones de la page TEL, ou None si elle est a laisser vide. Vu sur la voiture : le compteur montre les deux premiers
        textes, centres, et coupe chacun sur deux lignes entre les mots ; les textes 3 et 4 n'apparaissent pas."""
        if self.set['page'] == 'audio' or not self.state.get('on') and not self.call and not self.last: return None
        if self.last and now >= self.last['end']: self.last = None
        how = self.set['arret' if self.still(car, now) else 'roule']
        if self.call:
            n = int(now - self.call['from']) // 60
            return short(self.call['who']), 'Appel' if self.call['cat'] == self.CALL else 'En appel' + (' %d min' % n if n else '')
        m = self.last
        if m and now >= m['at'] and not (how == 'non' and m['text']):
            if how == 'texte' and plain(m['text']):
                p = sheets(m['text']); return p[int((now - m['at']) / 3.5) % len(p)], short(m['who'])       # un texte long passe page par page
            return short(m['who']) or m['what'], m['what']
        b = self.state.get('bat', -1); k = self.state.get('lien', 0)
        return 'iPhone', 'Batterie %d' % b if k == 3 and b >= 0 else 'Relie' if k == 3 else 'Absent' if k == 0 else 'Connexion'

    def text(self, car, now, near=False):
        """(titre, petite ligne) a montrer a la place de la musique, ou None. near : une manoeuvre approche, le guidage garde l'ecran."""
        if self.set['page'] == 'tel': self.wait = []; self.now = None; return None
        still = self.still(car, now)
        if self.call: return None if near else (self.call['who'], 'Appel' if self.call['cat'] == self.CALL else 'En appel')
        how = self.set['arret' if still else 'roule']
        if self.now and now >= self.now['until']: self.now = None
        if not self.now:
            self.wait = [m for m in self.wait if now - m['at'] < 60]
            if near or not self.wait or self.wait[0]['at'] > now: return None
            m = self.now = self.wait.pop(0); n = self.set['sec']
            if how == 'texte' and m['text']: n = min(25, max(n, 4 + .35 * max(0, len(clean(m['text'])) - 8)))        # le temps de defiler
            m['until'] = now + n
        m = self.now
        if near or how == 'non' and m['text']: return None
        if how == 'texte' and plain(m['text']): return m['text'], m['who']
        return (m['who'], m['what']) if plain(m['who']) else (m['what'], ' ')

    def road(self, car, now, near=False, free=False):
        """Ce qui remplace un moment le nom de la rue sur la page NAV (24 caracteres : le genre et le nom, jamais le texte), ou None.
        near : une manoeuvre approche, la rue reste ; la notification passe apres, si elle a moins d'une minute.
        free : pas de guidage, il n'y a pas de rue a garder."""
        c, m = self.call, self.last
        if not (self.set['nav'] or free) or near: self.nav_end = None; return None
        if c: key, who, what, sec = (c['uid'], c['cat']), c['who'], 'Appel' if c['cat'] == self.CALL else 'En appel', 90 if c['cat'] == self.CALL else self.set['sec']
        elif m and now >= m['at']:
            if m['text'] and self.set['arret' if self.still(car, now) else 'roule'] == 'non': return None
            key, who, what, sec = (m['uid'], m['at']), m['who'], m['what'], self.set['sec']
        else: self.nav_end = None; return None
        if self.told_nav == key: return None
        if not self.nav_end or self.nav_end[0] != key:
            if not c and now - m['at'] > 60: return None
            self.nav_end = key, now + sec
        if now >= self.nav_end[1]: self.told_nav, self.nav_end = key, None; return None
        who = plain(who); return what if not who or who == what else what + ' ' + who

    def busy(self): return bool(self.call or self.now or self.last)


class Keys:
    """Boutons du volant (0x1A8, un bit chacun). Vers Nyx : B:08=1 appui court, au relachement ; B:08=2 appui long, des qu'il dure."""
    LONG = .7

    def __init__(self, send): self.send = send; self.mask, self.t0, self.told = 0, 0, False

    def frame(self, i, d, now):
        if i != 0x1A8 or not d or d[0] == self.mask: return
        if self.mask and not self.told and now - self.t0 < self.LONG and not d[0]: self.send('B:%02X=1\n' % self.mask)
        one = d[0] and not d[0] & d[0] - 1                  # deux boutons a la fois : aucun
        self.told = bool(self.mask) and bool(d[0]) or not one
        self.mask, self.t0 = d[0], now

    def tick(self, now):
        if self.mask and not self.told and now - self.t0 >= self.LONG: self.told = True; self.send('B:%02X=2\n' % self.mask)


class Crank:
    """Un demarrage : tension avant, tension la plus basse, duree, eau. Une ligne C: redite a Nyx, qui la reconnait a son numero."""
    LAST = 15                           # un demarrage plus long que cela n'en est pas un

    def __init__(self): self.volt = self.low = None; self.t0 = 0; self.before = None; self.line = None

    def frame(self, i, d, car, now):
        if i == 0x016 and d and 40 < d[0] < 200:
            self.volt = d[0]
            if self.t0: self.low = min(self.low or 255, d[0])
        elif i == 0x000 and d:
            if d[0] & 0x10 and d[0] & 0x04 and not self.t0:
                r = car.f.get(0x002)
                if r and len(r) >= 4 and 500 < field(r, 16, 16) < 8000: return      # moteur deja lance
                self.t0, self.before, self.low = now, self.volt, None
            elif self.t0 and not d[0] & 0x04: self.t0 = 0
        elif i == 0x002 and self.t0 and len(d) >= 5:
            rpm = field(d, 16, 16)
            if now - self.t0 > self.LAST: self.t0 = 0
            elif 600 < rpm < 8000:
                if self.low and self.before:
                    self.line = 'C:id=%d,avant=%.1f,min=%.1f,sec=%.1f' % (time.time(), self.before / 10, self.low / 10, now - self.t0) + (',eau=%d' % (d[4] - 40) if 0 < d[4] < 255 else '')
                    log('demarrage', self.line)
                self.t0 = 0


# ---------------------------------------------------------------- ESP32
class Esp:
    def __init__(self, path):
        self.path = path
        self.fd = os.open(path, os.O_RDWR | os.O_NOCTTY | os.O_NONBLOCK)
        a = termios.tcgetattr(self.fd)
        a[0] = a[1] = a[3] = 0
        a[2] = termios.CS8 | termios.CREAD | termios.CLOCAL
        a[4] = a[5] = termios.B115200
        a[6][termios.VMIN], a[6][termios.VTIME] = 0, 0
        termios.tcsetattr(self.fd, termios.TCSANOW, a)
        self.buf = b''

    def lines(self, wait):
        if not select.select([self.fd], [], [], wait)[0]: return []
        b = os.read(self.fd, 65536)
        if not b: raise OSError('ESP32 debranche')
        self.buf = (self.buf + b)[-131072:]
        *l, self.buf = self.buf.split(b'\n')
        return [x.decode('ascii', 'replace').strip() for x in l]

    def send(self, s):
        os.write(self.fd, (s + '\n').encode())

    def close(self): os.close(self.fd)

    def write(self, b):
        while b:
            select.select([], [self.fd], [], 2)
            try: b = b[os.write(self.fd, b):]
            except BlockingIOError: time.sleep(0.01)

    def flash(self, path, tell):
        """Envoie un programme (fichier complet ou application seule). Vrai si l'ESP32 l'a verifie et accepte."""
        with open(path, 'rb') as f: b = f.read(17 << 20)
        if len(b) > 0x10000 and b[0x8000:0x8002] == b'\xaa\x50': b = b[0x10000:]     # fichier complet : l'application commence a 0x10000
        if len(b) < 100000 or b[0] != 0xE9 or b[12] != 9 or b'CAN B W203' not in b: tell("Ce fichier n'est pas un programme radio pour ESP32-S3"); return False
        def answer(wait):
            end = time.monotonic() + wait
            while time.monotonic() < end:
                for l in self.lines(0.2):
                    if l.startswith('U:'): return l[2:]
            return ''
        self.send('U:%d %s' % (len(b), hashlib.md5(b).hexdigest()))
        a = answer(6)
        if a != 'pret': tell('Refus : ' + a if a else "L'ESP32 ne sait pas se mettre \u00e0 jour ainsi (il faut d'abord la version 10, par c\u00e2ble)"); return False
        for i in range(0, len(b), 1024):
            self.write(b[i:i + 1024])
            a = answer(6)
            if a != str(min(len(b), i + 1024)): tell("Arr\u00eat\u00e9 \u00e0 %d %% : %s. L'ancien programme reste en place" % (i * 100 // len(b), a or 'pas de r\u00e9ponse')); return False
            if i // 1024 % 30 == 0: tell('%d %%' % (i * 100 // len(b)))
        a = answer(10)
        tell('Programme v\u00e9rifi\u00e9, red\u00e9marrage' if a == 'ok' else 'Refus : ' + (a or 'pas de r\u00e9ponse')); return a == 'ok'


def clean(t, empty=IDLE):
    """Une ligne courte ; l'ESP32 retire lui-meme les accents."""
    t = unicodedata.normalize('NFC', re.sub(r'\s+', ' ', t)).strip()
    while len(t.encode()) > 110: t = t[:-1]
    return t or empty


def plain(t):
    t = unicodedata.normalize('NFKD', t.replace('\u2019', "'").replace('\u0153', 'oe'))
    return re.sub(r"[^A-Za-z0-9 .,'()!?:/&+-]", '', t).strip()


def wide(t):
    """Largeur en pixels de l'ecriture fine du compteur, espace d'un pixel compris (mesuree sur l'alphabet filme)."""
    return sum(2 if c in "ilI.'!:" else 3 if c in ' ,()' else 4 if c in 'cjt' else 6 if c in 'gmvwx' or c.isdigit() or c.isupper() and c != 'J' or c in '-&?+' else 5 for c in t)


WIDTH, PIECE, ROWS = 62, 26, (0x38, 0x43)     # largeur utile, largeur d'un morceau (le compteur compte aussi le code de position), lignes


def pieces(t):
    """Commande D: : le texte centre sous le titre, sur une ou deux lignes, en morceaux dans l'ordre du dessin."""
    t = plain(t); rows = ['']
    if not t: return 'D:'
    for w in t.split():
        x = (rows[-1] + ' ' + w).strip()
        if wide(x) <= WIDTH or not rows[-1]: rows[-1] = x
        else: rows.append(w)
    if len(rows) > 2: rows = [rows[0], rows[1] + '..']
    out = []
    for y, r in zip(ROWS, rows):
        if wide(r) > WIDTH:
            r = r.rstrip('.')
            while wide(r + '..') > WIDTH: r = r[:-1]
            r = r.rstrip() + '..'
        x, i, line = max(1, (64 - wide(r)) // 2), 0, []
        while i < len(r):
            if r[i] == ' ': x += wide(' '); i += 1; continue
            n = 1
            while i + n < len(r) and wide(r[i:i + n + 1]) <= PIECE: n += 1
            line.append('%02X%02X%s' % (x, y, r[i:i + n].rstrip())); x += wide(r[i:i + n]); i += n
        out = line[::-1] + out
    return 'D:' + '|'.join(out)


def nav(road, now='', unit=0x0B, dist=100, bar=0xD4, shape=(0x03C0,), fmt=0x10):
    """Contenu d'un message de la page NAV, sur le modele de la capture d'un GPS d'origine : route suivante, route actuelle, manoeuvre.
    unit : bit 0 = barre, bit 1 = distance, 08 = m (sinon km en dixiemes), 10 = mesures anglaises (vu : 12 miles, 16 yd, 1A ft).
    shape : 0300 | angle pour une fleche ; pour un rond-point 0100 | angle par route et 0F00 | angle pour la sortie. Angle sur 256, vers la gauche."""
    t = [bytes([len(x) + 3, f]) + x.encode('ascii', 'replace') + b'\0' for x, f in ((road, 0x10), (now, fmt))]
    t.append(bytes([8 + 2 * len(shape), 0x80, unit]) + dist.to_bytes(3, 'big') + bytes([bar, len(shape)]) + b''.join(x.to_bytes(2, 'little') for x in shape))
    return 'N:' + (b'\x03' + b''.join(t)).hex()


def around(exit, angle=None):
    """Rond-point : entree en bas, sortie n (0 : inconnue), angle de sortie en degres (0 tout droit, positif a droite).
    Sorties tous les 45 degres et deux petites routes au plus : ce qui a ete vu sur la voiture."""
    if angle is None: out = {0: 0, 1: 0xC0, 2: 0, 3: 0x40}.get(exit, 0x60)
    else: out = round(-angle / 45) * 32 & 255
    if out == 0x80: out = 0x60
    thin = [a for a in (0xC0, 0x00, 0x40) if (a - 0x80 & 255) < (out - 0x80 & 255)][:2]
    return (0x0180,) + tuple(0x0100 | a for a in thin) + (0x0F00 | out,)


# codes de manoeuvre de LIVI (API.md) -> angle de la fleche, positif a droite ; demi-tour : le compteur n'a pas de fleche a 180
TURNS = {1: -90, 20: -90, 2: 90, 21: 90, 4: -135, 18: -135, 26: -135, 8: 45, 23: 45, 50: 45, 53: 45, 22: -45, 49: -45, 52: -45, 13: -45, 14: 45, 47: -135, 48: 135}


def guide(v, name=None):
    """Ligne N: pour le compteur, d'apres le guidage de CarPlay. name : a la place de la rue, fleche et distance restent."""
    g = lambda k: v.get('Navigation.Guidance.' + k, '').strip()
    far = num(g('ManeuverDistance'))
    if g('IsActive') != 'true' or far < 0: return nav(plain(name)[:36].strip() if name else 'PAS DE GUIDAGE', '', 0, 0, 0, (0x0380,))
    code, angle = int(num(g('Maneuver'))), num(g('ManeuverAngle')) if g('ManeuverAngle') else None
    if angle is not None and not -180 <= angle <= 180: angle = None
    if code in (6, 7) or 28 <= code <= 46: shape = around(code - 27 if code >= 28 else 0, angle)
    elif code == 19: shape = around(0, 180)
    else: shape = (0x0300 | (round(-TURNS.get(code, 0) * 256 / 360) & 255),)
    if far >= 1000: unit, dist = 0x02, min(9999, round(far / 100))
    else: unit, dist = 0x0A, round(far / (50 if far > 200 else 10)) * (50 if far > 200 else 10)
    if far <= 300: unit |= 1
    return nav(plain(name or g('ManeuverRoad') or g('ManeuverText'))[:24].strip(), '', unit, dist, min(255, int(far * 255 / 300)), shape)


def fat(t):
    """Largeur en pixels de l'ecriture grasse du compteur (Radio::width de l'ESP32, verifiee sur photo)."""
    return sum(int('66676686356397766667579766'[ord(c) - 97]) if 'a' <= c <= 'z' else 3 if c in "I.,:'!" else 11 if c == 'W' else 8 if c in 'MN' else 7 if c.isupper() or c.isdigit() else 6 for c in t)


def rows(t, wide=57):
    """Le texte coupe comme le compteur le fait, entre les mots ; un mot trop large est coupe."""
    out = ['']
    for w in re.sub(r' +([,.])', r'\1', plain(t)).split():
        while fat(w) > wide:
            n = next(i for i in range(len(w), 0, -1) if fat(w[:i]) <= wide); n = w.rfind('-', 1, n) + 1 or n        # au trait d'union si possible
            out.append(w[:n]); w = w[n:]
        x = (out[-1] + ' ' + w).strip()
        if fat(x) <= wide: out[-1] = x
        else: out.append(w)
    return [x for x in out if x]


def sheets(t): l = rows(t); return [' '.join(l[i:i + 2]) for i in range(0, len(l), 2)] or [' ']


def short(t): return sheets(t)[0]


def tel(*rows):
    """Contenu d'un message de la page TEL : quatre lignes, comme le telephone d'origine (PHONE, OFF, vide, vide)."""
    t = [plain(x)[:22] for x in (rows + ('',) * 4)[:4]]
    while sum(map(len, t)) > 44: k = max(range(4), key=lambda i: len(t[i])); t[k] = t[k][:-1]
    return 'Y:' + (b'\x04' + b''.join(bytes([len(x) + 2, 0x10]) + x.encode('ascii') for x in t)).hex()


def under(t): return nav(t, '', 0x0A, 650, 0, (0x03C0,)).replace('3f', 'a0') if '\xa0' in t else nav(t, '', 0x0A, 650, 0, (0x03C0,))


def page(n, init, fields, extra=''):
    """Essai n : page NAV avec sa mise en page (24) et ses champs : t titre, b "BAS n", e texte vide, a fleche, v manoeuvre vide, u et c les memes sans zero final."""
    z = lambda x: bytes([len(x) + 3, 0x10]) + x.encode() + b'\0'
    k = {'t': z('ESSAI %d' % n), 'b': z('BAS %d' % n), 'e': z(''), 'a': bytes((10, 0x80, 0x0A, 0, 2, 0x8A, 0, 1, 0xC0, 3)), 'v': bytes((8, 0x80, 0, 0, 0, 0, 0, 0)),
         'u': bytes([9, 0x10]) + b'ESSAI%2d' % n, 'c': bytes([8, 0x10]) + b'BAS %2d' % n}
    return 'Q:%s\nN:%s' % (init, (bytes([len(fields)]) + b''.join(k[x] for x in fields)).hex()) + ('\nZ:' + extra if extra else '')


TRIALS = {      # (duree, message a l'ecran du PC, lignes pour l'ESP32)
    'nav': [(20, 'Afficher la page NAV avec les fleches du volant (20 s)', nav('ESSAI METRES'))]
           + [(4, t, nav(t, *a)) for t, *a in (('2,3 KM', '', 2, 23, 255), ('650 M', '', 0x0A, 650, 255), ('RUE DE PARIS',), ('RUE UNE', 'RUE DEUX'),
              ('RUE DE LA REPUBLIQUE',), ('AVENUE DU GENERAL LECLERC',))] + [(4, 'Sans guidage', guide({}))]
           + [(5, t, nav(t, '', 0x0B, 100, 0x55, s)) for t, s in (('SORTIE 3', around(3)), ('ROND A', (0x0180, 0x01C0, 0x0F20)), ('ROND B', (0x0180, 0x0120, 0x0FC0)),
              ('ROND C', (0x0180, 0x01C0, 0x0F60)), ('ROND D', (0x0180, 0x01C0, 0x0FE0)))] + [(5, 'Fin, tout droit', nav('FINI', '', 0x0B, 100, 0x55, (0x0300,)))],
    # un texte en bas de la page NAV ? Vu sur la voiture : le deuxieme texte est accepte mais jamais dessine, les sequences ~ figent la page.
    # Ici on change la mise en page elle-meme (Q: = 24, Z: = 28 ou 29, firmware v20)
    'bas': [(20, 'Afficher la page NAV avec les fleches du volant (20 s)', nav('ESSAI', '', 0, 0, 0, (0x0300,)))]
           + [(7, '%d %s' % (i + 1, m), page(i + 1, *a)) for i, (m, *a) in enumerate((
              ('manoeuvre vide', '', 'tbv'), ('sans manoeuvre', '03000102000000000000', 'tb'), ('un seul texte', '03000101000000000000', 't'),
              ('texte apres la fleche', '', 'tab'), ('quatre champs', '03000104000000000000', 'teab'), ('cinq champs', '03000105000000000000', 'teabb'),
              ('ligne du haut seule', '', 'tea', '2910' + b'BAS'.hex() + '00'), ('option 60', '03600103000000000000', 'tba'), ('option 02', '03000203000000000000', 'tba'),
              ('page comme AUDIO', '02000102000000120001000200' + '20' * 10 + '00', 'uc'), ('page comme TEL', '026001040000001500010002000300040005004e4156202000', 'uccc'),
              ('type 01', '01000103000000000000', 'tba'), ('type 04', '04000103000000000000', 'tba')))]
           + [(7, 'Fini', 'Q:\n' + nav('FINI', '', 0, 0, 0, (0x0300,)))],
    # une musique sous le nom de la rue : comment forcer le passage a la ligne ? les caracteres de controle en dernier, ils peuvent figer la page
    'rue': [(20, 'Afficher la page NAV avec les fleches du volant (20 s)', nav('ESSAI', '', 0, 0, 0, (0x0300,)))]
           + [(6, m, under(t)) for m, t in (('1 mots simples', 'A10 Le Morceau'), ('2 espaces apres', 'A10' + ' ' * 6 + 'Le Morceau'), ('3 espaces autour', '   A10' + ' ' * 3 + 'Le Morceau'),
              ('4 espace insecable', 'A10 Le\xa0Morceau'), ('5 retour a la ligne', 'A10\nLe Morceau'), ('6 retour chariot', 'A10\rLe Morceau'))]
           + [(6, 'Fini', nav('FINI', '', 0, 0, 0, (0x0300,)))],
    'tel': [(20, 'Afficher la page TEL avec les fleches du volant (20 s)', tel('NYX', 'ESSAI'))]
           + [(6, ', '.join(a), tel(*a)) for a in (('Marie Dupont', 'Appel'), ('Message', 'Marie', 'je pars dans', 'dix minutes'), ('UN', 'DEUX', 'TROIS', 'QUATRE'), ('FINI',))],
    'audio': [(10, 'Afficher la page AUDIO', 'E:Pret')]
           + [(5, 'Alphabet %d' % (i + 1), 'H:%s\nXb101:%d' % (t, i + 1)) for i, t in enumerate(('abcdefghijk', 'lmnopqrstu', 'vwxyz01234', 'KLMNOPQR', 'STUVWXYZ', "56789.,-'/&"))]
           + [(6, t, 'E:\nH:\nT:Titre %d\n' % (i + 1) + pieces(t)) for i, t in enumerate(('Artiste', 'Nom Artiste', 'Artiste Nom Long', 'Artiste Au Nom Entier'))],
}


class Trial:
    def __init__(self, esp, say): self.esp, self.say, self.todo, self.until = esp, say, None, 0; self.nav, self.name, self.now, self.was, self.done = False, '', None, None, False; self.v = 0

    def seen(self, line):
        """Compteurs de la page NAV, dans la ligne R: de l'ESP32."""
        k = 'tel' if self.nav == 'tel' else 'nav'; v = re.search(r',v=(\d+)', line); self.v = int(v[1]) if v else 0
        n = dict(re.findall(k + r'(ok|nok|muet)=(\d+)', line))
        if len(n) == 3: self.now = [int(n[x]) for x in ('ok', 'nok', 'muet')]

    def report(self):
        if self.nav and self.name and self.was and self.now:
            d = [max(0, a - b) for a, b in zip(self.now, self.was)]
            m = '   %s : accepte %d, refuse %d, sans reponse %d' % (self.name, *d)
            log('essai', m); self.say({'t': 'essai', 'm': m, 'end': 0})
        self.was = self.now

    def end(self, why, ok):
        self.esp.send('D:'); self.done = True
        self.todo = None; self.name = ''; self.esp.send('E:'); self.esp.send('H:'); self.nav == 'nav' and self.v >= 20 and self.esp.send('Q:'); self.nav == 'tel' and self.esp.send('Y:'); self.say({'t': 'essai', 'm': why, 'end': 2 if ok else 1})

    def command(self, c, can):
        if not c.startswith('essai '): return
        k = c[6:]
        if k == 'stop': self.end('Arrete', True)
        elif k in ('radar', 'ecoute', 'tout'): return
        elif k not in TRIALS: self.say({'t': 'essai', 'm': 'Essai inconnu', 'end': 1})
        elif k == 'bas' and self.v < 20: self.say({'t': 'essai', 'm': "Cet essai demande la version 20 du programme de l'ESP32 (flash.sh), ou la page n'est pas encore ouverte : attendre 5 s", 'end': 1})
        elif not can: self.say({'t': 'essai', 'm': 'Le CAN est silencieux : mets le contact', 'end': 1})
        else: self.esp.send('D:'); self.todo, self.until, self.nav, self.name = list(TRIALS[k]), 0, {'nav': 'nav', 'bas': 'nav', 'rue': 'nav', 'tel': 'tel'}.get(k, False), ''; self.now = self.was = None

    def tick(self, car, now):
        if self.todo is None: return
        d = car.f.get(0x00C)
        if d and len(d) > 1 and 0 < d[1] < 255: return self.end('La voiture roule : essai arrete', False)
        if now < self.until: return
        if not self.todo: self.report(); return self.end('Fini', True)
        self.report()
        t, m, line = self.todo.pop(0); self.until = now + t; self.name = m
        if line.startswith('E:') and '\n' not in line: line += '\nH:'
        self.esp.send(line); self.say({'t': 'essai', 'm': m, 'end': 0})


class Radar:
    """Distances des capteurs de stationnement, lues dans leur module (PTS).
    essai radar : 3 min, voiture a l'arret. Sinon toutes seules en R jusqu'a 15 km/h et en D jusqu'a 10 (radar auto 0 : jamais).
    Vu avec une valise : 01C 10 92 ouvre la session, 01C 3E 02 la garde ouverte, 733 21 02 -> 61 02 + 10 octets en cm, 255 = rien.
    Avant de gauche a droite (verifie). Arriere : ordre suppose, de droite a gauche comme les numeros des capteurs."""
    WATCH = float(os.environ.get('KOMBI_RADAR', 180))
    NAMES = ('avant G ext', 'avant G milieu', 'avant G int', 'avant D int', 'avant D milieu', 'avant D ext', 'arriere D ext', 'arriere D int', 'arriere G int', 'arriere G ext')
    LIMIT = {'R': (12, 15), 'D': (8, 10)}      # km/h : reprise, arret
    STILL = float(os.environ.get('KOMBI_STILL', 30))      # en D, arrete depuis ce temps (feu rouge) : pause jusqu'au prochain metre
    ZONES = ('fl', 'fml', 'fml', 'fmr', 'fmr', 'fr', 'rr', 'rmr', 'rml', 'rl')      # Nyx dessine 4 zones par bout

    def __init__(self, esp, nyx):
        self.esp, self.nyx, self.on, self.auto = esp, nyx, False, False      # auto : la lecture en cours vient du levier et de la vitesse
        self.path = os.path.join(D, 'kombi-radar'); self.back = self.left = self.stood = None; self.dead = False
        try: self.wanted = open(self.path).read().strip() != '0'
        except OSError: self.wanted = True

    def tell(self, m, end=0):
        if self.auto: return
        log('radar :', m); self.nyx.say({'t': 'essai', 'm': m, 'end': end})

    def command(self, c, can):
        if c in ('radar auto 0', 'radar auto 1'):
            self.wanted = c[-1] == '1'; log('radar tout seul :', 'oui' if self.wanted else 'non')
            try:
                with open(self.path, 'w') as f: f.write(c[-1])
            except OSError as e: log(e)
            if self.on and self.auto and not self.wanted: self.end('', 1)
            return
        if c == 'essai stop' and self.on and not self.auto: self.end('Arrete', 1)
        if c != 'essai radar': return
        if self.on and self.auto: self.end('', 1)
        if self.on: return
        if not can: return self.tell('Le CAN est silencieux : mets le contact', 1)
        self.begin(time.monotonic(), False)
        self.tell('Je lis les distances pendant %d min' % (self.WATCH / 60))

    def begin(self, now, auto):
        self.on, self.auto, self.t0, self.sent, self.kept, self.told, self.shown = True, auto, now, None, 0, 0, None
        self.good = self.bad = self.miss = self.opened = self.streak = 0; self.lo, self.hi = [255] * 10, [0] * 10
        self.open(now)

    def open(self, now): self.esp.send('G:1092'); self.opened += 1; self.kept = now; self.at = now + .5       # la valise attend autant

    def end(self, m, code):
        self.on = False; self.nyx.write('P:none=0\n')              # la session se ferme seule, sans rappel
        log('radar%s : %d lectures, %d refus, %d sans reponse, %d ouvertures' % (' (manoeuvre)' if self.auto else '', self.good, self.bad, self.miss, self.opened))
        self.tell(m, code); self.auto = False

    @staticmethod
    def line(b):
        z = {}
        for k, x in zip(Radar.ZONES, b):
            if x < 255: z[k] = min(x, z.get(k, 255))
        return 'P:' + (','.join('%s=%d' % i for i in z.items()) or 'none=0') + '\n'

    def answer(self, x):
        if not self.on or not self.sent: return
        now = time.monotonic(); self.sent = None; self.at = now + .1
        if x[:4] == '6102' and len(x) == 24:
            b = bytes.fromhex(x[4:]); self.good += 1; self.streak = 0
            self.lo, self.hi = list(map(min, self.lo, b)), list(map(max, self.hi, b))
            self.nyx.write(self.line(b))
            if now - self.told > 1 and b != self.shown:
                self.told, self.shown = now, b
                self.tell('   avant  %s   |   arriere  %s' % tuple('  '.join('%4s' % ('-' if v == 255 else v) for v in p) for p in (b[:6], b[:5:-1])))
            return
        self.streak += 1
        if x[:6] == '7F2180': self.bad += 1; self.open(now)
        elif x.startswith('-'): self.miss += 1
        else: self.tell('   reponse inattendue : ' + x[:40])
        if self.streak > 15: self.dead = True; self.end("Pas de distances : " + ("la session de diagnostic ne s'ouvre pas" if self.bad else 'le module ne repond pas') + ' (%s). Programme radio 18 installe ?' % x[:20], 1)

    def move(self, car, now, busy):
        """Lance et arrete la lecture selon le levier et la vitesse ; busy : une valise ou un autre essai occupe le module."""
        g = car.gear() if 0x003 in car.f else None
        if g not in self.LIMIT: self.dead = False                   # un echec ne se retente pas avant de repasser par N ou P
        if g in self.LIMIT: self.left = None; self.back = self.back or now
        else: self.back = None; self.left = self.left or now
        d = car.f.get(0x00C); v = d[1] if d and len(d) > 1 and d[1] < 255 else None
        slow, fast = self.LIMIT.get(g, (12, 15))
        if g != 'D' or v: self.stood = None
        else: self.stood = self.stood or now
        idle = self.stood and now - self.stood > self.STILL
        if self.on and self.auto:
            if busy or idle or v is None or v > fast or self.left and now - self.left > .4: self.end('', 1)
        elif not self.on and self.wanted and self.back and not (busy or idle or self.dead) and v is not None and v <= slow and now - self.back > .3: self.begin(now, True)

    def tick(self, car, now, busy=False):
        self.move(car, now, busy)
        if not self.on: return
        d = car.f.get(0x00C)
        if not self.auto:
            if d and len(d) > 1 and 0 < d[1] < 255: return self.end('La voiture roule : essai arrete', 1)
            if now - self.t0 > self.WATCH: return self.result()
        if now - self.kept > .8: self.esp.send('G:3E02'); self.kept = now
        if self.sent and now - self.sent > 4: self.answer('- rien')
        if self.on and not self.sent and now >= self.at: self.sent = now; self.esp.send('K:2102')

    def result(self):
        if not self.good: return self.end('Aucune distance lue', 1)
        for n, a, b in zip(self.NAMES, self.lo, self.hi): self.tell('   %s : %s' % (n, 'rien vu' if a == 255 else 'de %d cm a %s' % (a, 'rien' if b == 255 else '%d cm' % b)))
        self.end('Fini, %d lectures' % self.good, 2)


# ---------------------------------------------------------------- ecoute d'une valise de diagnostic
MODULES = {'AAG': 'Attelage', 'AGW': 'Radio', 'ARMADA': 'ARMADA', 'DBE': 'Plafonnier', 'EZS': 'Contacteur', 'FDSVL': 'FDSVL', 'FDSVR': 'FDSVR', 'HFS': 'Hayon', 'ICANI': 'ICANI',
        'KLA': 'Climatisation', 'KOMBI': 'Compteur', 'LRK': 'LRK', 'MRM': 'Volant et comodos', 'MSS': 'MSS', 'NAVI': 'Navigation', 'OBF': 'Commandes du plafond', 'PFDS': 'PFDS',
        'PTS': 'Radars', 'SAM_H': 'SAM arriere', 'SAM_V': 'SAM avant', 'SB': 'Siege passager', 'SF': 'Siege conducteur', 'SHZ': 'Sieges chauffants', 'STH': 'Chauffage autonome',
        'THL': 'Porte arriere gauche', 'THR': 'Porte arriere droite', 'TLM': 'TLM', 'TPM': 'Pression des pneus', 'TVL': 'Porte avant gauche', 'TVR': 'Porte avant droite',
        'UBF': 'Commandes de la console', 'WSS': 'WSS'}
DIAG = {0x01C: ('', 0), 0x4BB: ('ICANI', 1), 0x4C6: ('WSS', 1), 0x4DF: ('EZS', 0), 0x4E0: ('EZS', 0), 0x4E2: ('SAM_V', 1), 0x4E3: ('SAM_H', 1), 0x4E5: ('OBF', 1), 0x4E6: ('MSS', 1),
        0x4E7: ('DBE', 1), 0x4E8: ('TVL', 1), 0x4E9: ('THL', 1), 0x4EA: ('TVR', 1), 0x4EB: ('THR', 1), 0x4EC: ('SF', 1), 0x4ED: ('SB', 1), 0x4EE: ('PFDS', 1), 0x4EF: ('LRK', 1),
        0x4F0: ('AAG', 1), 0x4F1: ('KLA', 1), 0x4F3: ('PTS', 1), 0x4F4: ('KOMBI', 1), 0x4F5: ('MRM', 1), 0x4F6: ('AGW', 1), 0x4F7: ('HFS', 1), 0x4F8: ('TPM', 1), 0x4F9: ('STH', 1),
        0x4FA: ('TLM', 1), 0x4FB: ('SHZ', 1), 0x4FC: ('ARMADA', 1), 0x4FD: ('UBF', 1), 0x4FE: ('FDSVL', 1), 0x4FF: ('FDSVR', 1), 0x54A: ('NAVI', 0), 0x563: ('SAM_H', 0), 0x568: ('HFS', 0),
        0x577: ('HFS', 0), 0x57B: ('SHZ', 0), 0x57C: ('SAM_H', 0), 0x58A: ('NAVI', 1), 0x5AB: ('KOMBI', 0), 0x5B4: ('KOMBI', 0), 0x5C9: ('AGW', 0), 0x5D6: ('AGW', 0), 0x5DA: ('TLM', 0),
        0x5FF: ('EZS', 1), 0x662: ('SAM_V', 0), 0x667: ('DBE', 0), 0x678: ('DBE', 0), 0x67D: ('SAM_V', 0), 0x6A3: ('ARMADA', 0), 0x6A5: ('OBF', 0), 0x6A7: ('TPM', 0), 0x6A8: ('WSS', 0),
        0x6AC: ('SF', 0), 0x6AD: ('SB', 0), 0x6AF: ('LRK', 0), 0x6B2: ('SB', 0), 0x6B3: ('SF', 0), 0x6B7: ('WSS', 0), 0x6B8: ('TPM', 0), 0x6BA: ('OBF', 0), 0x6BC: ('ARMADA', 0),
        0x6BE: ('FDSVL', 0), 0x6BF: ('FDSVR', 0), 0x6C0: ('TVR', 0), 0x6C1: ('MRM', 0), 0x6C8: ('TVL', 0), 0x6CA: ('TVR', 0), 0x6D5: ('MRM', 0), 0x6D7: ('TVL', 0), 0x706: ('WSS', 1),
        0x720: ('MSS', 0), 0x722: ('UBF', 0), 0x726: ('MSS', 0), 0x72C: ('PTS', 0), 0x72E: ('PFDS', 0), 0x72F: ('AAG', 0), 0x730: ('AAG', 0), 0x733: ('PTS', 0), 0x739: ('STH', 0),
        0x73D: ('UBF', 0), 0x73F: ('STH', 0), 0x749: ('THL', 0), 0x74B: ('THR', 0), 0x754: ('THR', 0), 0x756: ('THL', 0), 0x760: ('EZS', 1), 0x762: ('SAM_V', 1), 0x763: ('SAM_H', 1),
        0x765: ('OBF', 1), 0x766: ('MSS', 1), 0x767: ('DBE', 1), 0x768: ('TVL', 1), 0x769: ('THL', 1), 0x76A: ('TVR', 1), 0x76B: ('THR', 1), 0x76C: ('SF', 1), 0x76D: ('SB', 1),
        0x770: ('AAG', 1), 0x771: ('KLA', 1), 0x773: ('PTS', 1), 0x774: ('KOMBI', 1), 0x775: ('MRM', 1), 0x776: ('AGW', 1), 0x777: ('HFS', 1), 0x778: ('TPM', 1), 0x779: ('STH', 1),
        0x77C: ('ARMADA', 1), 0x77D: ('UBF', 1), 0x78E: ('KLA', 0), 0x791: ('KLA', 0), 0x7DA: ('ICANI', 0)}      # tables W203 : trame -> module, 1 = reponse
VIN = re.compile(rb'W[A-Z0-9]{16}|WDB[A-Z0-9]{3,}|[A-Z0-9]{0,8}203[0-9]{3}[0-9A-Z][A-Z][0-9]{6}')


class Ear:
    """Ecoute une valise de diagnostic branchee sur la prise OBD : ses questions et les reponses des modules. N'emet rien.
    essai ecoute : 5 min, radars seulement. essai tout : 45 min, tous les modules et toutes les trames qui changent."""
    LAST = float(os.environ.get('KOMBI_EAR', 300)); LONG = float(os.environ.get('KOMBI_EAR', 2700))

    def __init__(self, esp, say): self.esp, self.say, self.on, self.f = esp, say, False, None

    def tell(self, m, end=0): log('ecoute :', m); self.say({'t': 'essai', 'm': m, 'end': end})

    def command(self, c, car, can):
        if c == 'essai stop' and self.on: self.end()
        if c not in ('essai ecoute', 'essai tout') or self.on: return
        if not can: return self.tell('Le CAN est silencieux : mets le contact', 1)
        self.all = c == 'essai tout'
        self.name = time.strftime('nyx-valise-%s%%Y%%m%%d-%%H%%M%%S.txt' % ('tout-' if self.all else ''))
        try: self.f = open(os.path.join(os.environ.get('KOMBI_REC', '/sdcard/Download'), self.name), 'w')
        except OSError as e: return self.tell('Fichier impossible : %s' % e, 1)
        now = time.monotonic()
        self.last = self.LONG if self.all else self.LAST
        self.on, self.t0, self.said, self.at, self.n, self.known, self.part, self.mods = True, now, now, 0, 0, {}, {}, {}
        if self.all:
            for i, d in sorted(car.f.items()): self.raw(i, d)
        self.esp.send('R0')                  # l'ESP32 se tait, le compteur revient a la boite
        self.tell("J'ecoute la valise pendant %d min, l'affichage est coupe" % (self.last / 60))

    def put(self, line):
        try: self.f.write('%.2f %s\n' % (time.monotonic() - self.t0, line)); return True
        except OSError as e: self.on = False; self.tell('Ecriture impossible : %s' % e, 1); return False

    def raw(self, i, d):
        if i not in PRIVATE and i not in DIAG: self.put('F %03X %s' % (i, d.hex(' ').upper()))

    def end(self):
        self.on = False
        for m, (q, a) in sorted(self.mods.items()): self.tell('   %s : %d questions, %d reponses' % (MODULES.get(m, 'A tous'), q, a))
        try: self.f.close()
        except OSError as e: log(e)
        self.f = None
        self.tell('Fini : %d messages, fichier %s' % (self.n, self.name), 2)

    def frame(self, i, d):
        if not self.on or not d: return
        if i not in DIAG:
            if self.all: self.raw(i, d)
            return
        m, back = DIAG[i]
        if not self.all and m not in ('', 'PTS'): return
        t = d[0] >> 4
        if t == 0 and 0 < d[0] < len(d): self.part.pop(i, None); return self.message(i, m, back, d[1:1 + d[0]])
        if t == 1 and len(d) == 8:
            if i in self.part: self.cut(i)
            self.part[i] = [(d[0] & 15) << 8 | d[1], d[2:], 1]
        elif t == 2 and i in self.part:
            p = self.part[i]
            if d[0] & 15 != p[2] & 15: return self.cut(i)      # une trame manque : on ne recolle pas de travers
            p[1] += d[1:]; p[2] += 1
            if len(p[1]) >= p[0]: del self.part[i]; self.message(i, m, back, p[1][:p[0]])

    def cut(self, i):
        n, x, _ = self.part.pop(i)
        self.put('? %03X incomplet, %d octets sur %d : %s' % (i, len(x), n, x[:3].hex(' ').upper()))

    def message(self, i, m, back, x):
        self.n += 1
        hidden = VIN.sub(lambda g: b'X' * len(g[0]), x)                  # le numero de serie ne sort pas de la voiture
        name = MODULES.get(m, 'A tous')
        if not self.put('%s %03X %s : %s' % ('AQ'[not back], i, name, hidden.hex(' ').upper())): return
        c = self.mods.get(m)
        if c is None: c = self.mods[m] = [0, 0]; self.all and self.tell('   module : ' + name)
        c[back] += 1
        k = (i, bytes(x[:2])); old = self.known.get(k); self.known[k] = x
        if self.all and m != 'PTS': return
        if old is None and len(self.known) < 2000: self.tell('   %s : %s' % (('radars, ' if self.all else '') + ('reponse' if back else 'question a tous' if not m else 'question'), hidden.hex(' ').upper()))
        elif old != x and len(old or b'') == len(x) and i == 0x4F3 and time.monotonic() - self.said > 1:
            self.said = time.monotonic(); self.tell('   ca bouge : ' + ' '.join('[%02X]' % a if a != b else '%02X' % a for a, b in zip(x, old)))

    def tick(self, now):
        if not self.on: return
        if now - self.t0 > self.last: return self.end()
        if now - self.at > 10:
            self.at = now
            if not self.put(time.strftime('# %H:%M:%S')): return           # pour retrouver l'instant d'une photo
            try: self.f.flush()
            except OSError as e: self.on = False; return self.tell('Ecriture impossible : %s' % e, 1)
        if now - self.said > 20: self.said = now; self.tell("   j'ecoute toujours, %d messages, %d modules" % (self.n, len([m for m in self.mods if m])))


def session(esp, nyx, livi, learn, live, idle, phone):
    hunt = Hunt(nyx.say, live)
    ear = Ear(esp, nyx.say)
    radar = Radar(esp, nyx)
    trial = Trial(esp, nyx.say); seen = None; since_t = 0; road = turn = None
    car, screen, crank = Car(learn.map), Screen(), Crank(); song = Song(); keys = Keys(nyx.write)
    phone.reset(); esp.send('Y:'); esp.send('d')                       # redonne une fois toutes les valeurs
    heard = time.monotonic(); two = False; on = False; can = False; shown = None; quiet = 0; tel_was = None
    retry_at, retry, since, hits, slips, born = 0, 2, 0, 0, 0, 0; last_push = last_text = 0
    while True:
        for l in esp.lines(0.05 if learn.run or hunt.on or radar.on or keys.mask else 0.2):
            if l.startswith('F:'):
                p = l[2:].split()
                try:
                    i, n, d = int(p[1], 16), int(p[2]), bytes(int(x, 16) for x in p[3:])
                    if len(d) == n: hunt.frame(i, d, car.f.get(i)); car.feed(i, d); crank.frame(i, d, car, time.monotonic()); keys.frame(i, d, time.monotonic()); i == 0x1A4 and (phone.busy() or time.monotonic() < quiet) or (live.frame(i, d), ear.frame(i, d))
                except (ValueError, IndexError): pass
            elif l.startswith('S:'):
                heard = time.monotonic(); was, can = can, 'can=1' in l
                if was != can: log('CAN', 'entendu' if can else 'silencieux'); retry_at, retry = heard + 1.5, 2
                if not can: car.f.clear(); keys.mask = 0
                nyx.push(['S:can=%d' % can], True)
            elif l.startswith('R:'):
                on = 'on=1' in l; trial.seen(l)
                if not on: since = time.monotonic()
                elif time.monotonic() - since > 60: retry = 2
                n = re.search(r'chocs=(\d+)', l)
                if n and int(n[1]) // 20 != hits // 20: log('ESP32', l[2:].split(',txt=')[0])
                if n: hits = int(n[1])
                n = re.search(r'passe=(\d+)', l)
                if n and int(n[1]) > slips: log('AUDIO OFF passe :', l[2:].split(',txt=')[0])
                if n: slips = int(n[1])
                m = re.search(r'mode=(\d)', l)
                if m and two != (m[1] != '0'): two = not two; shown = None
            elif l[:2] in ('N:', 'B:'): phone.line(l, time.monotonic())
            elif l.startswith('K:'): radar.answer(l[2:])
            elif l.startswith('I:'):
                log('ESP32', l[2:])
                if 'demarre en ecoute' in l:
                    shown = road = tel_was = None; on = False; retry_at, retry = time.monotonic() + 2, 2
                    if born: born = 0; nyx.say({'t': 'flash', 'm': 'Termin\u00e9 : ' + l[2:].split(' CAN')[0], 'end': 2})
                if "erreurs d'emission" in l or 'erreur CAN' in l: retry = min(30, retry * 2)
                if 'arrete' in l or 'refuse' in l: on = False; retry_at = time.monotonic() + retry
        now = time.monotonic(); keys.tick(now)
        for c in nyx.commands():
            if c.startswith('flash '):
                def tell(m, end=0): log('mise a jour :', m); nyx.say({'t': 'flash', 'm': m, 'end': end})
                learn.run = None
                try: done = esp.flash(c[6:], tell)
                except FileNotFoundError: done = False; tell('Fichier introuvable')
                if not done: tell('\u00c9chec', 1)
                else: born = time.monotonic()
                heard = time.monotonic(); continue
            phone.command(c, esp); idle.command(c); learn.command(c, can); live.command(c, car); trial.command(c, can); hunt.command(c, car); radar.command(c, can); ear.command(c, car, can)
        if born and now - born > 15: born = 0; nyx.say({'t': 'flash', 'm': "L'ESP32 n'a pas red\u00e9marr\u00e9 : reflashe-le par c\u00e2ble", 'end': 1})
        if not can and learn.run: learn.run = None; learn.say({'t': 'err', 'm': 'Le CAN est devenu silencieux'})
        phone.tick(now); learn.tick(car, now); live.tick(car, now); trial.tick(car, now); hunt.tick(car, now); radar.tick(car, now, ear.on or trial.todo is not None or not on); ear.tick(now)
        if now - heard > 8: raise OSError("l'ESP32 ne dit plus rien")
        nyx.push(car.lines() + car.engine(now) + live.state(car) + live.fuel(car) + ([crank.line] if crank.line else []), now - last_push >= 1)
        if now - last_push >= 1: last_push = now
        if can and now - last_text >= 0.5:
            last_text = now
            t = screen.text(livi.v, now, two, idle.text(car, now))
            p = phone.text(car, now, guiding(livi.v) and num(livi.v.get('Navigation.Guidance.ManeuverDistance')) <= 300)
            if p: t = p if two else (' - '.join(x.strip() for x in p if x.strip()),); quiet = now + 3
            t = (clean(t[0]), clean(t[1], ' ')) if two else (clean(t),)
            if t != seen: seen = t; since_t = now
            # CarPlay donne le titre puis l'artiste, avec parfois un vide entre deux chansons : attendre que ce soit pose
            if shown and not p and quiet <= now and not guiding(livi.v) and now - since_t < (3 if screen.idle else 0.9): t = shown
            if trial.done: trial.done = False; shown = None
            if trial.todo is None and t != shown:
                if two: esp.send('D:' if guiding(livi.v) and not p else pieces(t[1]))   # artiste en petit sous le titre, avant le titre (firmware v14)
                for k, x in zip('TA', t): esp.send(k + ':' + x)
                shown = t; log('compteur :', 'telephone' if p else ' / '.join(t))
            t = phone.page(car, now); t = tel(*t) if t else 'Y:'
            if trial.todo is not None: tel_was = None
            elif t != (tel_was or 'Y:'): esp.send(t); tel_was = t
            free = bool(phone.set['musique']) and not routed(livi.v)
            p = phone.road(car, now, turning(livi.v, car), free); t = guide(livi.v, p or (song.text(livi.v, now) if free else None))
            if p: quiet = now + 3
            if trial.todo is not None: road = None
            elif t != road:
                esp.send(t); road = t
                k = tuple(livi.v.get('Navigation.Guidance.' + x, '') for x in ('Maneuver', 'ManeuverAngle', 'JunctionType', 'ManeuverRoad'))
                if k != turn: turn = k; log('page NAV :', ' / '.join(k), guide(livi.v))       # jamais le nom
        if can and not on and not ear.on and now >= retry_at:
            esp.send('R1'); retry_at = now + max(2, retry)


def main():
    nyx, livi = Nyx(), Livi()
    learn, live, none = Learn(nyx.say), Live(nyx.say), Car({}); idle = Idle(); phone = Phone(nyx.say)
    nyx.start(); livi.start()
    told = None
    while True:
        why = 'aucun port ' + TTY
        for path in sorted(glob.glob(TTY)):
            esp = None
            try:
                esp = Esp(path); log('ESP32 :', path); told = None
                session(esp, nyx, livi, learn, live, idle, phone)
            except OSError as e: why = '%s : %s' % (path, e)
            finally:
                phone.reset(); live.stop()
                if learn.run: learn.run = None; learn.say({'t': 'err', 'm': 'ESP32 d\u00e9branch\u00e9'})
                if esp: esp.close()
        nyx.push(['S:can=0'], True)
        if why != told: log(why); told = why
        for _ in range(15):
            time.sleep(0.2); phone.tick(time.monotonic())
            for c in nyx.commands(): phone.command(c); idle.command(c); learn.command(c, False); live.command(c, none); c.startswith(('flash ', 'essai ')) and nyx.say({'t': c[:5], 'm': "L'ESP32 n'est pas branch\u00e9 au poste", 'end': 1})


def flash(path, what='flash'):
    """Demande la mise a jour (ou un essai) au kombi.py qui tourne deja, et affiche la suite."""
    s = socket.create_connection(('127.0.0.1', PORT), 3); s.settimeout(60)
    s.sendall((what + ' ' + (os.path.abspath(path) if what == 'flash' else path) + '\n').encode())
    for l in s.makefile():
        if not l.startswith('J:'): continue
        j = json.loads(l[2:])
        if j['t'] != what: continue
        print(j['m'], flush=True)
        if j['end']: return 0 if j['end'] == 2 else 1


def install():
    boot, me = D + '/boot.sh', os.path.abspath(__file__)
    line = 'pkill -f kombi.py; LD_LIBRARY_PATH=%s/lib %s %s' % (sys.prefix, sys.executable, me)
    s = open(boot).read()
    if 'kombi.py' in s: print('deja dans boot.sh'); return
    with open(boot + '.avant-kombi', 'w') as f: f.write(s)
    with open(boot, 'a') as f: f.write(('' if s.endswith('\n') else '\n') + '# compteur + CAN (ESP32)\n' + line + '\n')
    print('ajoute a boot.sh (copie : boot.sh.avant-kombi)')


if __name__ == '__main__':
    if '--flash' in sys.argv: sys.exit(flash(sys.argv[-1]))
    if '--essai' in sys.argv: sys.exit(flash(sys.argv[-1], 'essai'))
    if '--install' in sys.argv: install(); sys.exit()
    if '-f' not in sys.argv:
        if os.fork(): os._exit(0)
        os.setsid()
        if os.fork(): os._exit(0)
        p = D + '/kombi.log'
        if os.path.exists(p): os.replace(p, p + '.1')
        fd = os.open(p, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o644)
        nul = os.open('/dev/null', os.O_RDONLY)
        os.dup2(nul, 0); os.dup2(fd, 1); os.dup2(fd, 2)
    signal.signal(signal.SIGPIPE, signal.SIG_IGN)
    main()
