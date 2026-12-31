package dev.noir.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.SurfaceTexture;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The dashcam: joins its Wi-Fi, shows its live picture, watches the road in front, shows the rear when reversing.
 * One per process, alive behind the other apps through DashService.
 */
final class Dash {
    static final int OFF = 0, WIFI = 1, SEARCH = 2, LIVE = 3, NO_STREAM = 4;
    /** pictures older than this are not "live": says so rather than showing a frozen road */
    static final long STALE = 1200;

    static Context app;
    static SharedPreferences prefs;
    static final Handler ui = new Handler(Looper.getMainLooper());
    static volatile int state = OFF;
    static volatile DashCam cam;
    static volatile boolean rear, reversing, lensFailed;
    /** 1 recording, 0 stopped, -1 unknown */
    static volatile int recording = -1;
    static volatile long pictureAt;
    static volatile int fps, lookMs;
    static volatile float aspect = 9 / 16f;
    /** what the last look found, and the alert on show */
    static volatile DashAdas seen;
    static volatile int alert;
    static volatile long alertAt;
    /** the reversing lines are being placed: stay on the rear */
    static volatile boolean placing;
    static MainActivity screen;
    static boolean nyxVisible;

    private static DashWifi wifi;
    private static DashGl gl;
    private static Thread work, look, side;
    private static volatile boolean on;
    private static volatile DashRtsp rtsp;
    private static volatile DashMjpeg mjpeg;
    private static volatile String good;
    private static final Map<Object, SurfaceTexture> panes = new HashMap<Object, SurfaceTexture>();
    private static final Map<Object, Boolean> covers = new HashMap<Object, Boolean>();

    private Dash() { }

    static void init(MainActivity m) {
        app = m.getApplicationContext();
        prefs = m.prefs;
        screen = m;
        DashClip.recover();
        if (prefs.getBoolean("dashOn", false)) start();
    }

    static boolean running() { return on; }

    static boolean flag(String key, boolean def) { return prefs.getBoolean(key, def); }

    // ---------------------------------------------------------------- on and off

    static void start() {
        if (on) return;
        // three starts that did not last a minute: something kills Nyx, and the home screen matters more
        int tries = prefs.getInt("dashTries", 0);
        if (tries >= 3) {
            prefs.edit().putInt("dashTries", 0).putBoolean("dashOn", false).commit();
            DashLog.d("Arrêtée après trois démarrages ratés");
            return;
        }
        prefs.edit().putInt("dashTries", tries + 1).commit();
        ui.postDelayed(settled, 60_000);
        on = true;
        state = WIFI;
        wifi = new DashWifi(app);
        cuts = lost = 0;
        gap = 0;
        lensSays = "";
        hold = again = anew = false;
        gl = new DashGl(grab);
        for (Object k : panes.keySet()) gl.open(k, panes.get(k), covers.get(k));
        try { app.startService(new Intent(app, DashService.class)); } catch (RuntimeException e) { DashLog.d("Service " + e); }
        DashLog.d("Wi-Fi du poste : " + wifi.abilities());
        rear = reversing;
        work = new Thread("dash") { @Override public void run() { connect(); } };
        look = new Thread("dash-look") { @Override public void run() { // gives way to what is drawn; its helpers take the same rank from it
                android.os.Process.setThreadPriority(LOOK_RANK); watch(); } };
        side = new Thread("dash-side") { @Override public void run() {
            while (mine(this)) try { lenses(); } catch (RuntimeException e) { DashLog.d("Optique " + e); nap(500); }
        } };
        work.start();
        look.start();
        side.start();
        if (Car.camera) reverse(true);
    }

    private static final Runnable settled = new Runnable() { @Override public void run() { prefs.edit().putInt("dashTries", 0).apply(); } };

    static void stop() {
        if (!on) return;
        on = false;
        ui.removeCallbacks(settled);
        prefs.edit().putInt("dashTries", 0).apply();
        cut();
        Thread[] all = {work, look, side};
        for (Thread t : all) t.interrupt();
        for (Thread t : all) try { t.join(400); } catch (InterruptedException ignored) { }
        here = false;
        wifi.awake(false);
        wifi.drop();
        gl.release();
        gl = null;
        cam = null;
        seen = null;
        state = OFF;
        recording = -1;
        reversing = rear = false;
        DashFloat.update();
        app.stopService(new Intent(app, DashService.class));
    }

