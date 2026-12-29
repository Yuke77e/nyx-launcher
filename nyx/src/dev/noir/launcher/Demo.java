package dev.noir.launcher;

/** Made-up engine values, faults and tyres, to try the diagnostic without an adapter. Kept in memory only. */
final class Demo {
    static boolean on;
    static int t;                                        // seconds since it started

    private static double wave(double period) { return Math.sin(t / period); }

    static int rpm() { return on ? 820 + (int) (Math.max(0, wave(5)) * 1400) : Car.rpm; }
    static int speed() { return on ? 0 : Car.speed; }
    static int coolant() { return on ? 88 : Car.water(); }
    static int intake() { return on ? 31 + (int) (wave(20) * 3) : Obd.intake; }
    static float volts() { return on ? 14.1f + (float) wave(3) * .1f : Car.volts(); }
    static int railBar() { return on ? 310 + (int) (Math.max(0, wave(5)) * 650) : Obd.railBar; }
    static float boostBar() { return on ? .08f + (float) Math.max(0, wave(5)) * .7f : Obd.boostBar(); }
    static int load() { return on ? 22 + (int) (Math.max(0, wave(5)) * 50) : Obd.load; }
    static int pedal() { return on ? (int) (Math.max(0, wave(5)) * 45) : Obd.pedal; }
    static float maf() { return on ? 11 + (float) Math.max(0, wave(5)) * 45 : Obd.maf; }
    static int runtime() { return on ? 600 + t : Obd.runtime; }

    private static final float[] TYRES = { 2.2f, 1.7f, 2.4f, 2.4f };
    static float tyre(int i) { return on ? TYRES[i] : Esp.tyre(i); }

    /** what the four battery steps find */
    static final float[] BATTERY = { 12.5f, 10.4f, 14.1f, 13.8f };

    static Obd.Faults faults(boolean cleared) {
        Obd.Faults f = new Obd.Faults();
        f.heard = true;
        f.lamp = cleared ? 0 : 1;
        if (!cleared) {
            java.util.Collections.addAll(f.stored, "P0524", "P0401", "P0463");
            f.pending.add("P0087");
            f.frozen = "P0524";
            java.util.Collections.addAll(f.frame, new String[] { "Régime", "2150 tr/min" }, new String[] { "Vitesse", "90 km/h" }, new String[] { "Eau", "89 °C" });
        }
        Obd.tests(f, 0, cleared ? 0x7F : 0x0F, 0xEB, cleared ? 0xEB : 0x88);
        f.kmLamp = cleared ? -1 : 84;
        f.kmClear = cleared ? 0 : 1234;
        f.starts = cleared ? 0 : 27;
        f.volts = volts();
        return f;
    }
}
