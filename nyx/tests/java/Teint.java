package dev.noir.launcher;
import android.content.*; import android.graphics.*; import android.view.*; import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import java.util.*;
import static dev.noir.launcher.ThemeShots.*;
/** The colours the user chooses: an accent alone and a free tint, in every theme. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Teint {
    static final String T = "car|0|0|2|4|\nweather|2|0|2|2|\nclock|4|0|2|2|\nmedia|2|2|3|2|\nvalues|5|2|2|2|speed,rpm,boost,water\nclock|6|0|1|2|\n";
    static Bitmap one(Theme t, String set, String value, boolean light) throws Exception {
        SharedPreferences p = prefs();
        SharedPreferences.Editor e = p.edit().putString("skin", t.id).putString("theme", light ? "light" : "dark").putString("tiles", T).putBoolean("intro", false).putString("weatherCache", sample(1).encode()).putLong("weatherCacheAt", System.currentTimeMillis());
        if (set != null) e.putString(t.key(set), value);
        e.commit();
        Intro.shown = true; MainActivity.settingsPage = null; Homes.page = 0;
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); idle(1500); a.extras.hideSummary(); a.lastWeather = sample(1);
        Obd.lastObd = System.currentTimeMillis(); Car.obd(108, 2650);
        android.media.session.MediaController mc = new android.media.session.MediaSession(a, "x").getController(); org.robolectric.shadows.ShadowMediaController sm = org.robolectric.Shadows.shadowOf(mc); sm.setPackageName("CarPlay");
        Bitmap art = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888); art.eraseColor(0xFFE2843A);
        sm.setMetadata(new android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Afterglow").putString("android.media.metadata.ARTIST", "Kora").putBitmap("android.media.metadata.ALBUM_ART", art).putLong("android.media.metadata.DURATION", 200000).build());
        sm.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(3, 184000, 1f, android.os.SystemClock.elapsedRealtime()).build()); a.controller = mc;
        a.renderMedia(); idle(1200);
        View v = a.getWindow().getDecorView(); Bitmap b = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        a.finish();
        return Bitmap.createScaledBitmap(b, 960, 540, true);
    }
    static void sheet(int from, int to, String set, String value, boolean light, String name) throws Exception {
        for (int i = from; i < Math.min(to, Theme.ALL.length); i++) {
            Bitmap b = one(Theme.ALL[i], set, value, light);
            try (java.io.OutputStream o = new java.io.FileOutputStream("target/shots/t-" + name + "-" + String.format("%02d", i) + "-" + Theme.ALL[i].id + ".jpg")) { b.compress(Bitmap.CompressFormat.JPEG, 90, o); }
        }
    }
    @Test public void accA() throws Exception { sheet(0, 8, "accent", "red", false, "acc"); }
    @Test public void accB() throws Exception { sheet(8, 16, "accent", "red", false, "acc"); }
    @Test public void accC() throws Exception { sheet(16, 24, "accent", "red", false, "acc"); }
    @Test public void accD() throws Exception { sheet(24, 40, "accent", "red", false, "acc"); }
    @Test public void tonA() throws Exception { sheet(0, 8, "tone", "free:0:1.00:0.00", false, "ton"); }
    @Test public void tonB() throws Exception { sheet(8, 16, "tone", "free:0:1.00:0.00", false, "ton"); }
    @Test public void tonC() throws Exception { sheet(16, 24, "tone", "free:0:1.00:0.00", false, "ton"); }
    @Test public void tonD() throws Exception { sheet(24, 40, "tone", "free:0:1.00:0.00", false, "ton"); }
    @Test public void acbA() throws Exception { sheet(0, 16, "accent", "blue", true, "acbL"); }
    @Test public void acbB() throws Exception { sheet(16, 40, "accent", "blue", true, "acbL"); }
    @Test public void toLA() throws Exception { sheet(0, 16, "tone", "free:0:1.00:0.00", true, "tonL"); }
    @Test public void toLB() throws Exception { sheet(16, 40, "tone", "free:0:1.00:0.00", true, "tonL"); }
    /** On a page nothing is given over to the chip, which draws under it. */
    @Test public void page() throws Exception {
        for (Theme t : Theme.ALL) if (t.lens) {
            SharedPreferences p = prefs(); Living.broken = false; Living.pretend = true;
            try {
                p.edit().putString("skin", t.id).putBoolean("intro", false).putString("weatherCache", sample(1).encode()).putLong("weatherCacheAt", System.currentTimeMillis()).commit();
                Intro.shown = true; MainActivity.settingsPage = null; Homes.page = 0;
                MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); idle(1500); a.extras.hideSummary(); frames(a, 3);
                int home = Backdrop.asked().panes;
                a.showSettings(true); idle(900); frames(a, 3);
                int page = Backdrop.asked().panes, on = 0;
                for (Lens l : Lens.panes()) { View h = Lens.host(l); if (l.onChip() && h != null && h.isShown() && inside(h, a.settings)) on++; }
                System.out.println("PAGES#" + t.id + " accueil " + home + " page " + page + " effaces " + on);
                if (home == 0 || on > 0) throw new AssertionError(t.id);
                a.finish();
            } finally { Living.pretend = false; Living.broken = true; }
        }
    }
    static boolean inside(View v, View in) { for (ViewParent q = v.getParent(); q != null; q = q.getParent()) if (q == in) return true; return false; }

    /** The settings of one theme, the accent chosen. */
    @Test public void reg() throws Exception {
        for (String id : new String[] { "projection", "lagon", "digital", "fluo" }) for (int k = 0; k < 2; k++) {
            SharedPreferences p = prefs(); Backdrop.atOnce = false; Theme t = null; for (Theme x : Theme.ALL) if (x.id.equals(id)) t = x;
            p.edit().putString("skin", id).putBoolean("intro", false).putString(t.key("accent"), "red").putString("carName", k == 0 ? "La Mercedes" : "").commit(); Intro.shown = true; Homes.page = 0; MainActivity.settingsPage = k == 0 ? "Apparence" : "Voiture";
            MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); idle(1000); a.extras.hideSummary(); a.showSettings(true); idle(400); MainActivity.settingsPage = k == 0 ? "Apparence" : "Voiture"; a.fillSettings(); idle(900);
            if (k == 0) { View s = a.settingsBody; while (!(s instanceof android.widget.ScrollView)) s = (View) s.getParent(); s.scrollTo(0, 60); idle(300); }
            View v = a.getWindow().getDecorView(); Bitmap b = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
            try (java.io.OutputStream o = new java.io.FileOutputStream("target/shots/reg-" + id + k + ".jpg")) { b.compress(Bitmap.CompressFormat.JPEG, 90, o); }
            a.finish(); MainActivity.settingsPage = null;
        }
    }
    /** LIVI: only the position the phone told; without it nothing. */
    @Test public void livi() throws Exception {
        SharedPreferences p = prefs(); p.edit().putString("tiles", T).putBoolean("intro", false).commit(); Intro.shown = true; MainActivity.settingsPage = null;
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); idle(1200);
        android.media.session.MediaController mc = new android.media.session.MediaSession(a, "x").getController(); org.robolectric.shadows.ShadowMediaController sm = org.robolectric.Shadows.shadowOf(mc); sm.setPackageName(MainActivity.LIVI);
        sm.setMetadata(new android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Afterglow").putLong("android.media.metadata.DURATION", 233000).build());
        sm.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(3, 233000, 1f, android.os.SystemClock.elapsedRealtime()).build()); a.controller = mc;
        a.renderMedia(); a.updateProgress(); if (a.mediaProgressRow.getVisibility() == View.VISIBLE) throw new AssertionError("no figure from the phone");
        LiviMedia.State s = new LiviMedia.State(); s.title = "Afterglow"; s.position = 61000; s.readAt = android.os.SystemClock.elapsedRealtime(); s.playing = false; LiviMedia.state = s;
        System.out.println("LIVI mediaOn " + a.livi.mediaOn() + " title " + a.mediaTitle.getText());
        a.updateProgress(); if (a.livi.mediaOn() && !"01:01".equals(a.mediaElapsed.getText().toString())) throw new AssertionError("" + a.mediaElapsed.getText());
        if (!a.livi.mediaOn()) throw new AssertionError("reading is off by default");
    }
    /** The picture of the dashcam in the frame of each theme, and the weather beside it. */
    @Test public void rims() throws Exception {
        Bitmap all = Bitmap.createBitmap(8 * 330, 4 * 200, Bitmap.Config.ARGB_8888); Canvas k = new Canvas(all);
        for (int i = 0; i < Theme.ALL.length; i++) { Theme t = Theme.ALL[i];
            SharedPreferences p = prefs(); p.edit().putString("skin", t.id).putString("tiles", "dash|0|0|2|2|\nweather|2|0|2|2|\nclock|4|0|2|2|\n").putInt(t.key("weatherLook"), Vista.LOOKS.length - 1).putBoolean("intro", false).putString("weatherCache", sample(1).encode()).putLong("weatherCacheAt", System.currentTimeMillis()).commit(); Intro.shown = true; MainActivity.settingsPage = null; Homes.page = 0;
            MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); idle(900); a.extras.hideSummary();
            View v = a.getWindow().getDecorView(); Bitmap b = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); v.draw(c);
            DashPane d = find(v); int[] at = new int[2]; d.getLocationInWindow(at);
            Outline o = new Outline(); d.getOutlineProvider().getOutline(d, o); Rect r = new Rect(); o.getRect(r);
            View f = (View) d.getParent(); c.save(); c.translate(at[0], at[1]); Paint q = new Paint(1); q.setShader(new LinearGradient(0, 0, 0, d.getHeight(), 0xFFB9A15A, 0xFF2B6FB0, Shader.TileMode.CLAMP));
            // the software canvas knows no outline: the tile again as the screen makes it
            if (f.getBackground() != null) f.getBackground().draw(c); c.drawRoundRect(new RectF(r), o.getRadius(), o.getRadius(), q); if (f.getForeground() != null) f.getForeground().draw(c); c.restore();
            float in = Ui.frame() == null ? 0 : Ui.frame().hold(d.getWidth(), d.getHeight()); if (r.left < in || r.right > d.getWidth() - in) throw new AssertionError(t.id);
            k.drawBitmap(b, new Rect(at[0] - 12, at[1] - 12, at[0] + 638, at[1] + 382), new Rect(i % 8 * 330, i / 8 * 200, i % 8 * 330 + 325, i / 8 * 200 + 195), null); a.finish();
        }
        try (java.io.OutputStream o = new java.io.FileOutputStream("target/shots/frames.png")) { all.compress(Bitmap.CompressFormat.PNG, 90, o); }
    }
    static DashPane find(View v) { if (v instanceof DashPane) return (DashPane) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { DashPane d = find(((ViewGroup) v).getChildAt(i)); if (d != null) return d; } return null; }
    /** How long a page of the settings takes to build, and that each holds what it held when all were built. */
    @Test public void quick() throws Exception {
        SharedPreferences p = prefs(); p.edit().putString("skin", "arcade").putBoolean("intro", false).putBoolean("dashOn", false).commit(); Intro.shown = true; MainActivity.settingsPage = null;
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); idle(900); a.showSettings(true); idle(300);
        MainActivity.settingsPage = "*"; a.fillSettings(); a.fillSettings(); long t = System.nanoTime(); a.fillSettings(); long all = System.nanoTime() - t; String whole = words(a.settingsBody);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String[] g : MainActivity.PAGES) { MainActivity.settingsPage = g[0]; a.fillSettings(); t = System.nanoTime(); a.fillSettings(); System.out.println("PAGES " + g[0] + " " + (System.nanoTime() - t) / 1000000 + " ms, tout " + all / 1000000 + " ms");
            for (String w : words(a.settingsBody).split("\n")) { seen.add(w); if (!whole.contains(w)) throw new AssertionError(g[0] + ": " + w); } }
        for (int k = 0; k < 3; k++) { t = System.nanoTime(); if (k == 0) ThemePicker.build(a); else if (k == 1) { FontPicker.build(a, true); FontPicker.build(a, false); } else GroundPicker.build(a); System.out.println("PAGES choix " + k + " " + (System.nanoTime() - t) / 1000000 + " ms"); }
        MainActivity.settingsPage = null; t = System.nanoTime(); a.fillSettings(); System.out.println("PAGES accueil " + (System.nanoTime() - t) / 1000000 + " ms");
        for (String w : whole.split("\n")) if (!seen.contains(w) && !w.startsWith("Nyx 3.")) throw new AssertionError("nowhere: " + w);
    }
    static View by(View v, String s) { if (v instanceof android.widget.TextView && s.contentEquals(((android.widget.TextView) v).getText())) return v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { View r = by(((ViewGroup) v).getChildAt(i), s); if (r != null) return r; } return null; }
    static String words(View v) { if (v.getVisibility() != View.VISIBLE) return ""; if (v instanceof android.widget.TextView) return ((android.widget.TextView) v).getText().toString().replace('\n', ' ') + "\n"; StringBuilder b = new StringBuilder(); if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) b.append(words(((ViewGroup) v).getChildAt(i))); return b.toString(); }
    /** The page Système, whatever the state of the launcher the unit came with. */
    @Test public void stock() throws Exception {
        String[] st = { "", "coupe", "actif", "origine", "essai", "echec" }; Bitmap all = Bitmap.createBitmap(3 * 640, 2 * 360, Bitmap.Config.ARGB_8888); Canvas k = new Canvas(all);
        SharedPreferences p = prefs(); p.edit().putString("skin", "carbone").putBoolean("intro", false).commit(); Intro.shown = true; MainActivity.settingsPage = null;
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); idle(900); a.extras.hideSummary(); a.showSettings(true); idle(300);
        for (int i = 0; i < st.length; i++) {
            org.robolectric.shadows.ShadowSystemProperties.override("debug.nyx.launcher", st[i]); a.openPage("Système"); idle(600); ((android.widget.ScrollView) a.settingsBody.getParent()).scrollTo(0, 2000); idle(200);
            View v = a.getWindow().getDecorView(); Bitmap b = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b)); k.drawBitmap(b, null, new Rect(i % 3 * 640, i / 3 * 360, i % 3 * 640 + 636, i / 3 * 360 + 356), new Paint(2));
            String w = words(a.settingsBody); System.out.println("PAGES " + st[i] + ": " + w.replace("\n", " | ")); if (!w.contains("Launcher d'origine")) throw new AssertionError(st[i]);
            if (i == 0) { ((android.widget.TextView) by(a.settingsBody, "Installer la coupure")).performClick(); idle(300); System.out.println("PAGES tape " + words(a.settingsBody).contains(Stock.COMMAND)); }
        }
        try (java.io.OutputStream o = new java.io.FileOutputStream("target/shots/stock.jpg")) { all.compress(Bitmap.CompressFormat.JPEG, 90, o); }
        org.robolectric.shadows.ShadowEnvironment.setExternalStorageState(android.os.Environment.MEDIA_MOUNTED); a.getExternalFilesDir(null).mkdirs(); Stock.unpack(a); System.out.println("PAGES dossier " + a.getExternalFilesDir(null)); java.io.File f = new java.io.File(a.getExternalFilesDir(null), "leger.sh"); try (java.io.InputStream in = a.getAssets().open("secours/leger.sh")) { System.out.println("PAGES asset " + in.available()); } catch (Exception e) { System.out.println("PAGES asset " + e + " " + java.util.Arrays.toString(a.getAssets().list("")) + java.util.Arrays.toString(a.getAssets().list("popups"))); } System.out.println("PAGES " + java.util.Arrays.toString(a.getExternalFilesDir(null).list())); for (int i = 0; i < 30 && !f.exists(); i++) Thread.sleep(100); System.out.println("PAGES script " + f.length()); if (f.length() < 8000) throw new AssertionError();
    }
    /** A freeze is written down, with what held it. */
    @Test public void stall() throws Exception {
        android.content.Context c = RuntimeEnvironment.getApplication(); java.io.File f = new java.io.File(c.getFilesDir(), "gels.txt"); f.delete(); Stall.start(c);
        java.lang.reflect.Method w = Stall.class.getDeclaredMethod("write", long.class, String.class), b = Stall.class.getDeclaredMethod("busy"); w.setAccessible(true); b.setAccessible(true);
        w.invoke(null, 6200L, b.invoke(null)); String s = Stall.read(); System.out.println("PAGES " + s.replace("\n", " / ")); if (!s.contains("6.2 s") || !s.contains("ui :")) throw new AssertionError(s);
        for (int i = 0; i < 40; i++) w.invoke(null, 2000L, "x\n"); if (Stall.read().length() > 6000) throw new AssertionError("long");
    }
}
