package dev.noir.launcher;
import android.graphics.*;
import android.view.View;
import org.junit.*; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
/** The weather of every theme: tiles and pages at several hours, under several skies. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Vues {
    static final Object[][] SKIES = { { 13f, 1 }, { 17f, 1 }, { 23f, 0 }, { 14f, 63 }, { 22f, 65 }, { 11f, 73 }, { 15f, 3 }, { 9f, 45 } };
    static Bitmap view(MainActivity a, boolean full, int w, int h, float hour, int code) throws Exception {
        WeatherView v = new WeatherView(a, full, null); a.lastWeather = ThemeShots.sample(code); a.lastWeather.code = code; java.util.Arrays.fill(a.lastWeather.hourCode, code);
        v.measure(View.MeasureSpec.makeMeasureSpec(w, 1 << 30), View.MeasureSpec.makeMeasureSpec(h, 1 << 30)); v.layout(0, 0, w, h); v.show(0, hour);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); c.drawColor(Ui.BG);
        long t = System.nanoTime(); for (int i = 0; i < 12; i++) v.draw(c); b.eraseColor(0); c.drawColor(Ui.BG); v.draw(c); Fix53.say("TIME " + Ui.theme.id + " " + w + " " + code + " " + (System.nanoTime() - t) / 13000000 + " ms"); return b;
    }
    static void save(Bitmap b, String n) throws Exception { try (java.io.FileOutputStream o = new java.io.FileOutputStream("target/shots/" + n + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } }
    void both(String id) throws Exception {
        for (int l = 0; l < 2; l++) {
            MainActivity a = Fix53.open(id, l == 1, 1); String n = "v-" + id + (l == 1 ? "L" : "");
            Bitmap s = Bitmap.createBitmap(4 * 325, 2 * 349, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(s); c.drawColor(Ui.BG);
            for (int i = 0; i < 8; i++) c.drawBitmap(view(a, false, 313, 337, (Float) SKIES[i][0], (Integer) SKIES[i][1]), 6 + i % 4 * 325, 6 + i / 4 * 349, null);
            save(s, n);
            s = Bitmap.createBitmap(1280, 720 + 180, Bitmap.Config.ARGB_8888); c = new Canvas(s); c.drawColor(Ui.BG); c.drawBitmap(view(a, true, 1280, 720, l == 0 ? 17f : 13f, 1), 0, 0, null);
            c.drawBitmap(view(a, false, 313, 164, 13f, 2), 8, 728, null); c.drawBitmap(view(a, false, 313, 164, 23f, 1), 330, 728, null); c.drawBitmap(view(a, false, 150, 164, 13f, 63), 652, 728, null); c.drawBitmap(view(a, false, 150, 164, 17f, 73), 812, 728, null);
            save(s, n + "-page"); a.finish();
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
    static double lum(int c) { double r = 0; int[] q = { c >> 16 & 255, c >> 8 & 255, c & 255 }; double[] k = { .2126, .7152, .0722 }; for (int i = 0; i < 3; i++) { double v = q[i] / 255.0; r += k[i] * (v <= .03928 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4)); } return r; }
    static double contrast(int a, int b) { double x = lum(a), y = lum(b); return (Math.max(x, y) + .05) / (Math.min(x, y) + .05); }
    /** the ground under the words, against their colour: every hour, every sky, every theme (without the words) */
    void words(String... ids) throws Exception {
        for (String id : ids) for (int l = 0; l < 2; l++) for (String tone : new String[] { "own", "bw" }) {
            android.content.SharedPreferences p = ThemeShots.prefs(); Theme t = null; for (Theme x : Theme.ALL) if (x.id.equals(id)) t = x; p.edit().putString(t.key("tone"), tone.equals("bw") ? Tone.KEYS[1] : Tone.OWN).commit();
            Ui.scale = 1; t.wear(p); int acc = t.accentColour(t.accent(p), l == 1);
            double worst = 99; String at = "";
            for (boolean full : new boolean[] { false, true }) for (int code : new int[] { 0, 2, 3, 45, 63, 73, 95 }) for (float h = 0; h < 24; h += full ? 3 : 1) {
                Landscape v = Vista.of(t, l == 1, acc, Vista.OWN); if (v instanceof Vista) ((Vista) v).page = full; int W = full ? 1280 : 313, H = full ? 720 : 337;
                v.set(W, H, h, 8.7f, 17.2f, code, full ? .68f : .72f, 1); Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); c.drawColor(t.palette(l == 1).card | 0xFF000000); v.draw(c, 20);
                int[][] boxes = full ? new int[][] { { 92, 40, 480, 170 }, { 1000, 30, 1230, 160 }, { 48, 560, 700, 690 }, { 780, 545, 1240, 690 } } : new int[][] { { 22, 20, 170, 82 }, { 190, 20, 290, 78 }, { 22, 250, 290, 325 } };
                for (int[] q : boxes) { // a tenth of the ground may be worse: a drop, a star
                    java.util.ArrayList<Double> all = new java.util.ArrayList<>(); for (int y = q[1]; y < q[3]; y += 3) for (int x = q[0]; x < q[2]; x += 3) all.add(contrast(b.getPixel(x, y), v.ink[Landscape.INK])); java.util.Collections.sort(all);
                    double w = all.get(all.size() / 10); if (w < worst) { worst = w; at = (full ? "page " : "tile ") + "h" + h + " code " + code + " box " + q[0] + "," + q[1]; } }
            }
            Fix53.say(String.format("WORDS %s%s %s worst %.1f %s", id, l == 1 ? "L" : "", tone, worst, at));
        }
    }
    @Test public void wordsA() throws Exception { words("nyx", "aurore"); }
    @Test public void wordsB() throws Exception { words("verre", "trame"); }
    @Test public void wordsC() throws Exception { words("galet", "carbone"); }
    @Test public void wordsE() throws Exception { words("mercure", "sillage"); }
    @Test public void wordsF() throws Exception { words("lagon", "zinc"); }
    @Test public void wordsG() throws Exception { words("apex", "sellerie"); }
    @Test public void wordsH() throws Exception { words("cocon", "ciel"); }
    @Test public void wordsI() throws Exception { words("heritage", "atelier"); }
    @Test public void wordsJ() throws Exception { words("digital", "autoroute"); }
    @Test public void wordsK() throws Exception { words("tokyo", "rallye"); }
    @Test public void wordsM() throws Exception { words("endurance", "stand"); }
    @Test public void wordsN() throws Exception { words("dtm", "arcade"); }
    @Test public void wordsO() throws Exception { words("turbo", "fluo"); }
    @Test public void wordsP() throws Exception { words("banc", "electrique"); }
    @Test public void wordsQ() throws Exception { words("hifi", "studio"); }
    @Test public void wordsR() throws Exception { words("montre", "cockpit"); }
    @Test public void wordsS() throws Exception { words("showroom", "hexagone"); }
    @Test public void wordsT() throws Exception { words("orbite", "console"); }
    @Test public void wordsU() throws Exception { words("fluo"); }
    @Test public void wordsL() throws Exception { words("projection"); }
    @Test public void wordsD() throws Exception { words("metal", "papier"); }
}
