package dev.noir.launcher;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

/**
 * Writes the camera's own H.264 or H.265 pictures to an MP4, without encoding them again.
 * A crash can cut the power: the pictures go to disk at once with their list beside them, and finish() can be run at the next start.
 */
final class DashMp4 {
    static final String PART = ".part", LIST = ".list";
    private static final int HEAD = 32;                            // ftyp 24 + mdat 8

    private final FileOutputStream data, list;
    private final DataOutputStream row;
    private final ByteArrayOutputStream rows = new ByteArrayOutputStream();

    /** base = path without extension; config = parameter sets in Annex B form */
    DashMp4(File base, boolean hevc, byte[] config, int w, int h) throws IOException {
        data = new FileOutputStream(new File(base.getPath() + PART));
        try { list = new FileOutputStream(new File(base.getPath() + LIST)); } catch (IOException e) { data.close(); throw e; }
        row = new DataOutputStream(rows);
        row.writeBoolean(hevc);
        row.writeInt(w);
        row.writeInt(h);
        row.writeInt(config.length);
        row.write(config);
        flushRow();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(o);
        d.writeInt(24); d.writeBytes("ftypisom"); d.writeInt(512); d.writeBytes("isommp41");
        d.writeInt(8); d.writeBytes("mdat");
        data.write(o.toByteArray());
    }

    private void flushRow() throws IOException { row.flush(); list.write(rows.toByteArray()); rows.reset(); }

