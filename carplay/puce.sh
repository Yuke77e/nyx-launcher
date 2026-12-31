#!/system/bin/sh
# Garde de la puce Apple pour LIVI. En root : sh /sdcard/Download/puce.sh
# Montre pourquoi LIVI n'a pas trouve la puce, repare, et s'ajoute a boot.sh. "puce.sh non" l'enleve.
D=${PUCE_DIR:-/data/local/tmp}
T=${PUCE_PY:-/data/data/com.termux/files/usr}
B=$D/boot.sh
[ "$(id -u)" = 0 ] || { echo "a lancer en root"; exit 1; }
[ -f $B ] || { echo "boot.sh introuvable, voir docs/carplay.md"; exit 1; }
py() { LD_LIBRARY_PATH=$T/lib $T/bin/python3 "$@"; }
retire() { grep -v '# puce$' $B > $B.tmp; [ -s $B.tmp ] && cat $B.tmp > $B; rm -f $B.tmp; }
arrete() { for p in $(pgrep -f 'puce.py --garde'); do kill $p; done; sleep 1; }
if [ "$1" = non ]; then arrete; retire; echo "garde enlevee"; exit 0; fi
sed '1,/^#PUCE_PY$/d' "$0" > $D/puce.py.new && [ -s $D/puce.py.new ] && mv -f $D/puce.py.new $D/puce.py || exit 1
echo "--- maintenant"
date; echo "allume depuis $(cut -d. -f1 /proc/uptime) s"
py $D/puce.py --etat
echo "--- LIVI"
logcat -d -v time -s livi:V 2>/dev/null | grep -e 'MFi' -e 'coprocessor' | tail -8
echo "--- dernier demarrage"
ls -l $D/boot.log; tail -4 $D/boot.log
tail -3 /data/data/com.termux/files/home/boot-start.log 2>/dev/null
grep -n -e i2c -e z-link -e fio.livi $B
[ -f $B.avant-puce ] || cp $B $B.avant-puce
retire
# lance par Nyx a l'allumage : Termux:Boot, s'il arrive ensuite, ne le refait pas
G='[ -n "$NYX" ] || [ ! -d ${PUCE_DEV:-/dev}/.nyx-demarre ] || { echo "deja lance par Nyx"; exit 0; }  # puce'
{ head -1 $B; echo "$G"; tail -n +2 $B; } > $B.tmp && [ -s $B.tmp ] && cat $B.tmp > $B
rm -f $B.tmp
L="LD_LIBRARY_PATH=$T/lib $T/bin/python3 $D/puce.py"
if grep -q '^am force-stop dev.fio.livi' $B; then
  awk -v l="$L --avant  # puce" '/^am force-stop dev\.fio\.livi/ && !n {print l; n=1} {print}' $B > $B.tmp && [ -s $B.tmp ] && cat $B.tmp > $B
  rm -f $B.tmp
else echo "boot.sh ne lance pas LIVI comme prevu : ligne am force-stop dev.fio.livi absente"; fi
[ -z "$(tail -c1 $B)" ] || echo >> $B
echo "$L --garde  # puce" >> $B
arrete
py $D/puce.py --garde
echo "--- garde installee, LIVI est relance s'il est sans puce (15 s)"
[ "$1" = vite ] || sleep 15
tail -5 $D/puce.log
exit 0
#PUCE_PY
# puce v2
"""Garde de la puce Apple (MFi, /dev/i2c-0) pour LIVI. LIVI ne la cherche qu'une fois, a son lancement :
si l'acces manque a cet instant il affiche "No coprocessor found" jusqu'a sa relance.
  --avant : juste avant de lancer LIVI, attend que la puce reponde (20 s au plus)
  --garde : en fond, lit le journal de LIVI ; s'il n'a pas trouve la puce, repare l'acces et relance LIVI
  --repare : bouton de Nyx, repare et relance LIVI ; --tout : relance boot.sh (sans le theme ni la garde de Nyx)
  --demarre : appele par Nyx a l'allumage, lance boot.sh si Termux:Boot ne l'a pas deja fait
  --etat  : affiche l'etat, sans rien changer
Journal : /data/local/tmp/puce.log"""
import fcntl, os, select, socket, subprocess, sys, time

