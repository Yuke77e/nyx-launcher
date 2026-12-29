package dev.noir.launcher;
import android.graphics.*; import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import java.io.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SceneShots {
    @Test public void sheet() throws Exception {
        float[] h = { 7.6f, 9.5f, 13, 16, 17.0f, 18, 22, 15, 14, 15, 12, 23 }; int[] k = { 0, 0, 1, 2, 0, 0, 0, 3, 65, 95, 73, 63 };
        int W = 480, H = 500; Bitmap b = Bitmap.createBitmap(W * 4, H * 3, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b);
        for (int i = 0; i < 12; i++) { Landscape l = new Landscape(); l.set(W, H, h[i], 7.7f, 17.2f, k[i], 0.74f, 1); c.save(); c.translate(i % 4 * W, i / 4 * H); c.clipRect(0, 0, W, H); l.draw(c, k[i] == 95 ? 6.51f : 3); c.restore(); }
        save(b, "scenes");
        b = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888); Landscape l = new Landscape(); l.set(1280, 720, 16.9f, 7.7f, 17.2f, 1, 0.74f, 1); l.draw(new Canvas(b), 5); save(b, "wide");
    }
    static void save(Bitmap b, String n) throws Exception { try (OutputStream o = new FileOutputStream("target/shots/" + n + ".png")) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } }
}
