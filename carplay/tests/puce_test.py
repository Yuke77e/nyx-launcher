"""Garde de la puce (puce.sh) sur PC, avec de fausses commandes Android : LIVI n'est relance que si la puce repond, trois fois au plus."""
import os, sys, tempfile, threading, time
here = os.path.dirname(os.path.abspath(__file__)); T = tempfile.mkdtemp() + '/'; os.mkdir(T + 'bin')
stubs = {'stop': 'rm -f %szl' % T, 'pidof': '[ "$1" = z-link ] && { [ -e %szl ] && echo 11; exit; }; echo 12' % T, 'am': 'echo "am $*" >> %sact' % T,
         'logcat': 'echo "I/livi: [helper] no MFi chip on any I2C bus"; while [ ! -s %sact ]; do sleep .1; done; echo "I/livi: [helper] MFi on i2c-0"; sleep 60' % T}
for n, c in stubs.items():
    with open(T + 'bin/' + n, 'w') as f: f.write('#!/bin/sh\n' + c + '\n')
    os.chmod(T + 'bin/' + n, 0o755)
os.environ.update(PUCE_DIR=T[:-1], PUCE_PATH=T + 'bin:/usr/bin:/bin', PUCE_ZBT='1')
code = open(os.path.join(here, '..', 'puce.sh'), encoding='utf-8').read().split('\n#PUCE_PY\n', 1)[1]
with open(T + 'puce.py', 'w', encoding='utf-8') as f: f.write(code)
sys.path.insert(0, T); sys.dont_write_bytecode = True
import puce as p
p.DEV = T + 'i2c'
for n in ('i2c', 'zl', 'act'): open(T + n, 'w').close()
os.chmod(p.DEV, 0o660); p.QUIET = .5
p.chip = lambda wait=2: 0x10 if p.mode() == 0o666 and not os.path.exists(T + 'zl') else None
g = p.Guard(); threading.Thread(target=g.run, daemon=True).start(); time.sleep(4)
a = open(T + 'act').read(); assert g.last is True and a.count('am start') == 1, (g.last, a)
# puce qui ne repond jamais
p.repair = lambda: None; g = p.Guard(); g.line(p.NO, 0)
for t in range(2000): g.tick(t)
assert g.last is None and g.fails == 10
# relances sans effet
p.repair = lambda: 0x10; r = []; p.restart = lambda: r.append(1) or 'x'; g = p.Guard()
for t in range(600): g.line(p.NO, t) if t % 20 == 0 else g.tick(t)
assert len(r) == 3, r
# echec suivi d'une reussite : rien a faire
g = p.Guard(); g.line(p.NO, 0); g.line(p.OK, 0); g.tick(99); assert len(r) == 3
print('ok')
