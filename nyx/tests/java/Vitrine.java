package dev.noir.launcher;
import android.content.*; import android.graphics.*; import android.view.*; import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import static org.robolectric.Shadows.shadowOf;
/** The pictures of docs/images: a home with made-up values, one per theme. tools/car3d/home.py then lays the car over them. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Vitrine {
    static final String TILES = "car|0|0|3|3|\nweather|3|0|2|2|\nbig|5|0|2|1|k=clock\nvalues|5|1|2|1|speed,rpm\nlasttrip|3|2|4|2|km,time,avg,fuel,curve\nmedia|0|3|3|1|\n";
    static void one(String id, boolean light) throws Exception {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("GMT" + (15 - java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC).getHour() >= 0 ? "+" : "") + (15 - java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC).getHour())));
        SharedPreferences p = ThemeShots.prefs(); long now = System.currentTimeMillis(), e = now - 5 * 3600_000L;
        org.json.JSONArray cv = new org.json.JSONArray(); for (int i = 0; i < 90; i++) cv.put(Math.max(0, 55 + 45 * Math.sin(i / 7.0) + 20 * Math.sin(i / 2.3)) * Math.min(1, Math.min(i, 89 - i) / 8.0));
        Weather w = ThemeShots.sample(2); w.temp = 18; w.min = 11; w.max = 20; for (int i = 0; i < 168; i++) w.hourTemp[i] += 9; for (int i = 0; i < 7; i++) { w.dayMin[i] += 9; w.dayMax[i] += 9; } w = Weather.decode(w.encode());
        p.edit().putString("skin", id).putString("theme", light ? "light" : "dark").putString("tiles", TILES).putBoolean("intro", false).putBoolean("sumOn", false).putString("weatherCache", w.encode()).putLong("weatherCacheAt", now)
            .putString("journal", new org.json.JSONArray().put(new org.json.JSONObject().put("start", e - 31 * 60000).put("end", e).put("km", 23.4).put("ms", 31 * 60000L).put("max", 112).put("fuel", 1.42).put("curve", cv)).toString()).commit();
        Intro.shown = true; MainActivity.settingsPage = null; Homes.page = 0;
        org.robolectric.android.controller.ActivityController<MainActivity> ac = Robolectric.buildActivity(MainActivity.class).setup(); MainActivity a = ac.get(); ac.visible(); a.onWindowFocusChanged(true); ThemeShots.idle(300); a.lastWeather = w;
        Bitmap art = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(art); Paint q = new Paint(1);
        q.setShader(new LinearGradient(0, 0, 300, 300, new int[] { 0xFF2A0B14, 0xFFE2643A, 0xFFF7D08A }, null, Shader.TileMode.CLAMP)); c.drawRect(0, 0, 300, 300, q); q.setShader(null); q.setColor(0xFF1C0A12); c.drawCircle(150, 170, 80, q);
        android.media.session.MediaController mc = new android.media.session.MediaSession(a, "x").getController(); org.robolectric.shadows.ShadowMediaController sm = shadowOf(mc); sm.setPackageName("CarPlay");
        sm.setMetadata(new android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Afterglow").putString("android.media.metadata.ARTIST", "Kora").putString("android.media.metadata.ALBUM", "Daylight").putLong("android.media.metadata.DURATION", 222000).putBitmap("android.media.metadata.ALBUM_ART", art).build());
        sm.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(3, 92000, 1f, android.os.SystemClock.elapsedRealtime()).build());
        a.controller = mc; a.renderTiles();
        for (int i = 0; i < 40; i++) { Obd.lastObd = System.currentTimeMillis(); Car.obd(62, 1850); Esp.parse("M:v=62,rpm=1850,eau=88,volt=14.2,g=3,hand=0,range=520", false); ThemeShots.idle(60); }
        String n = "f-" + id + (light ? "L" : ""); ThemeShots.shot(a, n + "-home"); int[] at = new int[2]; a.carTile3d.getLocationOnScreen(at);
        Fix53.say("CAR " + n + " " + at[0] + " " + at[1] + " " + a.carTile3d.getWidth() + " " + a.carTile3d.getHeight() + " " + java.util.Arrays.toString(Ui.DISC) + java.util.Arrays.toString(Ui.RING) + " fragile false");
        if (id.equals("papier") || id.equals("nyx") || id.equals("lagon")) { a.weatherScreen.show(); ThemeShots.idle(500); a.weatherScreen.view.show(0, 15f); ThemeShots.frames(a, 20); ThemeShots.shot(a, n + "-meteo"); }
        a.finish();
    }
    @Test public void sombres() throws Exception { for (Theme t : Theme.ALL) one(t.id, false); }
    @Test public void clairs() throws Exception { for (String s : new String[] { "nyx", "papier", "verre", "ciel" }) one(s, true); }
}
