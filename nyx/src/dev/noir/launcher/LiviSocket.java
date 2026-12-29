package dev.noir.launcher;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.security.SecureRandom;

import javax.net.ssl.SSLSocket;

/**
 * One WebSocket to LIVI's VISS server on this unit, just enough of RFC 6455 for it: a single connection that LIVI
 * pushes into, instead of a new request (and a new TLS handshake) again and again.
 */
final class LiviSocket {
    private final SSLSocket s;
    private final DataInputStream in;
    private final OutputStream out;
    private final SecureRandom random = new SecureRandom();
    private boolean pinged;

    LiviSocket(int port) throws Exception {
        Socket plain = new Socket(java.net.Proxy.NO_PROXY);
        try {
            plain.connect(new InetSocketAddress("127.0.0.1", port), 1500);
            plain.setSoTimeout(5000);
            s = (SSLSocket) Nav.loopbackOnly().createSocket(plain, "127.0.0.1", port, true);
            s.startHandshake();
            in = new DataInputStream(new java.io.BufferedInputStream(s.getInputStream()));
            out = s.getOutputStream();
            byte[] key = new byte[16];
            random.nextBytes(key);
            out.write(("GET / HTTP/1.1\r\nHost: 127.0.0.1:" + port + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                    + "Sec-WebSocket-Key: " + base64(key) + "\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Protocol: VISSv3\r\n\r\n").getBytes("US-ASCII"));
            out.flush();
            StringBuilder head = new StringBuilder();
            while (head.indexOf("\r\n\r\n") < 0) {
                int c = in.read();
                if (c < 0 || head.length() > 4000) throw new IOException("no upgrade");
                head.append((char) c);
            }
            if (!head.toString().startsWith("HTTP/1.1 101")) throw new IOException("no upgrade");
            s.setSoTimeout(20_000);
        } catch (Exception e) {
            try { plain.close(); } catch (IOException ignored) {}
            throw e;
        }
    }

    private static String base64(byte[] b) {
        String a = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        StringBuilder r = new StringBuilder();
        for (int i = 0; i < b.length; i += 3) {
            int n = (b[i] & 255) << 16 | (i + 1 < b.length ? (b[i + 1] & 255) << 8 : 0) | (i + 2 < b.length ? b[i + 2] & 255 : 0);
            for (int k = 0; k < 4; k++) r.append(i + k <= b.length ? a.charAt(n >> (18 - 6 * k) & 63) : '=');
        }
        return r.toString();
    }

    void send(String text) throws IOException { frame(1, text.getBytes("UTF-8")); }

    /** a client's frames are masked */
    private synchronized void frame(int op, byte[] b) throws IOException {
        if (b.length > 65535) throw new IOException("too long");
        java.io.ByteArrayOutputStream f = new java.io.ByteArrayOutputStream(b.length + 8);
        f.write(0x80 | op);
        if (b.length < 126) f.write(0x80 | b.length);
        else { f.write(0x80 | 126); f.write(b.length >> 8); f.write(b.length & 255); }
        byte[] mask = new byte[4];
        random.nextBytes(mask);
        f.write(mask);
        for (int i = 0; i < b.length; i++) f.write(b[i] ^ mask[i & 3]);
        out.write(f.toByteArray());
        out.flush();
    }

    /** The next text message; waits for it. Throws when the connection is over. */
    String next() throws IOException {
        java.io.ByteArrayOutputStream whole = new java.io.ByteArrayOutputStream();
        while (true) {
            int first;
            try {
                first = in.read();
            } catch (SocketTimeoutException quiet) {       // nothing to say for a while: still there?
                if (pinged) throw quiet;
                pinged = true;
                frame(9, new byte[0]);
                continue;
            }
            if (first < 0) throw new IOException("closed");
            pinged = false;
            int second = in.readUnsignedByte();
            long length = second & 127;
            if (length == 126) length = in.readUnsignedShort();
            else if (length == 127) length = in.readLong();
            if (length < 0 || length > 500_000 || whole.size() + length > 500_000 || (second & 128) != 0) throw new IOException("bad frame");
            byte[] b = new byte[(int) length];
            in.readFully(b);
            int op = first & 15;
            if (op == 8) throw new IOException("closed");
            if (op == 9) frame(10, b);
            if (op > 2) continue;
            whole.write(b);
            if ((first & 128) != 0) return whole.toString("UTF-8");
        }
    }

    void close() {
        try { s.close(); } catch (IOException ignored) {}
    }
}
