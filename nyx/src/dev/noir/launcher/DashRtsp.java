package dev.noir.launcher;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Small RTSP client: H.264 or H.265 video, over TCP when the camera allows it, else UDP. */
final class DashRtsp {
    interface Sink {
        /** config = parameter sets in Annex B form, possibly empty when the camera only sends them in-band */
        void format(boolean hevc, byte[] config);
        /** one whole picture in Annex B form */
        void picture(byte[] data, boolean key, long ptsUs);
        /** the same, from a camera that sends JPEG pictures */
        void jpeg(byte[] data);
    }

    private final DashNet net;
    private final String url;
    private final Sink sink;
    private volatile boolean stop;
    private Socket sock;
    private DatagramSocket rtp, rtcp;
    private InputStream in;
    private OutputStream out;
    private int cseq;
    private String session, alive = "OPTIONS";
    private DashJpeg jpeg;

    boolean hevc;
    private final ByteArrayOutputStream au = new ByteArrayOutputStream(1 << 18);
    private boolean key, fuOpen, broken, started;
    private long ts = -1, tsBase = -1, tsWrap;
    private int lastSeq = -1;
    int lost;

    /** which picture of the stream, for cameras that send two */
    private final int pick;
    /** 0 = TCP, else UDP; 1 = TCP only; 2 = UDP only */
    int transport;
    /** after a loss, go on with the next pictures rather than wait for a whole one */
    boolean goOn = true;
    /** longest wait between two pictures, ms */
    long gap;
    private long lastAt;
    private int ssrc, udpRtcp;
    private String peer;

    DashRtsp(DashNet net, String url, Sink sink) {
        this.net = net;
        pick = url.endsWith("#2") ? 2 : 1;
        this.url = pick == 2 ? url.substring(0, url.length() - 2) : url;
        this.sink = sink;
    }

    /** What a stream announces, "1280x720 H.264", without playing it; null when it isn't there. */
    static String describe(DashNet net, String url) {
        final int[] size = new int[2];
        DashRtsp r = new DashRtsp(net, url, new Sink() {
            @Override public void format(boolean h, byte[] c) { int[] s = DashSize.of(c, h); if (s != null) { size[0] = s[0]; size[1] = s[1]; } }
            @Override public void picture(byte[] d, boolean k, long p) { }
            @Override public void jpeg(byte[] d) { } });
        try {
            r.connect();
            Reply d = r.request("DESCRIBE", url, "Accept: application/sdp\r\n");
            if (d.code != 200) return null;
            r.sdp(d.body, url);
            return (size[0] > 0 ? size[0] + "x" + size[1] + " " : "") + (r.jpeg != null ? "JPEG" : r.hevc ? "H.265" : "H.264");
        } catch (IOException e) { return null; }
        finally { r.close(); }
    }

    void close() {
        boolean first = !stop;
        stop = true;
        final Socket s = sock;
        if (first && session != null) {
            // says goodbye, or a small camera keeps the place taken for a minute; may be called on the main thread
            new Thread("dash-bye") { @Override public void run() {
                try { send("TEARDOWN", url, null); } catch (IOException ignored) { }
                try { s.close(); } catch (IOException ignored) { }
            } }.start();
        } else try { if (s != null) s.close(); } catch (IOException ignored) { }
        if (rtp != null) rtp.close();
        if (rtcp != null) rtcp.close();
    }

    private void connect() throws IOException {
        String rest = url.substring(7);
        int slash = rest.indexOf('/');
        String hp = slash < 0 ? rest : rest.substring(0, slash);
        int colon = hp.indexOf(':');
        String host = colon < 0 ? hp : hp.substring(0, colon);
        int port = colon < 0 ? 554 : Integer.parseInt(hp.substring(colon + 1));
        peer = host;
            sock = net.socket();
            sock.setTcpNoDelay(true);
            sock.setReceiveBufferSize(1 << 20);      // room for the bursts after a Wi-Fi hiccup
            sock.connect(new InetSocketAddress(host, port), 3000);
            sock.setSoTimeout(6000);
            in = new BufferedInputStream(sock.getInputStream(), 1 << 16);
            out = sock.getOutputStream();
    }

