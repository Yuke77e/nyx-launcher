package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Keeps the last seconds of the picture, and writes them with what follows when something happens. */
final class DashClip {
    static final int NONE = 0, PHOTO = 1, VIDEO = 2, BOTH = 3;
    static final String BRAKE = "freinage", CRASH = "collision", PERSON = "pieton", OTHER = "alerte", BUTTON = "bouton";
    /** the driver asked to keep this one */
    static final String KEPT = "_garde";
    private static final int ROOM = 40 << 20;
    private static final long LONGEST = 120_000, SPARE = 300L << 20;

    private static final class Pic { byte[] d; boolean key; long pts, at; }

    private static final ExecutorService disk = Executors.newSingleThreadExecutor();
    private static final ArrayDeque<Pic> ring = new ArrayDeque<Pic>();
    private static int bytes;
    private static boolean hevc;
    private static byte[] config = new byte[0];
    private static boolean on;
    private static long since, until;
    /** only used on the disk thread */
    private static DashMp4 file;
    private static File base;
    private static long synced;
    private static final DashBrake brake = new DashBrake();
    private static long speedAt;
    /** said on the picture for a moment */
    static volatile String note = "";
    static volatile long noteAt;

    private DashClip() { }

    static File dir() {
        File f = new File(Dash.app.getExternalFilesDir(null), "dashcam");
        f.mkdirs();
        return f;
    }

    static synchronized boolean recording() { return on; }

    private static void say(String s) { note = s; noteAt = SystemClock.elapsedRealtime(); }

    // ---------------------------------------------------------------- the pictures

    /** a stream opens; the pictures of the one before can't be joined to it */
    static synchronized void stream(boolean h, byte[] c) { end(); ring.clear(); bytes = 0; hevc = h; config = c; }

    static synchronized void end() { if (on) { on = false; finish(); } }

    static void picture(byte[] d, boolean key, long pts) {
        long now = SystemClock.elapsedRealtime();
        synchronized (DashClip.class) {
            if (key && config.length == 0) config = DashMp4.config(d, hevc);
            Pic p = new Pic();
            p.d = d; p.key = key; p.pts = pts; p.at = now;
            ring.add(p);
            bytes += d.length;
            trim(now - Dash.prefs.getInt("dashBefore", 10) * 1000L);
            if (on) {
                write(p);
                if (now >= until) { on = false; finish(); }
            }
        }
        long at = Car.speedAt();
        if (at != speedAt) {
            speedAt = at;
            int force = Dash.prefs.getInt("dashForce", 1);
            if (brake.step(at, Car.speed, force == 0 ? 4.5f : force == 2 ? 7.5f : 6f)) event(BRAKE, Dash.prefs.getInt("dashOnBrake", VIDEO));
        }
    }

    /** drops the oldest pictures, always up to a whole one, while what is left still reaches back far enough */
    private static void trim(long from) {
        while (true) {
            int n = 0, size = 0;
            boolean first = true, found = false;
            for (Pic p : ring) {
                if (p.key && !first) { found = p.at <= from || bytes > ROOM; break; }
                first = false;
                n++;
                size += p.d.length;
            }
            if (!found) return;
            while (n-- > 0) ring.remove();
            bytes -= size;
        }
    }

    // ---------------------------------------------------------------- what starts it

    /** an alert of the driving aid */
    static void alert(int kind) {
        if (kind == DashAdas.CRASH) event(CRASH, Dash.prefs.getInt("dashOnCrash", VIDEO));
        else if (kind == DashAdas.PERSON) event(PERSON, Dash.prefs.getInt("dashOnPerson", VIDEO));
        else event(OTHER, Dash.prefs.getInt("dashOnOther", NONE));
    }

    static void button() { event(BUTTON, Dash.prefs.getInt("dashOnButton", BOTH)); }

