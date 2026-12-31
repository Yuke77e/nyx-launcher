package dev.noir.launcher;
import android.content.*; import android.view.*;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RepairTest {
    @Test public void go() throws Exception {
        Living.broken = true; Backdrop.atOnce = true; Intro.shown = true; Adb.port = 1;
        RuntimeEnvironment.getApplication().getSharedPreferences("noir", 0).edit().clear().putBoolean("intro", false).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); LearnTest.idle(2500); a.extras.hideSummary(); View root = a.getWindow().getDecorView();
        a.showSettings(true); View v = null;
        for (String p : new String[] { "LIVI", "CarPlay", "LIVI et CarPlay" }) { try { a.openPage(p); LearnTest.idle(300); } catch (Exception e) { } v = LearnTest.find(root, "Réparer"); if (v != null) { System.out.println("PAGE " + p); break; } }
        v.requestRectangleOnScreen(new android.graphics.Rect(0, 0, 10, 200), true); LearnTest.idle(300); LearnTest.shot(a, "rp");
        View c = v; while (c != null && !c.performClick()) c = (View) c.getParent();
        Thread.sleep(1500); LearnTest.idle(300); System.out.println("TOAST " + org.robolectric.shadows.ShadowToast.getTextOfLatestToast() + " VERSION " + MainActivity.VERSION);
    }
}