    /** Blocks until the stream ends; throws when it cannot start or breaks. */
    void run() throws IOException {
        try {
            connect();
            if (stop) return;
            String can = request("OPTIONS", url, null).head.get("public");
            if (can != null && can.contains("GET_PARAMETER")) alive = "GET_PARAMETER";
            Reply d = request("DESCRIBE", url, "Accept: application/sdp\r\n");
            if (d.code != 200) throw new IOException("DESCRIBE " + d.code);
            DashLog.d("SDP " + d.body.replaceAll("(?m)^(?!m=|a=rtpmap|a=fmtp).*$", "").replaceAll("[\r\n]+", " | "));
            String base = d.head.get("content-base");
            if (base == null) base = d.head.get("content-location");
            if (base == null) base = url;
            String track = sdp(d.body, base);
            boolean tcp = transport != 2;
            Reply s = tcp ? request("SETUP", track, "Transport: RTP/AVP/TCP;unicast;interleaved=0-1\r\n") : null;
            if (s == null || s.code != 200 && transport == 0) {
                tcp = false;
                rtp = net.udp();
                rtcp = net.udp();
                s = request("SETUP", track, "Transport: RTP/AVP;unicast;client_port=" + rtp.getLocalPort() + "-"
                        + rtcp.getLocalPort() + "\r\n");
            }
            if (s.code != 200) throw new IOException("SETUP " + s.code);
            session = s.head.get("session");
            if (session != null && session.indexOf(';') > 0) session = session.substring(0, session.indexOf(';'));
            DashLog.d("Flux " + (jpeg != null ? "JPEG" : hevc ? "H.265" : "H.264") + " en " + (tcp ? "TCP" : "UDP"));
            Reply p = request("PLAY", base, "Range: npt=0.000-\r\n");
            if (p.code != 200) throw new IOException("PLAY " + p.code);
            if (tcp) tcpLoop(); else udpLoop(base, peer, s.head.get("transport"));
        } finally {
            boolean asked = stop;
            close();
            if (!asked) try { sock.close(); } catch (IOException ignored) { }
        }
    }

    // ---- control channel

    private static final class Reply {
        int code;
        final Map<String, String> head = new HashMap<String, String>();
        String body = "";
    }

    private synchronized void send(String method, String uri, String extra) throws IOException {
        String r = method + " " + uri + " RTSP/1.0\r\nCSeq: " + (++cseq) + "\r\nUser-Agent: Dashcam\r\n"
                + (session == null ? "" : "Session: " + session + "\r\n") + (extra == null ? "" : extra) + "\r\n";
        out.write(r.getBytes("ISO-8859-1"));
        out.flush();
    }

    private Reply request(String method, String uri, String extra) throws IOException {
        send(method, uri, extra);
        while (true) {
            int c = in.read();
            if (c < 0) throw new EOFException("fermé après " + method);
            if (c == '$') { interleaved(); continue; }
            return reply(c);
        }
    }

    private Reply reply(int first) throws IOException {
        Reply r = new Reply();
        String l = line(first);
        String[] w = l.split(" ");
        try { r.code = Integer.parseInt(w[1]); } catch (RuntimeException e) { throw new IOException("réponse " + l); }
        while ((l = line(-1)).length() > 0) {
            int i = l.indexOf(':');
            if (i > 0) r.head.put(l.substring(0, i).trim().toLowerCase(Locale.US), l.substring(i + 1).trim());
        }
        String n = r.head.get("content-length");
        if (n != null) r.body = new String(full(Math.min(65536, Integer.parseInt(n))), "ISO-8859-1");
        return r;
    }

    private String line(int first) throws IOException {
        StringBuilder b = new StringBuilder();
        if (first >= 0) b.append((char) first);
        int c;
        while ((c = in.read()) != '\n') {
            if (c < 0) throw new EOFException();
            if (c != '\r') b.append((char) c);
            if (b.length() > 8192) throw new IOException("ligne trop longue");
        }
        return b.toString();
    }

    private byte[] full(int n) throws IOException {
        byte[] b = new byte[n];
        int o = 0;
        while (o < n) {
            int k = in.read(b, o, n - o);
            if (k < 0) throw new EOFException();
            o += k;
        }
        return b;
    }