    /** one picture in Annex B form, in display order */
    void add(byte[] picture, boolean key, long ptsUs) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream(picture.length + 16);
        for (int[] n : nals(picture)) {
            int len = n[1] - n[0];
            o.write(len >>> 24); o.write(len >>> 16); o.write(len >>> 8); o.write(len);
            o.write(picture, n[0], len);
        }
        if (o.size() == 0) return;
        data.write(o.toByteArray());
        row.writeInt(o.size());
        row.writeLong(ptsUs);
        row.writeBoolean(key);
        flushRow();
    }

    /** makes what is written survive a loss of power */
    void sync() throws IOException { data.getFD().sync(); list.getFD().sync(); }

    void close() throws IOException { try { sync(); } finally { data.close(); list.close(); } }

    /** {start, end} of each unit, without its start code */
    static List<int[]> nals(byte[] b) {
        List<int[]> l = new ArrayList<int[]>();
        int from = -1;
        for (int i = 0; i + 2 < b.length; i++) {
            if (b[i] != 0 || b[i + 1] != 0 || b[i + 2] != 1) continue;
            if (from >= 0) l.add(new int[]{from, end(b, from, i)});
            from = i + 3;
            i += 2;
        }
        if (from >= 0) l.add(new int[]{from, b.length});
        return l;
    }

    private static int end(byte[] b, int from, int to) { while (to > from && b[to - 1] == 0) to--; return to; }

    private static int type(byte b, boolean hevc) { return hevc ? b >> 1 & 63 : b & 31; }

    private static boolean set(int type, boolean hevc) { return hevc ? type >= 32 && type <= 34 : type == 7 || type == 8; }

    /** the parameter sets found in a picture, Annex B; empty when there are none */
    static byte[] config(byte[] picture, boolean hevc) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int[] n : nals(picture)) if (n[1] > n[0] && set(type(picture[n[0]], hevc), hevc)) {
            o.write(0); o.write(0); o.write(0); o.write(1);
            o.write(picture, n[0], n[1] - n[0]);
        }
        return o.toByteArray();
    }

    /** Turns base.part and base.list into base.mp4; null when there is nothing to show. The two files are gone afterwards. */
    static File finish(File base) throws IOException {
        File part = new File(base.getPath() + PART), listed = new File(base.getPath() + LIST), out = new File(base.getPath() + ".mp4");
        List<int[]> size = new ArrayList<int[]>();                  // bytes, key
        List<Long> at = new ArrayList<Long>();
        boolean hevc = false;
        int w = 0, h = 0;
        byte[] config = new byte[0];
        long end = HEAD, have = part.length();
        DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(listed)));
        try {
            hevc = in.readBoolean();
            w = in.readInt();
            h = in.readInt();
            int n = in.readInt();
            if (n < 0 || n > 65536) throw new EOFException();
            config = new byte[n];
            in.readFully(config);
            while (true) {
                int s = in.readInt();
                long t = in.readLong();
                boolean k = in.readBoolean();
                // the power went before these bytes reached the disk
                if (s <= 0 || end + s > have || !at.isEmpty() && t < at.get(at.size() - 1)) break;
                size.add(new int[]{s, k ? 1 : 0});
                at.add(t);
                end += s;
            }
        } catch (EOFException e) {
            // the end of the list, whole or not
        } finally { in.close(); }
        if (size.isEmpty() || config.length == 0) { part.delete(); listed.delete(); return null; }
        RandomAccessFile f = new RandomAccessFile(part, "rw");
        try {
            f.setLength(end);
            f.seek(24);
            f.writeInt((int) (end - 24));
            f.seek(end);
            f.write(moov(hevc, w, h, config, size, at));
            f.getFD().sync();
        } finally { f.close(); }
        if (!part.renameTo(out)) throw new IOException("renommage de " + part);
        listed.delete();
        return out;
    }

    // ---- the index

    private static byte[] box(String name, Object... parts) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(o);
        d.writeInt(0);
        d.writeBytes(name);
        for (Object p : parts) {
            if (p instanceof Integer) d.writeInt((Integer) p);
            else if (p instanceof Short) d.writeShort((Short) p);
            else if (p instanceof String) d.writeBytes((String) p);
            else d.write((byte[]) p);
        }
        byte[] b = o.toByteArray();
        b[0] = (byte) (b.length >>> 24); b[1] = (byte) (b.length >>> 16); b[2] = (byte) (b.length >>> 8); b[3] = (byte) b.length;
        return b;
    }

    private static byte[] ints(List<Integer> l) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(o);
        for (int v : l) d.writeInt(v);
        return o.toByteArray();
    }

    private static final byte[] MATRIX = {0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0x40, 0, 0, 0};

    private static byte[] moov(boolean hevc, int w, int h, byte[] config, List<int[]> size, List<Long> at) throws IOException {
        int n = size.size(), total = 0, from = HEAD, runs = 0, before = -1, count = 0;
        List<Integer> stts = new ArrayList<Integer>(), stss = new ArrayList<Integer>(), stsz = new ArrayList<Integer>(), stco = new ArrayList<Integer>();
        for (int i = 0; i < n; i++) {
            // the last picture lasts as long as the one before it
            int step = i + 1 < n ? (int) ((at.get(i + 1) - at.get(0)) * 9 / 100 - (at.get(i) - at.get(0)) * 9 / 100) : before > 0 ? before : 3000;
            if (step != before && count > 0) { stts.add(count); stts.add(before); runs++; count = 0; }
            before = step;
            count++;
            total += step;
            if (size.get(i)[1] == 1) stss.add(i + 1);
            stsz.add(size.get(i)[0]);
            stco.add(from);
            from += size.get(i)[0];
        }
        stts.add(count); stts.add(before); runs++;
        byte[] zero8 = new byte[8];
        short one = 1, no = 0;
        byte[] entry = box(hevc ? "hvc1" : "avc1", new byte[6], one, new byte[16], (short) w, (short) h, 0x480000, 0x480000, 0, one, new byte[32], (short) 24, (short) -1,
                hevc ? box("hvcC", hvcC(config)) : box("avcC", avcC(config)));
        byte[] stbl = box("stbl", box("stsd", 0, 1, entry), box("stts", 0, runs, ints(stts)), box("stss", 0, stss.size(), ints(stss)),
                box("stsc", 0, 1, 1, 1, 1), box("stsz", 0, 0, n, ints(stsz)), box("stco", 0, n, ints(stco)));
        byte[] minf = box("minf", box("vmhd", 1, zero8), box("dinf", box("dref", 0, 1, box("url ", 1))), stbl);
        byte[] mdia = box("mdia", box("mdhd", 0, 0, 0, 90000, total, (short) 0x55C4, no), box("hdlr", 0, 0, "vide", new byte[12], "Nyx", new byte[1]), minf);
        byte[] trak = box("trak", box("tkhd", 3, 0, 0, 1, 0, total, zero8, new byte[8], MATRIX, w << 16, h << 16), mdia);
        return box("moov", box("mvhd", 0, 0, 0, 90000, total, 0x10000, (short) 0x100, no, zero8, MATRIX, new byte[24], 2), trak);
    }

    private static byte[] avcC(byte[] config) throws IOException {
        ByteArrayOutputStream sps = new ByteArrayOutputStream(), pps = new ByteArrayOutputStream(), o = new ByteArrayOutputStream();
        int ns = 0, np = 0, first = -1;
        for (int[] u : nals(config)) {
            int t = type(config[u[0]], false), len = u[1] - u[0];
            if (!set(t, false)) continue;
            ByteArrayOutputStream to = t == 7 ? sps : pps;
            if (t == 7) { if (first < 0) first = u[0]; ns++; } else np++;
            to.write(len >> 8); to.write(len); to.write(config, u[0], len);
        }
        if (first < 0 || np == 0) throw new IOException("paramètres vidéo absents");
        o.write(1); o.write(config, first + 1, 3); o.write(0xFF); o.write(0xE0 | ns);
        o.write(sps.toByteArray());
        o.write(np);
        o.write(pps.toByteArray());
        return o.toByteArray();
    }

    private static byte[] hvcC(byte[] config) throws IOException {
        ByteArrayOutputStream arrays = new ByteArrayOutputStream(), o = new ByteArrayOutputStream();
        byte[] level = null;
        int n = 0, layers = 1;
        for (int want = 32; want <= 34; want++) for (int[] u : nals(config)) {
            if (type(config[u[0]], true) != want) continue;
            int len = u[1] - u[0];
            if (want == 33 && level == null) {
                // profile and level follow the first byte of the set; 00 00 03 only keeps start codes out
                ByteArrayOutputStream r = new ByteArrayOutputStream();
                for (int i = u[0] + 2; i < u[1] && r.size() < 13; i++) {
                    if (config[i] == 3 && config[i - 1] == 0 && config[i - 2] == 0) continue;
                    r.write(config[i]);
                }
                level = r.toByteArray();
                if (level.length < 13) throw new IOException("paramètres vidéo courts");
                layers = (level[0] >> 1 & 7) + 1;
            }
            arrays.write(0x80 | want); arrays.write(0); arrays.write(1); arrays.write(len >> 8); arrays.write(len); arrays.write(config, u[0], len);
            n++;
        }
        if (level == null) throw new IOException("paramètres vidéo absents");
        o.write(1); o.write(level, 1, 12);
        // no segmentation, any parallelism, 4:2:0, 8 bits, rate unknown, 4 byte lengths
        o.write(0xF0); o.write(0); o.write(0xFC); o.write(0xFD); o.write(0xF8); o.write(0xF8); o.write(0); o.write(0);
        o.write(layers << 3 | (level[0] & 1) << 2 | 3);
        o.write(n);
        o.write(arrays.toByteArray());
        return o.toByteArray();
    }
}