D = os.environ.get('PUCE_DIR', '/data/local/tmp')
DEV = '/dev/i2c-0'
ADDRS, I2C_SLAVE = (0x10, 0x11), 0x0703
OK, NO = '[helper] MFi on i2c', '[helper] no MFi chip'
QUIET, MAX, SPAN = 3, 3, 900     # secondes de calme avant d'agir ; relances au plus par periode

def log(*a):
    s = time.strftime('%d/%m %H:%M:%S ') + ' '.join(map(str, a))
    print(s, flush=True)
    try:
        p = D + '/puce.log'
        if os.path.exists(p) and os.path.getsize(p) > 200000: os.replace(p, p + '.1')
        with open(p, 'a') as f: f.write(s + '\n')
    except OSError: pass

def env():
    """Sans les bibliotheques de Termux, qui font planter les commandes d'Android."""
    e = {k: v for k, v in os.environ.items() if k not in ('LD_LIBRARY_PATH', 'LD_PRELOAD')}
    e['PATH'] = os.environ.get('PUCE_PATH') or '/system/bin:/system/xbin:/vendor/bin:' + os.environ.get('PATH', '')
    return e

def sh(cmd):
    try: return subprocess.run(['sh', '-c', cmd], env=env(), timeout=20, stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL).stdout.decode(errors='replace').strip()
    except (OSError, subprocess.SubprocessError) as e: return 'erreur ' + type(e).__name__

def holders():
    """Programmes qui tiennent la puce ouverte."""
    out = []
    for p in os.listdir('/proc'):
        if not p.isdigit() or int(p) == os.getpid(): continue
        try:
            if any(os.readlink('/proc/%s/fd/%s' % (p, f)) == DEV for f in os.listdir('/proc/%s/fd' % p)):
                out.append(open('/proc/%s/cmdline' % p).read().split('\0')[0] or p)
        except OSError: pass
    return out

def chip(wait=2):
    """Adresse de la puce, None si elle ne repond pas. Endormie, elle refuse le premier acces : on insiste, comme LIVI."""
    try: fd = os.open(DEV, os.O_RDWR)
    except OSError: return None
    try:
        end = time.time() + wait
        while True:
            for a in ADDRS:
                try:
                    fcntl.ioctl(fd, I2C_SLAVE, a)
                    if os.read(fd, 1): return a
                except OSError: pass
            if time.time() > end: return None
            time.sleep(.01)
    finally: os.close(fd)

def mode():
    try: return os.stat(DEV).st_mode & 0o777
    except OSError: return None

def zlink(): return sh('pidof z-link')

def state():
    m = mode()
    return 'acces=%s zlink=%s tenue par=%s' % ('absent' if m is None else '%o' % m, 'oui' if zlink() else 'non', ','.join(holders()) or 'personne')

def repair():
    """Memes gestes que boot.sh : ZLINK arrete, acces ouvert. Renvoie l'adresse si la puce repond."""
    if zlink(): sh('stop z-link'); time.sleep(.5)
    if mode() not in (None, 0o666):
        try: os.chmod(DEV, 0o666)
        except OSError as e: log('acces refuse :', e)
    return chip()

def before(limit=20):
    log('avant LIVI :', state())
    t = time.time()
    while True:
        a = repair()
        if a: log('puce prete a 0x%02X apres %.1f s' % (a, time.time() - t)); return True
        if time.time() - t > limit: log('la puce ne repond pas apres %d s :' % limit, state()); return False
        time.sleep(1)

def restart():
    """Par le pont zbt.py, qui revient ensuite a l'appli affichee ; sinon directement."""
    try:
        with socket.create_connection(('127.0.0.1', int(os.environ.get('PUCE_ZBT', '3161'))), 3) as s:
            s.sendall(b'restart\n\n')
            if s.recv(200).startswith(b'S '): return 'par le pont'
    except OSError: pass
    sh('am force-stop dev.fio.livi; am start -n dev.fio.livi/.LiviActivity')
    return 'directement'