    private String sdp(String body, String base) throws IOException {
        boolean video = false;
        int seen = 0;
        String control = null, fmtp = "", map = "";
        for (String l : body.split("\r?\n")) {
            if (l.startsWith("m=")) { if (video) break; video = l.startsWith("m=video") && ++seen == pick; }
            if (!video) continue;
            if (l.startsWith("m=video") && l.trim().endsWith(" 26")) map = "JPEG";
            if (l.startsWith("a=control:")) control = l.substring(10).trim();
            if (l.startsWith("a=fmtp:")) fmtp = l;
            if (l.startsWith("a=rtpmap:")) map = l.toUpperCase(Locale.US);
        }
        if (!video) throw new IOException("pas de vidéo dans le SDP");
        if (map.contains("JPEG")) jpeg = new DashJpeg();
        hevc = map.contains("H265") || map.contains("HEVC");
        ByteArrayOutputStream cfg = new ByteArrayOutputStream();
        String[] keys = hevc ? new String[]{"sprop-vps", "sprop-sps", "sprop-pps"} : new String[]{"sprop-parameter-sets"};
        for (String k : keys) {
            int i = fmtp.indexOf(k + "=");
            if (i < 0) continue;
            String v = fmtp.substring(i + k.length() + 1);
            if (v.indexOf(';') >= 0) v = v.substring(0, v.indexOf(';'));
            for (String p : v.trim().split(",")) {
                try {
                    byte[] n = Base64.getDecoder().decode(p.trim());
                    if (n.length > 0) { cfg.write(START); cfg.write(n); }
                } catch (IllegalArgumentException ignored) { }
            }
        }
        if (jpeg == null) sink.format(hevc, cfg.toByteArray());
        if (control == null || control.equals("*")) return base;
        if (control.startsWith("rtsp://")) return control;
        return base + (base.endsWith("/") || control.startsWith("/") ? "" : "/") + control;
    }

    // ---- media

    private static final byte[] START = {0, 0, 0, 1};

    private void tcpLoop() throws IOException {
        long asked = System.nanoTime(), told = 0;
        while (!stop) {
            int c = in.read();
            if (c < 0) throw new EOFException("flux coupé");
            if (c == '$') interleaved();
            else if (c == 'R') reply(c);
            // any other byte: out of step, skip until the next marker
            if (System.nanoTime() - told > 3_000_000_000L) { told = System.nanoTime(); byte[] r = heard(); write(new byte[]{'$', 1, 0, (byte) r.length}, r); }
            if (System.nanoTime() - asked > 3_000_000_000L) { asked = System.nanoTime(); send(alive, url, null); }
        }
    }

    private synchronized void write(byte[] a, byte[] b) throws IOException {
        byte[] all = new byte[a.length + b.length];
        System.arraycopy(a, 0, all, 0, a.length);
        System.arraycopy(b, 0, all, a.length, b.length);
        out.write(all);
        out.flush();
    }

    /** RTCP receiver report: tells the camera somebody is still watching; many close the picture without it */
    private byte[] heard() {
        byte[] r = new byte[32];
        r[0] = (byte) 0x81; r[1] = (byte) 201; r[3] = 7;
        r[7] = 1;                                                       // our own number
        for (int i = 0; i < 4; i++) r[8 + i] = (byte) (ssrc >> (24 - 8 * i));
        r[13] = (byte) (lost >> 16); r[14] = (byte) (lost >> 8); r[15] = (byte) lost;
        r[16] = (byte) (turns >> 8); r[17] = (byte) turns;
        r[18] = (byte) (lastSeq >> 8); r[19] = (byte) lastSeq;
        return r;
    }
    private int turns;

    private void interleaved() throws IOException {
        int ch = in.read(), hi = in.read(), lo = in.read();
        if (lo < 0) throw new EOFException();
        byte[] b = full(hi << 8 | lo);
        if (ch == 0) packet(b, b.length);
    }

    private void udpLoop(String base, String host, String transport) throws IOException {
        rtp.setReceiveBufferSize(1 << 20);
        rtp.setSoTimeout(5000);
        int i = transport == null ? -1 : transport.indexOf("server_port=");
        if (i >= 0) {
            int sp = Integer.parseInt(transport.substring(i + 12).split("[-;]")[0].trim());
            udpRtcp = sp + 1;
            rtp.send(new DatagramPacket(new byte[]{(byte) 0x80, 0, 0, 0}, 4, InetAddress.getByName(host), sp));
        }
        byte[] b = new byte[65536];
        long asked = System.nanoTime(), told = 0;
        while (!stop) {
            DatagramPacket p = new DatagramPacket(b, b.length);
            try { rtp.receive(p); } catch (SocketTimeoutException e) { throw new IOException("aucune image en UDP"); }
            packet(b, p.getLength());
            if (udpRtcp > 0 && System.nanoTime() - told > 3_000_000_000L) {
                told = System.nanoTime();
                byte[] r = heard();
                rtcp.send(new DatagramPacket(r, r.length, InetAddress.getByName(host), udpRtcp));
            }
            if (System.nanoTime() - asked > 3_000_000_000L) { asked = System.nanoTime(); send(alive, base, null); }
        }
    }

