package dev.noir.launcher;
/** java -ea: the frost glides between readings, small steps and refreezing are immediate. */
public class E {
    public static void main(String[] z) {
        Glass.Ease e = new Glass.Ease(); long t = 1000; e.step(t);
        float prev = 0, big = 0; int still = 0, n = 0;
        for (int i = 1; i <= 300; i++) {      // a reading every 250 ms (the test bench), a frame every 33 ms
            t += 33; if (i % 8 == 0 && i < 240) Glass.melt[0] += 0.02f;
            boolean going = e.step(t);
            if (i > 24 && i < 230) { float d = e.shown[0] - prev; big = Math.max(big, d); n++; if (d == 0) still++; }
            prev = e.shown[0];
            if (i == 299 && (going || e.shown[0] != Glass.melt[0])) throw new AssertionError("never arrives");
        }
        if (big > 0.006f || still > n / 8) throw new AssertionError("jumps " + big + " still " + still + "/" + n);
        System.out.println("ok glides, largest step " + big + ", still " + still + "/" + n);
        Glass.melt[0] += 0.004f; if (e.step(t += 1000) || e.shown[0] != Glass.melt[0]) throw new AssertionError("small step");
        Glass.melt[0] = 0f; if (e.step(t += 33) || e.shown[0] != 0f) throw new AssertionError("refrozen");
        System.out.println("ok small step and refreeze immediate");
    }
}