    static void event(String why, int what) {
        if (what == NONE) return;
        if (!Dash.live()) { if (why.equals(BUTTON)) say("Pas d'image"); return; }
        int kmh = System.currentTimeMillis() - Car.speedAt() < 5000 ? Car.speed : -1;
        String name = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date()) + "_" + why + (kmh >= 0 ? "_" + kmh + "kmh" : "") + (Dash.rear ? "_arriere" : "");
        if ((what & VIDEO) != 0) video(name);
        if ((what & PHOTO) != 0) Dash.photo(name);
    }

    private static synchronized void video(String name) {
        long now = SystemClock.elapsedRealtime(), end = now + Dash.prefs.getInt("dashAfter", 10) * 1000L;
        if (on) { until = Math.max(until, Math.min(end, since + LONGEST)); return; }      // the same event goes on
        if (config.length == 0 || ring.isEmpty() || !ring.peek().key) { say("Vidéo impossible"); return; }
        on = true;
        since = now;
        until = end;
        final File b = new File(dir(), name);
        final boolean h = hevc;
        final byte[] c = config;
        disk.execute(new Runnable() { @Override public void run() {
            try {
                room();
                if (dir().getUsableSpace() < SPARE) { say("Mémoire pleine"); return; }
                int[] s = DashSize.of(c, h);
                file = new DashMp4(b, h, c, s == null ? 1280 : s[0], s == null ? 720 : s[1]);
                base = b;
                synced = 0;
            } catch (IOException e) { failed(e); }
        } });
        for (Pic p : ring) write(p);
    }

    private static void write(final Pic p) {
        disk.execute(new Runnable() { @Override public void run() {
            if (file == null) return;
            try {
                file.add(p.d, p.key, p.pts);
                if (p.at - synced > 1000) { synced = p.at; file.sync(); }
            } catch (IOException e) { failed(e); }
        } });
    }

    private static void failed(IOException e) {
        DashLog.d("Vidéo " + e);
        say("Vidéo impossible");
        if (file != null) try { file.close(); } catch (IOException ignored) { }
        file = null;
    }

    private static void finish() {
        disk.execute(new Runnable() { @Override public void run() {
            if (file == null) return;
            try {
                file.close();
                file = null;
                DashLog.d("Vidéo " + DashMp4.finish(base));
                room();
            } catch (IOException e) { failed(e); }
        } });
    }

    /** a photo ready to be written, on the graphics thread */
    static void photo(final Bitmap b, final String name) {
        disk.execute(new Runnable() { @Override public void run() {
            try {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                float s = b.getHeight() / 26f;
                p.setTextSize(s);
                p.setColor(0xFFFFFFFF);
                p.setShadowLayer(s * .2f, 0, 0, 0xFF000000);
                new Canvas(b).drawText(title(name + ".jpg"), s, b.getHeight() - s, p);
                FileOutputStream o = new FileOutputStream(new File(dir(), name + ".jpg"));
                try { b.compress(Bitmap.CompressFormat.JPEG, 92, o); o.getFD().sync(); } finally { o.close(); }
                say("Photo prise");
                room();
            } catch (IOException e) { DashLog.d("Photo " + e); say("Photo impossible"); }
            b.recycle();
        } });
    }

    // ---------------------------------------------------------------- the files

    /** videos cut short by a loss of power */
    static void recover() {
        disk.execute(new Runnable() { @Override public void run() {
            File[] l = dir().listFiles();
            if (l != null) for (File f : l) if (f.getName().endsWith(DashMp4.LIST) && file == null) {
                String p = f.getPath();
                try { DashLog.d("Vidéo récupérée " + DashMp4.finish(new File(p.substring(0, p.length() - DashMp4.LIST.length())))); }
                catch (IOException e) { DashLog.d("Vidéo perdue " + e); }
            }
        } });
    }

    // ---------------------------------------------------------------- the journal of alerts

    static final String RIGHT = "juste", FALSE = "fausse";
    private static final int PAGES = 200;

    static File journalDir() {
        File f = new File(dir(), "alertes");
        f.mkdirs();
        return f;
    }

    /** one picture for each alert, just as the analysis saw it, with what it made of it drawn on it */
    static void journal(byte[] rgba, final int w, final int h, int kind, DashAdas a, DashAdas.Setup s, int kmh) {
        final byte[] d = Arrays.copyOf(rgba, w * h * 4);        // the next picture overwrites the other
        String why = kind == DashAdas.CRASH ? CRASH : kind == DashAdas.PERSON ? PERSON : kind == DashAdas.GAP ? "distance"
                : kind == DashAdas.LANE_LEFT ? "sortie gauche" : kind == DashAdas.LANE_RIGHT ? "sortie droite" : "redémarrage";
        final String name = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date()) + "_" + why + (kmh >= 0 ? "_" + kmh + "kmh" : "");
        final List<float[]> boxes = new ArrayList<float[]>();
        for (DashBox b : a.boxes) boxes.add(new float[]{b.x0, b.y0, b.x1, b.y1, b.dist, b.danger ? 2 : b == a.lead ? 1 : 0});
        final float[] lines = {a.lane.left, a.lane.right};
        final float curve = a.lane.curve, f = DashAdas.focal(s);
        final float hz = a.horizon(s), va = s.vanish, v = a.lane.vanish == 0 ? s.vanish : a.lane.vanish, height = s.height, bonnet = s.bonnet;
        disk.execute(new Runnable() { @Override public void run() {
            try {
                for (int i = 3; i < d.length; i += 4) d[i] = -1;
                Bitmap m = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                m.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(d));
                Canvas c = new Canvas(m);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setStrokeWidth(3);
                p.setColor(0xFF35D0FF);
                for (float side : lines) if (!Float.isNaN(side)) {
                    float xb = va + side * (1 - hz) * h / w / height, top = .16f, bot = Math.max(top, (bonnet - hz) / (1 - hz));
                    float px = 0, py = 0;
                    for (int i = 0; i <= 12; i++) {
                        float t = bot + (top - bot) * i / 12, z = height * f * w / ((1 - hz) * h * t);
                        float x = (v + (xb - v) * t + curve * f * z / 2) * w, y = (hz + (1 - hz) * t) * h;
                        if (i > 0) c.drawLine(px, py, x, y, p);
                        px = x; py = y;
                    }
                }
                p.setTextSize(h / 26f);
                for (float[] b : boxes) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setColor(b[5] == 2 ? 0xFFFF2D2D : b[5] == 1 ? 0xFFF2F2F2 : 0x99F2F2F2);
                    c.drawRect(b[0] * w, b[1] * h, b[2] * w, b[3] * h, p);
                    p.setStyle(Paint.Style.FILL);
                    if (b[4] > 0) c.drawText(Math.round(b[4]) + " m", b[0] * w, b[1] * h - 4, p);
                }
                p.setColor(0xFFFFFFFF);
                p.setShadowLayer(3, 0, 0, 0xFF000000);
                c.drawText(title(name + ".jpg"), 12, h - 12, p);
                FileOutputStream o = new FileOutputStream(new File(journalDir(), name + ".jpg"));
                try { m.compress(Bitmap.CompressFormat.JPEG, 88, o); o.getFD().sync(); } finally { o.close(); }
                m.recycle();
                List<File> all = journalFiles();
                for (int i = PAGES; i < all.size(); i++) all.get(i).delete();
            } catch (IOException e) { DashLog.d("Journal " + e); }
        } });
    }

    static List<File> journalFiles() { return newest(journalDir()); }

    /** the driver's word on an alert: juste, fausse, or nothing again */
    static File mark(File f, String mark) {
        String n = f.getName().substring(0, f.getName().length() - 4).replace("_" + RIGHT, "").replace("_" + FALSE, "");
        File to = new File(f.getParentFile(), n + (f.getName().contains("_" + mark) ? "" : "_" + mark) + ".jpg");
        return f.renameTo(to) ? to : f;
    }

    /** newest first */
    static List<File> files() { return newest(dir()); }

    private static List<File> newest(File in) {
        File[] l = in.listFiles();
        List<File> r = new ArrayList<File>();
        if (l != null) for (File f : l) if (f.getName().endsWith(".mp4") || f.getName().endsWith(".jpg")) r.add(f);
        Collections.sort(r, new Comparator<File>() { @Override public int compare(File a, File b) { return b.getName().compareTo(a.getName()); } });
        return r;
    }

    static boolean kept(File f) { return f.getName().contains(KEPT) || f.getName().contains("_" + BUTTON); }

    /** The oldest automatic ones make room for the new; what the driver took or kept is never removed. */
    static void room() {
        long max = Dash.prefs.getInt("dashRoom", 1000) * 1000_000L, sum = 0;
        for (File f : files()) {
            if (kept(f)) continue;
            sum += f.length();
            if (sum > max && f.delete()) DashLog.d("Supprimé, place : " + f.getName());
        }
    }

    static File keep(File f) {
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        File to = new File(f.getParentFile(), n.contains(KEPT) ? n.replace(KEPT, "") : n.substring(0, dot) + KEPT + n.substring(dot));
        return f.renameTo(to) ? to : f;
    }

    /** "23/12 13:24:05   Freinage   87 km/h" from the name of a file */
    static String title(String name) {
        String[] w = name.substring(0, name.lastIndexOf('.')).split("_");
        if (w.length < 3 || w[0].length() < 10) return name;
        StringBuilder b = new StringBuilder(w[0].substring(8, 10) + "/" + w[0].substring(5, 7) + " " + w[1].replace('-', ':'));
        for (String s : Arrays.asList(w).subList(2, w.length)) {
            if (s.equals(PERSON)) s = "Piéton";
            else if (s.equals("arriere")) s = "arrière";
            else if (s.equals("garde")) continue;
            else if (s.endsWith("kmh")) s = s.replace("kmh", " km/h");
            else s = s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
            b.append("   ").append(s);
        }
        return b.toString();
    }
}
