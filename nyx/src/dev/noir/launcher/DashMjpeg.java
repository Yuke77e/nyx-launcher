package dev.noir.launcher;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;

/** Reads JPEG pictures from an HTTP "multipart" stream by looking for their markers. */
final class DashMjpeg {
    interface Sink { void jpeg(byte[] data); }

    private final DashNet net;
    private final String url;
    private final Sink sink;
    private volatile boolean stop;
    private HttpURLConnection c;

    DashMjpeg(DashNet net, String url, Sink sink) { this.net = net; this.url = url; this.sink = sink; }

    void close() { stop = true; if (c != null) c.disconnect(); }

    void run() throws IOException {
        c = net.open(url);
        c.setConnectTimeout(3000);
        c.setReadTimeout(6000);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            InputStream in = new BufferedInputStream(c.getInputStream(), 1 << 16);
            ByteArrayOutputStream o = new ByteArrayOutputStream(1 << 17);
            int prev = 0, b;
            boolean on = false;
            while (!stop && (b = in.read()) >= 0) {
                if (!on && prev == 0xFF && b == 0xD8) { on = true; o.reset(); o.write(0xFF); o.write(0xD8); }
                else if (on) {
                    o.write(b);
                    if (prev == 0xFF && b == 0xD9) { on = false; sink.jpeg(o.toByteArray()); }
                    else if (o.size() > 4000000) on = false;
                }
                prev = b;
            }
            if (!stop) throw new IOException("flux coupé");
        } finally {
            c.disconnect();
        }
    }
}
