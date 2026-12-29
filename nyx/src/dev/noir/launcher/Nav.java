package dev.noir.launcher;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.URL;
import java.security.cert.X509Certificate;
import java.util.HashMap;
import java.util.Map;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSession;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * Route guidance of CarPlay as LIVI gives it out: VISS over one WebSocket on this unit, reading needs no token.
 * LIVI signs its own certificate, so it is accepted for this one loopback address and nowhere else.
 */
final class Nav {
    private static final String MISSING = "viss-inline:Data-not-available";

    /** One reading; never changed after it is made. */
    static final class State {
        boolean active;
        int code = -1, metres = -1, leftMetres = -1, leftSeconds = -1;
        long arrival = -1;
        /** lanes at the next junction, left to right; empty unless the phone asks to show them */
        java.util.List<Lane> lanes = new java.util.ArrayList<>();
        String distance = "", text = "", road = "", current = "", arrivalText = "", leftDistance = "", leftTime = "";
    }

    static final class Lane {
        boolean use;
        int go = 1000;        // degrees to take, 0 ahead, negative left; 1000 none
        int[] angles = new int[0];
    }

    static volatile State state = new State();
    /** true once LIVI has answered */
    static volatile boolean linked;
    private static volatile boolean running;
    private static volatile Thread thread;
    private static volatile LiviSocket socket;
    static Runnable onChange;
    /** every guidance value of the last reading, one per line, for the diagnostic screen */
    static volatile String raw = "";