    private static void cut() {
        DashRtsp r = rtsp;
        DashMjpeg j = mjpeg;
        if (r != null) r.close();
        if (j != null) j.close();
    }

    /** after a change of Wi-Fi name, password or address */
    static void restart() {
        if (!on) return;
        good = null;
        stop();
        start();
    }

    // ---------------------------------------------------------------- views

    static void open(Object key, SurfaceTexture st, boolean cover) {
        panes.put(key, st);
        covers.put(key, cover);
        if (gl != null) gl.open(key, st, cover);
    }

    /** a view that nobody saw is seen again */
    static void again() { DashGl g = gl; if (g != null) g.redraw(); }

    static void close(Object key) {
        panes.remove(key);
        covers.remove(key);
        if (gl != null) gl.close(key);
    }

    /** a picture that stopped this long ago is still shown, veiled, on the front view */
    static boolean frozen() { return state == LIVE && !rear && !blanked() && SystemClock.elapsedRealtime() - pictureAt < 5000; }

    static boolean blanked() { DashGl g = gl; return g != null && g.blank; }

    static boolean live() { return state == LIVE && SystemClock.elapsedRealtime() - pictureAt < STALE; }

    static String status() {
        switch (state) {
            case OFF: return "Dashcam désactivée";
            case WIFI:
                if (prefs.getString("dashSsid", "").isEmpty()) return "Choisir le Wi-Fi de la dashcam";
                DashWifi w = wifi;
                return w != null && w.joining() ? "Connexion à la dashcam…" : w != null && w.seeking() ? "Recherche de la dashcam…" : "Dashcam absente";
            case SEARCH: return "Recherche de l'image…";
            case NO_STREAM: return "Pas d'image, voir le diagnostic";
        }
        String s = lensSays;
        if (!s.isEmpty()) return s;
        if (rear && lensFailed) return "Caméra arrière indisponible";
        if (blanked()) return "";
        return SystemClock.elapsedRealtime() - pictureAt < STALE ? "" : "Image interrompue";
    }

    // ---------------------------------------------------------------- the stream

    /** false for a thread of an earlier start still finishing */
    private static final int LOOK_RANK = 5;
    /** how many looks at the road were finished */
    static volatile int looks;

    /** Time left between two looks. On the road they follow one another; stopped, and above all while a finger turns the 3D car, there is no need. */
    static long rest(float kmh, long sinceTurned) {
        boolean turned = sinceTurned < 700;
        // no speed, no alert: the lines only show
        return kmh >= 5 ? 0 : kmh >= 0 ? turned ? 500 : 250 : turned ? 400 : 100;
    }

    private static boolean mine(Thread t) { return on && Thread.currentThread() == t; }

