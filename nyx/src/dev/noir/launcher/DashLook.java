package dev.noir.launcher;

/** Tells two cameras apart from very small grey copies of their pictures. */
final class DashLook {
    static final int W = 32, H = 18;

    private DashLook() { }

    /** small grey copy of an RGBA picture */
    static float[] of(java.nio.ByteBuffer rgba, int w, int h) {
        float[] t = new float[W * H];
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int x0 = x * w / W, x1 = (x + 1) * w / W, y0 = y * h / H, y1 = (y + 1) * h / H, s = 0, n = 0;
            for (int j = y0; j < y1; j += 3) for (int i = x0; i < x1; i += 3) {
                int o = (j * w + i) * 4;
                s += (rgba.get(o) & 255) + 2 * (rgba.get(o + 1) & 255) + (rgba.get(o + 2) & 255);
                n += 4;
            }
            t[y * W + x] = s / (float) Math.max(1, n);
        }
        return t;
    }

    /** spread of the greys: near 0 in the dark */
    static float contrast(float[] a) { return (float) Math.sqrt(cov(a, a)); }

    /** 1 = same view, around 0 = nothing in common; light and exposure don't count */
    static float like(float[] a, float[] b) {
        double d = Math.sqrt(cov(a, a) * cov(b, b));
        return d < 1e-3 ? 0 : (float) (cov(a, b) / d);
    }

    private static double cov(float[] a, float[] b) {
        // row by row: both views are bright above and dark below, which would make them look related
        double s = 0;
        for (int y = 0; y < H; y++) {
            double ma = 0, mb = 0;
            for (int x = 0; x < W; x++) { ma += a[y * W + x]; mb += b[y * W + x]; }
            ma /= W; mb /= W;
            for (int x = 0; x < W; x++) s += (a[y * W + x] - ma) * (b[y * W + x] - mb);
        }
        return s / a.length;
    }
}
