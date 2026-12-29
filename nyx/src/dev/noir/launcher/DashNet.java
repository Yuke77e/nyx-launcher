package dev.noir.launcher;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;

/** Opens connections on the dashcam's Wi-Fi. The app overrides this to bind to one Android network. */
class DashNet {
    Socket socket() throws IOException { return new Socket(); }
    DatagramSocket udp() throws IOException { return new DatagramSocket(); }
    HttpURLConnection open(String url) throws IOException { return (HttpURLConnection) new URL(url).openConnection(); }

    boolean reachable(String host, int port, int timeout) {
        Socket s = null;
        try {
            s = socket();
            s.connect(new InetSocketAddress(host, port), timeout);
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            try { if (s != null) s.close(); } catch (IOException ignored) { }
        }
    }

    /** what the last get() met: an HTTP code, or 0 without an answer */
    volatile int code;

    /** Body of a small text page, or null. */
    String get(String url, int timeout) {
        HttpURLConnection c = null;
        code = 0;
        try {
            c = open(url);
            c.setConnectTimeout(timeout);
            c.setReadTimeout(timeout);
            code = c.getResponseCode();
            if (code != 200) return null;
            InputStream in = c.getInputStream();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0 && o.size() < 200000) o.write(b, 0, n);
            return o.toString("UTF-8");
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