class Guard:
    def __init__(self): self.last, self.at, self.done, self.fails = None, 0, [], 0

    def line(self, l, now):
        if OK in l:
            if self.last is not True: log('LIVI a trouve la puce')
            self.last, self.fails = True, 0
        elif NO in l: self.last, self.at = False, now + QUIET

    def tick(self, now):
        """LIVI est reste sans puce : reparer, puis le relancer si la puce repond."""
        if self.last is not False or now < self.at: return
        if not sh('pidof dev.fio.livi'): self.last = None; return
        self.done = [t for t in self.done if now - t < SPAN]
        if len(self.done) >= MAX:
            log('toujours sans puce apres %d relances, j\'arrete' % MAX, state()); self.last = None; return
        log('LIVI n\'a pas trouve la puce :', state())
        if repair():
            self.last = None; self.done.append(now)
            log('acces repare, LIVI relance', restart())
        else:
            self.fails += 1
            self.at = now + min(10 * self.fails, 120)
            log('la puce ne repond pas (essai %d)' % self.fails)
            if self.fails >= 10: self.last = None

    def run(self):
        # LIVI deja ouvert alors que l'acces manque : son journal peut avoir ete efface depuis
        if sh('pidof dev.fio.livi') and (mode() != 0o666 or zlink()): self.last, self.at = False, time.time() + QUIET
        while True:
            try: p = subprocess.Popen(['logcat', '-v', 'time', '-s', 'livi:V'], env=env(), stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
            except OSError as e: log('logcat :', e); time.sleep(60); continue
            fd, buf = p.stdout.fileno(), b''
            while True:
                r, _, _ = select.select([fd], [], [], 1 if self.last is False else None)
                if r:
                    d = os.read(fd, 65536)
                    if not d: break
                    *ls, buf = (buf + d).split(b'\n')
                    for l in ls: self.line(l.decode(errors='replace'), time.time())
                self.tick(time.time())
            p.wait(); time.sleep(5)

def everything():
    """Relance boot.sh en fond, sans ce qui ne se refait qu'au demarrage du poste (theme monte, garde et ecran de Nyx)."""
    try: ls = open(D + '/boot.sh', encoding='utf-8', errors='surrogateescape').read().split('\n')
    except OSError: return 'boot.sh introuvable'
    skip = ('noir-theme.sh', 'noir-boot.sh', 'dev.noir.launcher/.MainActivity', 'launcher.undercurrent')
    with open(D + '/relance.sh', 'w', encoding='utf-8', errors='surrogateescape') as f: f.write('\n'.join(l for l in ls if not any(k in l for k in skip)))
    log('tout le script est relance par Nyx')
    with open(D + '/relance.log', 'wb') as o:
        subprocess.Popen(['sh', D + '/relance.sh'], env=dict(env(), NYX='1'), stdin=subprocess.DEVNULL, stdout=o, stderr=o, start_new_session=True)
    return 'Script relancé, LIVI arrive'

DEVFS = os.environ.get('PUCE_DEV', '/dev')

def start():
    """/dev est vide a chaque allumage : /dev/rf_serial (pose par boot.sh) prouve que boot.sh a tourne."""
    if os.path.lexists(DEVFS + '/rf_serial'): return 'déjà fait'
    try: os.mkdir(DEVFS + '/.nyx-demarre')        # une seule fois par allumage
    except FileExistsError: return 'déjà demandé'
    except OSError as e: log('marque :', e)
    if sh('pgrep -f [/]boot.sh').split(): return 'en cours'
    log('Nyx lance boot.sh, %s s apres l\'allumage' % open('/proc/uptime').read().split('.')[0])
    with open(D + '/boot-nyx.log', 'wb') as o:
        subprocess.Popen(['sh', D + '/boot.sh'], env=dict(env(), NYX='1'), stdin=subprocess.DEVNULL, stdout=o, stderr=o, start_new_session=True)
    return 'Script de démarrage lancé'

if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8')
    if '--repare' in sys.argv:
        log('demande par Nyx :', state()); a = repair()
        if a: restart()
        print('! ' + ('Puce trouvée, LIVI redémarre' if a else 'La puce ne répond pas')); log('puce', 'ok' if a else 'muette'); sys.exit()
    if '--demarre' in sys.argv: print('! ' + start()); sys.exit()
    if '--tout' in sys.argv: print('! ' + everything()); sys.exit()
    if '--avant' in sys.argv: before()
    elif '--etat' in sys.argv:
        print(state()); a = chip(); print('puce :', 'repond a 0x%02X' % a if a else 'ne repond pas')
    elif '--garde' in sys.argv:
        if os.fork(): os._exit(0)
        os.setsid()
        if os.fork(): os._exit(0)
        n = os.open('/dev/null', os.O_RDWR)
        for i in (0, 1, 2): os.dup2(n, i)
        only = open(D + '/puce.lock', 'w')
        try: fcntl.flock(only, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except OSError: sys.exit()      # deja en route
        log('garde en route'); Guard().run()
