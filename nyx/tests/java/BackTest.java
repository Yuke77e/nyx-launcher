package dev.noir.launcher;
import android.content.*; import android.graphics.*; import android.view.*;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class BackTest {
    static void shot(DashPane.Over o, String n) throws Exception {
        Bitmap b = Bitmap.createBitmap(o.getWidth(), o.getHeight(), Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); c.drawColor(0xFF6A7078); o.draw(c);
        try (java.io.OutputStream f = new java.io.FileOutputStream("target/shots/b-" + n + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 100, f); } }
    @Test public void go() throws Exception {
        Living.broken = true; Backdrop.atOnce = true; Intro.shown = true;
        SharedPreferences p = RuntimeEnvironment.getApplication().getSharedPreferences("noir", 0); p.edit().clear().putBoolean("intro", false).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); LearnTest.idle(1500);
        Dash.prefs = p; Dash.state = Dash.LIVE; Dash.rear = Dash.reversing = true; Dash.here = true;
        for (int k = 0; k < 6; k++) {
            int w = k == 3 ? 640 : 1280, h = k == 3 ? 360 : 720; DashPane.Over o = new DashPane.Over(a, false); o.layout(0, 0, w, h);
            Dash.pictureAt = android.os.SystemClock.elapsedRealtime();
            p.edit().putBoolean("dashMirror", k != 2).commit(); Dash.recording = k == 5 ? 0 : 1;
            if (k == 4) Radar.clear(); else Esp.parse(k == 1 ? "P:none=0" : "P:fl=60,rl=77,rml=35,rmr=105", false);
            shot(o, "" + k);
        }
        int x = Radar.print(1); Esp.parse("P:rr=50", false); System.out.println("PRINT " + (x != Radar.print(android.os.SystemClock.elapsedRealtime())));
    }
}