    private static void nap(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) { } }

    private static void connect() {
        while (mine(work)) {
            try {
                state = WIFI;
                String fixed = prefs.getString("dashHost", "");
                if (!joined()) { nap(wifi.joining() || wifi.seeking() ? 1000 : 3000); continue; }
                state = SEARCH;
                List<String> hosts = new ArrayList<String>();
                if (!fixed.isEmpty()) hosts.add(fixed);
                hosts.addAll(wifi.gateways());
                DashCam c = DashCam.find(wifi, hosts);
                if (c == null) { nap(2000); continue; }
                cam = c;
                lensAsk = -1;
                swapUrl = null;
                List<String> urls = new ArrayList<String>(c.urls);
                String mine = prefs.getString("dashUrl", "");
                if (!mine.isEmpty()) { mine = "rtsp://" + c.host + "/" + mine; urls.remove(mine); urls.add(0, mine); }
                else if (good != null && urls.remove(good)) urls.add(0, good);
                boolean shown = false;
                for (String u : urls) {
                    if (!mine(work)) return;
                    if (!stay(u)) continue;
                    good = anew ? null : u;
                    anew = false;
                    shown = true;
                    break;
                }
                if (on && !shown) { state = NO_STREAM; nap(8000); }
            } catch (RuntimeException e) {
                DashLog.d("Erreur " + e);
                nap(2000);
            }
        }
    }

    /** the dashcam's network is joined; without it nothing of the dashcam comes up by itself */
    static volatile boolean here;

    private static boolean joined() {
        boolean yes = wifi.ready(prefs.getString("dashSsid", ""), prefs.getString("dashPass", "12345678"), prefs.getInt("dashJoin", DashWifi.AUTO));
        if (!mine(work)) return false;
        if (yes != here) {
            here = yes;
            wifi.awake(yes);
            ui.post(new Runnable() { @Override public void run() {
                DashFloat.update();
                if (here && reversing && !DashFloat.allowed() && nyxVisible && screen != null) screen.dashScreen.show();
            } });
        }
        return yes;
    }

    /** the user wants the dashcam now */
    static void seek() {
        DashWifi w = wifi;
        if (!on || here || w == null) return;
        w.seek();
        Thread t = work;
        if (t != null) t.interrupt();
    }

    /** Plays one address and opens it again at once after a cut, without looking for the camera anew. False when it never gave a picture. */
    private static boolean stay(String u) {
        boolean ever = false;
        int misses = 0;
        playing = u;
        while (mine(work)) {
            while (hold && mine(work)) nap(20);
            again = false;
            String swap = swapUrl;
            pictures = 0;
            serial++;
            long t = SystemClock.elapsedRealtime();
            String why = "fini";
            try { play(swap != null ? swap : u); } catch (Exception e) { why = String.valueOf(e.getMessage()); }
            boolean some = pictures > 0;
            ever |= some;
            if (!mine(work) || anew) return ever;
            if (again) { nap(150); continue; }           // closed on purpose, for the other lens
            DashLog.d((some ? "Coupure après " + (SystemClock.elapsedRealtime() - t) / 1000 + " s : " : (swap != null ? swap : u) + " : ") + why);
            if (some) cuts++;
            if (swap != null && !some) { swapFailed = true; swapUrl = null; continue; }
            // the camera may have gone back to the front: not a picture on show before that is settled
            if (rear) { gl.blank = true; lensAsk = -1; }
            misses = some ? 0 : misses + 1;
            if (!ever || misses >= 3 || !joined()) break;
            nap(some ? 100 : 700);
        }
        return ever;
    }

    /** pictures of the stream now open, how many times one was opened, cuts since the start, packets lost before this stream */
    private static volatile int pictures, serial, cuts, lost;
    private static volatile long gap;
    /** closed on purpose, to open again at once on the other lens; hold = not before the command has gone out */
    private static volatile boolean again, hold, swapFailed, anew;
    /** address of the rear when it has its own */
    private static volatile String swapUrl, playing;

    private static volatile String size = "?";

    /** the streams this camera has, "path  size kind"; asks the camera, so not on the main thread */
    static List<String> streams() {
        List<String> l = new ArrayList<String>();
        DashCam c = cam;
        if (c != null) for (String u : c.urls) {
            if (!u.startsWith("rtsp://" + c.host + "/")) continue;
            String d = DashRtsp.describe(wifi, u);
            DashLog.d(u + " : " + d);
            if (d != null) l.add(u.substring(8 + c.host.length()) + "   " + d);
        }
        return l;
    }

    /** opens the stream again with the settings as they are now */
    static void reopen() { if (on) { anew = true; cut(); } }

    private static void play(final String url) throws IOException {
        DashLog.d("Essai " + url);
        if (url.toLowerCase(java.util.Locale.ROOT).startsWith("http")) {
            DashMjpeg j = new DashMjpeg(wifi, url, new DashMjpeg.Sink() { @Override public void jpeg(byte[] d) { still(d); } });
            mjpeg = j;
            try { if (on) j.run(); } finally { mjpeg = null; }
            return;
        }
        final DashDecoder[] dec = new DashDecoder[1];
        final boolean[] hevc = new boolean[1];
        final byte[][] cfg = new byte[1][];
        final DashRtsp[] me = new DashRtsp[1];
        DashRtsp r = new DashRtsp(wifi, url, new DashRtsp.Sink() {
            @Override public void format(boolean h, byte[] c) { hevc[0] = h; cfg[0] = c; DashClip.stream(h, c); }
            @Override public void jpeg(byte[] d) { still(d); }
            @Override public void picture(byte[] d, boolean key, long pts) {
                try {
                    if (dec[0] == null) dec[0] = new DashDecoder(hevc[0], cfg[0], gl.input(), new DashDecoder.Size() {
                        @Override public void size(int w, int h) { aspect = h / (float) w; size = w + "x" + h; gl.size(w, h); } });
                    arrived(key);
                    DashClip.picture(d, key, pts);
                    if (dec[0].feed(d, key, pts)) return;
                } catch (Exception e) { DashLog.d("Décodeur " + e); }
                me[0].close();
            }
        });
        me[0] = r;
        r.transport = prefs.getInt("dashTransport", 0);
        r.goOn = flag("dashGoOn", true);
        rtsp = r;
        try { if (on) r.run(); }
        finally {
            rtsp = null;
            DashClip.end();
            lost += r.lost;
            gap = Math.max(gap, r.gap);
            if (dec[0] != null) { DashLog.d("Images " + pictures + ", paquets perdus " + r.lost + ", sautées " + dec[0].dropped); dec[0].close(); }
        }
    }

    private static void still(byte[] d) {
        Bitmap b = BitmapFactory.decodeByteArray(d, 0, d.length);
        if (b == null) return;
        arrived(true);
        aspect = b.getHeight() / (float) b.getWidth();
        gl.picture(b);
    }

    private static void arrived(boolean key) {
        if (pictures++ == 0) DashLog.d("Première image");
        state = LIVE;
        // after a change of lens the old camera's pictures stay hidden until a whole new one comes
        if (key && hidden > 0 && SystemClock.elapsedRealtime() > hidden + 150) { hidden = 0; gl.blank = false; }
    }

    // ---------------------------------------------------------------- front and rear

    private static final Object bell = new Object();
    /** the lens the camera was last set to, -1 unknown */
    private static volatile int lensAsk = -1;
    /** when the camera confirmed the change; 0 when nothing is hidden */
    private static volatile long hidden;

    static int index(boolean back) { return prefs.getInt(back ? "dashRear" : "dashFront", back ? 1 : 0); }

    /** The button: front or rear until pressed again (or until the time set in the settings). */
    static void show(boolean back) {
        DashCam c = cam;
        // not one picture of the old lens under the new name; lenses() shows it again
        if (back != rear && gl != null && c != null && c.ways().length > 0 && state == LIVE) gl.blank = true;
        rear = back;
        rearSince = SystemClock.elapsedRealtime();
        clearView();
        synchronized (bell) { bell.notifyAll(); }
    }

    private static long rearSince;

    private static volatile long failedAt;
    /** shown in place of the picture during the search or when there is no rear */
    static volatile String lensSays = "";
    /** the front as last seen, to recognise it */
    private static float[] lastFront;

    static String wayName() {
        DashCam c = cam;
        int w = prefs.getInt("dashRearWay", -1);
        return c == null || w < 0 || w >= c.ways().length ? "" : c.ways()[w].name;
    }

    /** looks for the rear again, from the front view */
    static void searchRear() { prefs.edit().putInt("dashRearWay", -1).apply(); lastFront = null; show(true); lensChanged(); }

    private static DashSwap swap(final DashCam c, final int want) {
        return new DashSwap(c.ways(), prefs.getInt("dashRearWay", -1)) {
            @Override float[] glance(int ms) { return gl.glance(ms); }
            @Override boolean send(DashCam.Way w, boolean back) { return c.send(w, back); }
            @Override boolean wanted() { return mine(side) && cam == c && index(rear) == want; }
            @Override void nap(int ms) { Dash.nap(ms); }
            @Override void trying(int i, int of) { lensSays = "Recherche de la caméra arrière " + i + "/" + of; }
            @Override void found(int w) { prefs.edit().putInt("dashRearWay", w).apply(); DashLog.d("Caméra arrière trouvée : " + ways[w].name); }
            @Override boolean reopen(DashCam.Way first, boolean back, DashCam.Way byUrl) {
                int was = serial;
                boolean ok = true;
                swapFailed = false;
                hold = true;
                swapUrl = byUrl == null ? null : c.address(byUrl, playing != null ? playing : c.urls.get(0));
                again = true;
                cut();
                if (first != null) { Dash.nap(500); ok = c.send(first, back); }
                hold = false;
                for (int i = 0; i < 60 && !swapFailed && mine(side) && cam == c; i++) {
                    if (serial > was && pictures > 0) { Dash.nap(200); return ok; }       // past what the old stream left in the pipe
                    Dash.nap(100);
                }
                return false;
            }
        };
    }

    /** the lens of a camera whose answers can't be trusted */
    private static void turn(DashCam c, int want) {
        long t = SystemClock.elapsedRealtime();
        boolean back = want == 1;
        if (!back && (lensAsk < 0 && c.shown() != 1 || prefs.getInt("dashRearWay", -1) < 0)) {
            if (c.shown() == 1) c.home();
            lensAsk = want; lensFailed = false; lensSays = ""; gl.blank = false; gl.redraw();
            return;
        }
        float[] before = lensAsk >= 0 ? gl.glance(400) : back ? lastFront : null;
        if (lensAsk == 0 && before != null) lastFront = before;
        gl.blank = true;
        gl.redraw();
        DashSwap s = swap(c, want);
        // the search compares with the front: be sure to start from it
        if (back && s.way < 0 && lensAsk != 0) { c.home(); s.reopen(null, false, null); }
        int r = s.go(back, before);
        hold = false;
        if (r == DashSwap.STOPPED) { lensSays = ""; lensAsk = back ? 1 : 0; return; }
        lensAsk = want;
        lensFailed = r != DashSwap.DONE;
        lensSays = r == DashSwap.DONE ? "" : r == DashSwap.MOVING ? "Caméra arrière : à chercher à l'arrêt" : r == DashSwap.DARK ? "Caméra arrière : à chercher de jour"
                : back ? "Caméra arrière indisponible" : "";
        failedAt = SystemClock.elapsedRealtime();
        if (lensFailed && s.way < 0) {                   // nothing worked: leave the camera as it was found
            swapUrl = null;
            c.home();
        }
        // a missing rear never shows the front in its place
        gl.blank = lensFailed && back;
        DashLog.d((back ? "Arrière" : "Avant") + (lensFailed ? " : échec en " : " en ") + (failedAt - t) + " ms");
        gl.redraw();
    }

    static void lensChanged() { lensAsk = -1; synchronized (bell) { bell.notifyAll(); } }

    private static void clearView() {
        alert = 0;
        seen = null;
        if (gl != null) { gl.mirror = rear && flag("dashMirror", true); gl.redraw(); }
    }

    private static boolean peek;
    /** The rear on demand, as in reverse, until asked again. @return false when the dashcam is off */
    static boolean peek() {
        if (prefs == null || !on) return false;
        ui.removeCallbacks(leave);
        if (reversing) { if (peek) { peek = false; leave.run(); } return true; }
        peek = reversing = true;
        show(true);
        DashFloat.update();
        if (here && !DashFloat.allowed() && nyxVisible && screen != null) screen.dashScreen.show();
        return true;
    }

    /** Reverse gear in or out (Backcar, on the main thread). */
    static void reverse(boolean in) {
        if (prefs == null || !on || !flag("dashReverse", true)) return;
        ui.removeCallbacks(leave);
        if (in) {
            peek = false;
            if (reversing) return;
            reversing = true;
            show(true);
            DashFloat.update();
            if (here && !DashFloat.allowed() && nyxVisible && screen != null) screen.dashScreen.show();
        } else if (reversing) ui.postDelayed(leave, prefs.getInt("dashHold", 3) * 1000L);
    }

    private static final Runnable leave = new Runnable() { @Override public void run() {
        if (!reversing) return;
        reversing = false;
        show(false);
        DashFloat.update();
        if (screen != null) screen.dashScreen.reverseDone();
    } };

    private static void lenses() {
        long recAt = 0;
        while (mine(side)) {
            synchronized (bell) {
                DashCam c = cam;
                if (c == null || lensAsk == index(rear)) try { bell.wait(1000); } catch (InterruptedException e) { continue; }
            }
            if (!mine(side)) return;
            int back = prefs.getInt("dashBack", 30);
            if (rear && !reversing && !placing && back > 0 && SystemClock.elapsedRealtime() - rearSince > back * 1000L) {
                if (lensSays.isEmpty() || lensFailed) { rear = false; clearView(); }
            }
            DashCam c = cam;
            if (c == null || state != LIVE) continue;
            int want = index(rear);
            if (!rear && lensFailed) lensSays = "";
            // the known command may work the next time
            if (rear && lensFailed && lensAsk == want && prefs.getInt("dashRearWay", -1) >= 0 && SystemClock.elapsedRealtime() - failedAt > 3000) lensAsk = -1;
            if (want == lensAsk && !lensFailed && c.ways().length > 0 && gl.blank) { gl.blank = false; gl.redraw(); }
            if (want != lensAsk && c.ways().length > 0) { turn(c, want); continue; }
            if (want != lensAsk) {
                // before the first change, cameras that can't tell are taken to show the front
                boolean first = lensAsk < 0 && !rear;
                if (!first) gl.blank = true;
                long t = SystemClock.elapsedRealtime();
                boolean ok = c.canSwitch() && c.lens(want);
                lensFailed = !ok;
                lensAsk = want;
                if (ok) {
                    DashLog.d("Optique " + want + " en " + (SystemClock.elapsedRealtime() - t) + " ms");
                    hidden = SystemClock.elapsedRealtime();
                    // no whole picture for long: better the picture as it is
                    for (int i = 0; i < 25 && hidden > 0 && on && index(rear) == want; i++) nap(100);
                    if (hidden > 0) { hidden = 0; gl.blank = false; }
                } else if (!rear) gl.blank = false;       // a missing rear never shows the front in its place
                gl.redraw();
                continue;
            }
            if (SystemClock.elapsedRealtime() - recAt > 10_000) { recAt = SystemClock.elapsedRealtime(); recording = c.recording(); }
        }
    }

    // ---------------------------------------------------------------- the road

    private static byte[] shot;
    private static int shotW, shotH;
    private static volatile boolean busy;
    private static long lookedAt, countAt;
    private static int count;

    private static final DashGl.Grab grab = new DashGl.Grab() {
        @Override public boolean wants() {
            return !busy && !rear && flag("dashAdas", true) && SystemClock.elapsedRealtime() - lookedAt >= 90;
        }
        @Override public void copy(byte[] d, int w, int h) {
            synchronized (grab) { shot = d; shotW = w; shotH = h; busy = true; lookedAt = SystemClock.elapsedRealtime(); grab.notifyAll(); }
        }
        @Override public void drawn() {
            long now = SystemClock.elapsedRealtime();
            pictureAt = now;
            count++;
            if (now - countAt >= 1000) { fps = Math.round(count * 1000f / (now - countAt)); count = 0; countAt = now; }
        }
    };

    static DashAdas.Setup setup() {
        DashAdas.Setup s = new DashAdas.Setup();
        s.horizon = prefs.getFloat("dashHorizon", .5f);
        s.vanish = prefs.getFloat("dashVanish", .5f);
        s.bonnet = prefs.getFloat("dashBonnet", .70f);
        s.height = prefs.getInt("dashHeight", 130) / 100f;
        s.angle = prefs.getInt("dashAngle", 110);
        s.width = prefs.getInt("dashWidth", 173) / 100f;
        s.offset = prefs.getInt("dashOffset", 0) / 100f;
        s.nose = prefs.getInt("dashNose", 180) / 100f;
        int crash = prefs.getInt("dashCrash", 2);
        s.crashOn = crash > 0;
        s.crash = crash == 1 ? 1.8f : crash == 3 ? 3f : 2.4f;
        s.personOn = flag("dashPerson", true);
        int gap = prefs.getInt("dashGap", 9);
        s.gapOn = gap > 0;
        s.gap = gap / 10f;
        int lane = prefs.getInt("dashLane", 60);
        s.laneOn = lane > 0;
        s.laneFrom = lane;
        s.goOn = flag("dashGo", true);
        s.autoHorizon = flag("dashAuto", true);
        return s;
    }

    private static void watch() {
        DashVision v = null;
        DashAdas a = new DashAdas();
        try {
            InputStream in = app.getAssets().open("dash/yolox_nano.onnx");
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(1 << 22);
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            in.close();
            v = new DashVision(o.toByteArray(), 3);
        } catch (Throwable e) { DashLog.d("Analyse indisponible : " + e); return; }
        long last = 0;
        float told = Float.NaN;                     // the learned horizon as last saved
        try {
            while (mine(look)) {
                synchronized (grab) { if (!busy) try { grab.wait(500); } catch (InterruptedException e) { continue; } }
                if (!busy) continue;
                try {
                    long t = SystemClock.elapsedRealtime();
                    if (t - last > 1500) a.reset();          // back from the rear lens or a cut
                    last = t;
                    DashAdas.Setup s = setup();
                    int h = shotH;
                    // saved from one drive to the next; moving the horizon line by hand forgets it
                    float kept = prefs.getFloat("dashTilt", 0);
                    if (kept != told) a.tilt = told = kept;
                    if (rear) s.autoHorizon = false;
                    List<DashBox> l = v.find(shot, h, s.horizon, s.vanish, s.bonnet, .30f, flag("dashFar", true));
                    a.lane.focal = DashAdas.focal(s);
                    a.lane.find(shot, shotW, h, a.horizon(s), s.vanish, s.height, s.bonnet, t / 1000f % 100000);
                    float kmh = System.currentTimeMillis() - Car.speedAt() < 3000 ? Car.speed : -1;
                    int k = a.step(l, s, h / (float) shotW, t / 1000f % 100000, kmh);
                    if (Math.abs(a.tilt - told) >= .002f) prefs.edit().putFloat("dashTilt", told = a.tilt).apply();
                    if (!rear) {
                        seen = a;
                        if (k != 0) { warn(k); if (flag("dashJournal", true)) DashClip.journal(shot, shotW, h, k, a, s, Math.round(kmh)); }
                    }
                    lookMs = (int) (SystemClock.elapsedRealtime() - t);
                    looks++;
                    nap(rest(kmh, SystemClock.uptimeMillis() - Car3DView.turned));
                } catch (Exception e) { DashLog.d("Analyse " + e); nap(1000); }
                busy = false;
            }
        } finally { busy = false; v.close(); }
    }

    static void warn(final int kind) {
        alert = kind;
        alertAt = SystemClock.elapsedRealtime();
        DashClip.alert(kind);
        ui.post(new Runnable() { @Override public void run() { DashFloat.warned(); } });
        if (!flag("dashSound", true)) return;
        try {
            final ToneGenerator g = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100);
            boolean hard = kind == DashAdas.CRASH || kind == DashAdas.PERSON;
            g.startTone(hard ? ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK : ToneGenerator.TONE_PROP_BEEP2, hard ? 1200 : 300);
            ui.postDelayed(new Runnable() { @Override public void run() { g.release(); } }, 1500);
        } catch (RuntimeException ignored) { }
    }

    static void photo(final String name) {
        DashGl g = gl;
        if (g != null) g.photo(new DashGl.Photo() { @Override public void taken(Bitmap b) { DashClip.photo(b, name); } });
    }

    static boolean warning() { return alert != 0 && SystemClock.elapsedRealtime() - alertAt < 2500; }

    static String words(int kind) {
        switch (kind) {
            case DashAdas.CRASH: return "FREINE";
            case DashAdas.PERSON: return "PIÉTON";
            case DashAdas.GAP: return "DISTANCE";
            case DashAdas.LANE_LEFT: return "‹ LIGNE";
            case DashAdas.LANE_RIGHT: return "LIGNE ›";
            case DashAdas.GO: return "ÇA REPART";
        }
        return "";
    }

    static List<String> wifiAround() { return (wifi != null ? wifi : new DashWifi(app)).around(); }

    static String report() {
        DashCam c = cam;
        StringBuilder b = new StringBuilder();
        b.append("Nyx ").append(MainActivity.VERSION).append(", Android ").append(android.os.Build.VERSION.SDK_INT).append('\n');
        b.append("État : ").append(state == LIVE && status().isEmpty() ? "direct" : status()).append("   ").append(fps).append(" images/s, analyse ").append(lookMs).append(" ms\n");
        if (c != null) b.append("Caméra ").append(c.name()).append(" ").append(c.host).append(", optiques ").append(c.lenses)
                .append(", enregistre ").append(recording == 1 ? "oui" : recording == 0 ? "non" : "?").append('\n');
        if (good != null) b.append(good).append(", image ").append(size).append('\n');
        DashRtsp r = rtsp;
        b.append("Coupures ").append(cuts).append(", paquets perdus ").append(lost + (r == null ? 0 : r.lost)).append(", plus long arrêt ")
                .append(Math.max(gap, r == null ? 0 : r.gap)).append(" ms, arrière : ").append(wayName().isEmpty() ? "pas trouvée" : wayName()).append('\n');
        // the search on top: one photo of the screen tells it all
        String all = DashLog.all();
        for (String l : all.split("\n")) if (l.contains("Essai arrière")) b.append(l.substring(l.indexOf("Essai arrière"))).append('\n');
        return b.append('\n').append(all).toString();
    }
}
