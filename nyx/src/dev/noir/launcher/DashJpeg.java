package dev.noir.launcher;

import java.io.ByteArrayOutputStream;

/** Puts back together the JPEG pictures cut up by RFC 2435, which leaves their headers out. */
final class DashJpeg {
    private static final int[] ZIG = {0, 1, 8, 16, 9, 2, 3, 10, 17, 24, 32, 25, 18, 11, 4, 5, 12, 19, 26, 33, 40, 48, 41, 34, 27, 20, 13, 6, 7, 14, 21, 28,
            35, 42, 49, 56, 57, 50, 43, 36, 29, 22, 15, 23, 30, 37, 44, 51, 58, 59, 52, 45, 38, 31, 39, 46, 53, 60, 61, 54, 47, 55, 62, 63};
    private static final int[] LUMA = {16, 11, 10, 16, 24, 40, 51, 61, 12, 12, 14, 19, 26, 58, 60, 55, 14, 13, 16, 24, 40, 57, 69, 56, 14, 17, 22, 29, 51, 87, 80, 62,
            18, 22, 37, 56, 68, 109, 103, 77, 24, 35, 55, 64, 81, 104, 113, 92, 49, 64, 78, 87, 103, 121, 120, 101, 72, 92, 95, 98, 112, 100, 103, 99};
    private static final int[] CHROMA = {17, 18, 24, 47, 99, 99, 99, 99, 18, 21, 26, 66, 99, 99, 99, 99, 24, 26, 56, 99, 99, 99, 99, 99, 47, 66, 99, 99, 99, 99, 99, 99};
    // the standard Huffman tables (JPEG annex K): how many codes of each length, then the symbols
    private static final String DC_L = "00010501010101010100000000000000" + "000102030405060708090a0b";
    private static final String DC_C = "00030101010101010101010000000000" + "000102030405060708090a0b";
    private static final String AC_L = "0002010303020403050504040000017d"
            + "01020300041105122131410613516107227114328191a1082342b1c11552d1f02433627282090a161718191a25262728292a3435363738393a434445464748494a"
            + "535455565758595a636465666768696a737475767778797a838485868788898a92939495969798999aa2a3a4a5a6a7a8a9aab2b3b4b5b6b7b8b9bac2c3c4c5c6c7"
            + "c8c9cad2d3d4d5d6d7d8d9dae1e2e3e4e5e6e7e8e9eaf1f2f3f4f5f6f7f8f9fa";
    private static final String AC_C = "00020102040403040705040400010277"
            + "0001020311040521310612415107617113223281081442 91a1b1c109233352f0156272d10a162434e125f11718191a262728292a35363738393a43444546474849".replace(" ", "")
            + "4a535455565758595a636465666768696a737475767778797a82838485868788898a92939495969798999aa2a3a4a5a6a7a8a9aab2b3b4b5b6b7b8b9bac2c3c4c5"
            + "c6c7c8c9cad2d3d4d5d6d7d8d9dae2e3e4e5e6e7e8e9eaf2f3f4f5f6f7f8f9fa";

    private final ByteArrayOutputStream o = new ByteArrayOutputStream(1 << 17);
    private final byte[][] kept = new byte[256][];
    private int want = -1;

    private static int u16(byte[] b, int i) { return (b[i] & 255) << 8 | b[i + 1] & 255; }

    /** @return the whole picture with its last packet, else null */
    byte[] packet(byte[] b, int i, int len, boolean marker) {
        if (len < i + 8) return null;
        int off = (b[i + 1] & 255) << 16 | u16(b, i + 2), type = b[i + 4] & 255, q = b[i + 5] & 255, w = (b[i + 6] & 255) * 8, h = (b[i + 7] & 255) * 8;
        i += 8;
        int every = 0;
        if (type >= 64) { if (len < i + 4) return null; every = u16(b, i); i += 4; }
        if (off == 0) {
            byte[] tables = null;
            if (q >= 128) {
                if (len < i + 4) return null;
                int n = u16(b, i + 2);
                i += 4;
                if (len < i + n) return null;
                if (n >= 64) {
                    // some senders give one table for brightness and colour
                    tables = new byte[128];
                    System.arraycopy(b, i, tables, 0, 64);
                    System.arraycopy(b, n >= 128 ? i + 64 : i, tables, 64, 64);
                    kept[q] = tables;
                } else tables = kept[q];
                i += n;
            } else tables = scaled(q);
            if (tables == null || (type & 63) > 1) { want = -1; return null; }
            o.reset();
            head(tables, w, h, type & 1, every);
            want = 0;
        }
        if (want != off) { want = -1; return null; }            // a packet is missing
        o.write(b, i, len - i);
        want += len - i;
        if (!marker) return null;
        want = -1;
        byte[] d = o.toByteArray();
        if ((d[d.length - 2] & 255) == 0xFF && (d[d.length - 1] & 255) == 0xD9) return d;
        o.write(0xFF);
        o.write(0xD9);
        return o.toByteArray();
    }

    private static byte[] scaled(int q) {
        q = Math.max(1, Math.min(99, q));
        int f = q < 50 ? 5000 / q : 200 - 2 * q;
        byte[] t = new byte[128];
        for (int k = 0; k < 64; k++) {
            t[k] = (byte) Math.max(1, Math.min(255, (LUMA[ZIG[k]] * f + 50) / 100));
            t[64 + k] = (byte) Math.max(1, Math.min(255, ((ZIG[k] < 32 ? CHROMA[ZIG[k]] : 99) * f + 50) / 100));
        }
        return t;
    }

    private void put(int... v) { for (int x : v) o.write(x); }

    private void huff(int id, String hex) {
        int n = hex.length() / 2;
        put(0xFF, 0xC4, (n + 3) >> 8, (n + 3) & 255, id);
        for (int k = 0; k < n; k++) o.write(Integer.parseInt(hex.substring(2 * k, 2 * k + 2), 16));
    }

    private void head(byte[] t, int w, int h, int type, int every) {
        put(0xFF, 0xD8);
        for (int k = 0; k < 2; k++) { put(0xFF, 0xDB, 0, 67, k); o.write(t, 64 * k, 64); }
        if (every > 0) put(0xFF, 0xDD, 0, 4, every >> 8, every & 255);
        put(0xFF, 0xC0, 0, 17, 8, h >> 8, h & 255, w >> 8, w & 255, 3, 1, type == 0 ? 0x21 : 0x22, 0, 2, 0x11, 1, 3, 0x11, 1);
        huff(0x00, DC_L); huff(0x10, AC_L); huff(0x01, DC_C); huff(0x11, AC_C);
        put(0xFF, 0xDA, 0, 12, 3, 1, 0, 2, 0x11, 3, 0x11, 0, 63, 0);
    }
}
