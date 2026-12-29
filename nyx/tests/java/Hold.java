package dev.noir.launcher;
import android.content.*; import android.view.*; import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Hold {
    static void ev(MainActivity a, long t, int kind, float x, float y) { MotionEvent e = MotionEvent.obtain(t, android.os.SystemClock.uptimeMillis(), kind, x, y, 0); a.dispatchTouchEvent(e); e.recycle(); }
    /** a short touch anywhere on a tile never opens the edit mode, a long one does; whichever way the touch ends, whatever the theme */
    @Test public void hold() throws Exception {
        for (String skin : new String[] { "nyx", "verre" }) for (int end : new int[] { 1, 3 }) for (float[] f : new float[][] { { 0.9f, 0.12f }, { 0.1f, 0.9f }, { 0.5f, 0.5f } }) {
            SharedPreferences p = ThemeShots.prefs(); p.edit().putString("skin", skin).putString("tiles", "big|0|0|2|2|k=clock\nvalues|2|0|2|2|speed,rpm\n").commit(); Intro.shown = true;
            MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); ThemeShots.idle(1500); a.extras.hideSummary();
            View v = a.grid.getChildAt(0); int[] q = new int[2]; v.getLocationOnScreen(q); float x = q[0] + v.getWidth() * f[0], y = q[1] + v.getHeight() * f[1];
            for (int hold : new int[] { 300, 600 }) {
                long t = android.os.SystemClock.uptimeMillis(); ev(a, t, 0, x, y); ThemeShots.idle(hold); boolean during = a.grid.editing; ev(a, t, end, x, y); ThemeShots.idle(900);
                System.out.println("Hold ok? " + skin + " end " + end + " at " + f[0] + " " + hold + " ms: during " + during + " after " + a.grid.editing + " rot " + v.getRotationY() + " " + v.getScaleX());
                if (a.grid.editing != (hold > 450)) throw new AssertionError("edit mode after " + hold);
            }
            a.finish();
        }
    }
}
