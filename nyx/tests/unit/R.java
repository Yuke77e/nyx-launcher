package dev.noir.launcher;

/** java -ea dev.noir.launcher.R : parking sensors. */
public class R {
    public static void main(String[] x) {
        int[] v = { -1, -1, 35, 120, -1, 400, -1, -1 };
        Radar.set(v, 1000);
        assert Radar.cm(0, 1000) == -1 && Radar.cm(2, 1000) == 35 && Radar.cm(5, 1000) == -1;
        assert Radar.nearest(1500) == 35 && Radar.level(35) == 0 && Radar.level(60) == 1 && Radar.level(120) == 2;
        assert Radar.shown(6, 1500) && !Radar.shown(25, 1500) && !Radar.shown(6, 4000);
        Radar.limit = 0;
        assert !Radar.shown(6, 1500);
        float[] o = new float[(Radar.STEPS + 1) * 6];
        assert Radar.arc(0, 0, o, 0) == o.length && o[0] < 0 && o[2] < -1.8f;      // front left
        Radar.arc(7, 0, o, 0);
        assert o[0] > 0 && o[2] > 1.8f;                                              // rear right
        Radar.set(v, 1000);
        assert Radar.closest(0, 1100) == 2 && Radar.closest(1, 1100) == -1;
        assert Radar.lit(20, 12345) && Radar.lit(100, 0) && !Radar.lit(100, 500);
        float[] p = Radar.place(2, 35);
        assert p[0] > 0 && p[1] < -2.2f;
        // the test drive: never jumps, stops short of the post, road = distance covered
        for (float t = 0; t < 9.9f; t += 0.02f) {
            assert Bench.ahead(t) - Bench.ahead(t + 0.02f) >= -1e-4f && Bench.ahead(t) - Bench.ahead(t + 0.02f) < 0.012f : t;
            assert Math.abs((Bench.ahead(t) - Bench.ahead(t + 0.02f)) / 0.02f - Bench.pace(t + 0.01f)) < 0.02f : t;
        }
        assert Math.abs(Bench.ahead(9f) - Bench.STOP) < 1e-3f && Bench.pace(9f) == 0f;
        System.out.println("R ok");
    }
}