    /** One RTP packet. */
    void packet(byte[] b, int len) {
        if (len < 13 || (b[0] & 0xC0) != 0x80) return;
        int o = 12 + 4 * (b[0] & 15);
        if ((b[0] & 0x10) != 0) { if (o + 4 > len) return; o += 4 + 4 * u16(b, o + 2); }
        if ((b[0] & 0x20) != 0) len -= b[len - 1] & 255;
        if (len <= o) return;
        boolean marker = (b[1] & 0x80) != 0;
        int seq = u16(b, 2);
        long t = (u16(b, 4) & 0xFFFFL) << 16 | u16(b, 6);
        boolean hole = false;
        if (lastSeq >= 0 && seq != ((lastSeq + 1) & 0xFFFF)) {
            int jump = (seq - lastSeq) & 0xFFFF;
            if (jump == 0 || jump > 0x8000) return;                     // twice the same, or late: its hole is already counted
            lost += jump - 1;
            hole = true;
            fuOpen = false;
        }
        if (seq < lastSeq) turns++;
        lastSeq = seq;
        ssrc = u16(b, 8) << 16 | u16(b, 10);
        if (jpeg != null) {
            byte[] whole = jpeg.packet(b, o, len, marker);
            if (whole != null) sink.jpeg(whole);
            return;
        }
        // a hole between two pictures touches the one that follows, and the one before when its end is missing
        if (t != ts) { if (hole && au.size() > 0) broken = true; flush(); ts = t; }
        if (hole) broken = true;
        if (hevc) h265(b, o, len); else h264(b, o, len);
        if (marker) flush();
    }

    private static int u16(byte[] b, int o) { return (b[o] & 255) << 8 | b[o + 1] & 255; }

    private void nal(byte[] b, int o, int n) {
        if (n <= 0) return;
        int type = hevc ? (b[o] >> 1) & 63 : b[o] & 31;
        if (hevc ? type >= 16 && type <= 21 : type == 5) key = true;
        au.write(START, 0, 4);
        au.write(b, o, n);
    }

    private void h264(byte[] b, int o, int len) {
        int type = b[o] & 31;
        if (type == 24) {
            aggregate(b, o + 1, len);
        } else if (type == 28) {
            if (len < o + 3) return;
            int fu = b[o + 1];
            if ((fu & 31) == 5) key = true;
            if ((fu & 0x80) != 0) {
                nal(new byte[]{(byte) (b[o] & 0xE0 | fu & 31)}, 0, 1);
                fuOpen = true;
            }
            if (fuOpen) au.write(b, o + 2, len - o - 2);
            if ((fu & 0x40) != 0) fuOpen = false;
        } else if (type > 0 && type < 24) {
            nal(b, o, len - o);
        }
    }

    private void h265(byte[] b, int o, int len) {
        int type = (b[o] >> 1) & 63;
        if (type == 48) {
            aggregate(b, o + 2, len);
        } else if (type == 49) {
            if (len < o + 4) return;
            int fu = b[o + 2];
            if ((fu & 63) >= 16 && (fu & 63) <= 21) key = true;
            if ((fu & 0x80) != 0) {
                nal(new byte[]{(byte) (b[o] & 0x81 | (fu & 63) << 1), b[o + 1]}, 0, 2);
                fuOpen = true;
            }
            if (fuOpen) au.write(b, o + 3, len - o - 3);
            if ((fu & 0x40) != 0) fuOpen = false;
        } else if (type < 48) {
            nal(b, o, len - o);
        }
    }

    private void aggregate(byte[] b, int i, int len) {
        while (i + 2 <= len) {
            int n = u16(b, i);
            i += 2;
            if (i + n > len) return;
            nal(b, i, n);
            i += n;
        }
    }

    private void flush() {
        if (au.size() == 0) {
            if (broken && (!goOn || key)) started = false;
            broken = key = false;
            return;
        }
        byte[] d = au.toByteArray();
        boolean k = key, bad = broken;
        au.reset();
        key = false;
        broken = false;
        // a picture with a hole in it smears until the next key picture: wait for that one
        // (or go on without it, as phone players do: a short smear instead of a stopped picture)
        if (bad) { if (!goOn || k) started = false; return; }
        if (!started && !k) return;
        started = true;
        long now = System.nanoTime() / 1_000_000;
        if (lastAt > 0) gap = Math.max(gap, now - lastAt);
        lastAt = now;
        if (tsBase < 0) tsBase = ts;
        long rel = (ts - tsBase) & 0xFFFFFFFFL;
        if (rel + tsWrap < lastRel - 0x80000000L) tsWrap += 0x100000000L;
        lastRel = rel + tsWrap;
        sink.picture(d, k, lastRel * 100 / 9);
    }

    private long lastRel;
}
