package dev.noir.launcher;
import android.content.*; import android.view.*;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
/** Cold engine, fill-ups, starts and oversights on the real screens. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class IdeasTest {
    static View root; static MainActivity A;
    static void feed(int n, String... l) throws Exception { for (int i = 0; i < n; i++) { for (String x : l) Esp.parse(x, false); LearnTest.idle(1000); java.lang.reflect.Field f = Extras.class.getDeclaredField("watchedAt"); f.setAccessible(true); f.setLong(A.extras, 0); A.extras.watch(); } }
    static boolean on(String s) { return LearnTest.find(root, s) != null; }
    @Test public void go() throws Exception {
        Living.broken = true; Backdrop.atOnce = true; Intro.shown = true;
        SharedPreferences p = RuntimeEnvironment.getApplication().getSharedPreferences("noir", 0);
        StringBuilder b = new StringBuilder(); float[] v = { 10.9f, 10.8f, 10.8f, 10.6f, 10.7f, 10.4f, 10.5f, 10.1f, 9.8f, 9.3f }; long d = 1798000000000L; for (int i = 0; i < v.length; i++) b.append(i + 1).append(';').append(d + i * 40000000L).append(";12.4;").append(v[i]).append(";1.0;20|");
        p.edit().clear().putBoolean("intro", false).putString("starts", b.toString()).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); LearnTest.idle(2500); a.extras.hideSummary(); A = a; root = a.getWindow().getDecorView();
        for (int i = 0; i < 3; i++) feed(1, "C:id=99,avant=12.1,min=9.2,sec=1.4,eau=4"); System.out.println("DEMARRAGE " + a.extras.starts().all.size() + " " + on("Batterie faible au démarrage") + " " + a.metric("crank")[0]); LearnTest.shot(a, "i1"); a.extras.hideBanner();
        a.showCar(true); a.selectCarTab(0); String key = "G:key=1,fl=0,fr=0,rl=0,rr=0";
        feed(3, key, "M:v=0,rpm=2900,eau=22,volt=14.1,g=3,hand=0,range=431"); System.out.println("FROID " + Gauge.cold); LearnTest.shot(a, "i2");
        feed(3, "M:v=0,rpm=2900,eau=85,volt=14.1,g=3,hand=0,range=431"); System.out.println("85 " + Gauge.cold);
        feed(5, "M:v=30,rpm=1500,eau=85,volt=14.1,g=3,hand=1,range=431"); System.out.println("FREIN " + on("Frein à main serré")); LearnTest.shot(a, "i3"); a.extras.hideBanner();
        feed(38, "F:fuel=20", "O:km=293300", "L:tl=1,tr=0,lb=1", "M:v=60,rpm=1500,eau=85,volt=14.1,g=3,hand=0,range=431"); System.out.println("CLIGNO " + on("Clignotant resté allumé")); a.extras.hideBanner();
        feed(70, "F:fuel=20", "O:km=293300", "L:tl=0,tr=0,lb=1", "M:v=60,rpm=1500,eau=85,volt=14.1,g=3,hand=0,range=431");
        feed(2, "G:key=0,fl=0,fr=0,rl=0,rr=0"); feed(64, "F:fuel=95", "O:km=293301", key, "M:v=60,rpm=1500,eau=85,volt=14.1,g=3,hand=0,range=431"); System.out.println("PLEIN " + on("Plein repéré") + " froid " + Gauge.cold + " " + p.getString("fillFound", "")); 
        a.extras.hideBanner(); a.selectCarTab(5); LearnTest.idle(500); LearnTest.shot(a, "i4"); a.fills.entry(a.fills.found().getJSONObject(0)); LearnTest.idle(500); LearnTest.shot(a, "i5"); a.fills.closeEntry();
        System.out.println("NOTE " + a.fills.add(46.2, 80, 293301, true, a.fills.found().getJSONObject(0)).replace("\n", " ") + " reste " + a.fills.found().length() + " " + p.getString("fills", ""));
        a.showCar(false); MainActivity.settingsPage = "Voiture"; a.showSettings(true); LearnTest.idle(500); LearnTest.shot(a, "i6");
    }
}