    static State parse(String body) throws org.json.JSONException {
        Object data = new JSONObject(body).get("data");
        JSONArray a = data instanceof JSONArray ? (JSONArray) data : new JSONArray().put(data);
        Map<String, String> v = new HashMap<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Object value = o.getJSONObject("dp").get("value");
            String path = o.getString("path");
            if (value instanceof String && !MISSING.equals(value)) v.put(path.substring(path.lastIndexOf('.') + 1), (String) value);
        }
        StringBuilder seen = new StringBuilder();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            String path = o.getString("path"), value = String.valueOf(o.getJSONObject("dp").opt("value"));
            if (MISSING.equals(value)) continue;
            if (value.length() > 400) value = value.substring(0, 400) + "…";
            seen.append(path.substring(path.lastIndexOf('.') + 1)).append(" = ").append(value).append('\n');
        }
        raw = seen.toString();
        State s = new State();
        if ("true".equals(v.get("IsLaneGuidanceShown"))) s.lanes = lanes(a, number(v.get("LaneGuidanceIndex")));
        s.active = "true".equals(v.get("IsActive"));
        s.code = number(v.get("Maneuver"));
        s.metres = number(v.get("ManeuverDistance"));
        s.leftMetres = number(v.get("DistanceToDestination"));
        s.leftSeconds = number(v.get("TimeToDestination"));
        s.arrival = NavLogic.iso(v.get("ArrivalTime"));
        s.distance = text(v, "ManeuverDistanceText");
        if (s.distance.isEmpty()) s.distance = NavLogic.metres(s.metres);
        s.text = text(v, "ManeuverText");
        s.road = text(v, "ManeuverRoad");
        s.current = text(v, "CurrentRoad");
        s.arrivalText = text(v, "ArrivalTimeText");
        s.leftDistance = text(v, "DistanceToDestinationText");
        if (s.leftDistance.isEmpty()) s.leftDistance = NavLogic.metres(s.leftMetres);
        s.leftTime = text(v, "TimeToDestinationText");
        if (s.leftTime.isEmpty() && s.leftSeconds >= 0) s.leftTime = (s.leftSeconds + 30) / 60 + " min";
        return s;
    }

    private static java.util.List<Lane> lanes(JSONArray a, int index) throws org.json.JSONException {
        java.util.List<Lane> out = new java.util.ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            if (!o.getString("path").endsWith(".LaneGuidance")) continue;
            JSONArray all = o.getJSONObject("dp").optJSONArray("value");
            if (all == null || all.length() == 0) return out;
            JSONObject now = null;
            for (int k = 0; k < all.length(); k++) {
                Object e = all.get(k);
                JSONObject g = e instanceof JSONObject ? (JSONObject) e : new JSONObject(String.valueOf(e));
                if (now == null || g.optInt("index", -2) == index) now = g;
            }
            JSONArray lanes = now.optJSONArray("lanes");
            for (int k = 0; lanes != null && k < lanes.length() && k < 8; k++) {
                JSONObject j = lanes.getJSONObject(k);
                Lane lane = new Lane();
                lane.use = j.optInt("status", 0) > 0;
                lane.go = j.optInt("highlightAngle", 1000);
                JSONArray angles = j.optJSONArray("angles");
                if (angles != null) {
                    lane.angles = new int[angles.length()];
                    for (int n = 0; n < angles.length(); n++) lane.angles[n] = angles.optInt(n, 1000);
                }
                out.add(lane);
            }
        }
        return out;
    }

    private static String text(Map<String, String> v, String k) { String s = v.get(k); return s == null ? "" : s; }

    private static int number(String s) {
        if (s == null) return -1;
        try { return (int) Math.round(Double.parseDouble(s)); } catch (NumberFormatException e) { return -1; }
    }

    static synchronized void start(final android.os.Handler ui) {
        if (running) return;
        running = true;
        thread = new Thread(new Runnable() {
            @Override public void run() {
                while (running && thread == Thread.currentThread()) {
                    try {
                        listen(ui);
                    } catch (Exception e) {
                        // LIVI not started or API off
                        raw = e.getClass().getSimpleName() + " : " + e.getMessage();
                    }
                    if (!running || thread != Thread.currentThread()) return;
                    boolean was = state.active;
                    state = new State();
                    if (was && onChange != null) ui.post(onChange);
                    try { Thread.sleep(5000); } catch (InterruptedException e) { return; }
                }
            }
        }, "livi-nav");
        thread.setDaemon(true);
        thread.start();
    }

    static synchronized void stop() {
        running = false;
        if (thread != null) thread.interrupt();
        thread = null;
        final LiviSocket s = socket;
        socket = null;
        if (s != null) new Thread(new Runnable() { @Override public void run() { s.close(); } }).start();
        state = new State();
    }

    static final HostnameVerifier LOOPBACK = new HostnameVerifier() {
        @Override public boolean verify(String host, SSLSession s) { return "127.0.0.1".equals(host); }
    };
    private static javax.net.ssl.SSLSocketFactory shared;

    static synchronized javax.net.ssl.SSLSocketFactory loopbackOnly() throws Exception {
        if (shared != null) return shared;
        SSLContext c = SSLContext.getInstance("TLS");
        c.init(null, new TrustManager[] { new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] chain, String type) {}
            @Override public void checkServerTrusted(X509Certificate[] chain, String type) {}
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        } }, null);
        shared = c.getSocketFactory();
        return shared;
    }

    /** Subscribes once; LIVI then writes the guidance into the same connection every second. */
    private static void listen(android.os.Handler ui) throws Exception {
        LiviSocket s = new LiviSocket(6443);
        synchronized (Nav.class) {
            if (thread != Thread.currentThread()) { s.close(); return; }
            socket = s;
        }
        try {
            s.send("{\"action\":\"subscribe\",\"path\":\"Vehicle.Cabin.Infotainment.Navigation.Guidance\",\"requestId\":\"1\",\"filter\":{\"variant\":\"timebased\",\"parameter\":{\"period\":\"1000\"}}}");
            linked = true;
            while (running && thread == Thread.currentThread()) {
                String body = s.next();
                if (!body.contains("\"data\"")) continue;
                State before = state, now = parse(body);
                state = now;
                if ((before.active || now.active) && onChange != null) ui.post(onChange);
            }
        } finally {
            s.close();
        }
    }
}
