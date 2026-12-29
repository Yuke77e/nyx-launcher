package dev.noir.launcher;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.RouteInfo;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Joins the dashcam's Wi-Fi for this feature alone; the rest of the unit keeps its own connection. */
final class DashWifi extends DashNet {
    private final ConnectivityManager cm;
    private final WifiManager wm;
    private volatile Network net;
    private volatile ConnectivityManager.NetworkCallback cb;
    private long askedAt;
    private final Context app;

    DashWifi(Context c) {
        app = c;
        cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    }

    @Override Socket socket() throws IOException {
        Network n = net;
        return n == null ? new Socket() : n.getSocketFactory().createSocket();
    }

    @Override DatagramSocket udp() throws IOException {
        DatagramSocket s = new DatagramSocket();
        Network n = net;
        if (n != null) n.bindSocket(s);
        return s;
    }

    @Override HttpURLConnection open(String url) throws IOException {
        Network n = net;
        return (HttpURLConnection) (n == null ? new URL(url).openConnection() : n.openConnection(new URL(url)));
    }

    private static String clean(String s) {
        if (s == null || s.contains("unknown ssid")) return "";
        return s.startsWith("\"") && s.endsWith("\"") && s.length() > 1 ? s.substring(1, s.length() - 1) : s;
    }

    static boolean likely(String ssid) {
        String s = ssid.toLowerCase(Locale.ROOT);
        return s.contains("redtiger") || s.startsWith("a4-") || s.startsWith("a4_") || s.contains("dashcam");
    }

    /** networks around, likely dashcams first */
    List<String> around() {
        List<String> l = new ArrayList<String>();
        try {
            wm.startScan();
            for (ScanResult r : wm.getScanResults()) {
                String s = clean(r.SSID);
                if (s.isEmpty() || l.contains(s)) continue;
                if (likely(s)) l.add(0, s); else l.add(s);
            }
        } catch (RuntimeException e) { DashLog.d("Recherche Wi-Fi " + e); }
        return l;
    }

    /** How it is joined: by itself, by itself with a search every 30 s, or only when asked. */
    static final int AUTO = 0, OFTEN = 1, TOUCH = 2;
    /** Android takes an approved network without its window only when it was seen less than 20 s ago */
    private static final long FRESH = 15_000;
    /** looks around on its own until then (just started, back from sleep, just lost), and until then because it was asked to */
    private volatile long hurryUntil, askedUntil;
    private long scannedAt = -600_000, asleep = -1, notBefore;
    private int failures;
    /** Android said no (or the user did, in its window) to the request that stands */
    private volatile boolean refused;
    /** refused once and never joined: not again by itself before the next start of the car */
    private boolean unwanted;

    /** the user wants it now: the settings, or the dashcam's page */
    void seek() { askedUntil = SystemClock.elapsedRealtime() + 30_000; }

    /** it is being joined, or looked for because the user asked */
    boolean joining() { return cb != null && net == null; }
    boolean seeking() { return SystemClock.elapsedRealtime() < askedUntil; }

