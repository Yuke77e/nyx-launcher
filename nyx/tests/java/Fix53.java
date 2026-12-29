package dev.noir.launcher;
import android.app.Activity; import android.content.*; import android.graphics.*; import android.view.*;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
import java.io.*;
/** faults seen on the unit: weather late at night, edges of picture tiles, home showing through pages */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Fix53 {
    static final String TILES = "car|0|0|3|3|\nweather|3|0|2|2|\ndash|5|0|2|2|\nclock|3|2|2|1|\nvalues|5|2|2|1|boost,intake\nmedia|3|3|4|1|\nweather|0|3|2|1|\n";
    static MainActivity open(String skin, boolean light, int code, Object... more) throws Exception {
        SharedPreferences p = ThemeShots.prefs(); Theme t = null; for (Theme x : Theme.ALL) if (x.id.equals(skin)) t = x;
        SharedPreferences.Editor e = p.edit().putString("skin", skin).putString("theme", light ? "light" : "dark").putString("tiles", TILES).putBoolean("intro", false).putInt(t.key("weatherLook"), 0)
            .putString("weatherCache", ThemeShots.sample(code).encode()).putLong("weatherCacheAt", System.currentTimeMillis());
        for (int i = 0; i < more.length; i += 2) { if (more[i + 1] instanceof Integer) e.putInt(t.key((String) more[i]), (Integer) more[i + 1]); else e.putBoolean((String) more[i], (Boolean) more[i + 1]); }
        e.commit(); Intro.shown = true; MainActivity.settingsPage = null;
        org.robolectric.android.controller.ActivityController<MainActivity> ac = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = ac.get(); ac.visible(); a.onWindowFocusChanged(true); ThemeShots.idle(1500); a.extras.hideSummary(); a.lastWeather = ThemeShots.sample(code); ThemeShots.frames(a, 4); return a;
    }
    void both(String id) throws Exception {
        for (int l = 0; l < 2; l++) {
            MainActivity a = open(id, l == 1, 1); String n = "f-" + id + (l == 1 ? "L" : "");
            ThemeShots.shot(a, n + "-home");
            int[] at = new int[2]; a.carTile3d.getLocationOnScreen(at); say("CAR " + n + " " + at[0] + " " + at[1] + " " + a.carTile3d.getWidth() + " " + a.carTile3d.getHeight() + " " + java.util.Arrays.toString(Ui.DISC) + java.util.Arrays.toString(Ui.RING) + " fragile " + a.carTile3d.fragile());
            // deep night, clear and nearly clear, for as many pictures as a minute on the page takes
            a.weatherScreen.show(); ThemeShots.idle(500);
            for (int c : new int[] { 1, 0 }) { a.lastWeather = ThemeShots.sample(c); a.lastWeather.code = c; java.util.Arrays.fill(a.lastWeather.hourCode, c); a.weatherScreen.view.show(0, 23f); ThemeShots.frames(a, 60); ThemeShots.shot(a, n + "-night" + c); }
            int[] k = Landscape.colours(23, 8.7f, 17.2f, 1); if (k[Landscape.TOP] != 0xFF0B1330) throw new AssertionError("night " + Integer.toHexString(k[Landscape.TOP]));
            a.finish();
        }
    }
    @Test public void nyx() throws Exception { both("nyx"); }
    @Test public void aurore() throws Exception { both("aurore"); }
    @Test public void verre() throws Exception { both("verre"); }
    @Test public void trame() throws Exception { both("trame"); }
    @Test public void galet() throws Exception { both("galet"); }
    @Test public void carbone() throws Exception { both("carbone"); }
    @Test public void metal() throws Exception { both("metal"); }
    @Test public void mercure() throws Exception { both("mercure"); }
    @Test public void sillage() throws Exception { both("sillage"); }
    @Test public void lagon() throws Exception { both("lagon"); }
    @Test public void heritage() throws Exception { both("heritage"); }
    @Test public void atelier() throws Exception { both("atelier"); }
    @Test public void digital() throws Exception { both("digital"); }
    @Test public void autoroute() throws Exception { both("autoroute"); }
    @Test public void tokyo() throws Exception { both("tokyo"); }
    @Test public void rallye() throws Exception { both("rallye"); }
    @Test public void projection() throws Exception { both("projection"); }
    @Test public void endurance() throws Exception { both("endurance"); }
    @Test public void stand() throws Exception { both("stand"); }
    @Test public void dtm() throws Exception { both("dtm"); }
    @Test public void arcade() throws Exception { both("arcade"); }
    @Test public void turbo() throws Exception { both("turbo"); }
    @Test public void fluo() throws Exception { both("fluo"); }
    @Test public void banc() throws Exception { both("banc"); }
    @Test public void electrique() throws Exception { both("electrique"); }
    @Test public void hifi() throws Exception { both("hifi"); }
    @Test public void studio() throws Exception { both("studio"); }
    @Test public void montre() throws Exception { both("montre"); }
    @Test public void cockpit() throws Exception { both("cockpit"); }
    @Test public void showroom() throws Exception { both("showroom"); }
    @Test public void hexagone() throws Exception { both("hexagone"); }
    @Test public void orbite() throws Exception { both("orbite"); }
    @Test public void console() throws Exception { both("console"); }
    @Test public void apex() throws Exception { both("apex"); }
    @Test public void sellerie() throws Exception { both("sellerie"); }
    @Test public void cocon() throws Exception { both("cocon"); }
    @Test public void ciel() throws Exception { both("ciel"); }
    @Test public void zinc() throws Exception { both("zinc"); }
    @Test public void papier() throws Exception { both("papier"); }
    static synchronized void say(String t) { try (FileWriter w = new FileWriter("target/shots/fix53.txt", true)) { w.write(t + "\n"); } catch (IOException e) { } }
    static boolean hidden(View v) { return v.getClipBounds() != null && v.getClipBounds().isEmpty(); }
    /** nothing of the home is drawn under a whole page, everything is back once it is closed, menus still let it show */
    @Test public void pages() throws Exception {
        for (String id : new String[] { "nyx", "aurore", "verre", "carbone", "papier" }) for (int l = 0; l < 2; l++) {
            MainActivity a = open(id, l == 1, 1); ViewGroup root = (ViewGroup) ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0); View home = (View) a.grid.getParent().getParent();
            Runnable[] in = { () -> a.showSettings(true), () -> a.showDrawer(true), () -> a.showCar(true), () -> a.weatherScreen.show(), () -> a.diag.show(), () -> a.night.show(false), () -> a.nowScreen.show(), () -> a.dashScreen.show(), () -> a.navScreen.show() };
            Runnable[] out = { () -> a.showSettings(false), () -> a.showDrawer(false), () -> a.showCar(false), () -> a.weatherScreen.hide(), () -> a.diag.hide(), () -> a.night.hide(), () -> a.nowScreen.hide(), () -> a.dashScreen.hide(), () -> a.navScreen.hide() };
            if (hidden(home) || hidden(root)) throw new AssertionError("hidden at start");
            for (int i = 0; i < in.length; i++) {
                in[i].run(); ThemeShots.idle(1500); ThemeShots.frames(a, 3);
                if (!hidden(home) && !hidden(root)) say("SHOWS " + id + l + " page " + i);
                out[i].run(); ThemeShots.idle(1500); ThemeShots.frames(a, 3);
                if (hidden(home) || hidden(root)) throw new AssertionError(id + " page " + i + " leaves the home hidden");
            }
            a.showMenu(a.grid, "Nyx", new String[] { "Un", "Deux" }, null); ThemeShots.idle(500); ThemeShots.frames(a, 2); if (hidden(home) || hidden(root)) throw new AssertionError("menu");
            a.onBackPressed(); a.finish();
        }
    }
    /** the screen's level, at the top of the settings: a finger along the bar, then back to the unit's own */
    @Test public void light() throws Exception {
        String[] ids = { "nyx", "aurore", "verre", "trame", "galet", "carbone", "metal", "papier" };
        for (int i = 0; i < ids.length; i++) {
            CAN(false);
            MainActivity a = open(ids[i], i % 2 == 1, 1); a.showSettings(true); ThemeShots.frames(a, 3);
            slide(a); float now = a.getWindow().getAttributes().screenBrightness; if (Math.abs(now - 0.44f) > 0.02f) throw new AssertionError(ids[i] + " " + now);
            if (a.prefs.getInt("backlight", -1) != 44) throw new AssertionError("kept");
            ThemeShots.shot(a, "l-" + ids[i]);
            Film.word(a.settingsBody, "Celle du poste").performClick(); if (a.getWindow().getAttributes().screenBrightness != -1f || a.prefs.contains("backlight")) throw new AssertionError("unit");
            slide(a);
            // Android asked from the button, then allows it: the level goes to the whole unit, Nyx's own window lets go
            Film.word(a.settingsBody, "Aussi hors de Nyx").performClick(); CAN(true); Backlight.back(a); ThemeShots.frames(a, 2);
            if (a.getWindow().getAttributes().screenBrightness != -1f) throw new AssertionError("window kept its own");
            int unit = android.provider.Settings.System.getInt(a.getContentResolver(), "screen_brightness", -1); if (Math.abs(unit - 112) > 2) throw new AssertionError("system " + unit);
            if (i == 5) ThemeShots.shot(a, "l-all");
            a.openPage("Voiture 3D"); ThemeShots.frames(a, 3); if (i == 5) ThemeShots.shot(a, "l-3d");
            a.finish();
        }
    }
    static void CAN(boolean yes) {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication(); android.app.AppOpsManager o = (android.app.AppOpsManager) c.getSystemService("appops");
        org.robolectric.Shadows.shadowOf(o).setMode("android:write_settings", android.os.Process.myUid(), c.getPackageName(), yes ? 0 : 2);
        if (Backlight.everywhere(c) != yes) throw new AssertionError("canWrite " + yes);
    }
    static void slide(MainActivity a) throws Exception {
        View bar = ThemeShots.described(a.settings, "Luminosité"); int[] at = new int[2]; bar.getLocationOnScreen(at); float w = bar.getWidth(), y = at[1] + bar.getHeight() / 2f;
        ThemeShots.finger(a, at[0] + w * 0.8f, at[0] + w * 0.4f, y); ThemeShots.frames(a, 2);
    }
    /** each look of the 3D car's card: plain where the card is, see-through elsewhere */
    @Test public void ground() throws Exception {
        MainActivity a = open("nyx", false, 1); if (!a.carTile3d.fragile() || !a.car3d.fragile()) throw new AssertionError("nyx plain"); a.finish();
        a = open("carbone", false, 1, "clear3d", false); if (!a.carTile3d.fragile()) throw new AssertionError("plain asked for"); ThemeShots.shot(a, "g-plain"); a.finish();
        a = open("carbone", false, 1, "veil", 3); if (a.carTile3d.fragile()) throw new AssertionError("light veil"); ThemeShots.shot(a, "g-veil"); a.showCar(true); ThemeShots.idle(600); ThemeShots.frames(a, 2); a.showCar(false); ThemeShots.idle(600); ThemeShots.frames(a, 2);
        if (a.carTile3d.getVisibility() != View.VISIBLE) throw new AssertionError("car gone after its page"); a.finish();
        a = open("nyx", false, 1, "backdrop", 0); if (a.carTile3d.fragile()) throw new AssertionError("nyx over a picture"); a.finish();
    }
}
