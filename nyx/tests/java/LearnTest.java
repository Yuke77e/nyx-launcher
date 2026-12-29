package dev.noir.launcher;
import android.app.Activity; import android.content.*; import android.graphics.*; import android.os.Looper; import android.view.*; import android.widget.*;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
import java.io.*; import java.net.*; import java.time.Duration; import java.util.*; import static org.robolectric.Shadows.shadowOf;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LearnTest {
    static void idle(long ms) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); }
    static void shot(Activity a, String n) throws Exception { idle(30); View v = a.getWindow().getDecorView(); Bitmap b = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (OutputStream o = new FileOutputStream("target/shots/" + n + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } }
    static View find(View v, String t) { if (v instanceof TextView && t.contentEquals(((TextView) v).getText())) return v;
        if (v instanceof ViewGroup) for (int i = ((ViewGroup) v).getChildCount() - 1; i >= 0; i--) { View f = find(((ViewGroup) v).getChildAt(i), t); if (f != null) return f; } return null; }
    @Test public void go() throws Exception {
        // the real kombi.py answers on 3160: esp32/tests/fausse_voiture.py, started by run.sh
        Living.broken = true; Backdrop.atOnce = true; Intro.shown = true;
        SharedPreferences p = RuntimeEnvironment.getApplication().getSharedPreferences("noir", 0); p.edit().clear().putBoolean("intro", false).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); idle(2500); a.extras.hideSummary();
        View root = a.getWindow().getDecorView();
        a.showSettings(true); a.openPage("Voiture"); shot(a, "l0");
        find(root, "Apprentissage").performClick();
        for (int i = 0; i < 40 && find(root, "Frein") == null; i++) { Thread.sleep(100); idle(200); }
        Thread.sleep(500); shot(a, "l1");
        ((View) find(root, "Clignotant gauche").getParent()).performClick();
        boolean s = false; long end = System.currentTimeMillis() + 14000;
        while (System.currentTimeMillis() < end) { Thread.sleep(60); idle(60);
            if (!s && find(root, "Mettre le clignotant gauche") != null) { Thread.sleep(400); idle(0); shot(a, "l2"); s = true; }
            if (find(root, "Confirmé") != null && find(root, "Confirmé").getRootView() == root && find(root, "Clignotant gauche") != null && s) { shot(a, "l3"); break; } }
        for (int i = 0; i < 50; i++) { Thread.sleep(60); idle(60); }
        shot(a, "l4");
        System.out.println("LAMPS " + Esp.lamps() + " ext " + Esp.ext + " km " + Esp.km + " rev " + Esp.lampsFresh());
        a.onBackPressed(); System.out.println("CLOSED " + !a.learn.showing());
    }
}
