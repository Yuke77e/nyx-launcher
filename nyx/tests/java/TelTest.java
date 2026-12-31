package dev.noir.launcher;
import android.content.*; import android.view.*; import java.util.*;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
/** Settings of the iPhone's calls and messages. */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TelTest {
    static View root;
    static void say(String more) throws Exception { Esp.parse("S:can=1", false); System.out.print(Tel.line("{\"t\":\"tel\"," + more + "}") ? "" : "PAS LU "); LearnTest.idle(400); }
    static boolean on(String s) { return LearnTest.find(root, s) != null; }
    static final String REST = ",\"appels\":1,\"manques\":1,\"agenda\":0,\"arret\":\"texte\",\"roule\":\"nom\",\"sec\":6,\"page\":\"deux\",\"nav\":1,\"applis\":[[\"com.apple.MobileSMS\",\"Message\",1],[\"net.whatsapp.WhatsApp\",\"WhatsApp\",0]]";
    static void tap(String s) throws Exception { View c = LearnTest.find(root, s); while (c != null && !c.performClick()) c = (View) c.getParent(); LearnTest.idle(300); Thread.sleep(150); }
    @Test public void go() throws Exception {
        Living.broken = true; Backdrop.atOnce = true; Intro.shown = true;
        RuntimeEnvironment.getApplication().getSharedPreferences("noir", 0).edit().clear().putBoolean("intro", false).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); LearnTest.idle(2500); a.extras.hideSummary(); root = a.getWindow().getDecorView();
        java.io.ByteArrayOutputStream sent = new java.io.ByteArrayOutputStream(); java.lang.reflect.Field o = Esp.class.getDeclaredField("out"); o.setAccessible(true); o.set(null, sent);
        a.showSettings(true); LearnTest.shot(a, "t0"); a.openPage("iPhone"); LearnTest.idle(300); System.out.println("SANS " + on("L'ESP32 n'est pas entendu."));
        say("\"fw\":0" + REST); System.out.println("V18 " + on("Il faut la version 19 du programme de l'ESP32."));
        say("\"fw\":1,\"on\":0,\"lien\":0,\"paires\":0,\"fen\":0,\"bat\":-1" + REST); System.out.println("ETEINT " + !on("Appels") + " " + a.metric("phone")[0]); tap("Oui");
        say("\"fw\":1,\"on\":1,\"lien\":0,\"paires\":0,\"fen\":1,\"bat\":-1" + REST); System.out.println("CHERCHE " + !on("Chercher 2 minutes")); LearnTest.shot(a, "t1");
        say("\"fw\":1,\"on\":1,\"lien\":2,\"paires\":1,\"fen\":0,\"bat\":-1" + REST); LearnTest.shot(a, "t2");
        say("\"fw\":1,\"on\":1,\"lien\":3,\"paires\":1,\"fen\":0,\"bat\":83" + REST); System.out.println("RELIE " + on("iPhone relié.") + " " + on("Messages (SMS et iMessage)") + " " + a.metric("phone")[0]); LearnTest.shot(a, "t3"); tap("Page TEL"); System.out.println("NAV " + on("Page Navigation, à la place de la rue")); tap("10 s"); tap("Essayer"); tap("Oublier");
        View t = LearnTest.find(root, "WhatsApp"); t.requestRectangleOnScreen(new android.graphics.Rect(0, 0, 10, 300), true); LearnTest.idle(300); LearnTest.shot(a, "t4");
        System.out.println("ENVOYE " + sent.toString("UTF-8").replace("\n", " | ")); System.out.println("AUTRE " + !Tel.line("{\"t\":\"list\"}")); Tel.forget(); System.out.println("OUBLIE " + a.metric("phone")[0]);
    }
}
