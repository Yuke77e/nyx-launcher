package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

import javax.net.ssl.HttpsURLConnection;

/** What the phone plays, the volume, the call and Siri, as LIVI gives them out. Reading needs no token. */
final class LiviMedia {
    static final String ROOT = "https://127.0.0.1:6443";

    static final class State {
        String title = "", artist = "", app = "", eq = "", cover = "";
        long duration = -1, position = -1, readAt;
        int volume = -1;
        boolean playing, call, siri;

        /** the figure LIVI gave last, and when it was first seen */
        long figure = -1, figureAt;
        /** it goes on with the count of the track before: the position is counted here */
        boolean stale;

        /** how many times the figure moved on by itself during this track: LIVI is told the position every second */
        int beats;
        /** longest time seen between two of them */
        long every;
        /** longest silence believed once the figures come regularly: beyond it nothing plays any more, whatever is said */
        static final long SILENCE = 5000;

        /** the position now: the last one LIVI had, moved on while it plays; -1 unknown */
        long at(long now) {
            if (position < 0) return -1;
            long run = Math.max(0, now - readAt);
            long p = position + (!playing ? 0 : beats >= 3 ? Math.min(run, Math.max(0, figureAt - readAt) + Math.max(SILENCE, every * 5 / 2)) : run);
            if (duration > 0 && p > duration + 3000) return -1;      // belongs to something else
            return duration > 0 ? Math.min(p, duration) : p;
        }
    }

    static volatile State state = new State();
    static volatile Bitmap cover;
    /** false: nothing on screen wants it, so it is left alone */
    static volatile boolean wanted;
    static Runnable onChange;
    private static volatile boolean running;
    private static volatile Thread thread;
    private static String coverOf = "";
    private static int coverTries;
    private static Bitmap shownCover;
    private static volatile LiviSocket socket;

