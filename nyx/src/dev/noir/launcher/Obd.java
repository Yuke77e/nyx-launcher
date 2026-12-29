package dev.noir.launcher;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.os.Handler;
import android.os.Looper;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;

/**
 * ELM327 Bluetooth OBD2 dongle (the kind Torque uses): speed, RPM, coolant temperature,
 * fuel level and battery voltage from the engine ECU. Body data (indicators, doors) is not
 * on the OBD port's generic PIDs. Runs its own thread and reconnects on its own.
 */
final class Obd {
    static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    static final String NAMES = "(?i).*(obd|elm|v-?link|vgate|icar|konnwei|carista|veepeak|scan).*";

    interface Sink { void onObd(); }

    static volatile String status = "arrêté";
    static volatile String deviceName = "";
    static volatile String protocol = "";
    static int coolant = Integer.MIN_VALUE, fuelPct = -1;
    /** What to read: everything in turn, a recorded run (rpm, boost, air every cycle) or the stopwatch (speed alone). */
    static final int NORMAL = 0, RECORD = 1, SPRINT = 2;
    static volatile int focus = NORMAL;
    static float volts = -1;
    static long lastObd;
    static volatile String lastRaw = "";

    private static Thread thread;
    private static volatile boolean running;
    private static BluetoothSocket socket;
    /** Bytes from the dongle, filled by a blocking reader thread (available() is unreliable on some stacks). */
    private static final StringBuffer rx = new StringBuffer();
    private static volatile boolean rxAlive;
    static volatile String initLog = "";

