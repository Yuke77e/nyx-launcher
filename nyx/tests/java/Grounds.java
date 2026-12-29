package dev.noir.launcher;
import android.app.Activity; import android.content.*; import android.graphics.*; import android.view.*;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import java.io.*;
/** The screens of the lens and shader themes with the ground left out, and what the chip is asked for: tools/ground draws it with Passes. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Grounds {
    static void write(Passes.State s, DataOutputStream o) throws IOException {
        o.writeInt(s.kind); o.writeInt(s.w); o.writeInt(s.h); o.writeInt(s.panes); o.writeInt(s.hues); o.writeFloat(s.time); o.writeFloat(s.speed); o.writeFloat(s.push); o.writeFloat(s.unit); o.writeBoolean(s.light); o.writeFloat(s.blur); o.writeFloat(s.keep);
        for (float[] v : new float[][] { s.bg, s.hue, s.pane, s.touch, s.sky }) for (float q : v) o.writeFloat(q); }
    static void dump(Passes.State s, String f) throws IOException { try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(f)))) { write(s, o); } }
    static void home(MainActivity a, String name) throws Exception {
        View root = ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0);
        root.setBackground(null); a.getWindow().setBackgroundDrawable(null);
        ThemeShots.frames(a, 2); Passes.State s = Backdrop.asked(); if (s == null) throw new AssertionError("no ground");
        dump(s, ThemeShots.OUT + name + ".state"); StringBuilder q = new StringBuilder("Grounds# " + name + " panes " + s.panes + " of " + Lens.panes().size() + ":"); for (Lens l : Lens.panes()) { View v = Lens.host(l); q.append(l.plain() ? "" : "-" + (l.bare ? "b" : "") + l.box.toShortString()).append(v == null ? "null " : v.isShown() + "/"); String why = ""; for (View x = v; x != null; x = x.getParent() instanceof View ? (View) x.getParent() : null) if (x.getAlpha() != 1 || x.getScaleX() != 1 || x.getRotationX() != 0) why += x.getClass().getSimpleName() + x.getAlpha() + "," + x.getScaleX() + " "; q.append(why); } java.nio.file.Files.write(java.nio.file.Paths.get(ThemeShots.OUT + name + ".txt"), q.toString().getBytes());
        ThemeShots.shot(a, name); }
    static Weather weather(int code) throws Exception { Weather w = ThemeShots.sample(code); w.code = code; if (code != 1) { java.util.Arrays.fill(w.hourCode, code); w.dayCode[0] = code; } if (code >= 71 && code < 80) w.temp = 1; return w; }
    static MainActivity open(String skin, boolean light) throws Exception {
        SharedPreferences p = ThemeShots.prefs(); Living.pretend = true; Living.broken = false; Intro.shown = true; MainActivity.settingsPage = null;
        p.edit().putString("tiles", ThemeShots.AT).putBoolean("intro", false).putString("theme", light ? "light" : "dark").putString("skin", skin).putString("weatherCache", Grounds.weather(code).encode()).putLong("weatherCacheAt", System.currentTimeMillis()).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); a.onWindowFocusChanged(true); ThemeShots.idle(2500); a.extras.hideSummary(); a.weatherFailed = false; return a; }
    static void two(String skin) throws Exception { for (int l = 0; l < 2; l++) home(open(skin, l == 1), "g-" + skin + (l == 1 ? "-light" : "-dark")); }
    /** where the chip can't be used Nyx carries on with the drawings; where it gave up twice it isn't tried */
    @Test public void fallback() throws Exception {
        for (String skin : new String[] { "mercure", "verre", "carbone" }) {
            SharedPreferences p = ThemeShots.prefs(); Living.pretend = false; Living.broken = false; Intro.shown = true;
            p.edit().putString("tiles", ThemeShots.AT).putBoolean("intro", false).putString("skin", skin).commit();
            MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); a.onWindowFocusChanged(true); ThemeShots.idle(1500); a.extras.hideSummary(); Backdrop.fallBack(); Living.broken = true;
            ThemeShots.shot(a, "fb-" + skin); a.showSettings(true); a.openPage("Apparence"); ThemeShots.shot(a, "fb-" + skin + "-set"); a.finish(); }
        SharedPreferences p = ThemeShots.prefs(); Living.broken = false; p.edit().putInt("livingTried", 2).commit(); Living.load(p); if (Living.on()) throw new AssertionError("tried again");
        Living.level(p, Living.NORMAL); if (!Living.on() || p.getInt("livingTried", 9) != 0) throw new AssertionError("asked for"); }
    @Test public void ripple() throws Exception {
        MainActivity a = open("lagon", false); a.prefs.edit().putBoolean("groundTouch", true).commit(); ThemeShots.frames(a, 2);
        if (!a.atHome() || !a.resumed || !Motion.ambient()) throw new AssertionError("home " + a.atHome() + " resumed " + a.resumed + " ambient " + Motion.ambient());
        Backdrop.touch(640, 480); ThemeShots.idle(280); View root = ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0); root.setBackground(null); a.getWindow().setBackgroundDrawable(null);
        Passes.State s = Backdrop.asked(); String t = java.util.Arrays.toString(s.touch); dump(s, ThemeShots.OUT + "g-ripple.state"); ThemeShots.shot(a, "g-ripple"); boolean any = false; for (float q : s.touch) any |= q > 0; if (!any) throw new AssertionError(t); }
    /** the ground softened and faded: at home, then by a finger in the settings */
    @Test public void worn() throws Exception {
        Object[][] q = { { "heritage", 100, 100 }, { "tokyo", 60, 45 }, { "atelier", 0, 30 }, { "nyx", 50, 50 } };
        for (int i = 0; i < q.length; i++) { MainActivity a = open((String) q[i][0], i == 2); a.prefs.edit().putInt(Ui.theme.key("groundBlur"), (Integer) q[i][1]).putInt(Ui.theme.key("groundKeep"), (Integer) q[i][2]).commit(); a.finish();
            MainActivity b = Robolectric.buildActivity(MainActivity.class).setup().visible().get(); b.onWindowFocusChanged(true); ThemeShots.idle(1500); b.extras.hideSummary();
            if (Backdrop.keep != (Integer) q[i][2] || Backdrop.blur != (Integer) q[i][1]) throw new AssertionError(q[i][0] + " " + Backdrop.keep + " " + Backdrop.blur);
            if (i < 3) home(b, "g-worn-" + q[i][0]); b.finish(); } }
    @Test public void slides() throws Exception {
        for (String id : new String[] { "tokyo", "digital", "rallye" }) { MainActivity a = open(id, id.equals("digital")); a.showSettings(true); a.openPage("Apparence"); ThemeShots.frames(a, 4);
            android.widget.ScrollView sv = (android.widget.ScrollView) a.settingsBody.getParent();
            for (String w : new String[] { "Motif du fond", "Opacité du fond", "Barre de lecture", "Horloge et compteurs" }) { android.widget.TextView l = Film.word(a.settingsBody, w); if (l == null) throw new AssertionError(id + " " + w);
                int[] at = new int[2], in = new int[2]; sv.scrollTo(0, 0); l.getLocationInWindow(at); sv.getLocationInWindow(in); sv.scrollTo(0, at[1] - in[1] - 60); ThemeShots.idle(400); ThemeShots.frames(a, 3); ThemeShots.shot(a, "sl-" + id + "-" + w.charAt(0)); }
            a.finish(); } }
    @Test public void heritage() throws Exception { two("heritage"); }
    @Test public void atelier() throws Exception { two("atelier"); }
    @Test public void digital() throws Exception { two("digital"); }
    @Test public void autoroute() throws Exception { two("autoroute"); }
    @Test public void tokyo() throws Exception { two("tokyo"); }
    @Test public void rallye() throws Exception { two("rallye"); }
    @Test public void projection() throws Exception { two("projection"); }
    @Test public void endurance() throws Exception { two("endurance"); }
    @Test public void stand() throws Exception { two("stand"); }
    @Test public void dtm() throws Exception { two("dtm"); }
    @Test public void arcade() throws Exception { two("arcade"); }
    @Test public void turbo() throws Exception { two("turbo"); }
    @Test public void fluo() throws Exception { two("fluo"); }
    @Test public void banc() throws Exception { two("banc"); }
    @Test public void electrique() throws Exception { two("electrique"); }
    @Test public void hifi() throws Exception { two("hifi"); }
    @Test public void studio() throws Exception { two("studio"); }
    @Test public void montre() throws Exception { two("montre"); }
    @Test public void cockpit() throws Exception { two("cockpit"); }
    @Test public void showroom() throws Exception { two("showroom"); }
    @Test public void hexagone() throws Exception { two("hexagone"); }
    @Test public void orbite() throws Exception { two("orbite"); }
    @Test public void console() throws Exception { two("console"); }
    @Test public void apex() throws Exception { two("apex"); }
    @Test public void sellerie() throws Exception { two("sellerie"); }
    @Test public void cocon() throws Exception { two("cocon"); }
    static final Object[][] SKY = { { "nuit", 22.5f, 0 }, { "matin", 8.9f, 1 }, { "midi", 13f, 2 }, { "soir", 17.1f, 1 }, { "gris", 14f, 3 }, { "pluie", 15f, 63 }, { "neige", 11f, 73 }, { "orage", 20f, 95 }, { "brume", 9.5f, 45 } };
    static void sky(int from, int to) throws Exception { for (int i = from; i < to; i++) for (int l = 0; l < 2; l++) { Heaven.at = (Float) SKY[i][1]; code = (Integer) SKY[i][2]; MainActivity a = open("ciel", l == 1); ThemeShots.idle(6000); if (a.weatherTile != null) a.weatherTile.show(0, Heaven.at); home(a, "g-ciel-" + SKY[i][0] + (l == 1 ? "-light" : "-dark")); } }
    static int code = 1;
    @Test public void ciel1() throws Exception { sky(0, 3); }
    @Test public void ciel2() throws Exception { sky(3, 6); }
    @Test public void ciel3() throws Exception { sky(6, 9); }
    @Test public void mercure() throws Exception { two("mercure"); }
    @Test public void sillage() throws Exception { two("sillage"); }
    @Test public void lagon() throws Exception { two("lagon"); }
    @Test public void zinc() throws Exception { two("zinc"); }
    @Test public void verre() throws Exception { two("verre"); }
    @Test public void aurore() throws Exception { two("aurore"); }
    @Test public void trame() throws Exception { two("trame"); }
    @Test public void galet() throws Exception { two("galet"); }
    @Test public void carbone() throws Exception { two("carbone"); }
    @Test public void metal() throws Exception { two("metal"); }
    @Test public void papier() throws Exception { two("papier"); }
}