    /** Puts the signals of one message of LIVI into v; false if it carries none (an answer to subscribe). */
    static boolean merge(Map<String, String> v, String body) throws org.json.JSONException {
        Object data = new JSONObject(body).opt("data");
        if (data == null) return false;
        JSONArray a = data instanceof JSONArray ? (JSONArray) data : new JSONArray().put(data);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Object value = o.getJSONObject("dp").get("value");
            String path = o.getString("path");
            int cut = path.indexOf(".Infotainment.");
            String key = cut < 0 ? path : path.substring(cut + 14);
            if (value instanceof String && !"viss-inline:Data-not-available".equals(value)) v.put(key, (String) value);
            else v.remove(key);
        }
        return true;
    }

    static State of(Map<String, String> v, long now, State before) {
        State s = new State();
        s.title = text(v, "Media.Played.Track");
        s.artist = text(v, "Media.Played.Artist");
        s.app = text(v, "Media.Played.App");
        s.eq = text(v, "Media.EqProfile");
        s.cover = text(v, "Media.Played.ArtworkURI");
        s.duration = number(v.get("Media.Played.Duration"), -1);
        s.volume = (int) number(v.get("Media.Volume"), -1);
        String playing = v.get("SmartphoneProjection.IsMediaPlaying");
        s.playing = playing != null ? "true".equals(playing) : number(v.get("Media.Played.PlaybackRate"), 0) > 0;
        s.call = "true".equals(v.get("SmartphoneProjection.IsCallActive"));
        s.siri = "true".equals(v.get("SmartphoneProjection.IsVoiceAssistantActive"));
        long figure = number(v.get("Media.Played.Position"), -1);
        if (figure < 0) return s;
        boolean next = !before.title.isEmpty() && !s.title.equals(before.title);
        // another title and the figure of the previous track, the same or going on: count from the start
        long due = before.figure < 0 ? -1 : before.figure + (before.playing ? now - before.figureAt : 0);
        s.figure = figure;
        s.figureAt = figure == before.figure && before.playing ? before.figureAt : now;
        if ((next || before.stale) && before.figure >= 0 && (figure == before.figure || figure > 6000 && Math.abs(figure - due) < 3000)) {
            s.stale = true;
            s.position = next ? 0 : before.playing == s.playing ? before.position : Math.max(0, before.position + (before.playing ? now - before.readAt : 0));
        } else if (!next && figure == before.figure && before.playing && !s.playing) {
            s.position = Math.max(figure, before.at(now));      // paused before the next figure came: it stays where it was
        } else if (!next && figure == before.figure && !before.playing) {
            s.position = before.position;                       // and goes on from there
        } else s.position = figure;
        boolean beat = !next && figure != before.figure && before.playing && s.playing;
        s.beats = next ? 0 : before.beats + (beat ? 1 : 0);
        s.every = next ? 0 : beat && before.figure >= 0 ? Math.max(before.every, now - before.figureAt) : before.every;
        // the player reports now and then: the same figure keeps the time it was first seen
        boolean same = !next && before.position == s.position && before.playing;
        s.readAt = same ? before.readAt : now;
        return s;
    }

    private static String text(Map<String, String> v, String key) {
        String s = v.get(key);
        return s == null ? "" : s;
    }

    private static long number(String s, long def) {
        if (s == null) return def;
        try { return Math.round(Double.parseDouble(s)); } catch (NumberFormatException e) { return def; }
    }

    static synchronized void start(final android.os.Handler ui) {
        if (running) return;
        running = true;
        thread = new Thread(new Runnable() {
            @Override public void run() {
                while (running && thread == Thread.currentThread()) {
                    long wait = 500;
                    if (wanted) {
                        try {
                            listen(ui);
                        } catch (Exception e) {
                            wait = wanted ? 5000 : 500;
                        }
                        if (!running || thread != Thread.currentThread()) return;
                        if (wanted) publish(ui, new State(), true);
                    }
                    try { Thread.sleep(wait); } catch (InterruptedException e) { return; }
                }
            }
        }, "livi-media");
        thread.setDaemon(true);
        thread.start();
    }

    /** Subscribes once, then takes what LIVI sends, for as long as it is wanted. */
    private static void listen(android.os.Handler ui) throws Exception {
        LiviSocket s = new LiviSocket(6443);
        synchronized (LiviMedia.class) {
            if (thread != Thread.currentThread() || !wanted) { s.close(); return; }
            socket = s;
        }
        try {
            int id = 0;
            for (String branch : new String[] { "Media", "SmartphoneProjection" })
                s.send("{\"action\":\"subscribe\",\"path\":\"Vehicle.Cabin.Infotainment." + branch + "\",\"requestId\":\"" + ++id
                        + "\",\"filter\":{\"variant\":\"timebased\",\"parameter\":{\"period\":\"1000\"}}}");
            Map<String, String> v = new HashMap<>();
            boolean first = true;
            javax.net.ssl.SSLSocketFactory factory = Nav.loopbackOnly();
            while (wanted && thread == Thread.currentThread()) {
                if (!merge(v, s.next())) continue;
                // what was known before the connection was closed is too old to count from
                State now = of(v, android.os.SystemClock.elapsedRealtime(), first ? new State() : state);
                first = false;
                fetchCover(factory, now.cover);
                publish(ui, now, false);
            }
        } finally {
            s.close();
        }
    }

    /** The screen is only told when something on it changes. */
    private static void publish(android.os.Handler ui, State s, boolean lost) {
        State b = state;
        boolean news = lost || shownCover != cover || !s.title.equals(b.title) || !s.artist.equals(b.artist) || !s.app.equals(b.app)
                || !s.eq.equals(b.eq) || s.duration != b.duration || s.position != b.position || s.volume != b.volume
                || s.playing != b.playing || s.call != b.call || s.siri != b.siri;
        if (lost) { cover = null; coverOf = ""; }
        state = s;
        shownCover = cover;
        if (news && onChange != null) ui.post(onChange);
    }

    /** Nothing on screen wants it any more: the connection is closed. */
    static void want(boolean yes) {
        wanted = yes;
        LiviSocket s = socket;
        if (!yes && s != null) {
            socket = null;
            new Thread(new Closer(s)).start();
            // nobody follows the track from now on: coming back, no position rather than one that ran on by itself
            state.position = -1;
        }
    }

    /** closing talks on the network: not on the screen's thread */
    private static final class Closer implements Runnable {
        private final LiviSocket s;
        Closer(LiviSocket s) { this.s = s; }
        @Override public void run() { s.close(); }
    }

    static synchronized void stop() {
        running = false;
        if (thread != null) thread.interrupt();
        thread = null;
        want(false);
        state = new State();
        cover = null;
        coverOf = "";
    }

    private static void fetchCover(javax.net.ssl.SSLSocketFactory factory, String uri) {
        // a cover that can't be had is not asked for again and again
        if (uri.equals(coverOf) && (cover != null || uri.isEmpty() || coverTries >= 3)) return;
        coverTries = uri.equals(coverOf) ? coverTries + 1 : 1;
        coverOf = uri;
        cover = null;
        int at = uri.indexOf("/_livi/");
        if (at < 0) return;
        try {
            byte[] b = get(factory, uri.substring(at), 4_000_000);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(b, 0, b.length, o);
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= 400) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            cover = BitmapFactory.decodeByteArray(b, 0, b.length, o);
        } catch (Exception ignored) {}
    }

    private static byte[] get(javax.net.ssl.SSLSocketFactory factory, String path, int most) throws Exception {
        HttpsURLConnection c = (HttpsURLConnection) new URL(ROOT + path).openConnection(java.net.Proxy.NO_PROXY);
        c.setSSLSocketFactory(factory);
        c.setHostnameVerifier(Nav.LOOPBACK);
        c.setConnectTimeout(1500);
        c.setReadTimeout(2500);
        c.setInstanceFollowRedirects(false);
        InputStream in = c.getInputStream();
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0 && out.size() < most; ) out.write(buf, 0, n);
            return out.toByteArray();
        } finally { in.close(); }
    }
}
