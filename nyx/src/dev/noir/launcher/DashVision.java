package dev.noir.launcher;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Road users in an 832-wide RGBA picture, with YOLOX-nano (Apache 2.0). Two looks: everything, then the far centre. */
final class DashVision {
    static final int IN = 416, W = 2 * IN;
    private final OrtEnvironment env = OrtEnvironment.getEnvironment();
    private final OrtSession session;
    private final String input;
    private final float[] planes = new float[3 * IN * IN];
    private final FloatBuffer buf = ByteBuffer.allocateDirect(planes.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();

    DashVision(byte[] model, int threads) throws Exception {
        OrtSession.SessionOptions o = new OrtSession.SessionOptions();
        o.setIntraOpNumThreads(threads);
        // its threads sleep between two looks: by default they turn round and round, and take from the 3D car and the screens
        o.addConfigEntry("session.intra_op.allow_spinning", "0");
        o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        session = env.createSession(model, o);
        input = session.getInputNames().iterator().next();
    }

    void close() { try { session.close(); } catch (Exception ignored) { } }

    /** horizon = fraction of the height where the road vanishes, vanish = fraction of the width, bonnet = under it is our own car */
    List<DashBox> find(byte[] rgba, int h, float horizon, float vanish, float bonnet, float min, boolean far) throws Exception {
        // our own bonnet and dashboard are greyed out: the model takes them for a car right in front
        int stop = Math.min(h, Math.round((bonnet + .02f) * h));
        List<DashBox> all = new ArrayList<DashBox>();
        // whole picture, halved
        int hh = Math.min(IN, h / 2);
        java.util.Arrays.fill(planes, 114f);
        for (int y = 0; y < hh && 2 * y + 1 < stop; y++) {
            int a = y * 2 * W * 4, b = a + W * 4, p = y * IN;
            for (int x = 0; x < IN; x++, a += 8, b += 8, p++) {
                for (int c = 0; c < 3; c++)
                    planes[(2 - c) * IN * IN + p] = ((rgba[a + c] & 255) + (rgba[a + 4 + c] & 255) + (rgba[b + c] & 255) + (rgba[b + 4 + c] & 255)) * .25f;
            }
        }
        run(all, 0, 0, 2, h, min, false);
        if (far) {
            int cx = clamp(Math.round(vanish * W) - IN / 2, 0, W - IN), ch = Math.min(IN, h);
            int cy = clamp(Math.round(horizon * h) - IN / 2, 0, h - ch);
            java.util.Arrays.fill(planes, 114f);
            for (int y = 0; y < ch && cy + y < stop; y++) {
                int a = ((cy + y) * W + cx) * 4, p = y * IN;
                for (int x = 0; x < IN; x++, a += 4, p++)
                    for (int c = 0; c < 3; c++) planes[(2 - c) * IN * IN + p] = rgba[a + c] & 255;
            }
            run(all, cx, cy, 1, h, min, true);
        }
        return nms(all);
    }

    private static int clamp(int v, int a, int b) { return Math.max(a, Math.min(b, v)); }

    private void run(List<DashBox> out, int ox, int oy, float k, int h, float min, boolean crop) throws Exception {
        buf.clear();
        buf.put(planes);
        buf.rewind();
        OnnxTensor t = OnnxTensor.createTensor(env, buf, new long[]{1, 3, IN, IN});
        OrtSession.Result r = null;
        try {
            r = session.run(Collections.singletonMap(input, t));
            FloatBuffer f = ((OnnxTensor) r.get(0)).getFloatBuffer();
            int n = 0;
            for (int s = 8; s <= 32; s *= 2) {
                int g = IN / s;
                for (int gy = 0; gy < g; gy++) for (int gx = 0; gx < g; gx++, n += 85) {
                    float obj = f.get(n + 4);
                    if (obj < min) continue;
                    int best = -1;
                    float bs = 0;
                    for (int c = 0; c < 8; c++) {
                        if (c == 4 || c == 6) continue;   // aeroplane, train
                        float v = f.get(n + 5 + c);
                        if (v > bs) { bs = v; best = c; }
                    }
                    if (best < 0 || obj * bs < min) continue;
                    float cx = (f.get(n) + gx) * s, cy = (f.get(n + 1) + gy) * s;
                    float w = (float) Math.exp(f.get(n + 2)) * s, hh = (float) Math.exp(f.get(n + 3)) * s;
                    float x0 = cx - w / 2, y0 = cy - hh / 2, x1 = cx + w / 2, y1 = cy + hh / 2;
                    // cut by the edge of the centre crop: the whole picture has it better
                    if (crop && (x0 < 4 && ox > 0 || x1 > IN - 4 && ox + IN < W || y0 < 4 && oy > 0 || y1 > IN - 4 && oy + IN < h)) continue;
                    DashBox b = new DashBox();
                    b.kind = best;
                    b.score = obj * bs;
                    b.x0 = Math.max(0, (x0 * k + ox) / W);
                    b.y0 = Math.max(0, (y0 * k + oy) / h);
                    b.x1 = Math.min(1, (x1 * k + ox) / W);
                    b.y1 = Math.min(1, (y1 * k + oy) / h);
                    if (b.x1 > b.x0 && b.y1 > b.y0) out.add(b);
                }
            }
        } finally {
            if (r != null) r.close();
            t.close();
        }
    }

    private static List<DashBox> nms(List<DashBox> in) {
        Collections.sort(in, new Comparator<DashBox>() {
            @Override public int compare(DashBox a, DashBox b) { return Float.compare(b.score, a.score); }
        });
        List<DashBox> out = new ArrayList<DashBox>();
        for (DashBox b : in) {
            boolean keep = true;
            for (DashBox o : out) if (b.vehicle() == o.vehicle() && b.iou(o) > .5f) { keep = false; break; }
            if (keep) out.add(b);
        }
        return out;
    }
}
