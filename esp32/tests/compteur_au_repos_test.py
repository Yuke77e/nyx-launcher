"""Texte du compteur sans musique, reglages venant de Nyx et ligne de demarrage, de bout en bout : vrai kombi.py, voiture simulee. Environ 50 s."""
import os, pty, tty, sys, subprocess, threading, time, tempfile, socket
ICI = os.path.dirname(os.path.abspath(__file__)); port = 3997; d = tempfile.mkdtemp(); m, s = pty.openpty(); tty.setraw(m); tty.setraw(s)
env = dict(os.environ, KOMBI_DIR=d, KOMBI_PORT=str(port), KOMBI_LIVI='6997', KOMBI_TTY=os.ttyname(s), PYTHONDONTWRITEBYTECODE='1', KOMBI_REC=d)
k = subprocess.Popen([sys.executable, os.path.join(ICI, '..', 'kombi.py'), '-f'], env=env, stdout=open(d + '/e', 'w'), stderr=subprocess.STDOUT)
S = dict(key=0x0F, eau=60, volt=125, rpm=0); got = []; seen = []; bad = 0
def voiture():
    n = 0
    while 1:
        n += 1
        if n % 5 == 0: os.write(m, b'S:can=1,x\r\nR:on=1,mode=2,passe=0\r\nF:1 0D4 7 00 00 12 D6 87 01 F4\r\nF:1 017 1 5F\r\n')
        os.write(m, b'F:12 000 1 %02X\r\nF:1 016 1 %02X\r\nF:12 002 8 00 00 %02X %02X %02X FF FF 00\r\n' % (S['key'], S['volt'], S['rpm'] >> 8, S['rpm'] & 255, S['eau'] + 40)); time.sleep(.1)
def ecoute():
    b = b''
    while 1:
        b += os.read(m, 4096); *l, b = b.split(b'\n')
        got.extend(x.decode().strip() for x in l if x[:2] in (b'T:', b'A:', b'D:'))
for f in (voiture, ecoute): threading.Thread(target=f, daemon=True).start()
def verifie(nom, attente, *mots):
    global bad
    fin = time.time() + attente
    while time.time() < fin and not all(any(w in g for g in got) for w in mots): time.sleep(.2)
    ok = all(any(w in g for g in got) for w in mots); bad += not ok; print('ok  ' if ok else 'FAUX', nom, got); got.clear()
try:
    time.sleep(1); c = socket.create_connection(('127.0.0.1', port)); threading.Thread(target=lambda: [seen.append(l.strip()) for l in c.makefile()], daemon=True).start()
    verifie('contact mis', 12, 'Eau 60 C', '12.5 V')
    S.update(key=0x17, volt=108); time.sleep(.6); S.update(key=7, rpm=850); time.sleep(.3); S.update(key=0x0F, volt=142); verifie('moteur en marche', 14, '14.2 V')
    c.sendall(b'conso 6.4\nrepos conso,ext\n'); verifie('consommation et exterieur', 12, '6.4 L/100', 'Dehors')
    c.sendall(b'repos -\n'); verifie('NYX seul', 12, 'NYX')
    x = {l for l in seen if l[:2] == 'C:'}; ok = len(x) == 1 and 'avant=12.5,min=10.8' in list(x)[0]; bad += not ok; print('ok  ' if ok else 'FAUX', 'demarrage', x)
finally: k.kill()
sys.exit(bool(bad))
