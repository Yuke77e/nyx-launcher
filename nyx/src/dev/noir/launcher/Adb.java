package dev.noir.launcher;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Just enough of the adb protocol to run one command on the unit itself: its own adb server (127.0.0.1:9876) gives root without
 * a key, the way the start script already gets it from Termux. Only the fixed repair commands of Repair go through here.
 */
final class Adb {
    static int port = 9876;
    private static final int CNXN = 0x4e584e43, OPEN = 0x4e45504f, OKAY = 0x59414b4f, WRTE = 0x45545257, CLSE = 0x45534c43, AUTH = 0x48545541;
    private static final int MAX = 4096;

    /** What the command printed; an IOException when the server is not there or wants a key. */
    static String run(String command, int timeoutMs) throws IOException {
        Socket s = new Socket(java.net.Proxy.NO_PROXY);
        try {
            s.connect(new InetSocketAddress("127.0.0.1", port), 2000);
            s.setSoTimeout(timeoutMs);
            DataInputStream in = new DataInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();
            send(out, CNXN, 0x01000000, MAX, "host::\0".getBytes("UTF-8"));
            ByteArrayOutputStream text = new ByteArrayOutputStream();
            boolean open = false;
            while (true) {
                byte[] h = new byte[24];
                in.readFully(h);
                ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
                int cmd = b.getInt(), from = b.getInt(); b.getInt();
                int n = b.getInt();
                if (n < 0 || n > 1 << 20) throw new IOException("adb: " + n);
                byte[] d = new byte[n];
                in.readFully(d);
                if (cmd == AUTH) throw new IOException("adb: key");
                if (cmd == CNXN && !open) { open = true; send(out, OPEN, 1, 0, ("shell:" + command + "\0").getBytes("UTF-8")); }
                else if (cmd == WRTE) { text.write(d); send(out, OKAY, 1, from, new byte[0]); }
                else if (cmd == CLSE) return text.toString("UTF-8").trim();
            }
        } finally { s.close(); }
    }

    private static void send(OutputStream out, int cmd, int a, int b, byte[] d) throws IOException {
        int sum = 0;
        for (byte x : d) sum += x & 0xFF;
        ByteBuffer h = ByteBuffer.allocate(24 + d.length).order(ByteOrder.LITTLE_ENDIAN);
        h.putInt(cmd).putInt(a).putInt(b).putInt(d.length).putInt(sum).putInt(~cmd).put(d);
        out.write(h.array());
        out.flush();
    }
}
