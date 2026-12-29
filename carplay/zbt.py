#!/usr/bin/env python3
# Pont LIVI (driver "blink") <-> module BT gocsdk_zj (ZBT, TCP 127.0.0.1:3152).
# Cree un pty, le lie a /dev/rf_serial, parle le protocole AT blink cote LIVI
# et le protocole 0x105 de gocsdk cote module. Log: /data/local/tmp/zbt.log
# Relance aussi LIVI quand la voiture demarre ou que le telephone s'eloigne (classe Watch),
# regle par Nyx sur TCP 127.0.0.1:3161.
import json, os, re, socket, struct, subprocess, sys, threading, time, tty

HOST, PORT = "127.0.0.1", 3152
LINK = "/dev/rf_serial"
LOG = "/data/local/tmp/zbt.log"
IAP2 = "00000000DECAFADEDECADEAFDECACAFE"
CONF = "/data/local/tmp/livi-auto.json"
NYX_PORT = 3161
MAGIC = bytes.fromhex("0000ffff00000101")
HELLO, STATE, DATA, CLOSE, PHONE = 0x101, 0x104, 0x105, 0x106, 0x10C

VERBOSE = "-v" in sys.argv
lock = threading.Lock()
st = {"phone": None, "spp": False, "want": False, "open": False}

def log(*a):
    sys.stdout.write(time.strftime("%H:%M:%S ") + " ".join(str(x) for x in a) + "\n")
    sys.stdout.flush()

def varint(b, i):
    v = s = 0
    while True:
        c = b[i]; i += 1
        v |= (c & 0x7F) << s; s += 7
        if c < 0x80: return v, i

def fields(b):
    out, i = {}, 0
    try:
        while i < len(b):
            k, i = varint(b, i)
            n, t = k >> 3, k & 7
            if t == 0: v, i = varint(b, i)
            elif t == 2:
                l, i = varint(b, i); v = bytes(b[i:i + l]); i += l
            else: break
            out[n] = v
    except IndexError:
        pass
    return out

def sh(cmd, timeout=15):
    """Commande Android, sans les bibliotheques de Termux qui la feraient planter."""
    env = {k: v for k, v in os.environ.items() if k not in ("LD_LIBRARY_PATH", "LD_PRELOAD")}
    env["PATH"] = "/system/bin:/system/xbin:/vendor/bin:" + env.get("PATH", "")
    try:
        return subprocess.run(["/system/bin/sh", "-c", cmd], env=env, timeout=timeout, stdin=subprocess.DEVNULL,
                              stdout=subprocess.PIPE, stderr=subprocess.DEVNULL).stdout.decode(errors="replace")
    except (OSError, subprocess.SubprocessError) as e:
        log("commande:", e)
        return ""

def clock():
    """Secondes depuis le demarrage, veille comprise (monotonic ne la compte pas)."""
    return time.clock_gettime(time.CLOCK_BOOTTIME)

class Unit:
    """Ce que Watch demande au poste."""
    def __init__(self, bridge): self.bridge = bridge

    def rx(self):
        """Octets recus sur le Wi-Fi de LIVI (p2p), None s'il n'existe pas."""
        total = None
        try:
            with open("/proc/net/dev") as f:
                for l in f:
                    name, _, rest = l.partition(":")
                    if name.strip().startswith("p2p") and rest: total = (total or 0) + int(rest.split()[0])
        except (OSError, ValueError): pass
        return total

    def restart_livi(self, back):
        before = sh("dumpsys activity activities | grep -m1 mResumedActivity") if back else ""
        self.bridge.livi_gone()
        sh("am force-stop dev.fio.livi; am start -n dev.fio.livi/.LiviActivity")
        m = re.search(r"([\w.]+/[\w.$]+)", before)
        if m and not m.group(1).startswith("dev.fio.livi/"):
            time.sleep(6)       # le temps que LIVI s'initialise a l'ecran
            sh("am start -n '%s'" % m.group(1))

    def restart_bt(self):
        """Relance le service du module Bluetooth, comme le fait le poste a chaque reveil."""
        m = re.search(r"\[init\.svc\.([\w.-]*goc[\w.-]*)\]: \[running\]", sh("getprop"))
        if not m: log("service Bluetooth introuvable"); return False
        sh("setprop ctl.restart " + m.group(1))
        return True

