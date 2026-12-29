package dev.noir.launcher;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Restarting LIVI needs root, which Nyx does not have: the Bluetooth bridge (zbt.py) does it. Nyx tells it on
 * 127.0.0.1:3161 when the car starts and how the driver wants it, and gets one line of state back.
 */
final class LiviLink {
    static final int PORT = 3161;
    static final int[] AWAY = { 0, 10, 20, 40, 60 };
    /** an engine heard again after less than this was only a gap in the OBD readings */
    private static final long ENGINE_OFF_MS = 30_000;

    interface Done { void done(String state); }

    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static long ranAt = -ENGINE_OFF_MS;
    /** what the bridge said last, null when it is not there or too old */
    static String state;

    /** Called with the engine speed; true once when the engine starts. */
    static boolean engine(long now, boolean running) {
        if (!running) return false;
        boolean fresh = now - ranAt >= ENGINE_OFF_MS;
        ranAt = now;
        return fresh;
    }

    private static String settings(SharedPreferences p) {
        return "start=" + p.getInt("liviStart", 1) + "\naway=" + p.getInt("liviAway", 20) + "\nbt=" + p.getInt("liviBt", 1)
                + "\nback=" + p.getInt("liviBack", 1) + "\n";
    }

    /** order: "car", "engine", "restart", or empty for the settings alone */
    static void send(SharedPreferences p, String order, final Done done) {
        final String text = settings(p) + (order.isEmpty() ? "" : order + "\n") + "state\n";
        QUEUE.execute(new Runnable() {
            @Override public void run() {
                String r = null;
                Socket s = new Socket(java.net.Proxy.NO_PROXY);
                try {
                    s.connect(new InetSocketAddress("127.0.0.1", PORT), 1500);
                    s.setSoTimeout(3000);
                    s.getOutputStream().write(text.getBytes("US-ASCII"));
                    r = new BufferedReader(new InputStreamReader(s.getInputStream(), "US-ASCII")).readLine();
                } catch (Exception ignored) {
                } finally { try { s.close(); } catch (Exception ignored) {} }
                final String got = r != null && r.startsWith("S ") ? r : null;
                main.post(new Runnable() { @Override public void run() { state = got; if (done != null) done.done(got); } });
            }
        });
    }
}
