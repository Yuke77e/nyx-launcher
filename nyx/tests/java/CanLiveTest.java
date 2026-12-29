package dev.noir.launcher;
import android.app.Activity; import android.content.*; import android.view.*;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CanLiveTest {
    // the real kombi.py answers on 3160: esp32/tests/fausse_voiture.py, started by run.sh
    static void live(int n) throws Exception { for (int i = 0; i < n; i++) { Thread.sleep(50); LearnTest.idle(50); } }
    @Test public void go() throws Exception {
        Living.broken = true; Backdrop.atOnce = true; Intro.shown = true;
        SharedPreferences p = RuntimeEnvironment.getApplication().getSharedPreferences("noir", 0); p.edit().clear().putBoolean("intro", false).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); LearnTest.idle(2500); a.extras.hideSummary();
        View root = a.getWindow().getDecorView(); a.canLive.show(); live(50); LearnTest.shot(a, "v1");
        ((View) LearnTest.find(root, "Régime").getParent().getParent()).performClick(); LearnTest.find(root, "Enregistrer").performClick(); live(30); LearnTest.shot(a, "v2");
        for (String t : new String[] { "Route", "Radar", "Défauts", "Trames" }) { LearnTest.find(root, t).performClick(); live(30); LearnTest.shot(a, "v-" + t.charAt(0)); }
        LearnTest.find(root, "Arrêter").performClick(); live(12); LearnTest.shot(a, "v3");
        a.onBackPressed(); System.out.println("CLOSED " + (LearnTest.find(root, "Valeurs en direct") == null));
    }
}