    private static void startReader(final InputStream in) {
        rx.setLength(0);
        rxAlive = true;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                byte[] b = new byte[256];
                try {
                    int n;
                    while ((n = in.read(b)) > 0) {
                        synchronized (rx) { rx.append(new String(b, 0, n, "US-ASCII")); rx.notifyAll(); }
                    }
                } catch (Exception ignored) {}
                rxAlive = false;
                synchronized (rx) { rx.notifyAll(); }
            }
        }, "noir-obd-rx");
        t.setDaemon(true);
        t.start();
    }
    private static final Handler ui = new Handler(Looper.getMainLooper());

    static synchronized void start(final String preferredAddr, final Sink sink) {
        if (running) return;
        running = true;
        thread = new Thread(new Runnable() {
            @Override public void run() { loop(preferredAddr, sink); }
        }, "noir-obd");
        thread.start();
    }

    static android.content.SharedPreferences prefs;
    private static volatile boolean knownFailed;
    private static volatile boolean kicked;

    /** Retry now instead of waiting for the back-off (panel opened, ignition on). */
    static void kick() {
        if (!running || "connecté".equals(status)) return;
        kicked = true;
        Thread t = thread;
        if (t != null && !status.startsWith("connexion") && !status.startsWith("initialisation")
                && !status.startsWith("recherche") && !status.startsWith("réveil")) t.interrupt();
    }

    static synchronized void stop() {
        running = false;
        closeSocket();
        if (thread != null) thread.interrupt();
        status = "arrêté";
    }

    private static void closeSocket() {
        try { if (socket != null) socket.close(); } catch (Exception ignored) {}
        socket = null;
    }

    private static BluetoothDevice findDevice(BluetoothAdapter a, String preferred) {
        try {
            for (BluetoothDevice d : a.getBondedDevices()) {
                if (preferred != null && preferred.equalsIgnoreCase(d.getAddress())) return d;
            }
            for (BluetoothDevice d : a.getBondedDevices()) {
                String n = d.getName();
                if (n != null && n.matches(NAMES)) return d;
            }
        } catch (SecurityException e) {
            status = "permission Bluetooth manquante";
        }
        return null;
    }

    private static void loop(String preferred, Sink sink) {
        long backoff = 5000;
        while (running) {
            try {
                BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
                if (a == null || !a.isEnabled()) { status = "Bluetooth du poste éteint"; sleep(10000); continue; }
                BluetoothDevice d = findDevice(a, preferred);
                if (d == null) {
                    if (!status.startsWith("permission")) status = "aucun boîtier OBD appairé (nom contenant OBD / ELM / V-LINK…)";
                    sleep(15000);
                    continue;
                }
                deviceName = d.getName() + " " + d.getAddress();
                status = "connexion à " + d.getName() + "…";
                try { a.cancelDiscovery(); } catch (Exception ignored) {}
                socket = connect(d);
                InputStream in = socket.getInputStream();
                OutputStream out = socket.getOutputStream();
                startReader(in);
                status = "initialisation";
                sleep(500);
                StringBuilder il = new StringBuilder();
                il.append(cmd(in, out, "ATZ", 4000)).append(" | ");
                sleep(800);
                // reuse the protocol found last time (K-line auto search alone takes ~15 s)
                String known = prefs != null ? prefs.getString("obdProto", "") : "";
                boolean useKnown = !known.isEmpty() && !knownFailed;
                for (String c0 : new String[] { "ATE0", "ATL0", "ATS0", "ATH0", useKnown ? "ATSP" + known : "ATSP0" })
                    il.append(c0).append("=").append(cmd(in, out, c0, 2000)).append(" | ");
                il.append("ATE0=").append(cmd(in, out, "ATE0", 2000));   // again: the first one is often eaten by the reset
                initLog = il.toString();
                status = useKnown ? "réveil du calculateur" : "recherche du protocole (jusqu'à 20 s)";
                String r = cmd(in, out, "0100", useKnown ? 9000 : 20000);
                if (!r.contains("4100") && useKnown) knownFailed = true;   // next try: full search
                if (!r.contains("4100")) {
                    status = "le calculateur ne répond pas (contact mis ?) : " + r;
                    closeSocket();
                    sleep(kicked ? 1000 : backoff);
                    backoff = kicked ? 5000 : Math.min(60000, backoff * 2);
                    kicked = false;
                    continue;
                }
                protocol = cmd(in, out, "ATDPN", 1500);
                knownFailed = false;
                String pn = protocol.replace("A", "").trim();
                if (prefs != null && pn.matches("[1-9A-C]")) prefs.edit().putString("obdProto", pn).apply();
                status = "lecture des capacités du calculateur";
                scanSupported(in, out, r);
                status = "connecté";
                backoff = 5000;
                int n = 0, extra = 0;
                long since = System.currentTimeMillis();
                while (running) {
                    if (dtcJob != 0) runDtcJob(in, out);
                    if (voltsUntil > System.currentTimeMillis()) { runVolts(in, out); n = 0; }      // n: read the voltage again at once
                    look(in, out, since);
                    int how = focus;
                    // the CAN gives speed, engine speed and water: the slow K-line is kept for what only the OBD has
                    boolean can = Car.canFresh();
                    int speed = can ? -1 : pid(in, out, "010D", 1);
                    int rpmRaw = can ? n % 10 != 0 ? -1 : pid(in, out, "010C", 2) : how == SPRINT && n % 10 != 0 ? -1 : pid(in, out, "010C", 2);
                    boolean extraOk = false;
                    long now = System.currentTimeMillis();
                    if (how == RECORD) {
                        if (supported("010B")) readExtra(in, out, "010B");
                        if (supported("0110")) readExtra(in, out, "0110");
                    }
                    // one extra PID per cycle, in rotation, so speed/RPM stay fast on the slow K-line
                    String[] rot = EXTRA;
                    for (int tries = 0; how != SPRINT && tries < rot.length; tries++) {
                        String px = rot[extra++ % rot.length];
                        if (!supported(px) || can && px.equals("0105")) continue;
                        extraOk = readExtra(in, out, px);
                        break;
                    }
                    if (can && rpmRaw < 0 && !extraOk) rpmRaw = pid(in, out, "010C", 2);      // always one question per turn
                    if (speed >= 0 || rpmRaw >= 0 || extraOk) {
                        lastObd = now;
                        final int sp = speed, rpm = rpmRaw >= 0 ? rpmRaw / 4 : -1;
                        ui.post(new Runnable() { @Override public void run() { Car.obd(sp, rpm); if (sink != null) sink.onObd(); } });
                    }
                    if (n % 15 == 0) {
                        String v = cmd(in, out, "ATRV", 1500).replace("V", "").trim();
                        try { volts = Float.parseFloat(v); } catch (Exception ignored) {}
                    }
                    n++;
                    if (speed < 0 && rpmRaw < 0 && !extraOk && n > 3 && System.currentTimeMillis() - lastObd > 15000) {
                        throw new Exception("plus de réponse");
                    }
                }
            } catch (Exception e) {
                if (!running) break;
                status = "déconnecté (" + e.getMessage() + "), nouvel essai dans " + (backoff / 1000) + " s";
                closeSocket();
                sleep(kicked ? 1000 : backoff);
                backoff = kicked ? 5000 : Math.min(60000, backoff * 2);
                kicked = false;
            }
        }
        closeSocket();
    }

    // ---- extra live data (mode 01)
    static final String[] EXTRA = { "0105", "0104", "010B", "0110", "010F", "0149", "0111", "0133", "012F", "011F", "0123" };
    static int load = -1, mapKpa = -1, baroKpa = -1, intake = Integer.MIN_VALUE, pedal = -1, throttle = -1, runtime = -1, railBar = -1;
    static float maf = -1;
    static long lastMaf;
    /** PIDs the ECU says it supports (bitmaps from 0100 / 0120 / 0140). */
    static final boolean[] sup = new boolean[0x61];
    static volatile String supportedList = "";

    static boolean supported(String p) {
        int n = Integer.parseInt(p.substring(2), 16);
        return n < sup.length && sup[n];
    }

    private static void scanSupported(InputStream in, OutputStream out, String first) throws Exception {
        java.util.Arrays.fill(sup, false);
        String r = first.replace(" ", "");
        for (int base = 0; base <= 0x40; base += 0x20) {
            if (base > 0) {
                if (!sup[base]) break;
                r = cmd(in, out, String.format("01%02X", base), 3000).replace(" ", "");
            }
            String key = String.format("41%02X", base);
            int i = r.indexOf(key);
            if (i < 0 || r.length() < i + 12) break;
            long bits = Long.parseLong(r.substring(i + 4, i + 12), 16);
            for (int k = 0; k < 32; k++) if (((bits >> (31 - k)) & 1) == 1 && base + k + 1 < sup.length) sup[base + k + 1] = true;
        }
        StringBuilder sb = new StringBuilder();
        for (int k = 1; k < sup.length; k++) if (sup[k]) sb.append(String.format("%02X ", k));
        supportedList = sb.toString().trim();
    }

    private static boolean readExtra(InputStream in, OutputStream out, String p) throws Exception {
        int bytes = p.equals("0110") || p.equals("011F") || p.equals("0123") ? 2 : 1;
        int v = pid(in, out, p, bytes);
        if (v < 0) return false;
        switch (p) {
            case "0105": coolant = v - 40; break;
            case "0104": load = Math.round(v * 100f / 255f); break;
            case "010B": mapKpa = v; break;
            case "0133": baroKpa = v; break;
            case "010F": intake = v - 40; break;
            case "0110": maf = v / 100f; lastMaf = System.currentTimeMillis(); break;
            case "0149": pedal = Math.round(v * 100f / 255f); break;
            case "0111": throttle = Math.round(v * 100f / 255f); break;
            case "012F": fuelPct = Math.round(v * 100f / 255f); break;
            case "011F": runtime = v; break;
            case "0123": railBar = v / 10; break;   // x10 kPa -> bar
        }
        return true;
    }

    /** Boost above atmospheric in bar, or NaN when unknown. */
    static float boostBar() {
        if (mapKpa < 0) return Float.NaN;
        int baro = baroKpa > 0 ? baroKpa : 100;
        return (mapKpa - baro) / 100f;
    }

    // ---- fault codes (mode 03 stored, 07 pending, 04 clear), run by the OBD thread
    /** what one reading of the engine computer gives */
    static final class Faults {
        java.util.List<String> stored = new java.util.ArrayList<>(), pending = new java.util.ArrayList<>();
        String error;
        /** the answers were understood: an empty list then really means no fault */
        boolean heard;
        /** engine lamp; -1 not told */
        int lamp = -1;
        /** self tests: name, then "1" when finished */
        final java.util.List<String[]> tests = new java.util.ArrayList<>();
        int kmLamp = -1, kmClear = -1, starts = -1;
        float volts = -1;
        /** the moment the fault was stored: its code, then name and value */
        String frozen;
        final java.util.List<String[]> frame = new java.util.ArrayList<>();
        final long at = System.currentTimeMillis();
    }
    interface DtcSink { void onDtc(Faults f); }
    private static volatile int dtcJob;   // 1 read, 2 clear then read
    /** a quiet look at the codes: 0 never, 1 once after the start, 2 also every ten minutes */
    static volatile int watch = 1;
    static DtcSink watcher;
    private static long watchAt;
    private static DtcSink dtcSink;

    interface VoltSink { void volts(float v); }
    private static volatile VoltSink voltSink;
    private static volatile long voltsUntil;
    /** the voltage alone, as fast as the adapter gives it: it asks the adapter, not the car, so it goes on while cranking */
    static void onlyVolts(VoltSink s, int ms) { voltSink = s; voltsUntil = s == null ? 0 : System.currentTimeMillis() + ms; }

    private static void runVolts(InputStream in, OutputStream out) throws Exception {
        while (running && System.currentTimeMillis() < voltsUntil) {
            final float v;
            try { v = Float.parseFloat(cmd(in, out, "ATRV", 800).replace("V", "").trim()); } catch (NumberFormatException e) { continue; }
            volts = v;
            final VoltSink s = voltSink;
            if (s != null) ui.post(new Runnable() { @Override public void run() { s.volts(v); } });
        }
        lastObd = System.currentTimeMillis();      // the silence was ours
    }

    static void readDtc(DtcSink s) { dtcSink = s; dtcJob = 1; }
    static void clearDtc(DtcSink s) { dtcSink = s; dtcJob = 2; }

    // ---- full scan for the debug page: every supported mode 01 PID, mode 09 info, and a
    // read-only probe of KWP local identifiers (service 21) that Mercedes ECUs often answer.
    static final String[] PID_NAMES = new String[0x61];
    static {
        String[][] n = {
            { "01", "état MIL / nb de codes" }, { "03", "état boucle carburant" }, { "04", "charge calculée (%)" },
            { "05", "temp. eau (°C)" }, { "06", "correction carb. court terme B1" }, { "07", "correction carb. long terme B1" },
            { "0A", "pression carburant" }, { "0B", "pression admission (kPa)" }, { "0C", "régime (/4)" }, { "0D", "vitesse (km/h)" },
            { "0E", "avance" }, { "0F", "temp. admission (°C)" }, { "10", "débit d'air (/100 g/s)" }, { "11", "papillon (%)" },
            { "13", "sondes O2 présentes" }, { "1C", "norme OBD" }, { "1F", "temps depuis démarrage (s)" },
            { "21", "km avec voyant allumé" }, { "22", "pression rampe relative" }, { "23", "pression rampe (x10 kPa)" },
            { "2C", "EGR commandée (%)" }, { "2D", "erreur EGR (%)" }, { "2F", "niveau carburant (%)" },
            { "30", "démarrages depuis effacement" }, { "31", "km depuis effacement" }, { "33", "pression atmo (kPa)" },
            { "42", "tension calculateur (mV)" }, { "43", "charge absolue" }, { "45", "papillon relatif" }, { "46", "temp. ambiante (°C)" },
            { "49", "pédale D (%)" }, { "4A", "pédale E (%)" }, { "4C", "papillon commandé" }, { "4D", "minutes avec voyant" },
            { "4E", "minutes depuis effacement" }, { "51", "type de carburant" }, { "5C", "temp. huile (°C)" }, { "5E", "débit carburant (L/h)" },
        };
        for (String[] e : n) PID_NAMES[Integer.parseInt(e[0], 16)] = e[1];
    }
    static volatile String scanReport = "";
    static volatile boolean scanning;
    private static Runnable scanDone;

    static void fullScan(Runnable done) { scanDone = done; scanning = true; dtcJob = 3; }

    private static void runScan(InputStream in, OutputStream out) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("Protocole : ").append(cmd(in, out, "ATDP", 2000)).append(" (").append(protocol).append(")\n");
        sb.append("Tension prise OBD : ").append(cmd(in, out, "ATRV", 1500)).append('\n');
        sb.append("\nMODE 01 (données en direct) — PID acceptés : ").append(supportedList).append('\n');
        for (int k = 1; k < sup.length; k++) {
            if (!sup[k] || k % 0x20 == 0) continue;
            String c = String.format("01%02X", k);
            String r = cmd(in, out, c, 2500);
            sb.append("  ").append(c).append("  ").append(PID_NAMES[k] == null ? "?" : PID_NAMES[k]).append("  →  ").append(r).append('\n');
        }
        sb.append("\nMODE 09 (identification)\n");
        for (String c : new String[] { "0900", "0902", "0904", "0906", "090A" }) sb.append("  ").append(c).append("  →  ").append(cmd(in, out, c, 4000)).append('\n');
        sb.append("\nCODES : stockés ").append(parseDtc(cmd(in, out, "03", 5000), "43"))
                .append("   en attente ").append(parseDtc(cmd(in, out, "07", 5000), "47")).append('\n');
        sb.append("\nKWP 21xx (identifiants locaux Mercedes, lecture seule)\n");
        int answered = 0;
        for (int k = 1; k <= 0x3F && running; k++) {
            String c = String.format("21%02X", k);
            String r = cmd(in, out, c, 1500);
            String rr = r.replace(" ", "");
            if (rr.startsWith("61") || rr.contains(String.format("61%02X", k))) {
                sb.append("  ").append(c).append("  →  ").append(r).append('\n');
                answered++;
            }
        }
        if (answered == 0) sb.append("  aucune réponse positive (le calculateur demande peut-être une session de diagnostic)\n");
        sb.append("\nScan terminé à ").append(android.text.format.DateFormat.format("HH:mm:ss", System.currentTimeMillis())).append('\n');
        scanReport = sb.toString();
        scanning = false;
        final Runnable d = scanDone;
        if (d != null) ui.post(d);
    }

    private static void runDtcJob(InputStream in, OutputStream out) throws Exception {
        int job = dtcJob;
        dtcJob = 0;
        if (job == 3) { scanReport = "Scan en cours…"; runScan(in, out); return; }
        final Faults f = new Faults();
        if (job == 2) {
            String r = cmd(in, out, "04", 5000).replace(" ", "");
            if (!r.contains("44")) f.error = "effacement refusé par le calculateur (" + r + ")";
        }
        readCodes(in, out, f);
        readState(in, out, f);
        if (!f.stored.isEmpty()) readFrame(in, out, f);
        final DtcSink sink = dtcSink;
        if (sink != null) ui.post(new Runnable() { @Override public void run() { sink.onDtc(f); } });
    }

    private static void readCodes(InputStream in, OutputStream out, Faults f) throws Exception {
        String a = cmd(in, out, "03", 5000), b = cmd(in, out, "07", 5000);
        f.stored = parseDtc(a, "43");
        f.pending = parseDtc(b, "47");
        f.pending.removeAll(f.stored);
        f.heard = heard(a, "43");
    }

    /** a list of codes, or "NO DATA": how many cars say that there is none */
    static boolean heard(String r, String head) {
        if (r.contains("NO DATA") || r.contains("NODATA")) return true;
        for (String t : r.split("\\s+")) if (t.startsWith(head) && t.matches("[0-9A-F]+")) return true;
        return false;
    }

    private static void readState(InputStream in, OutputStream out, Faults f) throws Exception {
        String r = cmd(in, out, "0101", 3000).replace(" ", "");
        int i = r.indexOf("4101");
        if (i >= 0 && r.length() >= i + 12) try {
            tests(f, Integer.parseInt(r.substring(i + 4, i + 6), 16), Integer.parseInt(r.substring(i + 6, i + 8), 16),
                    Integer.parseInt(r.substring(i + 8, i + 10), 16), Integer.parseInt(r.substring(i + 10, i + 12), 16));
        } catch (NumberFormatException ignored) {}
        if (supported("0121")) f.kmLamp = pid(in, out, "0121", 2);
        if (supported("0131")) f.kmClear = pid(in, out, "0131", 2);
        if (supported("0130")) f.starts = pid(in, out, "0130", 1);
        f.volts = volts;
    }

    private static final String[] ALWAYS = { "Ratés de combustion", "Alimentation en carburant", "Composants" };
    private static final String[] PETROL = { "Catalyseur", "Catalyseur chauffé", "Vapeurs d'essence", "Air secondaire", "Climatisation",
            "Sondes à oxygène", "Chauffage des sondes", "Recirculation (EGR)" };
    private static final String[] DIESEL = { "Catalyseur", "Oxydes d'azote", null, "Pression du turbo", null, "Sonde d'échappement",
            "Filtre à particules", "Recirculation (EGR)" };

    /** the four bytes of PID 01 (SAE J1979): lamp, then for every self test "has it" and "not finished yet" */
    static void tests(Faults f, int a, int b, int c, int d) {
        f.lamp = a >> 7;
        for (int k = 0; k < 3; k++) if ((b >> k & 1) == 1) f.tests.add(new String[] { ALWAYS[k], (b >> k + 4 & 1) == 0 ? "1" : "" });
        String[] names = (b & 8) != 0 ? DIESEL : PETROL;
        for (int k = 0; k < 8; k++) if ((c >> k & 1) == 1 && names[k] != null) f.tests.add(new String[] { names[k], (d >> k & 1) == 0 ? "1" : "" });
    }

    private static final String[][] FRAME = { { "0C", "Régime" }, { "0D", "Vitesse" }, { "04", "Charge" }, { "05", "Eau" },
            { "0F", "Admission" }, { "0B", "Pression d'admission" }, { "23", "Rampe" } };

    /** mode 02: what the engine was doing when the first fault was stored. Many computers don't keep it. */
    private static void readFrame(InputStream in, OutputStream out, Faults f) throws Exception {
        String c = frame(cmd(in, out, "020200", 3000), "02", 2);
        if (c == null || c.equals("0000")) return;
        java.util.List<String> code = parseDtc("43" + c, "43");
        if (code.isEmpty()) return;
        f.frozen = code.get(0);
        for (String[] p : FRAME) {
            if (!supported("01" + p[0])) continue;
            String v = frame(cmd(in, out, "02" + p[0] + "00", 3000), p[0], p[0].equals("0C") || p[0].equals("23") ? 2 : 1);
            if (v != null) f.frame.add(new String[] { p[1], frameValue(p[0], Integer.parseInt(v, 16)) });
        }
    }

    /** the data bytes of a mode 02 answer, null without a proper one */
    static String frame(String r, String p, int bytes) {
        r = r.replace(" ", "");
        int i = r.indexOf("42" + p + "00");
        if (i < 0 || r.length() < i + 6 + bytes * 2) return null;
        String v = r.substring(i + 6, i + 6 + bytes * 2);
        return v.matches("[0-9A-F]+") ? v : null;
    }

    static String frameValue(String p, int v) {
        switch (p) {
            case "0C": return v / 4 + " tr/min";
            case "0D": return v + " km/h";
            case "04": return Math.round(v * 100f / 255f) + " %";
            case "05": case "0F": return v - 40 + " °C";
            case "0B": return v * 10 + " mbar";
            default: return v / 10 + " bar";
        }
    }

    /** From the reading loop. The first look waits a minute: right after the start the bus is busy enough. */
    private static void look(InputStream in, OutputStream out, long since) throws Exception {
        long now = System.currentTimeMillis();
        if (watch == 0 || watcher == null || dtcJob != 0 || focus != 0 || now - since < 60_000) return;
        if (watchAt >= since && (watch == 1 || now - watchAt < 600_000)) return;
        watchAt = now;
        final Faults f = new Faults();
        readCodes(in, out, f);
        if (f.heard) ui.post(new Runnable() { @Override public void run() { if (watcher != null) watcher.onDtc(f); } });
    }

    static java.util.List<String> parseDtc(String r, String head) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String tok : r.split("\\s+")) {
            String t = tok.trim();
            if (!t.startsWith(head)) continue;
            t = t.substring(2);
            // CAN-style answers carry a count byte first; K-line ones are 3 codes per line
            if (t.length() % 4 == 2) t = t.substring(2);
            for (int i = 0; i + 4 <= t.length(); i += 4) {
                String c = t.substring(i, i + 4);
                if (c.equals("0000")) continue;
                int first = Integer.parseInt(c.substring(0, 1), 16);
                String code = "PCBU".charAt(first >> 2) + "" + (first & 3) + c.substring(1);
                if (!out.contains(code)) out.add(code);
            }
        }
        return out;
    }

    private static BluetoothSocket connect(BluetoothDevice d) throws Exception {
        Exception last = null;
        try {
            BluetoothSocket s = d.createRfcommSocketToServiceRecord(SPP);
            s.connect();
            return s;
        } catch (Exception e) { last = e; }
        try {
            BluetoothSocket s = d.createInsecureRfcommSocketToServiceRecord(SPP);
            s.connect();
            return s;
        } catch (Exception e) { last = e; }
        try {   // some cheap clones only answer on channel 1
            BluetoothSocket s = (BluetoothSocket) d.getClass().getMethod("createRfcommSocket", int.class).invoke(d, 1);
            s.connect();
            return s;
        } catch (Exception e) { last = e; }
        throw last;
    }

    /** Sends a command and reads up to the ELM's '>' prompt. */
    private static String cmd(InputStream in, OutputStream out, String c, long timeout) throws Exception {
        synchronized (rx) { rx.setLength(0); }
        out.write((c + "\r").getBytes("US-ASCII"));
        out.flush();
        String got = "";
        long end = System.currentTimeMillis() + timeout;
        synchronized (rx) {
            while (System.currentTimeMillis() < end) {
                int k = rx.indexOf(">");
                if (k >= 0) { got = rx.substring(0, k); rx.delete(0, k + 1); break; }
                if (!rxAlive) throw new Exception("flux fermé");
                rx.wait(Math.max(1, end - System.currentTimeMillis()));
            }
            if (got.isEmpty() && rx.length() > 0) got = rx.toString();   // no prompt: show what came
        }
        String r = got.replace("\r", " ").replace("\n", " ").replace("SEARCHING...", "").trim();
        lastRaw = c + " → " + r;
        if (r.startsWith(c)) r = r.substring(c.length()).trim();   // echo still on (cheap clones miss ATE0 after ATZ)
        return r;
    }

    /** Mode 01 PID: returns A (bytes=1) or A*256+B (bytes=2), or -1. */
    private static int pid(InputStream in, OutputStream out, String p, int bytes) throws Exception {
        String r = cmd(in, out, p, 2000).replace(" ", "");
        String key = "41" + p.substring(2);
        int i = r.indexOf(key);
        if (i < 0 || r.length() < i + 4 + bytes * 2) return -1;
        try {
            int a = Integer.parseInt(r.substring(i + 4, i + 6), 16);
            if (bytes == 1) return a;
            int b = Integer.parseInt(r.substring(i + 6, i + 8), 16);
            return a * 256 + b;
        } catch (Exception e) { return -1; }
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }
}