    /** Android shows an app the networks around only with the location permission, and the location on. */
    static boolean blind(Context c) {
        if (c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return true;
        return Settings.Secure.getInt(c.getContentResolver(), Settings.Secure.LOCATION_MODE, 0) == Settings.Secure.LOCATION_MODE_OFF;
    }

    /**
     * True once the dashcam's network is there; call again every few seconds. Asks Android for it only once it has been seen
     * around: a request for a network that is not there opens a window over everything, and has Android search the air again
     * and again on the radio that CarPlay plays through.
     */
    boolean ready(String ssid, String pass, int mode) {
        long t = SystemClock.elapsedRealtime(), slept = t - SystemClock.uptimeMillis();
        if (asleep < 0 || slept - asleep > 60_000) { hurry(t); unwanted = false; }
        asleep = slept;

        Network n = net;
        if (n != null && cm.getNetworkCapabilities(n) != null) { failures = 0; unwanted = false; return true; }
        if (n != null) { drop(); hurry(t); }

        // joined by Android on its own, or by hand in its settings
        String now = "";
        try { now = clean(wm.getConnectionInfo().getSSID()); } catch (RuntimeException ignored) { }
        if (cb == null && !now.isEmpty() && (now.equals(ssid) || ssid.isEmpty() && likely(now))) {
            for (Network k : cm.getAllNetworks()) {
                NetworkCapabilities c = cm.getNetworkCapabilities(k);
                if (c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    net = k;
                    DashLog.d("Wi-Fi déjà sur " + now);
                    return true;
                }
            }
        }
        if (ssid.isEmpty() || Build.VERSION.SDK_INT < 29) return false;

        if (cb != null) {
            if (!refused && t - askedAt < 40_000) return false;
            // as long as the request stands Android goes on searching
            DashLog.d(refused ? "Wi-Fi refusé" : "Wi-Fi sans réponse");
            unwanted = refused && !approved.contains(ssid);
            drop();
            askedUntil = 0;
            notBefore = t + Math.min(600_000, 60_000L << Math.min(4, failures++));
            return false;
        }

        boolean told = seeking();
        long newest = 0;
        ScanResult best = null;
        try {
            for (ScanResult r : wm.getScanResults()) {
                long at = r.timestamp / 1000;
                newest = Math.max(newest, at);
                if (t - at < FRESH && ssid.equals(clean(r.SSID)) && (best == null || r.level > best.level)) best = r;
            }
        } catch (RuntimeException e) { DashLog.d("Recherche Wi-Fi " + e); }
        if (best != null && (told || mode != TOUCH && !unwanted && t >= notBefore)) { ask(ssid, best.BSSID, pass); return false; }
        // it can't be seen from here: Android's own window looks for it, once
        if (told && blind(app)) { askedUntil = 0; ask(ssid, null, pass); return false; }

        // Android looks around by itself now and then: only fills the holes, each search costs CarPlay a little of the radio
        long every = told ? 10_000 : mode == TOUCH ? Long.MAX_VALUE : mode == OFTEN || t < hurryUntil ? 30_000 : 180_000;
        if (t - Math.max(newest, scannedAt) >= every) {
            scannedAt = t;
            try { wm.startScan(); } catch (RuntimeException e) { DashLog.d("Recherche Wi-Fi " + e); }
        }
        return false;
    }

    private void hurry(long t) { hurryUntil = t + 180_000; scannedAt = Math.min(scannedAt, t - 25_000); notBefore = 0; failures = 0; }

    /** networks joined at least once: Android remembers the yes, so asking again shows nothing */
    private final java.util.Set<String> approved = new java.util.HashSet<String>();

    private void ask(final String ssid, String bssid, String pass) {
        drop();
        askedAt = SystemClock.elapsedRealtime();
        refused = false;
        try {
            // WifiNetworkSpecifier is newer than the API this app is built with
            Class<?> k = Class.forName("android.net.wifi.WifiNetworkSpecifier$Builder");
            Object b = k.getConstructor().newInstance();
            k.getMethod("setSsid", String.class).invoke(b, ssid);
            // one access point and no other: what lets Android use the yes it was given before
            if (bssid != null) {
                Class<?> mac = Class.forName("android.net.MacAddress");
                k.getMethod("setBssid", mac).invoke(b, mac.getMethod("fromString", String.class).invoke(null, bssid));
            }
            if (!pass.isEmpty()) k.getMethod("setWpa2Passphrase", String.class).invoke(b, pass);
            Object spec = k.getMethod("build").invoke(b);
            NetworkRequest.Builder r = new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            NetworkRequest.Builder.class.getMethod("setNetworkSpecifier", Class.forName("android.net.NetworkSpecifier")).invoke(r, spec);
            final ConnectivityManager.NetworkCallback c = new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network n) { if (cb == this) { net = n; approved.add(ssid); DashLog.d("Wi-Fi rejoint : " + ssid); } }
                @Override public void onLost(Network n) { if (n.equals(net)) DashLog.d("Wi-Fi perdu"); }
                // newer than the API this app is built with: Android calls it all the same
                public void onUnavailable() { if (cb == this) refused = true; }
            };
            cb = c;
            cm.requestNetwork(r.build(), c);
            DashLog.d("Wi-Fi demandé : " + ssid);
        } catch (Exception e) { refused = true; DashLog.d("Wi-Fi " + (e.getCause() == null ? e : e.getCause())); }
    }

    void drop() {
        ConnectivityManager.NetworkCallback c = cb;
        cb = null;
        net = null;
        if (c != null) try { cm.unregisterNetworkCallback(c); } catch (RuntimeException ignored) { }
    }

    List<String> gateways() {
        List<String> l = new ArrayList<String>();
        Network n = net;
        LinkProperties p = n == null ? null : cm.getLinkProperties(n);
        if (p != null) for (RouteInfo r : p.getRoutes())
            if (r.getGateway() instanceof Inet4Address && !r.getGateway().isAnyLocalAddress()) l.add(r.getGateway().getHostAddress());
        return l;
    }

    private final List<WifiManager.WifiLock> locks = new ArrayList<WifiManager.WifiLock>();

    /** keeps the radio awake while the picture runs: its naps and searches are what freezes a live view */
    synchronized void awake(boolean yes) {
        if (yes != locks.isEmpty()) return;
        for (WifiManager.WifiLock l : locks) try { l.release(); } catch (RuntimeException ignored) { }
        locks.clear();
        if (!yes) return;
        for (int mode : Build.VERSION.SDK_INT >= 29 ? new int[]{3, 4} : new int[]{3})      // high performance, low latency
            try { WifiManager.WifiLock l = wm.createWifiLock(mode, "nyx:dash" + mode); l.setReferenceCounted(false); l.acquire(); locks.add(l); }
            catch (RuntimeException e) { DashLog.d("Verrou Wi-Fi " + e); }
    }

    /** what the chip says it can hold at once, for the diagnostic */
    String abilities() {
        StringBuilder b = new StringBuilder();
        for (String m : new String[]{"isStaApConcurrencySupported", "isStaConcurrencyForLocalOnlyConnectionsSupported", "is5GHzBandSupported", "isP2pSupported"})
            try { b.append(m.replace("Supported", "").substring(2)).append('=').append(WifiManager.class.getMethod(m).invoke(wm)).append("  "); }
            catch (Exception ignored) { }
        return b.toString();
    }
}
