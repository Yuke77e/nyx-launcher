package dev.noir.launcher;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

import javax.net.ssl.HttpsURLConnection;

/**
 * Orders to LIVI over its API on this unit (keys, pages, day and night). Reading is free, writing
 * needs the token LIVI makes in Settings > General > Connections > API.
 */
final class Livi {
    static final String BASE = "https://127.0.0.1:6443/Vehicle/Cabin/Infotainment/";
    static final String FEED = "https://127.0.0.1:6443/_livi/feed";
    /** buttons of the shortcut widget, besides the destinations: id, label */
    static final String[][] ACTIONS = { { "siri", "Siri" }, { "maps", "Plans" }, { "waze", "Waze" }, { "google", "Google Maps" },
            { "spotify", "Spotify" }, { "music", "Musique" }, { "now", "En écoute" }, { "phone", "Téléphone" },
            { "accept", "Décrocher" }, { "reject", "Raccrocher" }, { "prev", "Précédent" }, { "play", "Lecture / pause" }, { "next", "Suivant" } };
    static final String[] APPS = { "Plans", "Google Maps", "Waze" };

    /** a saved destination */
    static final class Dest {
        String name, address;
        int app;
        Dest(String name, String address, int app) { this.name = name; this.address = address; this.app = app; }
    }

    static List<Dest> dests(String json) {
        List<Dest> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                l.add(new Dest(o.getString("n"), o.getString("a"), o.optInt("app")));
            }
        } catch (org.json.JSONException ignored) {}
        return l;
    }

    static String pack(List<Dest> l) {
        JSONArray a = new JSONArray();
        try { for (Dest d : l) a.put(new JSONObject().put("n", d.name).put("a", d.address).put("app", d.app)); }
        catch (org.json.JSONException ignored) {}
        return a.toString();
    }

    /** The page that starts the route to this address in the app chosen. */
    static String route(Dest d) {
        String q;
        try { q = URLEncoder.encode(d.address, "UTF-8").replace("+", "%20"); }
        catch (java.io.UnsupportedEncodingException e) { throw new AssertionError(e); }
        if (d.app == 1) return "/projection/comgooglemaps://?daddr=" + q + "&directionsmode=driving";
        if (d.app == 2) return "/projection/waze://?q=" + q + "&navigate=yes";
        return "/projection/https://maps.apple.com/directions?destination=" + q + "&mode=driving";
    }

    /** {signal, value...}: what a button sends; null when the id is unknown. */
    static String[] order(String id) {
        if (id.equals("siri")) return new String[] { "HMI/Key", "voiceAssistant", "voiceAssistantRelease" };
        if (id.equals("accept")) return new String[] { "HMI/Key", "acceptPhone" };
        if (id.equals("reject")) return new String[] { "HMI/Key", "rejectPhone" };
        if (id.equals("prev")) return new String[] { "HMI/Key", "prev" };
        if (id.equals("play")) return new String[] { "HMI/Key", "playPause" };
        if (id.equals("next")) return new String[] { "HMI/Key", "next" };
        if (id.equals("maps")) return new String[] { "HMI/CurrentPage", "/projection/map" };
        if (id.equals("waze")) return new String[] { "HMI/CurrentPage", "/projection/waze" };
        if (id.equals("google")) return new String[] { "HMI/CurrentPage", "/projection/comgooglemaps" };
        if (id.equals("spotify")) return new String[] { "HMI/CurrentPage", "/projection/spotify" };
        if (id.equals("music")) return new String[] { "HMI/CurrentPage", "/projection/music" };
        if (id.equals("now")) return new String[] { "HMI/CurrentPage", "/projection/nowplaying" };
        if (id.equals("phone")) return new String[] { "HMI/CurrentPage", "/projection/mobilephone" };
        return null;
    }

    interface Done { void done(String error); }

    private static final java.util.concurrent.ExecutorService QUEUE = java.util.concurrent.Executors.newSingleThreadExecutor();

    /** Writes the values one after the other; done gets null, or what to tell the driver. */
    static void send(final String token, final String signal, final String[] values, final android.os.Handler ui, final Done done) {
        QUEUE.execute(new Runnable() {
            @Override public void run() {
                String error = null;
                try {
                    javax.net.ssl.SSLSocketFactory factory = Nav.loopbackOnly();
                    for (int i = 0; i < values.length && error == null; i++) {
                        if (i > 0) Thread.sleep(200);
                        int code = post(factory, token, BASE + signal, new JSONObject().put("value", values[i]).toString());
                        if (code == 401 || code == 403) error = "LIVI refuse le jeton";
                        else if (code >= 300) error = "LIVI refuse la commande (" + code + ")";
                    }
                } catch (Exception e) { error = "LIVI ne répond pas"; }
                final String result = error;
                ui.post(new Runnable() { @Override public void run() { done.done(result); } });
            }
        });
    }

    /** Car values for LIVI: a JSON object of VSS paths. Nothing is told when it fails. */
    static void feed(final String token, final String json) {
        QUEUE.execute(new Runnable() {
            @Override public void run() {
                try { post(Nav.loopbackOnly(), token, FEED, json); } catch (Exception ignored) {}
            }
        });
    }

    private static int post(javax.net.ssl.SSLSocketFactory factory, String token, String url, String body) throws Exception {
        HttpsURLConnection c = (HttpsURLConnection) new URL(url).openConnection(java.net.Proxy.NO_PROXY);
        c.setSSLSocketFactory(factory);
        c.setHostnameVerifier(Nav.LOOPBACK);
        c.setConnectTimeout(1500);
        c.setReadTimeout(2500);
        c.setInstanceFollowRedirects(false);
        c.setRequestMethod("POST");
        c.setRequestProperty("Authorization", "Bearer " + token);
        c.setRequestProperty("Content-Type", "application/json");
        c.setDoOutput(true);
        OutputStream out = c.getOutputStream();
        try { out.write(body.getBytes("UTF-8")); } finally { out.close(); }
        int code = c.getResponseCode();
        c.disconnect();
        return code;
    }
}
