package dev.noir.launcher;
import android.content.*; import android.graphics.*; import android.view.*; import android.widget.*; import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import java.util.*;
import static dev.noir.launcher.ThemeShots.*;
/** Walks through the views of every screen: texts cut, texts over each other, things outside their card, uneven margins. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Audit {
    static final Map<String, Set<String>> found = new TreeMap<>();
    static void note(String what, String where) { Set<String> s = found.get(what); if (s == null) found.put(what, s = new TreeSet<>()); s.add(where); }
    static final class T { TextView v; RectF ink; String s; View card; }
    static void walk(View v, float alpha, View card, boolean scroll, List<T> out, String where) {
        if (v.getVisibility() != View.VISIBLE || alpha * v.getAlpha() < 0.1f || v.getWidth() == 0 || v.getHeight() == 0) return;
        Rect seen = new Rect(); if (!v.getGlobalVisibleRect(seen)) return;
        if (v.getBackground() != null && v.getWidth() > 60 && !(v instanceof TextView)) card = v;
        if (v instanceof ScrollView || v instanceof HorizontalScrollView || v instanceof AbsListView) scroll = true;
        if (v instanceof TextView && ((TextView) v).getText().length() > 0 && ((TextView) v).getLayout() != null) {
            TextView t = (TextView) v; android.text.Layout l = t.getLayout(); String s = t.getText().toString().replace('\n', '|'); int[] at = new int[2]; t.getLocationInWindow(at);
            boolean cut = false; float left = 1e9f, right = 0;
            for (int i = 0; i < l.getLineCount(); i++) { if (l.getEllipsisCount(i) > 0) cut = true; left = Math.min(left, l.getLineLeft(i)); right = Math.max(right, l.getLineRight(i)); }
            if (cut) note("COUPE  \"" + s + "\"", where);
            int room = t.getHeight() - t.getCompoundPaddingTop() - t.getCompoundPaddingBottom();
            if (l.getHeight() > room + 1) note("HAUTEUR \"" + s + "\" " + l.getHeight() + ">" + room, where);
            if (!cut && right - left > t.getWidth() - t.getCompoundPaddingLeft() - t.getCompoundPaddingRight() + 1.5f) note("LARGEUR \"" + s + "\" " + (int) (right - left) + ">" + (t.getWidth() - t.getCompoundPaddingLeft() - t.getCompoundPaddingRight()), where);
            if (!scroll && (seen.width() < t.getWidth() - 1 || seen.height() < t.getHeight() - 1)) note("ROGNE  \"" + s + "\"", where);
            // the ink itself, line by line
            float x = at[0] + t.getTotalPaddingLeft() - t.getScrollX(), y = at[1] + t.getTotalPaddingTop();
            RectF ink = null; for (int i = 0; i < l.getLineCount(); i++) { Rect r = new Rect(); String line = l.getText().subSequence(l.getLineStart(i), l.getLineEnd(i)).toString(); l.getPaint().getTextBounds(line, 0, line.length(), r); if (r.isEmpty()) continue; RectF q = new RectF(x + l.getLineLeft(i), y + l.getLineBaseline(i) + r.top, x + Math.min(l.getLineRight(i), l.getLineLeft(i) + l.getWidth()), y + l.getLineBaseline(i) + r.bottom); if (ink == null) ink = q; else ink.union(q); }
            if (ink != null && ink.intersect(new RectF(seen))) { T e = new T(); e.v = t; e.ink = ink; e.s = s; e.card = card; out.add(e);
                Drawable: { android.graphics.drawable.Drawable b = t.getBackground(); if (b == null || t.getGravity() == 0) break Drawable; float up = ink.top - at[1], down = at[1] + t.getHeight() - ink.bottom, le = ink.left - at[0], ri = at[0] + t.getWidth() - ink.right;
                    if (Math.abs(le - ri) > 5 && le < 60 && ri < 60) note("BOUTON DECENTRE \"" + s + "\" g" + Math.round(le) + " d" + Math.round(ri), where); if (le < 5 || ri < 5) note("BOUTON SERRE \"" + s + "\" g" + Math.round(le) + " d" + Math.round(ri), where); } }
        }
        if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i), alpha * v.getAlpha(), card, scroll, out, where); }
    }
    static View top(MainActivity a) { return a.getWindow().getDecorView(); }
    static void look(MainActivity a, View root, String where) {
        List<T> l = new ArrayList<>(); walk(root, 1, null, false, l, where);
        for (int i = 0; i < l.size(); i++) { T p = l.get(i);
            for (int j = i + 1; j < l.size(); j++) { T q = l.get(j); RectF r = new RectF(p.ink); if (r.intersect(q.ink) && r.width() > 1.5f && r.height() > 1.5f) note("SUR    \"" + p.s + "\" / \"" + q.s + "\" " + Math.round(r.width()) + "x" + Math.round(r.height()), where);
                else if (Math.abs(p.ink.centerY() - q.ink.centerY()) < 6 && p.card == q.card) { float gap = Math.max(q.ink.left - p.ink.right, p.ink.left - q.ink.right); if (gap >= 0 && gap < 5) note("COLLE  \"" + p.s + "\" / \"" + q.s + "\" " + Math.round(gap), where); } }
            if (p.card != null) { int[] at = new int[2]; p.card.getLocationInWindow(at); float e = Math.min(Math.min(p.ink.left - at[0], at[0] + p.card.getWidth() - p.ink.right), Math.min(p.ink.top - at[1], at[1] + p.card.getHeight() - p.ink.bottom)); if (e < 5 && p.card.getHeight() < 700) note("BORD   \"" + p.s + "\" " + Math.round(e), where); } }
    }
    static final String[] LAYOUTS = { TILES,
        "values|0|0|2|1|speed,rpm\nvalues|2|0|2|2|speed,rpm,water,fuel\nvalues|4|0|3|1|boost,rpm,load\nvalues|4|1|1|1|speed\nvalues|5|1|2|1|water,fuel\nlasttrip|0|1|2|1|km,time\nfills|0|2|3|2|\nlasttrip|3|2|4|2|km,time,avg,fuel,curve\n",
        "clock|0|0|3|1|\nclock|3|0|3|2|\ncompass|6|0|1|1|\nchrono|0|1|2|1|0\nessai|0|2|3|2|\nchrono|3|2|2|2|0\nfills|5|2|2|1|\napp|5|3|1|1|\napp|6|3|1|1|\n",
        "media|0|0|3|1|\nmedia|3|0|2|2|\nmedia|5|0|2|2|\nmedia|0|1|3|2|\nnav|3|2|2|2|\nlivi|5|2|2|2|\ncar|0|3|3|1|\n", "car|0|0|3|2|\ncar|3|0|2|2|\ncar|5|0|2|1|\nnav|5|1|2|1|\nlivi|0|2|3|1|\nlivi|3|2|4|2|\nnav|0|3|3|1|\n" };
    static void all(String skin, boolean light, String tag, Object... kv) throws Exception {
        SharedPreferences p = prefs(); SharedPreferences.Editor e = p.edit().putString("skin", skin).putString("theme", light ? "light" : "dark").putString("tiles", TILES).putBoolean("intro", false).putString("weatherCache", sample(1).encode()).putLong("weatherCacheAt", System.currentTimeMillis());
        org.json.JSONArray cv = new org.json.JSONArray(); for (int i = 0; i < 90; i++) cv.put(Math.max(0, 55 + 45 * Math.sin(i / 7.0))); long now = System.currentTimeMillis() - 5 * 3600_000L; e.putString("journal", new org.json.JSONArray().put(new org.json.JSONObject().put("start", now - 71 * 60000).put("end", now).put("km", 123.4).put("ms", 71 * 60000L).put("max", 132).put("fuel", 7.42).put("curve", cv)).toString()).commit();
        for (int i = 0; i < kv.length; i += 2) { if (kv[i + 1] instanceof Integer) p.edit().putInt((String) kv[i], (Integer) kv[i + 1]).commit(); else p.edit().putString((String) kv[i], (String) kv[i + 1]).commit(); }
        Intro.shown = true; MainActivity.settingsPage = null; Homes.page = 0;
        org.robolectric.android.controller.ActivityController<MainActivity> ac = Robolectric.buildActivity(MainActivity.class).setup(); MainActivity a = ac.get(); ac.visible(); a.onWindowFocusChanged(true); idle(1500); a.extras.hideSummary(); a.lastWeather = sample(1);
        Obd.lastObd = System.currentTimeMillis(); Car.obd(108, 2650);
        android.media.session.MediaController mc = new android.media.session.MediaSession(a, "x").getController(); org.robolectric.shadows.ShadowMediaController sm = org.robolectric.Shadows.shadowOf(mc); sm.setPackageName("CarPlay");
        sm.setMetadata(new android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Afterglow").putString("android.media.metadata.ARTIST", "Kora").putString("android.media.metadata.ALBUM", "Daylight").putLong("android.media.metadata.DURATION", 222000).build());
        sm.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(3, 92000, 1f, android.os.SystemClock.elapsedRealtime()).build()); a.controller = mc;
        String w = tag;
        for (int i = 0; i < LAYOUTS.length; i++) { p.edit().putString("tiles", LAYOUTS[i]).commit(); a.loadTiles(); a.renderTiles(); a.renderMedia(); Obd.lastObd = System.currentTimeMillis(); idle(900); look(a, top(a), w + ":accueil" + i); if (SHOTS) shot(a, "au-" + tag + "-h" + i); }
        a.gearMenu(described(top(a), "Voiture et réglages")); idle(400); look(a, a.menuLayer, w + ":engrenage"); a.onBackPressed(); idle(300);
        a.addTileMenu(a.grid); idle(400); if (a.menuLayer != null) { look(a, a.menuLayer, w + ":ajouter"); a.onBackPressed(); idle(300); }
        a.showDrawer(true); idle(400); look(a, a.drawer, w + ":tiroir"); a.showDrawer(false); idle(300);
        a.showSettings(true); idle(400); look(a, a.settings, w + ":reglages"); if (SHOTS) shot(a, "au-" + tag + "-set");
        for (String s : PAGES) { a.openPage(s); idle(400); View body = a.settingsBody; look(a, a.settings, w + ":" + s); ScrollView sv = (ScrollView) body.getParent(); int far = body.getHeight() - sv.getHeight(); for (int y = 560; y < far + 560 && far > 0; y += 560) { sv.scrollTo(0, Math.min(far, y)); idle(60); look(a, a.settings, w + ":" + s); } }
        a.showSettings(false); idle(300);
        a.showCar(true); for (int i = 0; i < 6; i++) { a.selectCarTab(i); idle(600); look(a, a.carPanel, w + ":voiture" + i); if (SHOTS) shot(a, "au-" + tag + "-c" + i); } a.showCar(false); idle(300);
        a.diag.show(); idle(500); look(a, top(a), w + ":diagnostic"); a.diag.hide(); idle(200);
        a.nowScreen.show(); idle(400); look(a, top(a), w + ":lecture"); a.nowScreen.hide();
        ac.pause().stop().destroy();
    }
    static final String[] PAGES = { "Apparence", "Accueil et nuit", "CarPlay", "Dashcam", "Voiture", "Voiture 3D", "Trajets", "Alertes", "Applications", "Système" };
    static final boolean SHOTS = !"0".equals(System.getenv("SHOTS"));
    static void run(String... skins) throws Exception { for (String s : skins) { all(s, false, s); all(s, true, s + "L"); } out(skins[0]); }
    static void out(String name) throws Exception { StringBuilder o = new StringBuilder(); for (Map.Entry<String, Set<String>> e : found.entrySet()) o.append(e.getKey()).append("  <- ").append(e.getValue()).append('\n'); try (java.io.FileWriter f = new java.io.FileWriter("target/shots/audit-" + name + ".txt")) { f.write(o.toString()); } }
    @Test public void a() throws Exception { run("nyx", "aurore"); }
    @Test public void b() throws Exception { run("verre", "trame"); }
    @Test public void c() throws Exception { run("galet", "carbone"); }
    @Test public void g() throws Exception { run("mercure", "sillage"); }
    @Test public void i() throws Exception { run("apex", "sellerie"); }
    @Test public void j() throws Exception { run("cocon", "ciel"); }
    @Test public void k() throws Exception { run("heritage", "atelier"); }
    @Test public void l() throws Exception { run("digital", "autoroute"); }
    @Test public void m() throws Exception { run("tokyo", "rallye"); }
    @Test public void o() throws Exception { run("endurance"); }
    @Test public void p() throws Exception { run("stand"); }
    @Test public void q() throws Exception { run("dtm"); }
    @Test public void r() throws Exception { run("arcade"); }
    @Test public void s() throws Exception { run("turbo"); }
    @Test public void t() throws Exception { run("fluo"); }
    @Test public void u() throws Exception { run("banc"); }
    @Test public void v() throws Exception { run("electrique"); }
    @Test public void w1() throws Exception { run("hifi"); }
    @Test public void w2() throws Exception { run("studio"); }
    @Test public void w3() throws Exception { run("montre"); }
    @Test public void w4() throws Exception { run("cockpit"); }
    @Test public void w5() throws Exception { run("digital"); }
    @Test public void w6() throws Exception { run("sellerie"); }
    @Test public void w7() throws Exception { run("trame"); }
    @Test public void y1() throws Exception { run("showroom"); }
    @Test public void y2() throws Exception { run("hexagone"); }
    @Test public void y3() throws Exception { run("orbite"); }
    @Test public void y4() throws Exception { run("console"); }
    @Test public void n() throws Exception { run("projection"); }
    @Test public void h() throws Exception { run("lagon", "zinc"); }
    @Test public void d() throws Exception { run("metal", "papier"); }
    /** the user's own fonts and sizes, at their widest */
    @Test public void e() throws Exception { all("nyx", false, "nyxMono", "figures", "mono", "texts", "mono", "size", 2, "caps", 1); all("papier", true, "papSaira", "figures@papier", "saira", "texts@papier", "newsreader", "size@papier", 0); out("own1"); }
    @Test public void f() throws Exception { all("metal", false, "metDoto", "figures@metal", "doto", "texts@metal", "grotesk", "size@metal", 2, "stroke@metal", 2, "buttons@metal", 0); all("verre", false, "verNews", "figures@verre", "newsreader", "texts@verre", "geist", "size@verre", 2, "veil@verre", 3, "caps@verre", 1); out("own2"); }
    /** An accent of one's own, on every screen. */
    @Test public void x1() throws Exception { all("projection", false, "xproj", "accent@projection", "red"); all("atelier", false, "xatel", "tone@atelier", "bw", "accent@atelier", "red"); out("x1"); }
    @Test public void x2() throws Exception { all("digital", false, "xdigi", "accent@digital", "violet"); all("lagon", true, "xlagL", "accent@lagon", "red"); out("x2"); }
    @Test public void x3() throws Exception { all("apex", false, "xapex", "accent@apex", "green"); all("autoroute", false, "xauto", "accent@autoroute", "white"); out("x3"); }
    @Test public void x4() throws Exception { all("fluo", true, "xfluL", "accent@fluo", "amber"); all("tokyo", false, "xtoky", "tone@tokyo", "free:0:1.00:0.00"); out("x4"); }
}
