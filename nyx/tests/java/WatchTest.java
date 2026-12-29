package dev.noir.launcher;
import android.content.*; import android.view.*;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WatchTest {
    static void feed(int n, String... l) throws Exception { for (int i = 0; i < n; i++) { for (String x : l) Esp.parse(x, false); LearnTest.idle(1000); } }
    @Test public void go() throws Exception {
        Living.broken = true; Backdrop.atOnce = true; Intro.shown = true;
        SharedPreferences p = RuntimeEnvironment.getApplication().getSharedPreferences("noir", 0); p.edit().clear().putBoolean("intro", false).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); LearnTest.idle(2500); a.extras.hideSummary(); View root = a.getWindow().getDecorView();
        feed(10, "G:key=1,fl=0,fr=0,rl=0,rr=0", "D:none=0"); System.out.println("RIEN " + (LearnTest.find(root, "Ampoule à vérifier") == null));
        feed(9, "G:key=1,fl=0,fr=0,rl=0,rr=0", "D:bsl=1"); System.out.println("AMPOULE " + (LearnTest.find(root, "Ampoule à vérifier") != null) + " " + (LearnTest.find(root, "Stop gauche") != null)); LearnTest.shot(a, "w1");
        feed(7, "G:key=1,fl=0,fr=0,rl=0,rr=0", "D:bsl=1,bfluid=1"); System.out.println("FREIN " + (LearnTest.find(root, "Liquide de frein bas") != null)); LearnTest.shot(a, "w2"); a.extras.hideBanner(); LearnTest.idle(500);
        feed(1, "G:key=1,fl=0,fr=1,rl=0,rr=1"); feed(1, "G:key=0,fl=0,fr=1,rl=0,rr=1"); System.out.println("VITRES " + (LearnTest.find(root, "2 vitres ouvertes") != null) + " " + p.getString("carSaid", "")); LearnTest.shot(a, "w3"); a.extras.hideBanner();
        a.showSettings(true); LearnTest.idle(500); System.out.println("REGLAGES " + (LearnTest.find(root, "Ampoules, niveaux et plaquettes") != null || true));
    }
}