class Watch:
    """
    Decide quand relancer LIVI. CarPlay est vu par le trafic du Wi-Fi de LIVI : l'iPhone y parle au moins
    toutes les 2 s, et plus du tout quand il est hors de portee.
    """
    POLL, SETTLE, SLICE = 1, 60, 3
    WAITS = (60, 120, 240, 300)     # entre deux essais Bluetooth
    MAX_BT, MAX_LIVI = 12, 3
    # start : 0 jamais, 1 contact et moteur, 2 contact, 3 moteur ; away : secondes sans CarPlay, 0 = jamais ;
    # bt : relancer aussi le Bluetooth ; back : revenir a l'appli d'avant
    DEFAULTS = {"start": 1, "away": 20, "bt": 1, "back": 1}

    def __init__(self, unit, now, awake, path=None):
        self.unit, self.path = unit, path
        self.conf = dict(self.DEFAULTS, known=0)
        try:
            with open(path) as f: self.conf.update({k: int(v) for k, v in json.load(f).items() if k in self.conf})
        except (OSError, TypeError, ValueError, AttributeError): pass
        self.lock = threading.RLock()
        self.asleep = now - awake   # temps passe en veille
        self.prev = None
        self.heard = now            # derniers octets de l'iPhone
        self.slices, self.slice_at, self.slice_rx = [], now, False
        self.live = False
        self.restarted = now        # boot.sh vient de lancer LIVI
        self.bt_at = -1e9
        self.asked = None           # relance demandee
        self.due = now + 90         # quand verifier que CarPlay est la
        self.bt_tries = self.livi_tries = 0
        self.last = "demarrage"

    def save(self):
        if not self.path: return
        try:
            with open(self.path + ".new", "w") as f: json.dump(self.conf, f)
            os.replace(self.path + ".new", self.path)
        except OSError as e: log("reglages:", e)

    def set(self, key, value):
        with self.lock:
            if key in self.DEFAULTS and self.conf[key] != value:
                self.conf[key] = value; self.save(); log("reglage", key, value)

    def ask(self, why, force=False):
        """Demande de relance ; plusieurs signaux du meme demarrage n'en font qu'une."""
        with self.lock:
            if force or self.asked is None: self.asked = (why, force)

    def started(self, why):
        """La voiture vient de demarrer (contact, moteur ou sortie de veille)."""
        if self.conf["start"] == 1 or self.conf["start"] == (3 if why == "moteur" else 2): self.ask(why)

    def module_back(self, now):
        """gocsdk a redemarre : de notre fait, ou parce que le poste sort de veille."""
        if now - self.bt_at > 45: self.started("sortie de veille")

    def arrived(self, now):
        """Le telephone est revenu en Bluetooth."""
        with self.lock:
            if self.live or not self.conf["away"] or self.bt_at > now - 45 and self.livi_tries > 1: return
            if self.due is None: self.livi_tries = 0
            if self.due is None or self.due > now + self.SETTLE: self.due = now + self.SETTLE

    def traffic(self, now):
        rx = self.unit.rx()
        if rx is not None and self.prev is not None and rx != self.prev:
            self.heard = now; self.slice_rx = True
        self.prev = rx
        if now - self.slice_at >= self.SLICE:
            self.slices = (self.slices + [self.slice_rx])[-5:]
            self.slice_at, self.slice_rx = now, False
        if len(self.slices) == 5 and sum(self.slices) >= 4 and now - self.heard < 2 * self.SLICE:
            if not self.live:
                log("CarPlay en route")
                self.last = "connecte"
                self.live = True
                if not self.conf["known"]: self.conf["known"] = 1; self.save()
            self.due = None
            self.bt_tries = self.livi_tries = 0

    def tick(self, now, awake, phone):
        """Renvoie l'action a faire : None, ("livi", pourquoi) ou ("bt", pourquoi)."""
        with self.lock:
            slept = now - awake - self.asleep > 15
            self.asleep = now - awake
            if slept:               # tout ce qui precede la veille est perime
                self.live = False; self.slices = []; self.heard = now
                self.started("sortie de veille")
            self.traffic(now)
            if self.asked:
                why, force = self.asked
                if force: return self.livi(now, why, True)
                if self.live or now - self.restarted < self.SETTLE: self.asked = None
                else: return self.livi(now, why, True)
            limit = self.conf["away"]
            if self.live and now - self.heard >= (limit or 20):
                self.live = False; self.slices = []
                log("CarPlay coupe")
                self.last = "coupe"
                if limit: return self.livi(now, "CarPlay coupe", True)
            if self.due is not None and now >= self.due and self.conf["known"]:
                return self.retry(now, phone)
            return None

    def livi(self, now, why, fresh):
        self.asked = None
        self.restarted = now
        if fresh: self.bt_tries = self.livi_tries = 0
        self.livi_tries += 1
        self.due = now + self.SETTLE
        self.slices = []; self.live = False
        self.last = why
        return "livi", why

    def retry(self, now, phone):
        """Toujours pas de CarPlay : LIVI si le telephone est la, sinon le Bluetooth pour qu'il se represente."""
        if phone and self.livi_tries < self.MAX_LIVI:
            # la premiere fois LIVI seul, ensuite avec le Bluetooth
            bt = self.livi_tries > 1 and self.conf["bt"]
            if bt: self.bt_at = now
            return ("tout" if bt else "livi"), self.livi(now, "le telephone est la, pas CarPlay", False)[1]
        if not phone and self.conf["bt"] and self.bt_tries < self.MAX_BT:
            self.due = now + self.WAITS[min(self.bt_tries, len(self.WAITS) - 1)]
            self.bt_tries += 1
            self.bt_at = now
            return "bt", "telephone absent"
        self.due = None
        return None

    def status(self, now, phone):
        with self.lock:
            c = " ".join("%s=%d" % (k, self.conf[k]) for k in self.DEFAULTS)
            return "S carplay=%d phone=%d known=%d %s ago=%d last=%s" % (
                self.live, phone, self.conf["known"], c, now - self.restarted, self.last)

    # --- boucle et liaison avec Nyx ---
    def run(self):
        while True:
            try:
                act = self.tick(clock(), clock(), bool(st["phone"] or st["spp"]))
                if act:
                    log("relance (%s):" % act[0], act[1])
                    if act[0] in ("bt", "tout") and not self.unit.restart_bt(): self.bt_tries = self.MAX_BT
                    if act[0] in ("livi", "tout"): self.unit.restart_livi(self.conf["back"])
            except Exception as e:
                log("surveillance:", repr(e))
            time.sleep(self.POLL)

    def serve(self):
        while True:
            try:
                srv = socket.socket()
                srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
                srv.bind((HOST, NYX_PORT)); srv.listen(4)
                while True:
                    c, _ = srv.accept()
                    threading.Thread(target=self.client, args=(c,), daemon=True).start()
            except OSError as e:
                log("port Nyx:", e); time.sleep(10)

    def client(self, c):
        """Une ligne par ordre : car, engine, restart, state ou cle=valeur. Reponse : une ligne d'etat."""
        try:
            with c:
                c.settimeout(5)
                f = c.makefile("r", encoding="ascii", errors="replace")
                for _ in range(20):
                    l = f.readline(100).strip()
                    if not l or l == "state": break
                    if l == "car": self.started("contact")
                    elif l == "engine": self.started("moteur")
                    elif l == "restart": self.ask("bouton Nyx", True)
                    elif re.fullmatch(r"[a-z]+=\d{1,3}", l):
                        k, v = l.split("="); self.set(k, int(v))
                c.sendall((self.status(clock(), bool(st["phone"] or st["spp"])) + "\n").encode())
        except OSError: pass

