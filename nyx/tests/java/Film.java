package dev.noir.launcher;
import android.content.*; import android.graphics.*; import android.view.*; import android.widget.HorizontalScrollView; import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import java.io.*; import java.nio.*; import static org.robolectric.Shadows.shadowOf;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Film {
    static OutputStream out; static Bitmap b = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888); static Canvas c = new Canvas(b); static ByteBuffer buf = ByteBuffer.allocate(1280 * 720 * 4);
    static MainActivity a; static long touchT;
    /** with the grounds drawn by the launcher's own shaders (tools/ground) */
    static int motif = -1;
    static final String FULL = "big|0|0|2|1|k=clock\nvalues|0|1|2|1|speed,rpm\nweather|2|0|2|2|\nmedia|4|0|3|4|\nlasttrip|0|2|4|2|km,time,avg,fuel,curve\n";
    static final String OPEN = "big|0|0|2|1|k=text\nvalues|0|1|2|1|speed,rpm\nweather|2|0|2|2|\nmedia|4|0|3|2|\nlasttrip|0|2|4|2|km,time,avg,fuel,curve\n";
    static String tiles = FULL; static int code = 1;
    static Weather now() throws Exception { Weather w = Grounds.weather(code); w.temp = Math.max(4, w.temp); if (code == 73) { java.util.Arrays.fill(w.hourTemp, 4); w.dayMax[0] = 5; } return w; }
    static boolean ground; static Canvas c0 = new Canvas(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888));
    static void bare() { View r = ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0); r.setBackground(null); a.getWindow().setBackgroundDrawable(null); }
    static int go = -1, rev = -1;
    static void roll(int n) throws Exception { View v = a.getWindow().getDecorView(); for (int i = 0; i < n; i++) { Obd.lastObd = System.currentTimeMillis(); k += 0.04f; Car.obd(go >= 0 ? go : (int) (62 + 9 * Math.sin(k)), rev >= 0 ? rev : (int) (1850 + 320 * Math.sin(k * 1.3))); ThemeShots.idle(40); if (ground) b.eraseColor(0); v.draw(c); if (ground) { Passes.State g = Backdrop.asked(); DataOutputStream d = new DataOutputStream(out); d.writeInt(g == null ? 0 : 1); if (g != null) { v.draw(c0); b.eraseColor(0); v.draw(c); Grounds.write(g, d); } } buf.rewind(); b.copyPixelsToBuffer(buf); out.write(buf.array()); } }
    static float k;
    static void at(int kind, float x, float y) { MotionEvent e = MotionEvent.obtain(touchT, android.os.SystemClock.uptimeMillis(), kind, x, y, 0); a.dispatchTouchEvent(e); e.recycle(); }
    static void slide(float x0, float x1, float y, int n) throws Exception { touchT = android.os.SystemClock.uptimeMillis(); at(0, x0, y); for (int i = 1; i <= n; i++) { float q = i / (float) n; q = q * q * (3 - 2 * q); at(2, x0 + (x1 - x0) * q, y); roll(1); } at(1, x1, y); }
    static void tap(float x, float y) { touchT = android.os.SystemClock.uptimeMillis(); at(0, x, y); at(1, x, y); }
    @Test public void film() throws Exception { begin("aurore", "film"); aurore(); end(); }
    @Test public void verre() throws Exception { begin("verre", "verre"); tour(); end(); }
    @Test public void why() throws Exception {
        begin("verre", "why"); roll(60); View tile = (View) a.mediaTitle.getParent(); while (!(tile instanceof MainActivity.TileFrame)) tile = (View) tile.getParent();
        int[] q = new int[2]; tile.getLocationOnScreen(q); long t0 = android.os.SystemClock.uptimeMillis(); touchT = t0; at(0, q[0] + tile.getWidth() * .9f, q[1] + tile.getHeight() * .12f);
        for (int i = 0; i < 9; i++) { roll(1); System.out.println("why ok " + i + " t " + (android.os.SystemClock.uptimeMillis() - t0) + " edit " + a.grid.editing + " rot " + tile.getRotationY()); }
        at(3, q[0] + tile.getWidth() * .9f, q[1] + tile.getHeight() * .12f);
        for (int i = 0; i < 9; i++) { roll(1); System.out.println("why ok up " + i + " t " + (android.os.SystemClock.uptimeMillis() - t0) + " edit " + a.grid.editing + " rot " + tile.getRotationY()); }
        end(); }
    @Test public void trame() throws Exception { begin("trame", "trame"); tour(); end(); }
    @Test public void galet() throws Exception { begin("galet", "galet"); tour(); end(); }
    @Test public void carbone() throws Exception { begin("carbone", "carbone"); tour(); end(); }
    @Test public void metal() throws Exception { begin("metal", "metal"); tour(); end(); }
    @Test public void papier() throws Exception { begin("papier", "papier"); tour(); end(); }
    static Process ff;
    static void end() throws Exception { out.close(); ff.waitFor(); }
    static void begin(String skin, String name) throws Exception { begin(skin, name, "dark"); }
    static org.robolectric.android.controller.ActivityController<MainActivity> ac; static android.media.session.MediaController mc;
    static void begin(String skin, String name, String mode) throws Exception {
        org.robolectric.shadows.ShadowChoreographer.setPaused(true); org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(20));
        if (ground) ff = new ProcessBuilder("java", "-Xmx600m", "-cp", "target/ground", "dev.noir.launcher.Ground", "-film", "target/shots/" + name + ".mp4").inheritIO().redirectInput(ProcessBuilder.Redirect.PIPE).start(); else
        ff = new ProcessBuilder("ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "bgra", "-s", "1280x720", "-r", "25", "-i", "-", "-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-pix_fmt", "yuv420p", "-movflags", "+faststart", "target/shots/" + name + ".mp4").inheritIO().redirectInput(ProcessBuilder.Redirect.PIPE).start();
        out = new BufferedOutputStream(ff.getOutputStream(), 1 << 22);
        SharedPreferences p = ThemeShots.prefs(); Living.pretend = ground; if (ground) Living.broken = false; p.edit().putString("skin", skin).putString("theme", mode).putString("weatherCache", now().encode()).putLong("weatherCacheAt", System.currentTimeMillis()).putBoolean("sumOn", false)
            .putString("tiles", tiles).commit();
        org.json.JSONArray cv = new org.json.JSONArray(); for (int i = 0; i < 90; i++) cv.put(Math.max(0, 55 + 45 * Math.sin(i / 7.0) + 20 * Math.sin(i / 2.3)) * Math.min(1, Math.min(i, 89 - i) / 8.0));
        long e = System.currentTimeMillis() - 5 * 3600_000L; p.edit().putString("journal", new org.json.JSONArray().put(new org.json.JSONObject().put("start", e - 31 * 60000).put("end", e).put("km", 23.4).put("ms", 31 * 60000L).put("max", 112).put("fuel", 1.42).put("curve", cv)).toString()).commit();
        if (motif >= 0) p.edit().putInt("scenery@" + skin, motif).commit();
        Intro.shown = true; MainActivity.settingsPage = null; Homes.page = 0;
        ac = Robolectric.buildActivity(MainActivity.class).setup(); a = ac.get(); ac.visible(); a.onWindowFocusChanged(true); ThemeShots.idle(300); a.lastWeather = now();
        Bitmap art = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888); Canvas artC = new Canvas(art); Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
        ap.setShader(new LinearGradient(0, 0, 300, 300, new int[] { 0xFF2A0B14, 0xFFE2643A, 0xFFF7D08A }, null, Shader.TileMode.CLAMP)); artC.drawRect(0, 0, 300, 300, ap); ap.setShader(null); ap.setColor(0xFF1C0A12); artC.drawCircle(150, 170, 80, ap);
        mc = new android.media.session.MediaSession(a, "x").getController(); org.robolectric.shadows.ShadowMediaController sm = shadowOf(mc); sm.setPackageName("CarPlay");
        sm.setMetadata(new android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Afterglow").putString("android.media.metadata.ARTIST", "Kora").putString("android.media.metadata.ALBUM", "Daylight").putLong("android.media.metadata.DURATION", 222000).putBitmap("android.media.metadata.ALBUM_ART", art).build());
        sm.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(3, 92000, 1f, android.os.SystemClock.elapsedRealtime()).build());
        a.controller = mc; a.arriving = true; a.renderTiles(); if (ground) bare();
    }
    static void hold(View v, float fx, float fy, int n) throws Exception { int[] q = new int[2]; v.getLocationOnScreen(q); touchT = android.os.SystemClock.uptimeMillis(); at(0, q[0] + v.getWidth() * fx, q[1] + v.getHeight() * fy); roll(n); at(3, q[0] + v.getWidth() * fx, q[1] + v.getHeight() * fy); }
    static void click(String what) throws Exception { View v = ThemeShots.described(a.getWindow().getDecorView(), what); int[] q = new int[2]; v.getLocationOnScreen(q); touchT = android.os.SystemClock.uptimeMillis(); at(0, q[0] + v.getWidth() / 2f, q[1] + v.getHeight() / 2f); roll(3); at(1, q[0] + v.getWidth() / 2f, q[1] + v.getHeight() / 2f); }
    static android.widget.TextView word(View v, String s) { if (v instanceof android.widget.TextView && s.contentEquals(((android.widget.TextView) v).getText())) return (android.widget.TextView) v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { android.widget.TextView r = word(((ViewGroup) v).getChildAt(i), s); if (r != null) return r; } return null; }
    static void tour() throws Exception {
        roll(60);
        View tile = (View) a.mediaTitle.getParent(); while (!(tile instanceof MainActivity.TileFrame)) tile = (View) tile.getParent();
        hold(tile, 0.9f, 0.12f, 9); roll(18); hold(tile, 0.1f, 0.9f, 9); roll(18);
        int[] xy = new int[2]; a.weatherTile.getLocationOnScreen(xy); float W = a.weatherTile.getWidth(), H = a.weatherTile.getHeight();
        slide(xy[0] + W * 0.62f, xy[0] + W * 0.95f, xy[1] + H * 0.87f, 32); roll(8);
        click("Voiture et réglages"); roll(22); click("Voiture"); roll(14);
        for (int i : new int[] { 1, 4, 2 }) { a.carTabBtn[i].performClick(); roll(24); }
        a.showCar(false); roll(8); click("Voiture et réglages"); roll(18); click("Réglages"); roll(12);
        a.openPage("Apparence"); roll(28);
    }
    static void aurore() throws Exception {
        roll(75);
        int[] xy = new int[2]; a.weatherTile.getLocationOnScreen(xy); float W = a.weatherTile.getWidth(), H = a.weatherTile.getHeight();
        slide(xy[0] + W * 0.62f, xy[0] + W * 0.36f, xy[1] + H * 0.87f, 35); slide(xy[0] + W * 0.36f, xy[0] + W * 0.95f, xy[1] + H * 0.87f, 50); roll(12);
        tap(xy[0] + W * 0.5f, xy[1] + H * 0.4f); roll(45);
        slide(450, 640, 650, 45); roll(10);
        for (int x : new int[] { 895, 1035, 1100 }) { tap(x, 640); roll(48); }
        tap(52, 52); roll(20);
        a.showSettings(true); roll(12); a.openPage("Apparence"); roll(35);
    }
    // ---- 3.52: every theme, dark then light, and what can be changed in them; joined by join52.sh
    static void brief(String skin) throws Exception {
        begin(skin, "d-" + skin); roll(52);
        View tile = (View) a.mediaTitle.getParent(); while (!(tile instanceof MainActivity.TileFrame)) tile = (View) tile.getParent();
        hold(tile, 0.9f, 0.12f, 9); roll(14); sweep(0.62f, 0.93f, 26); roll(6);
        a.showCar(true); roll(6); a.carTabBtn[1].performClick(); roll(34); end(); ac.pause().stop().destroy();
        begin(skin, "l-" + skin, "light"); roll(48); sweep(0.62f, 0.30f, 26); roll(10); a.showSettings(true); roll(5); a.openPage("Apparence"); roll(30); end();
    }
    static void sweep(float from, float to, int n) throws Exception { int[] xy = new int[2]; View w = a.weatherTile; if (w == null) return; w.getLocationOnScreen(xy); slide(xy[0] + w.getWidth() * from, xy[0] + w.getWidth() * to, xy[1] + w.getHeight() * 0.87f, n); }
    @Test public void t1() throws Exception { brief("nyx"); }
    @Test public void t2() throws Exception { brief("aurore"); }
    @Test public void t3() throws Exception { brief("verre"); }
    @Test public void t4() throws Exception { brief("trame"); }
    @Test public void t5() throws Exception { brief("galet"); }
    @Test public void t6() throws Exception { brief("carbone"); }
    @Test public void t7() throws Exception { brief("metal"); }
    @Test public void t8() throws Exception { brief("papier"); }
    static void press(View v, int before) throws Exception { int[] q = new int[2]; v.getLocationOnScreen(q); touchT = android.os.SystemClock.uptimeMillis(); at(0, q[0] + v.getWidth() / 2f, q[1] + v.getHeight() / 2f); roll(3); at(1, q[0] + v.getWidth() / 2f, q[1] + v.getHeight() / 2f); roll(before > 6 ? 6 : 0); org.robolectric.shadows.ShadowChoreographer.setPaused(false); ThemeShots.idle(before > 6 ? 500 : 60); again(); org.robolectric.shadows.ShadowChoreographer.setPaused(true); }
    /** the screen built anew after a choice, with the same music */
    static void again() throws Exception { ThemeShots.idle(20); if (a != ac.get()) { a = ac.get(); a.onWindowFocusChanged(true); a.lastWeather = now(); a.controller = mc; a.renderTiles(); ThemeShots.idle(200); } }
    static void scroll(int to, int n) throws Exception { View s = (View) a.settingsBody.getParent(); int from = s.getScrollY(); for (int i = 1; i <= n; i++) { float q = i / (float) n; q = q * q * (3 - 2 * q); s.scrollTo(0, Math.round(from + (to - from) * q)); roll(1); } }
    static void home(int n) throws Exception { a.showSettings(false); a.arriving = true; a.renderTiles(); roll(n); }
    static void page(int y) throws Exception { a.showSettings(true); a.openPage("Apparence"); ThemeShots.idle(300); ((View) a.settingsBody.getParent()).scrollTo(0, y); }
    static int top(View v) { int y = 0; while (v != a.settingsBody) { y += v.getTop(); v = (View) v.getParent(); } return y; }
    static View choice(String row, String what) { return word((View) word(a.settingsBody, row).getParent(), what); }
    @Test public void own() throws Exception {
        begin("papier", "own", "light"); page(0); roll(16);
        press(choice("Teinte du thème", "Noir et blanc"), 12); roll(14); home(48);
        page(0); int y = top(word(a.settingsBody, "Police des chiffres et des titres")) - 60; ((View) a.settingsBody.getParent()).scrollTo(0, y); roll(12);
        press(ThemeShots.described(a.settingsBody, "Chiffres Space Grotesk"), 6); roll(12); press(ThemeShots.described(a.settingsBody, "Textes Space Grotesk"), 6); roll(12);
        scroll(top(word(a.settingsBody, "Contours")) - 80, 22); press(choice("Contours", "Épais"), 12); roll(6); press(choice("Boutons", "Ronds"), 12); roll(6); press(choice("Barre de lecture", "Vague"), 12); roll(6); press(choice("Bouton de lecture", "Galet"), 12); roll(8);
        home(52); end();
    }
    @Test public void own2() throws Exception {
        begin("aurore", "own2"); page(0); roll(8);
        View free = choice("Teinte du thème", "Libre"); int[] q = new int[2]; free.getLocationOnScreen(q); tap(q[0] + 20, q[1] + 10); roll(16);
        View rail = ThemeShots.described(a.menuLayer, "Teinte"); rail.getLocationOnScreen(q); slide(q[0] + rail.getWidth() * .60f, q[0] + rail.getWidth() * .30f, q[1] + rail.getHeight() / 2f, 40); roll(6);
        press(word(a.menuLayer, "Appliquer"), 6); roll(8); home(55); end();
    }
    // ---- 3.57: the grounds of every theme, dark then light; joined by join57.sh
    static void drop(float x, float y, int n) throws Exception { Backdrop.touch(x, y); roll(n); }
    static void now(String skin) throws Exception { ground = true; begin(skin, "n-" + skin); roll(30); drop(700, 470, 14); sweep(0.62f, 0.95f, 24); drop(300, 560, 24); end(); ac.pause().stop().destroy(); begin(skin, "m-" + skin, "light"); roll(26); drop(760, 420, 34); end(); }
    static void then(String skin) throws Exception { ground = true; begin(skin, "n-" + skin); roll(24); drop(700, 470, 32); end(); ac.pause().stop().destroy(); begin(skin, "m-" + skin, "light"); roll(38); end(); }
    @Test public void n0() throws Exception { now("mercure"); }
    @Test public void n1() throws Exception { now("sillage"); }
    @Test public void n2() throws Exception { now("lagon"); }
    @Test public void n3() throws Exception { now("zinc"); }
    @Test public void n4() throws Exception { then("aurore"); }
    @Test public void n5() throws Exception { then("verre"); }
    @Test public void n6() throws Exception { then("trame"); }
    @Test public void n7() throws Exception { then("galet"); }
    @Test public void n8() throws Exception { then("carbone"); }
    @Test public void n9() throws Exception { then("metal"); }
    @Test public void n10() throws Exception { then("papier"); }
    @Test public void n11() throws Exception { ground = true; begin("lagon", "n-set"); page(0); int y = top(word(a.settingsBody, "Motif du fond")) - 70; ((View) a.settingsBody.getParent()).scrollTo(0, y); roll(20);
HorizontalScrollView g = (HorizontalScrollView) ThemeShots.described(a.settingsBody, "Fond Eau").getParent().getParent(); int from = g.getScrollX();
        for (int q = 1; q <= 34; q++) { float z = q / 34f; z = z * z * (3 - 2 * z); g.scrollTo(Math.round(from * (1 - z)), 0); roll(1); } roll(8); end(); ac.pause().stop().destroy(); motif = Backdrop.AURORA; begin("lagon", "n-bor"); roll(24); drop(700, 470, 36); end(); motif = -1; }
    // ---- 3.58: Apex, Sellerie, Cocon and Ciel (join58.sh), then Ciel by weather and by hour (join58-ciel.sh)
    static void set(Object o, String f, Object v) throws Exception { java.lang.reflect.Field q = o.getClass().getDeclaredField(f); q.setAccessible(true); q.set(o, v); }
    static View find(View v, Class<?> k) { if (k.isInstance(v)) return v; if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) { View r = find(((ViewGroup) v).getChildAt(i), k); if (r != null) return r; } return null; }
    /** from one hour to another, faster than it goes */
    static void hours(float from, float to, int n) throws Exception {
        NightItem t = (NightItem) find(a.grid, NightItem.class); View b = find(a.getWindow().getDecorView(), Backdrop.class);
        for (int i = 0; i < n; i++) { float h = from + (to - from) * i / Math.max(1, n - 1f); Heaven.at = h; a.weatherTile.show(0, h);
            if (from != to) { set(b, "hues", null); set(b, "skied", false); }
            t.tile.arg = NightSpec.set(t.tile.arg, "x", String.format("%02d:%02d", (int) h, (int) (h * 60) % 60)); t.invalidate(); roll(1); } }
    static void sky(String name, int c, float from, float to, int n, boolean light) throws Exception {
        ground = true; code = c; Heaven.at = from; tiles = OPEN;
        begin("ciel", "s-" + name, light ? "light" : "dark");
        if (c == 95) set(find(a.getWindow().getDecorView(), Backdrop.class), "t", 448.6f);      // two flashes to come, in the open part of the screen
        hours(from, to, n); end(); ac.pause().stop().destroy(); }
    @Test public void s0() throws Exception { sky("matin", 1, 8.3f, 9.3f, 70, false); sky("midi", 1, 11f, 14.5f, 70, false); }
    @Test public void s1() throws Exception { sky("soir", 1, 16.4f, 17.7f, 75, false); sky("nuit", 0, 20f, 23.5f, 70, false); }
    @Test public void s2() throws Exception { sky("gris", 3, 14f, 14.3f, 60, false); sky("pluie", 63, 15f, 15.4f, 90, false); }
    @Test public void s3() throws Exception { sky("orage", 95, 20f, 20.4f, 100, false); sky("neige", 73, 11f, 11.4f, 90, false); }
    @Test public void s4() throws Exception { sky("brume", 45, 9.4f, 9.8f, 65, false); sky("pluienuit", 65, 22f, 22.4f, 70, false); }
    @Test public void s5() throws Exception { sky("l-midi", 1, 11.5f, 14f, 55, true); sky("l-soir", 1, 16.5f, 17.6f, 55, true); }
    @Test public void s6() throws Exception { sky("l-pluie", 63, 15f, 15.3f, 60, true); sky("l-orage", 95, 19.6f, 19.9f, 60, true); }
    @Test public void s7() throws Exception { sky("l-neige", 73, 11f, 11.3f, 60, true); sky("l-brume", 45, 9.5f, 9.8f, 50, true); }
    @Test public void s8() throws Exception { ground = true; Heaven.at = 13; tiles = OPEN; begin("ciel", "s-set"); page(0); ((View) a.settingsBody.getParent()).scrollTo(0, top(word(a.settingsBody, "Temps affiché")) - 130); roll(20);
        press(choice("Temps affiché", "Neige"), 12); roll(26); a.showSettings(false); a.arriving = false; a.renderTiles(); bare(); hours(13, 13, 60); end(); }
    @Test public void o0() throws Exception { now("apex"); }
    @Test public void o1() throws Exception { now("sellerie"); }
    @Test public void o2() throws Exception { now("cocon"); }
    @Test public void o3() throws Exception { code = 63; Heaven.at = 15; now("ciel"); }
    /** one of the car themes: home, a page turned, then the light look */
    static void ride(String skin) throws Exception { ground = true; begin(skin, "n-" + skin); set(find(a.getWindow().getDecorView(), Backdrop.class), "speed", 0.5f); roll(34); sweep(0.62f, 0.95f, 24); roll(14); end(); ac.pause().stop().destroy(); begin(skin, "m-" + skin, "light"); set(find(a.getWindow().getDecorView(), Backdrop.class), "speed", 0.5f); roll(52); end(); }
    @Test public void q0() throws Exception { ride("heritage"); }
    @Test public void q1() throws Exception { ride("atelier"); }
    @Test public void q2() throws Exception { ride("digital"); }
    @Test public void q3() throws Exception { ride("autoroute"); }
    @Test public void q4() throws Exception { ride("tokyo"); }
    @Test public void q5() throws Exception { ride("rallye"); }
    @Test public void q6() throws Exception { ride("projection"); }
    /** the ground softened, then faded */
    @Test public void q7() throws Exception { ground = true; begin("heritage", "n-blur"); roll(6);
        for (int i = 0; i <= 26; i++) { Backdrop.blur = i * 100 / 26; Backdrop.veiled(); roll(1); } roll(8); for (int i = 0; i <= 26; i++) { Backdrop.keep = 100 - i * 75 / 26; Backdrop.veiled(); roll(1); } roll(10); end(); }
    // ---- 3.60: eight more (join60.sh)
    @Test public void r0() throws Exception { ride("endurance"); }
    @Test public void r1() throws Exception { ride("stand"); }
    @Test public void r2() throws Exception { ride("dtm"); }
    @Test public void r3() throws Exception { ride("arcade"); }
    @Test public void r5() throws Exception { foot("fluo", false); foot("fluo", true); }
    @Test public void r6() throws Exception { ride("banc"); }
    /** the pressure goes up and down, or the car does */
    static void foot(String skin, boolean light) throws Exception { ground = true; boolean car = skin.equals("electrique"); begin(skin, (light ? "m-" : "n-") + skin, light ? "light" : "dark"); View g = find(a.getWindow().getDecorView(), Backdrop.class); float push = 0, speed = 0.3f, most = 0;
        java.lang.reflect.Method aim = Backdrop.class.getDeclaredMethod("aim", long.class); aim.setAccessible(true); if (car) go = 30; roll(20);
        for (int i = 0; i < 80; i++) { double k = 0.5 - 0.5 * Math.cos(i / 80.0 * Math.PI * 2); Obd.mapKpa = 100 + (int) (150 * Math.pow(k, 0.7)); if (car) go = 30 + (int) (90 * Math.min(1, i / 55.0));
            // as onChip() does it, with what the car says
            float to = (Float) aim.invoke(g, android.os.SystemClock.uptimeMillis()); push += (to - push) * 0.04f * (to > push ? 5 : 2.2f); speed += (Car.speed / 130f - speed) * 0.032f; most = Math.max(most, push); set(g, "push", push); set(g, "speed", speed); roll(1); }
        if (most < 0.4f) throw new AssertionError("push only " + most); System.err.println("PUSH " + skin + " " + most); go = -1; end(); ac.pause().stop().destroy(); }
    @Test public void r4() throws Exception { foot("turbo", false); foot("turbo", true); }
    @Test public void r7() throws Exception { foot("electrique", false); foot("electrique", true); }
    /** what the ground answers to, as onChip() works it out: the music that starts and stops, or the pedal */
    static void lively(String skin, boolean light) throws Exception { ground = true; begin(skin, (light ? "m-" : "n-") + skin, light ? "light" : "dark"); View g = find(a.getWindow().getDecorView(), Backdrop.class); boolean car = skin.equals("cockpit") || skin.equals("hexagone"); float push = 0, speed = 0.2f, most = 0; int n = light ? 62 : 92;
        java.lang.reflect.Method aim = Backdrop.class.getDeclaredMethod("aim", long.class); aim.setAccessible(true);
        for (int i = 0; i < n; i++) { if (car) { double q = i < 45 ? i / 45.0 : 0.45 + 0.4 * (i - 45) / 45.0; go = 20 + (int) (75.0 * i / n); rev = 900 + (int) (2900 * q); }
            float to = Backdrop.answers(skin.equals("hexagone") ? Backdrop.CELLS : skin.equals("console") ? Backdrop.PLATES : car ? Backdrop.TACHO : skin.equals("hifi") ? Backdrop.ALU : skin.equals("studio") ? Backdrop.STEPS : Backdrop.DIAL) ? (Float) aim.invoke(g, android.os.SystemClock.uptimeMillis()) : 0; push += (to - push) * 0.04f * (to > push ? 5 : 2.2f); speed += (Car.speed / 130f - speed) * 0.032f; most = Math.max(most, push); set(g, "push", push); set(g, "speed", speed); roll(1); }
        go = rev = -1; if (!skin.equals("montre") && most < 0.4f) throw new AssertionError("push only " + most); if (!light) sweep(0.62f, 0.95f, 20); end(); ac.pause().stop().destroy(); }
    @Test public void u0() throws Exception { lively("hifi", false); lively("hifi", true); }
    @Test public void u1() throws Exception { lively("studio", false); lively("studio", true); }
    @Test public void u2() throws Exception { lively("montre", false); lively("montre", true); }
    @Test public void u3() throws Exception { lively("cockpit", false); lively("cockpit", true); }
    /** those that were changed */
    static void again(int n, String... skins) throws Exception { for (String s : skins) { ground = true; begin(s, "n-" + s); roll(n); end(); ac.pause().stop().destroy(); begin(s, "m-" + s, "light"); roll(n * 3 / 4); end(); ac.pause().stop().destroy(); } }
    @Test public void u4() throws Exception { again(44, "digital"); }
    @Test public void u8() throws Exception { again(44, "sellerie"); }
    @Test public void u5() throws Exception { again(44, "stand"); }
    @Test public void u7() throws Exception { again(44, "trame"); }
    @Test public void v0() throws Exception { again(100, "showroom"); }
    @Test public void v1() throws Exception { lively("hexagone", false); lively("hexagone", true); }
    @Test public void v2() throws Exception { again(100, "orbite"); }
    @Test public void v3() throws Exception { lively("console", false); lively("console", true); }
    @Test public void v4() throws Exception { again(62, "fluo"); }
    @Test public void v5() throws Exception { begin("showroom", "n-kinds"); a.showSettings(true); roll(6); a.openPage("Apparence"); roll(20);
        for (String k : new String[] { "Sport", "Ambiances", "Rétro" }) { ThemeShots.described(a.getWindow().getDecorView(), "Thèmes " + k).performClick(); roll(26); } end(); }
    @Test public void u6() throws Exception { begin("montre", "n-kinds"); a.showSettings(true); roll(6); a.openPage("Apparence"); roll(20);
        for (String k : new String[] { "Rétro", "Sport", "Matières" }) { ThemeShots.described(a.getWindow().getDecorView(), "Thèmes " + k).performClick(); roll(26); } end(); }
    @Test public void r8() throws Exception { begin("endurance", "n-kinds"); a.showSettings(true); roll(6); a.openPage("Apparence"); roll(22);
        for (String k : new String[] { "Route", "Rétro", "Sport" }) { ThemeShots.described(a.getWindow().getDecorView(), "Thèmes " + k).performClick(); roll(26); } end(); }
}
