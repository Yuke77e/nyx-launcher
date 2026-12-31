package dev.noir.launcher;
import android.content.*; import android.view.*;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
/** Steering wheel buttons and reversing lines that follow the wheel. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WheelTest {
    static void key(String l) throws Exception { Esp.parse(l, false); LearnTest.idle(600); }
    @Test public void go() throws Exception {
        Living.broken = true; Backdrop.atOnce = true; Intro.shown = true;
        SharedPreferences p = RuntimeEnvironment.getApplication().getSharedPreferences("noir", 0); p.edit().clear().putBoolean("intro", false).putString("wheelKeys", "3l=car;2l=night;6s=cp:accept;1l=cam;0s=now;0l=swap").commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); LearnTest.idle(2500); a.extras.hideSummary(); View root = a.getWindow().getDecorView();
        key("B:08=1"); System.out.println("RIEN " + (a.carPanel == null || a.carPanel.getVisibility() != View.VISIBLE)); key("B:08=2"); System.out.println("VOITURE " + (a.carPanel.getVisibility() == View.VISIBLE)); a.showCar(false);
        key("B:04=2"); System.out.print("NUIT " + a.night.showing()); key("B:04=2"); System.out.println(" " + !a.night.showing());
        MainActivity.settingsPage = "Voiture"; a.showSettings(true); MainActivity.settingsPage = "Voiture"; a.fillSettings(); LearnTest.idle(300); View t = LearnTest.find(root, "Appuyer dessus"); Rect(t); LearnTest.shot(a, "k1");
        t.performClick(); key("B:80=2"); LearnTest.shot(a, "k2"); View c = LearnTest.find(root, "Caméra arrière"); while (c != null && !c.performClick()) c = (View) c.getParent(); LearnTest.idle(500); System.out.println("REGLE " + p.getString("wheelKeys", ""));
        Dash.prefs = p; Dash.state = Dash.LIVE; java.lang.reflect.Field on = Dash.class.getDeclaredField("on"); on.setAccessible(true); on.setBoolean(null, true); Dash.here = true; key("B:80=2"); System.out.print("CAMERA " + Dash.reversing); key("B:80=2"); System.out.print(" " + !Dash.reversing); key("B:80=2"); Dash.reverse(true); key("B:80=2"); System.out.println(" " + Dash.reversing);
        Dash.rear = Dash.reversing = true; Dash.recording = 1; float[] w = { 0, 90, -200, 540 };
        for (int k = 0; k < 6; k++) { DashPane.Over o = new DashPane.Over(a, false); o.layout(0, 0, 1280, 720); Dash.pictureAt = android.os.SystemClock.elapsedRealtime(); p.edit().putBoolean("dashMirror", k != 4).putBoolean("dashMarks", k != 5).commit(); Esp.parse("V:deg=" + (k < 4 ? w[k] : 200), false); BackTest.shot(o, "w" + k); }
    }
    static void Rect(View v) { v.requestRectangleOnScreen(new android.graphics.Rect(0, -100, 10, 300), true); }
}