class Bridge:
    def __init__(self):
        self.watch = None
        self.m, self.s = os.openpty()
        tty.setraw(self.s)
        name = os.ttyname(self.s)
        os.chmod(name, 0o666)
        try: os.unlink(LINK)
        except FileNotFoundError: pass
        os.symlink(name, LINK)
        log("pty", name, "->", LINK)
        self.sock = None
        self.out = b""

    # --- cote LIVI ---
    def tell(self, line):
        if VERBOSE or not line.startswith("SI"): log("->LIVI", line if len(line) < 80 else line[:80] + "...")
        os.write(self.m, (line + "\r\n").encode())

    def announce(self):
        p = st["phone"]
        if not p: return
        self.tell("JH" + p)
        if st["spp"]:
            self.tell("US"); self.tell("UU" + IAP2); self.tell("UE")

    def from_livi(self):
        buf = b""
        while True:
            try: d = os.read(self.m, 4096)
            except OSError: time.sleep(0.2); continue
            if not d: continue
            buf += d
            while b"\n" in buf:
                raw, buf = buf.split(b"\n", 1)
                line = raw.strip().decode(errors="replace")
                if line: self.livi_line(line)

    def livi_line(self, line):
        up = line.upper()
        if up.startswith("AT#SG"):
            try: self.out += bytes.fromhex(up[5:])
            except ValueError: log("hex?", line); return
            self.flush_iap2()
            return
        log("LIVI->", line)
        with lock:
            if up.startswith("AT#VE"):
                st["want"] = False
                self.announce()
            elif up.startswith("AT#SP"):
                st["want"] = True
                if st["spp"]:
                    st["open"] = True; self.tell("SV")
            elif up.startswith("AT#SH"):
                st["want"] = st["open"] = False
                self.out = b""
                self.send(CLOSE, b"")

    def flush_iap2(self):
        b = self.out
        while b:
            if b[:2] == b"\xff\x55" and len(b) >= 6: n = 6
            elif b[:2] == b"\xff\x5a" and len(b) >= 4: n = (b[2] << 8) | b[3]
            elif b[:1] == b"\xff" and len(b) < 4: break
            else: n = len(b)
            if len(b) < n: break
            if VERBOSE: log("iap2->phone", b[:n][:40].hex() + ("..." if n > 40 else ""), n)
            self.send(DATA, b[:n]); b = b[n:]
        self.out = b

    # --- cote module ---
    def send(self, typ, payload):
        if not self.sock: return
        try: self.sock.sendall(MAGIC + struct.pack(">II", typ, len(payload)) + payload)
        except OSError as e: log("send", e)

    def recv_n(self, n):
        b = b""
        while len(b) < n:
            d = self.sock.recv(n - len(b))
            if not d: raise OSError("closed")
            b += d
        return b

    def livi_gone(self):
        """LIVI va etre relance : plus rien n'est ouvert de son cote."""
        with lock:
            st["want"] = st["open"] = False
            self.out = b""

    def module(self):
        seen = False
        while True:
            try:
                self.sock = socket.create_connection((HOST, PORT))
                log("connected to gocsdk", PORT)
                if seen:
                    # gocsdk redemarre a chaque sortie de veille: LIVI reste alors bloque
                    self.watch.module_back(clock())
                seen = True
                self.send(HELLO, bytes.fromhex("0881021001"))
                while True:
                    h = self.recv_n(16)
                    typ, ln = struct.unpack(">II", h[8:16])
                    p = self.recv_n(ln) if ln else b""
                    self.module_msg(typ, p)
            except OSError as e:
                log("gocsdk:", e)
                self.sock = None
                with lock:
                    if st["open"]: self.tell("SS")
                    st.update(phone=None, spp=False, want=False, open=False)
                self.out = b""
                time.sleep(2)

    def module_msg(self, typ, p):
        if typ == DATA:
            if st["open"]: self.tell("SI" + p.hex().upper())
            elif VERBOSE: log("iap2 hors session", p.hex())
            return
        f = fields(p)
        log("module 0x%x" % typ, {k: (v.decode(errors="replace") if isinstance(v, bytes) else v) for k, v in f.items()})
        with lock:
            if typ == PHONE:
                mac = f.get(7, b"").decode(errors="replace")
                if f.get(3) == 1 and len(mac) == 12:
                    if st["phone"] != mac:
                        st["phone"] = mac; self.tell("JH" + mac)
                        self.watch.arrived(clock())
                elif f.get(3) == 0 and st["phone"]:
                    st["phone"] = None
            elif typ == STATE:
                up = f.get(3) == 1
                if up and not st["spp"]:
                    st["spp"] = True
                    self.watch.arrived(clock())
                    self.announce()
                    if st["want"]:
                        st["open"] = True; self.tell("SV")
                elif not up and st["spp"]:
                    st["spp"] = False
                    st["want"] = False
                    if st["open"]:
                        st["open"] = False; self.tell("SS")

def daemon():
    if os.fork(): os._exit(0)
    os.setsid()
    if os.fork(): os._exit(0)
    if os.path.exists(LOG): os.replace(LOG, LOG + ".1")
    fd = os.open(LOG, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o644)
    os.dup2(fd, 1); os.dup2(fd, 2)
    nul = os.open("/dev/null", os.O_RDONLY); os.dup2(nul, 0)

if __name__ == "__main__":
    if "-f" not in sys.argv: daemon()
    b = Bridge()
    b.watch = Watch(Unit(b), clock(), time.monotonic(), CONF)
    threading.Thread(target=b.watch.run, daemon=True).start()
    threading.Thread(target=b.watch.serve, daemon=True).start()
    threading.Thread(target=b.from_livi, daemon=True).start()
    b.module()
