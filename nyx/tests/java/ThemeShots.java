package dev.noir.launcher;
import android.app.Activity; import android.content.*; import android.graphics.*; import android.os.Looper; import android.view.View;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
import java.io.*; import java.time.Duration; import static org.robolectric.Shadows.shadowOf;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ThemeShots {
    static final String OUT = "target/shots/";
    static void idle(long ms) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); }
    static void shot(Activity a, String name) throws Exception {
        idle(600); View v = a.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (OutputStream o = new FileOutputStream(OUT + name + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
    static final String TILES = "clock|0|0|2|2|\nweather|2|0|2|2|\nmedia|4|0|3|2|\nvalues|0|2|3|1|boost,rpm,load\nfills|3|2|2|2|\nlasttrip|5|2|2|2|\nbig|0|3|2|1|k=clock\nchrono|2|3|1|1|0\n";
    static void tour(String tag, SharedPreferences p) throws Exception {
        p.edit().putString("tiles", TILES).putBoolean("intro", false).commit();
        Intro.shown = true; MainActivity.settingsPage = null;
        org.robolectric.android.controller.ActivityController<MainActivity> ac = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = ac.get(); ac.visible(); a.onWindowFocusChanged(true); idle(2500); a.extras.hideSummary();
        shot(a, tag + "-home");
        a.setEditing(true); shot(a, tag + "-edit"); a.setEditing(false);
        a.showMenu(a.grid, "Nyx", new String[] { "Un", "Deux", "Trois" }, null); shot(a, tag + "-menu"); a.onBackPressed();
        if (a.menuLayer != null) { ((android.view.ViewGroup) a.menuLayer.getParent()).removeView(a.menuLayer); a.menuLayer = null; }
        a.gearMenu(described(a.getWindow().getDecorView(), "Voiture et réglages")); shot(a, tag + "-gear"); a.onBackPressed(); if (a.menuLayer != null) throw new AssertionError("menu");
        a.showDrawer(true); shot(a, tag + "-drawer"); a.showDrawer(false);
        a.showSettings(true); shot(a, tag + "-set0");
        for (String s : new String[] { "Apparence", "Alertes", "Voiture 3D" }) { a.openPage(s); shot(a, tag + "-set-" + s.replace(" ", "")); }
        a.showSettings(false);
        for (int i = 1; i < 6; i++) { a.showCar(true); a.selectCarTab(i); idle(500); shot(a, tag + "-car" + i); }
        a.showCar(false);
        ac.pause().stop().destroy();
    }
    static SharedPreferences prefs() { Living.broken = true; Backdrop.atOnce = true; SharedPreferences p = RuntimeEnvironment.getApplication().getSharedPreferences("noir", 0); p.edit().clear().commit(); return p; }
    @Test public void dark() throws Exception { tour("dark", prefs()); }
    @Test public void light() throws Exception { SharedPreferences p = prefs(); p.edit().putString("theme", "light").putString("accent", "blue").putInt("cardStyle", 1).putInt("corners", 2).putInt("gap", 30).commit(); tour("light", p); }
    /** a loud theme, only here: whatever keeps a Nyx colour, font or corner shows up */
    static Theme loud() {
        Theme t = new Theme("loud", "Essai"); t.radii = new int[] { 0, 6, 12 }; t.pillRadius = 6; t.roundness = 0.2f; t.corners = 0; t.gap = 8; t.cardStyle = 1; t.labelCaps = false; t.labelSpacing = 0;
        t.fonts = new String[] { "Fredoka-600.ttf", "Fredoka-600.ttf", "Fredoka-600.ttf", "Fredoka-600.ttf", "Fredoka-600.ttf" };
        for (Theme.Palette p : new Theme.Palette[] { t.dark, t.light }) {
            p.bg = 0xFF102040; p.card = p.cardFilled = p.cardTint = 0xFF1B3A6B; p.cardEdge = p.pillEdge = p.menuEdge = 0xFF3C78C8; p.text = p.bright = 0xFFFFE9A0; p.text2 = 0xFF8FD0B0; p.text3 = p.album = 0xFF5F9080;
            p.artBg = p.track = 0xFF0C5050; p.menuBg = p.selected = 0xFF274F90; p.ripple = 0x33FFFFFF; p.scrim = 0x99001020; p.editVeil = 0x88001020; p.accent = 0xFFFF6A00; p.disc = p.ring = new float[] { .1f, .2f, .4f };
        }
        return t;
    }
    @Test public void other() throws Exception {
        Theme.ALL = new Theme[] { Theme.NYX, loud() };
        try { SharedPreferences p = prefs(); p.edit().putString("skin", "loud").commit(); tour("loud", p); } finally { Theme.ALL = ALL; }
    }
    static final Theme[] ALL = Theme.ALL;
    static void frames(Activity a, int n) { View v = a.getWindow().getDecorView(); Bitmap b = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); for (int i = 0; i < n; i++) { idle(33); v.draw(c); } }
    static Weather sample(int code) {
        Weather w = new Weather(); w.temp = 7; w.min = 2; w.max = 11; w.wind = 14; w.code = code; w.city = "Paris";
        w.date = new java.text.SimpleDateFormat("yyyy-MM-dd").format(new java.util.Date());
        w.hourTemp = new float[168]; w.hourRain = new float[168]; w.hourWind = new float[168]; w.hourCode = new int[168];
        int[] dc = { 1, 63, 3, 73, 95, 0, 2 };
        w.dayMin = new float[] { 2, 4, 3, -2, 5, 1, 2 }; w.dayMax = new float[] { 11, 12, 9, 2, 13, 8, 10 };
        for (int i = 0; i < 168; i++) { float q = (float) (0.5 - 0.5 * Math.cos((i % 24 - 3) / 24.0 * 2 * Math.PI)); w.hourTemp[i] = w.dayMin[i / 24] + (w.dayMax[i / 24] - w.dayMin[i / 24]) * q; w.hourRain[i] = dc[i / 24] > 50 ? 80 : 10; w.hourWind[i] = 12 + i % 9; w.hourCode[i] = dc[i / 24]; }
        w.dayCode = dc; w.dayRain = new float[7];
        w.rise = new float[7]; w.set = new float[7]; java.util.Arrays.fill(w.rise, 8.7f); java.util.Arrays.fill(w.set, 17.2f);
        return Weather.decode(w.encode());
    }
    static final String AT = "clock|0|0|2|2|\nweather|2|0|2|2|\nmedia|4|0|3|2|\nvalues|0|2|3|1|boost,rpm,load\nfills|3|2|2|2|\nlasttrip|5|2|2|2|\nbig|0|3|2|1|k=clock\nchrono|2|3|1|1|0\n";
    static void aurore(String tag, SharedPreferences p) throws Exception { full(tag, "aurore", p); }
    static void full(String tag, String skin, SharedPreferences p) throws Exception {
        p.edit().putString("skin", skin).putString("weatherCache", sample(1).encode()).putLong("weatherCacheAt", System.currentTimeMillis()).commit();
        tour(tag, p);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); idle(2500); a.extras.hideSummary(); a.weatherFailed = false;
        a.lastWeather = sample(1);
        int[] c = { 1, 63 };
        a.weatherScreen.show(); idle(500);
        WeatherView v = a.weatherScreen.view;
        v.show(0, 16.8f); frames(a, 12); shot(a, tag + "-w1"); v.show(3, 13); frames(a, 12); shot(a, tag + "-w2"); v.show(1, 22); frames(a, 12); shot(a, tag + "-w3"); v.show(4, 15); frames(a, 12); shot(a, tag + "-w4");
        a.onBackPressed(); idle(500); eq(false, a.weatherScreen.showing()); eq(true, a.atHome());
        a.diag.show(); frames(a, 4); shot(a, tag + "-diag"); a.diag.hide();
        a.night.show(false); frames(a, 4); shot(a, tag + "-night"); a.night.hide();
        a.nowScreen.show(); frames(a, 4); shot(a, tag + "-now"); a.nowScreen.hide();
        a.pickFromList("Choisir", new String[] { "Un", "Deux" }, null); frames(a, 14); shot(a, tag + "-list"); a.goHome();
        // a track playing
        Bitmap art = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888); Canvas ac = new Canvas(art); Paint ap = new Paint();
        ap.setShader(new LinearGradient(0, 0, 300, 300, new int[] { 0xFF2A0B14, 0xFFE2643A, 0xFFF7D08A }, null, Shader.TileMode.CLAMP)); ac.drawRect(0, 0, 300, 300, ap);
        ap.setShader(null); ap.setColor(0xFF1C0A12); ac.drawCircle(150, 170, 80, ap);
        android.media.session.MediaController mc = new android.media.session.MediaSession(a, "x").getController();
        org.robolectric.shadows.ShadowMediaController sm = shadowOf(mc);
        sm.setPackageName("dev.fio.livi");
        sm.setMetadata(new android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Afterglow").putString("android.media.metadata.ARTIST", "Kora").putString("android.media.metadata.ALBUM", "Daylight").putLong("android.media.metadata.DURATION", 222000).putBitmap("android.media.metadata.ALBUM_ART", art).build());
        sm.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(3, 92000, 1f, android.os.SystemClock.elapsedRealtime()).build());
        a.prefs.edit().putString("tiles", "media|0|0|4|4|\nweather|4|0|3|2|\nclock|4|2|2|1|\nweather|6|2|1|1|\nweather|4|3|2|1|\nweather|6|3|1|1|\n").commit(); a.loadTiles(); a.renderTiles(); a.controller = mc; a.renderMedia(); frames(a, 12); shot(a, tag + "-m1");
        a.prefs.edit().putString("tiles", "media|0|0|4|2|\nlivimedia|4|0|3|2|\nweather|0|2|2|2|\nweather|2|2|1|2|\nclock|3|2|2|2|\ncompass|5|2|2|2|\n").commit(); a.loadTiles(); a.renderTiles(); a.renderMedia(); frames(a, 12); shot(a, tag + "-m2");
        a.finish();
    }
    /** a finger along the hours, a tap, a swipe elsewhere; animations off; Nyx with the landscape */
    static void finger(MainActivity a, float x0, float x1, float y) {
        long t = android.os.SystemClock.uptimeMillis();
        for (int i = 0; i <= 10; i++) { android.view.MotionEvent e = android.view.MotionEvent.obtain(t, t + i * 16, i == 0 ? 0 : i == 10 ? 1 : 2, x0 + (x1 - x0) * i / 10, y, 0); a.dispatchTouchEvent(e); e.recycle(); }
    }
    @Test public void touch() throws Exception {
        SharedPreferences p = prefs(); p.edit().putString("skin", "nyx").putInt("weatherLook", 0).putInt("homeCount", 2).putString("weatherCache", sample(1).encode()).putLong("weatherCacheAt", System.currentTimeMillis()).putString("tiles", "weather|0|0|2|2|\nclock|2|0|2|2|\n").commit();
        Intro.shown = true; Homes.page = 0;
        org.robolectric.android.controller.ActivityController<MainActivity> ac = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = ac.get(); ac.visible(); a.onWindowFocusChanged(true); idle(2500); a.extras.hideSummary(); a.lastWeather = sample(1); frames(a, 4);
        int[] at = new int[2]; a.weatherTile.getLocationOnScreen(at); float W = a.weatherTile.getWidth(), H = a.weatherTile.getHeight();
        java.lang.reflect.Field f = WeatherView.class.getDeclaredField("pick"); f.setAccessible(true);
        finger(a, at[0] + W * 0.2f, at[0] + W * 0.75f, at[1] + H * 0.87f); frames(a, 3);
        float hour = f.getFloat(a.weatherTile); eq(0, Homes.page); eq(false, a.weatherScreen.showing()); eq(true, hour > 16 && hour < 21); shot(a, "touch-slide");
        idle(6000); frames(a, 2); eq(-1f, f.getFloat(a.weatherTile));
        finger(a, at[0] + W * 0.5f, at[0] + W * 0.5f, at[1] + H * 0.4f); idle(300); eq(true, a.weatherScreen.showing()); eq(false, a.atHome()); frames(a, 2); shot(a, "touch-full");
        // a day, then back by the arrow
        finger(a, 1000, 1000, 640); frames(a, 2); eq(true, f.getFloat(a.weatherScreen.view) >= 0);
        finger(a, 52, 52, 56); idle(400); eq(false, a.weatherScreen.showing());
        idle(500); finger(a, 900, 300, 200); idle(500); eq(1, Homes.page);
        Homes.page = 0; ac.pause().stop().destroy();
    }
    static SharedPreferences day() { SharedPreferences p = prefs(); p.edit().putString("theme", "light").commit(); return p; }
    @Test public void verre() throws Exception { full("ver", "verre", prefs()); }
    @Test public void verreLight() throws Exception { full("verl", "verre", day()); }
    /** the night screen of a theme whose unlit figures show, and of new ones */
    static void nights(String skin) throws Exception {
        SharedPreferences p = prefs(); p.edit().putString("skin", skin).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); idle(2500); a.extras.hideSummary();
        a.night.show(false); frames(a, 4); shot(a, "nx-" + skin); a.night.hide();
    }
    @Test public void nightTrame() throws Exception { nights("trame"); }
    @Test public void nightDigital() throws Exception { nights("digital"); }
    @Test public void nightMontre() throws Exception { nights("montre"); }
    @Test public void nightStudio() throws Exception { nights("studio"); }
    @Test public void nightShowroom() throws Exception { nights("showroom"); }
    @Test public void nightHexagone() throws Exception { nights("hexagone"); }
    @Test public void nightOrbite() throws Exception { nights("orbite"); }
    @Test public void nightConsole() throws Exception { nights("console"); }
    @Test public void trame() throws Exception { full("tra", "trame", prefs()); }
    @Test public void trameLight() throws Exception { full("tral", "trame", day()); }
    @Test public void galet() throws Exception { full("gal", "galet", prefs()); }
    @Test public void galetLight() throws Exception { full("gall", "galet", day()); }
    @Test public void carbone() throws Exception { full("crb", "carbone", prefs()); }
    @Test public void carboneLight() throws Exception { full("crbl", "carbone", day()); }
    @Test public void metal() throws Exception { full("met", "metal", prefs()); }
    @Test public void metalLight() throws Exception { full("metl", "metal", day()); }
    @Test public void papier() throws Exception { full("pap", "papier", prefs()); }
    @Test public void papierLight() throws Exception { full("papl", "papier", day()); }
    @Test public void mixesNew() throws Exception {
        mix("verre-formes", "verre", "scenery", 3, "backdropTint", 2); mix("verre-acier", "verre", "scenery", 5); mix("nyx-feuilles", "nyx", "backdrop", 0, "scenery", 6); mix("aurore-grille", "aurore", "scenery", 4, "backdropTint", 1);
        mix("galet-ciel", "galet", "backdropTint", 2, "cardStyle", 0); mix("carbone-ronds", "carbone", "corners", 2, "accent", "red", "cardStyle", 1); mix("metal-pleines", "metal", "cardStyle", 1, "backdropTint", 2); mix("papier-sans", "papier", "cardStyle", 2, "backdropTint", 2);
    }
    /** the longest rows of choices fit, in every theme */
    @Test public void rows() throws Exception {
        for (Theme t : Theme.ALL) {
            SharedPreferences p = prefs(); p.edit().putString("skin", t.id).putInt(t.key("backdrop"), 0).putInt(t.key("motion"), 0).commit(); Intro.shown = true; MainActivity.settingsPage = null;
            MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); idle(800); a.extras.hideSummary(); a.showSettings(true); a.openPage("Apparence"); frames(a, 4);
            for (String w : new String[] { "Motif du fond", "Couleurs du fond", "Style d'animation" }) { android.widget.TextView l = Film.word(a.settingsBody, w); android.view.ViewGroup row = (android.view.ViewGroup) l.getParent();
                l.measure(0, 0); View last = row.getChildAt(row.getChildCount() - 1); if (last.getRight() > row.getWidth() || l.getWidth() < l.getMeasuredWidth()) throw new AssertionError(t.id + ": " + w + " " + l.getWidth() + " < " + l.getMeasuredWidth() + ", " + last.getRight() + " > " + row.getWidth()); }
            android.widget.TextView l = Film.word(a.settingsBody, "Motif du fond"); View row = (View) l.getParent(); ((View) a.settingsBody.getParent()).scrollTo(0, row.getTop() - 300); frames(a, 3); shot(a, "row-" + t.id); a.finish();
        }
    }
    /** tints: black and white, presets, free ones, on grounds and pictures of every kind */
    @Test public void tones() throws Exception {
        look("pap-bw", "papier", with(prefs(), "tone@papier", "bw")); look("papl-bw", "papier", with(day(), "tone@papier", "bw"));
        look("met-blue", "metal", with(prefs(), "tone@metal", "blue")); look("gal-rose", "galet", with(day(), "tone@galet", "rose"));
        look("crb-free", "carbone", with(prefs(), "tone@carbone", "free:150:0.80:0.40", "accent@carbone", "free:20:0.90:0.60"));
    }
    @Test public void tones2() throws Exception {
        look("nyx-bw", "nyx", with(prefs(), "tone", "bw")); look("aur-violet", "aurore", with(prefs(), "tone@aurore", "violet")); look("ver-bw", "verre", with(prefs(), "tone@verre", "bw"));
        look("tra-green", "trame", with(prefs(), "tone@trame", "green")); look("nyxl-sand", "nyx", with(day(), "tone", "sand"));
    }
    static SharedPreferences with(SharedPreferences p, String... kv) { for (int i = 0; i < kv.length; i += 2) p.edit().putString(kv[i], kv[i + 1]).commit(); return p; }
    /** the rails: opened from the row, moved with a finger, kept or not */
    @Test public void picker() throws Exception {
        SharedPreferences p = prefs(); p.edit().putString("skin", "papier").commit(); Intro.shown = true; MainActivity.settingsPage = null;
        org.robolectric.android.controller.ActivityController<MainActivity> ac = Robolectric.buildActivity(MainActivity.class).setup(); MainActivity a = ac.get(); ac.visible(); a.onWindowFocusChanged(true); idle(1500); a.extras.hideSummary();
        a.showSettings(true); a.openPage("Apparence"); frames(a, 5);
        for (int k = 0; k < 2; k++) {
            android.view.ViewGroup row = (android.view.ViewGroup) Film.word(a.settingsBody, k == 0 ? "Teinte du thème" : "Couleur d'accent").getParent();
            Film.word(row, "Libre").performClick(); idle(900); eq(true, a.menuLayer != null); frames(a, 3);
            View rail = described(a.menuLayer, "Teinte"); int[] at = new int[2]; rail.getLocationInWindow(at); finger(a, at[0] + 40, at[0] + rail.getWidth() * 0.6f, at[1] + 26); frames(a, 3); shot(a, "pick" + k);
            Film.word(a.menuLayer, k == 0 ? "Appliquer" : "Annuler").performClick(); idle(1200); a = ac.get(); eq(true, a.menuLayer == null);
            if (k == 0) { eq(true, p.getString("tone@papier", "").startsWith("free:2")); eq("Apparence", MainActivity.settingsPage); }
        }
        eq(null, p.getString("accent@papier", null)); eq(true, Ui.theme.tone.key.startsWith("free")); shot(a, "pick2");
        Ui.theme.reset(p); eq(null, p.getString("tone@papier", null)); a.finish();
    }
    static SharedPreferences num(SharedPreferences p, Object... kv) { for (int i = 0; i < kv.length; i += 2) p.edit().putInt((String) kv[i], (Integer) kv[i + 1]).commit(); return p; }
    /** what the user makes of a theme: fonts, sizes, lines, buttons, player */
    @Test public void own() throws Exception {
        look("own-pap", "papier", num(with(day(), "tone@papier", "bw", "figures@papier", "grotesk", "texts@papier", "grotesk"), "stroke@papier", 2, "corners@papier", 2, "buttons@papier", 2, "trace@papier", 3, "play@papier", 2, "icons@papier", 2));
        look("own-nyx", "nyx", num(with(prefs(), "figures", "saira", "texts", "barlow"), "caps", 0, "buttons", 1, "trace", 2, "play", 1, "icons", 2, "stroke", 2));
        look("own-aur", "aurore", num(with(prefs(), "figures@aurore", "newsreader"), "veil@aurore", 3, "stroke@aurore", 0, "trace@aurore", 0, "play@aurore", 0, "icons@aurore", 0));
        look("own-ver", "verre", num(with(prefs(), "figures@verre", "doto", "texts@verre", "mono"), "veil@verre", 0, "buttons@verre", 0, "play@verre", 4, "icons@verre", 3, "trace@verre", 5, "size@verre", 2));
    }
    /** the rows of fonts: chosen by touching, the page stays where it was, and all goes back with the reset */
    @Test public void fonts() throws Exception {
        SharedPreferences p = prefs(); p.edit().putString("skin", "galet").commit(); Intro.shown = true; MainActivity.settingsPage = null;
        org.robolectric.android.controller.ActivityController<MainActivity> ac = Robolectric.buildActivity(MainActivity.class).setup(); MainActivity a = ac.get(); ac.visible(); a.onWindowFocusChanged(true); idle(1500); a.extras.hideSummary();
        a.showSettings(true); a.openPage("Apparence"); frames(a, 5);
        android.widget.ScrollView sv = (android.widget.ScrollView) a.settingsBody.getParent(); sv.scrollTo(0, 560); idle(200); shot(a, "fon0");
        described(a.settingsBody, "Chiffres Space Grotesk").performClick(); idle(1200); a = ac.get(); eq("grotesk", p.getString("figures@galet", null)); eq(560, ((View) a.settingsBody.getParent()).getScrollY());
        described(a.settingsBody, "Textes Geist").performClick(); idle(1200); a = ac.get(); eq("geist", Ui.theme.texts.key); shot(a, "fon1");
        for (int y = 1000; y < 2200; y += 540) { ((View) a.settingsBody.getParent()).scrollTo(0, y); idle(200); shot(a, "fon" + (2 + (y - 1000) / 540)); }
        ((android.view.ViewGroup) Film.word(a.settingsBody, "Barre de lecture").getParent()).getChildAt(1); Film.word((View) Film.word(a.settingsBody, "Barre de lecture").getParent(), "Encre").performClick(); idle(1800); a = ac.get(); eq(Theme.INK, Ui.theme.trace());
        described(a.settingsBody, "Chiffres Du thème").performClick(); idle(1200); a = ac.get(); eq(null, p.getString("figures@galet", null));
        Film.word(a.settingsBody, "Remettre d'origine").performClick(); idle(1200); a = ac.get(); eq(false, Ui.theme.customised(p)); eq(null, Ui.theme.texts); eq(Theme.WAVY, Ui.theme.trace()); a.finish();
    }
    static void look(String tag, String skin, SharedPreferences p) throws Exception {
        p.edit().putString("skin", skin).putString("tiles", "big|0|0|2|1|k=clock\nvalues|0|1|2|1|speed,rpm\nweather|2|0|2|2|\nmedia|4|0|3|4|\nfills|0|2|2|2|\ncompass|2|2|2|2|\n").putString("weatherCache", sample(1).encode()).putLong("weatherCacheAt", System.currentTimeMillis()).commit();
        Intro.shown = true; MainActivity.settingsPage = null; MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); idle(1500); a.extras.hideSummary(); a.lastWeather = sample(1);
        Bitmap art = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888); Canvas ac = new Canvas(art); Paint ap = new Paint(); ap.setShader(new LinearGradient(0, 0, 300, 300, new int[] { 0xFF14233F, 0xFF3F74C8, 0xFFA8D8F0 }, null, Shader.TileMode.CLAMP)); ac.drawRect(0, 0, 300, 300, ap);
        android.media.session.MediaController mc = new android.media.session.MediaSession(a, "x").getController(); org.robolectric.shadows.ShadowMediaController sm = shadowOf(mc); sm.setPackageName("CarPlay");
        sm.setMetadata(new android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Afterglow").putString("android.media.metadata.ARTIST", "Kora").putString("android.media.metadata.ALBUM", "Daylight").putLong("android.media.metadata.DURATION", 222000).putBitmap("android.media.metadata.ALBUM_ART", art).build());
        sm.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(3, 92000, 1f, android.os.SystemClock.elapsedRealtime()).build());
        a.controller = mc; a.renderMedia(); frames(a, 60); shot(a, tag + "-h"); a.showSettings(true); a.openPage("Apparence"); frames(a, 12); shot(a, tag + "-s"); a.finish();
    }
    @Test public void looks() throws Exception { for (String t : new String[] { "galet", "carbone", "metal", "papier" }) look(t, t, prefs()); }
    @Test public void looksLight() throws Exception { for (String t : new String[] { "galet", "carbone", "metal", "papier" }) look(t + "L", t, day()); }
    @Test public void aurore() throws Exception { aurore("aur", prefs()); }
    @Test public void auroreLight() throws Exception { SharedPreferences p = prefs(); p.edit().putString("theme", "light").commit(); aurore("aurl", p); }
    static View described(View v, String s) {
        if (s.contentEquals(v.getContentDescription() == null ? "" : v.getContentDescription())) return v;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) { View r = described(((android.view.ViewGroup) v).getChildAt(i), s); if (r != null) return r; }
        return null;
    }
    /** settings of one theme mixed with another's */
    static void mix(String name, String skin, Object... kv) throws Exception {
        SharedPreferences p = prefs(); SharedPreferences.Editor e = p.edit().putString("skin", skin).putString("tiles", TILES).putString("weatherCache", sample(1).encode()).putLong("weatherCacheAt", System.currentTimeMillis());
        for (int i = 0; i < kv.length; i += 2) { String k = skin.equals("nyx") ? (String) kv[i] : kv[i] + "@" + skin; if (kv[i + 1] instanceof Integer) e.putInt(k, (Integer) kv[i + 1]); else e.putString(k, (String) kv[i + 1]); }
        e.commit(); Intro.shown = true; MainActivity.settingsPage = null;
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); idle(2500); a.extras.hideSummary(); a.lastWeather = sample(1); frames(a, 4); shot(a, "mix-" + name); a.finish();
    }
    @Test public void mixes() throws Exception {
        mix("verre-ciel", "verre", "backdropTint", 2); mix("verre-bleu", "verre", "backdropTint", 1, "accent", "blue"); mix("verre-points", "verre", "scenery", 2); mix("verre-uni", "verre", "backdrop", 2);
        mix("verre-pleines", "verre", "cardStyle", 1); mix("verre-sans", "verre", "cardStyle", 2, "corners", 0); mix("verre-ciel-clair", "verre", "backdropTint", 2, "x", 0); mix("trame-ruban", "trame", "scenery", 0, "backdropTint", 2); mix("trame-pleines", "trame", "cardStyle", 1, "accent", "red");
        mix("aurore-degrade", "aurore", "scenery", 1); mix("aurore-ciel", "aurore", "backdropTint", 2); mix("nyx-degrade", "nyx", "backdrop", 0, "scenery", 1, "motion", 0, "motionStyle", 4, "touch", 1); mix("nyx-points", "nyx", "backdrop", 1, "scenery", 2);
    }
    /** the gear of the dock: its menu, its two buttons, and where it goes when set */
    @Test public void gear() throws Exception {
        SharedPreferences p = prefs(); p.edit().putString("skin", "verre").commit(); Intro.shown = true; MainActivity.settingsPage = null;
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); idle(1500); a.extras.hideSummary();
        View root = a.getWindow().getDecorView();
        described(root, "Voiture et réglages").performClick(); idle(600); eq(true, a.menuLayer != null);
        described(root, "Réglages").performClick(); idle(400); eq(View.VISIBLE, a.settings.getVisibility()); eq(true, a.menuLayer == null); a.showSettings(false);
        described(root, "Voiture et réglages").performClick(); idle(600); described(root, "Voiture").performClick(); idle(400); eq(View.VISIBLE, a.carPanel.getVisibility()); a.showCar(false); idle(400);
        p.edit().putInt("gearTo", 2).commit(); described(root, "Voiture et réglages").performClick(); idle(400); eq(View.VISIBLE, a.settings.getVisibility()); a.showSettings(false);
        p.edit().putInt("gearTo", 1).commit(); described(root, "Voiture et réglages").performClick(); idle(400); eq(View.VISIBLE, a.carPanel.getVisibility()); a.showCar(false); idle(400);
        described(root, "Voiture et réglages").performLongClick(); idle(400); eq(true, a.menuLayer != null); a.finish();
    }
    /** the picker switches, each theme keeps its own settings, a theme that is gone falls back to Nyx, backups carry it all */
    @Test public void choice() throws Exception {
        Theme.ALL = new Theme[] { Theme.NYX, loud() }; Theme.BY_KIND[0] = Theme.ALL;
        try {
            SharedPreferences p = prefs(); p.edit().putString("accent", "green").putInt("corners", 2).commit();
            Intro.shown = true;
            org.robolectric.android.controller.ActivityController<MainActivity> ac = Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity a = ac.get(); ac.visible(); idle(1000); a.extras.hideSummary();
            eq("nyx", Ui.theme.id); eq(2, Ui.corners); eq(0xFF4CAF78, Ui.ACCENT);
            a.showSettings(true); a.openPage("Apparence"); idle(300);
            described(a.settingsBody, "Thème Essai").performClick(); idle(1500);
            a = ac.get();
            eq("loud", Ui.theme.id); eq(0, Ui.corners); eq(0xFFFF6A00, Ui.ACCENT); eq(8, Ui.gap); eq("Apparence", MainActivity.settingsPage); eq(View.VISIBLE, a.settings.getVisibility());
            shot(a, "choice-loud");
            p.edit().putString("accent@loud", "violet").commit(); a.recreate(); idle(1000); a = ac.get();
            eq(0xFF9C7BD8, Ui.ACCENT); eq("green", p.getString("accent", ""));
            String pack = Backup.pack(p, true); p.edit().clear().commit(); Backup.unpack(p, pack);
            eq("loud", p.getString("skin", "")); eq("violet", p.getString("accent@loud", ""));
            Ui.theme.reset(p); Ui.load(a, p, false); eq(0xFFFF6A00, Ui.ACCENT); eq("green", p.getString("accent", ""));
            p.edit().putString("skin", "gone").commit(); Ui.load(a, p, false); eq("nyx", Ui.theme.id); eq(0xFF4CAF78, Ui.ACCENT); eq(2, Ui.corners);
            ac.pause().stop().destroy();
        } finally { Theme.ALL = ALL; }
    }
    static void eq(Object a, Object b) { org.junit.Assert.assertEquals(a, b); }
}
