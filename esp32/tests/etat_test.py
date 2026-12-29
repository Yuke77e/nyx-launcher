"""Vitres, ampoules, niveaux et plaquettes : chaque signal de la table, mis a 1 un par un, arrive bien a Nyx."""
import os, sys, tempfile
os.environ['KOMBI_DIR'] = tempfile.mkdtemp(); sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')); sys.dont_write_bytecode = True
import kombi
L = kombi.Live(lambda o: 0); c = kombi.Car({}); assert L.state(c) == []
ids = {v[3] for v in kombi.table()} | {0}; ref = {i: bytes(8) for i in ids}; ref[0] = b'\x0f' + bytes(7)
c.f = dict(ref); assert L.state(c) == ['G:key=1,fl=0,fr=0,rl=0,rr=0', 'D:none=0'], L.state(c)
for z, k in list(L.GLASS) + [(k, k) for k in L.FAULTS]:
    i, off = L.where[k][3:5]; c.f = dict(ref); b = bytearray(ref[i]); b[off // 8] |= 0x80 >> off % 8; c.f[i] = bytes(b); s = L.state(c)
    assert (z + '=1' in s[0]) if k != z else s[1] == 'D:' + k + '=1', (k, s)
L.seen[L.FAULTS[-1]] = 'no'; assert L.state(c)[1] == 'D:none=0'                      # marque faux : ne part plus
c.f[0] = bytes(8); assert L.state(c) == ['G:key=0,fl=0,fr=0,rl=0,rr=0'], L.state(c)   # contact coupe : pas de defauts
print('ok', 4 + len(L.FAULTS), 'signaux')
