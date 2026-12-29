package dev.noir.launcher;

/** Reads the picture size in the parameter sets of H.264 and H.265. */
final class DashSize {
    private final byte[] b;
    private int at;

    private DashSize(byte[] b) { this.b = b; }

    /** {width, height}, or null when the sets don't hold it */
    static int[] of(byte[] annexB, boolean hevc) {
        for (int i = 0; i + 5 < annexB.length; i++) {
            if (annexB[i] != 0 || annexB[i + 1] != 0 || annexB[i + 2] != 1) continue;
            int type = hevc ? (annexB[i + 3] >> 1) & 63 : annexB[i + 3] & 31;
            if (type != (hevc ? 33 : 7)) continue;
            int from = i + (hevc ? 5 : 4), n = 0;
            byte[] r = new byte[annexB.length - from];
            for (int k = from; k < annexB.length; k++) {
                // 00 00 03: the 03 only keeps start codes out
                if (k >= from + 2 && annexB[k] == 3 && annexB[k - 1] == 0 && annexB[k - 2] == 0) continue;
                r[n++] = annexB[k];
            }
            try { DashSize s = new DashSize(r); return hevc ? s.h265() : s.h264(); } catch (RuntimeException e) { return null; }
        }
        return null;
    }

    private int u(int n) { int v = 0; while (n-- > 0) { v = v << 1 | b[at >> 3] >> (7 - (at & 7)) & 1; at++; } return v; }
    private int ue() { int z = 0; while (u(1) == 0) if (++z > 31) throw new RuntimeException(); return (1 << z) - 1 + u(z); }
    private int se() { int v = ue(); return (v & 1) == 1 ? (v + 1) / 2 : -v / 2; }

    private int[] h264() {
        int profile = u(8), chroma = 1;
        u(16);
        ue();
        if (profile == 100 || profile == 110 || profile == 122 || profile == 244 || profile == 44 || profile == 83 || profile == 86 || profile == 118 || profile == 128) {
            chroma = ue();
            if (chroma == 3) u(1);
            ue(); ue(); u(1);
            if (u(1) == 1) for (int i = 0; i < (chroma != 3 ? 8 : 12); i++) if (u(1) == 1) {
                int last = 8, next = 8;
                for (int j = 0; j < (i < 6 ? 16 : 64); j++) { if (next != 0) next = (last + se() + 256) & 255; if (next != 0) last = next; }
            }
        }
        ue();
        int poc = ue();
        if (poc == 0) ue();
        else if (poc == 1) { u(1); se(); se(); int n = ue(); for (int i = 0; i < n; i++) se(); }
        ue(); u(1);
        int w = (ue() + 1) * 16, h = ue() + 1, frames = u(1);
        h *= 16 * (2 - frames);
        if (frames == 0) u(1);
        u(1);
        if (u(1) == 1) {
            int x = chroma == 1 || chroma == 2 ? 2 : 1, y = (chroma == 1 ? 2 : 1) * (2 - frames);
            w -= x * (ue() + ue());
            h -= y * (ue() + ue());
        }
        return new int[]{w, h};
    }

    private int[] h265() {
        u(4);
        int subs = u(3);
        u(1);
        at += 96;
        int[] f = new int[subs];
        for (int i = 0; i < subs; i++) f[i] = u(2);
        if (subs > 0) at += 2 * (8 - subs);
        for (int i = 0; i < subs; i++) at += ((f[i] & 2) != 0 ? 88 : 0) + ((f[i] & 1) != 0 ? 8 : 0);
        ue();
        int chroma = ue();
        if (chroma == 3) u(1);
        int w = ue(), h = ue();
        if (u(1) == 1) {
            int x = chroma == 1 || chroma == 2 ? 2 : 1, y = chroma == 1 ? 2 : 1;
            w -= x * (ue() + ue());
            h -= y * (ue() + ue());
        }
        return new int[]{w, h};
    }
}
