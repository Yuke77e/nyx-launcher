package dev.noir.launcher;
import android.content.*; import android.net.*; import android.net.wifi.*; import android.os.SystemClock; import android.view.*; import java.util.*; import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import org.robolectric.shadow.api.Shadow; import org.robolectric.shadows.*; import static org.robolectric.Shadows.shadowOf;
/** The dashcam's Wi-Fi: nothing is asked while it is not there, it joins by itself when it is; the gestures of its tile. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi", shadows = { Join.Air.class, Join.Con.class }) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Join {
    static int scans; static List<String> asked = new ArrayList<>(); static ConnectivityManager.NetworkCallback last; static int standing;
    @Implements(WifiManager.class) public static class Air extends ShadowWifiManager { @Implementation protected boolean startScan() { scans++; return true; } }
    @Implements(ConnectivityManager.class) public static class Con extends ShadowConnectivityManager {
        @Implementation protected void requestNetwork(NetworkRequest r, ConnectivityManager.NetworkCallback c) { asked.add(String.valueOf(r)); last = c; standing++; }
        @Implementation protected void unregisterNetworkCallback(ConnectivityManager.NetworkCallback c) { standing--; } }
    static final String S = "Redtigercam-A4-0000";
    Context c = RuntimeEnvironment.getApplication(); WifiManager wm = (WifiManager) c.getSystemService("wifi"); ConnectivityManager cm = (ConnectivityManager) c.getSystemService("connectivity");
    { scans = standing = 0; asked.clear(); last = null; shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION"); android.provider.Settings.Secure.putInt(c.getContentResolver(), "location_mode", 3); }
    void air(String... names) { List<ScanResult> l = new ArrayList<>(); for (String n : names) { ScanResult r = new ScanResult(); r.SSID = n; r.BSSID = "aa:bb:cc:00:11:22"; r.level = -50; r.timestamp = SystemClock.elapsedRealtime() * 1000; l.add(r); } shadowOf(wm).setScanResults(l); }
    /** seconds, one look every 3 s; the air is seen anew every `each` s */
    int go(DashWifi w, int mode, int seconds, int each, String... names) { int yes = 0; for (int s = 0; s < seconds; s += 3) { if (each > 0 && s % each == 0) air(names); if (w.ready(S, "12345678", mode)) yes++; SystemClock.sleep(3000); } return yes; }
    void eq(String what, Object a, Object b) { System.out.println("Join " + (a.equals(b) ? "ok " : "BAD ") + what + ": " + b); if (!a.equals(b)) throw new AssertionError(what + " " + a + " " + b); }
    Network up() { Network n = ShadowNetwork.newInstance(77); shadowOf(cm).setNetworkCapabilities(n, ShadowNetworkCapabilities.newInstance()); last.onAvailable(n); return n; }
    void down(Network n) { shadowOf(cm).setNetworkCapabilities(n, null); last.onLost(n); }
    @Test public void absent() {
        DashWifi w = new DashWifi(c); go(w, 0, 180, 60, "Maison"); System.out.println("Join scans in the first 3 min " + scans); scans = 0;
        go(w, 0, 3600, 60, "Maison"); eq("an hour without it, asked", 0, asked.size()); eq("own searches while Android looks around", 0, scans);
        go(w, 0, 3600, 0); System.out.println("Join searches in an hour when Android does not: " + scans); eq("few", true, scans <= 21); eq("asked", 0, asked.size()); scans = 0;
        go(w, 2, 3600, 0); eq("on touch, searches", 0, scans); air(S); go(w, 2, 60, 30, S); eq("on touch, seen, asked", 0, asked.size()); w.seek(); go(w, 2, 6, 3, S); eq("touched", 1, asked.size()); }
    @Test public void present() {
        DashWifi w = new DashWifi(c); go(w, 0, 600, 60, "Maison"); go(w, 0, 6, 3, "Maison", S); eq("seen, asked", 1, asked.size()); System.out.println("Join request " + asked.get(0)); eq("one access point", true, asked.get(0).contains("aa:bb:cc:00:11:22"));
        Network n = up(); eq("joined", 100, go(w, 0, 300, 60, S)); eq("still one request", 1, asked.size());
        down(n); go(w, 0, 600, 60, "Maison"); eq("lost and gone, asked", 1, asked.size()); eq("nothing standing", 0, standing);
        go(w, 0, 6, 3, S); eq("back, asked", 2, asked.size()); n = up(); eq("joined again", 10, go(w, 0, 30, 60, S)); }
    @Test public void refused() throws Exception {
        DashWifi w = new DashWifi(c); go(w, 0, 6, 3, S); eq("asked", 1, asked.size()); last.getClass().getMethod("onUnavailable").setAccessible(true); java.lang.reflect.Method no = last.getClass().getMethod("onUnavailable"); no.setAccessible(true); no.invoke(last);
        go(w, 0, 7200, 6, S); eq("refused: two hours in view of it, asked", 1, asked.size()); eq("nothing standing", 0, standing);
        w.seek(); go(w, 0, 6, 3, S); eq("touched, asked", 2, asked.size()); Network n = up(); go(w, 0, 9, 3, S); down(n); go(w, 0, 9, 3, S); eq("known, asked by itself", 3, asked.size());
        no.invoke(last); go(w, 0, 57, 3, S); eq("failed: not at once", 3, asked.size()); go(w, 0, 30, 3, S); eq("then again", 4, asked.size()); go(w, 0, 600, 3, S); System.out.println("Join tries in the next 10 min without an answer: " + (asked.size() - 4)); eq("rare", true, asked.size() - 4 <= 5); }
    @Test public void sleep() throws Exception {
        DashWifi w = new DashWifi(c); go(w, 0, 6, 3, S); java.lang.reflect.Method no = last.getClass().getMethod("onUnavailable"); no.setAccessible(true); no.invoke(last); go(w, 0, 60, 3, S); eq("refused", 1, asked.size());
        ShadowSystemClock.simulateDeepSleep(java.time.Duration.ofHours(8)); go(w, 0, 9, 3, S); eq("next drive, asked", 2, asked.size()); }
    @Test public void blind() { shadowOf(RuntimeEnvironment.getApplication()).denyPermissions("android.permission.ACCESS_FINE_LOCATION"); DashWifi w = new DashWifi(c); go(w, 0, 3600, 0); eq("blind, asked", 0, asked.size()); w.seek(); go(w, 0, 3, 0); eq("touched, asked once", 1, asked.size()); go(w, 0, 600, 0); eq("once", 1, asked.size()); eq("nothing standing", 0, standing); }
    static void tap(MainActivity a, View v) { int[] q = new int[2]; v.getLocationOnScreen(q); float x = q[0] + v.getWidth() / 2f, y = q[1] + v.getHeight() / 2f; long t = SystemClock.uptimeMillis(); Hold.ev(a, t, 0, x, y); ThemeShots.idle(60); Hold.ev(a, t, 1, x, y); ThemeShots.idle(60); }
    @Test public void tile() throws Exception {
        SharedPreferences p = ThemeShots.prefs(); p.edit().putString("skin", "nyx").putString("tiles", "dash|0|0|2|2|\nclock|2|0|2|1|\n").putBoolean("dashOn", true).putString("dashSsid", S).commit(); Intro.shown = true;
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); ThemeShots.idle(1500); a.extras.hideSummary(); View v = a.grid.getChildAt(0);
        eq("running", true, Dash.running()); Thread.sleep(300); eq("says", "Dashcam absente", Dash.status()); ThemeShots.shot(a, "d-absent");
        tap(a, v); ThemeShots.idle(400); eq("one touch when absent", "Recherche de la dashcam…", Dash.status()); eq("page closed", false, a.dashScreen.showing()); eq("asked", 0, asked.size());
        // the thread that looks for the network would say again that it is not there
        java.lang.reflect.Field k = Dash.class.getDeclaredField("work"); k.setAccessible(true); k.set(null, new Thread()); Thread.sleep(1300);
        Dash.here = true; tap(a, v); ThemeShots.idle(400); eq("one touch: rear", true, Dash.rear); eq("page", false, a.dashScreen.showing()); tap(a, v); ThemeShots.idle(400); eq("again: front", false, Dash.rear);
        Dash.here = true; tap(a, v); tap(a, v); ThemeShots.idle(400); eq("two: whole screen", true, a.dashScreen.showing()); eq("same camera", false, Dash.rear); a.dashScreen.hide(); ThemeShots.idle(400);
        eq("edit", false, a.grid.editing); int[] q = new int[2]; v.getLocationOnScreen(q); long t = SystemClock.uptimeMillis(); Hold.ev(a, t, 0, q[0] + 90, q[1] + 90); ThemeShots.idle(700); Hold.ev(a, t, 1, q[0] + 90, q[1] + 90); ThemeShots.idle(600); eq("held: widgets", true, a.grid.editing); eq("same camera", false, Dash.rear); eq("page", false, a.dashScreen.showing()); a.setEditing(false);
        Dash.here = false; Dash.reverse(true); ThemeShots.idle(300); eq("reverse without it: page", false, a.dashScreen.showing()); Dash.reverse(false); ThemeShots.idle(9000);
        a.showSettings(true); a.openPage("Dashcam"); ThemeShots.idle(600); ThemeShots.shot(a, "d-page"); Dash.stop(); }
}
