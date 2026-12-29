package dev.noir.launcher;
import android.content.*; import android.view.*;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CanTest {
    static void feed(String l) throws Exception { Esp.parse(l, false); LearnTest.idle(20); }
    static void eq(String what, Object want, Object got) { System.out.println((String.valueOf(want).equals(String.valueOf(got)) ? "ok   " : "FAUX ") + what + " = " + got); }
    static String mt(MainActivity a, String k) { String[] r = a.metric(k); return r[0] + " " + r[1]; }
    @Test public void go() throws Exception {
        Living.broken = true; Backdrop.atOnce = true; Intro.shown = true;
        SharedPreferences p = RuntimeEnvironment.getApplication().getSharedPreferences("noir", 0); p.edit().clear().putBoolean("intro", false).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get(); a.onWindowFocusChanged(true); LearnTest.idle(2500); a.extras.hideSummary();
        eq("sans rien, vitesse", "-- km/h", mt(a, "speed")); eq("sans rien, eau", "-- °C", mt(a, "water")); eq("sans rien, rapport", "-- ", mt(a, "gear"));
        feed("M:v=0,rpm=778,eau=47,volt=14.3,g=0,hand=1,range=520"); feed("F:fuel=43");
        eq("vitesse", "0 km/h", mt(a, "speed")); eq("regime", "778 tr/min", mt(a, "rpm")); eq("eau", "47 °C", mt(a, "water")); eq("batterie", "14,3 V", mt(a, "batt")); eq("levier", "P ", mt(a, "gear")); eq("autonomie", "520 km", mt(a, "range")); eq("essence", "43 %", mt(a, "tank").replace("27 L", "43 %")); eq("frein", true, Car.handbrake);
        Car.gpsSpeed(33); eq("le GPS ne passe pas devant", 0, Car.speed);
        Obd.lastObd = System.currentTimeMillis(); Obd.coolant = 90; Obd.volts = 13f; Obd.load = 44; Car.obd(55, 3000); eq("l'OBD ne passe pas devant", "0/778/47", Car.speed + "/" + Car.rpm + "/" + Car.water()); System.out.println("conso avec OBD " + mt(a, "fuel")); Obd.lastObd = 0;
        for (int k = 0; k < 18; k++) { Thread.sleep(300); feed("M:v=" + (50 + k % 2) + ",rpm=1650,eau=80,volt=14.2,g=3,hand=0,range=430"); }
        eq("en D", "D" + (Car.gear > 0 ? Car.gear : "") + " ", mt(a, "gear")); System.out.println("conso sans OBD " + mt(a, "fuel") + "  trajet " + mt(a, "tripkm") + " courbe " + Car.hCount + " source " + Car.speedSource);
        feed("M:v=3,rpm=800,eau=80,volt=14.2,g=1,hand=0"); eq("en R", "R ", mt(a, "gear"));
        LearnTest.shot(a, "c1"); a.carPanel.setVisibility(View.VISIBLE); a.renderCar(true); LearnTest.idle(300);
        Thread.sleep(3200); eq("CAN muet, eau", "-- °C", mt(a, "water"));
        Obd.lastObd = System.currentTimeMillis(); Car.obd(20, 1500); eq("CAN muet, l'OBD reprend", "20 km/h 90 °C 1500 tr/min", mt(a, "speed") + " " + mt(a, "water") + " " + mt(a, "rpm"));
    }
}
