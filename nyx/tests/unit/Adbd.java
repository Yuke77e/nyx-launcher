package dev.noir.launcher;
import java.io.*; import java.net.*; import java.nio.*;
/** java -ea: Adb against a small stand-in for the unit's adb server: a command, its output in pieces, then a server that wants a key. */
public class Adbd {
    static byte[] pack(int cmd, int a, int b, byte[] d) {
        int sum = 0; for (byte x : d) sum += x & 0xFF;
        return ByteBuffer.allocate(24 + d.length).order(ByteOrder.LITTLE_ENDIAN).putInt(cmd).putInt(a).putInt(b).putInt(d.length).putInt(sum).putInt(~cmd).put(d).array();
    }
    static int id(String s) { return ByteBuffer.wrap(s.getBytes()).order(ByteOrder.LITTLE_ENDIAN).getInt(); }
    static String asked;
    static int read(DataInputStream in) throws IOException {
        byte[] h = new byte[24]; in.readFully(h); ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        int cmd = b.getInt(); b.getInt(); b.getInt(); byte[] d = new byte[b.getInt()]; in.readFully(d);
        int sum = 0; for (byte x : d) sum += x & 0xFF; assert sum == b.getInt() && ~cmd == b.getInt();
        if (cmd == id("OPEN")) asked = new String(d, "UTF-8");
        return cmd;
    }
    public static void main(String[] z) throws Exception {
        final ServerSocket s = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")); Adb.port = s.getLocalPort();
        final byte[] said = "bruit\n! Puce trouvée, LIVI redémarre\n".getBytes("UTF-8");
        Thread t = new Thread() { @Override public void run() {
            for (int turn = 0; turn < 2; turn++) try (Socket c = s.accept()) {
                DataInputStream in = new DataInputStream(c.getInputStream()); OutputStream out = c.getOutputStream(); assert read(in) == id("CNXN");
                if (turn == 1) { out.write(pack(id("AUTH"), 1, 0, new byte[20])); continue; }
                out.write(pack(id("CNXN"), 0x01000000, 4096, "device::\0".getBytes())); assert read(in) == id("OPEN"); out.write(pack(id("OKAY"), 7, 1, new byte[0]));
                for (int i = 0; i < said.length; i += 7) { out.write(pack(id("WRTE"), 7, 1, java.util.Arrays.copyOfRange(said, i, Math.min(said.length, i + 7)))); assert read(in) == id("OKAY"); }
                out.write(pack(id("CLSE"), 7, 1, new byte[0]));
            } catch (IOException e) { throw new RuntimeException(e); }
        } };
        t.setDaemon(true); t.start();
        String r = Adb.run("id", 5000); assert asked.equals("shell:id\0") : asked;
        assert Repair.said(r).equals("Puce trouvée, LIVI redémarre") : r;
        try { Adb.run("id", 5000); assert false; } catch (IOException e) { assert e.getMessage().equals("adb: key") : e; }
        assert Repair.said("sh: not found").equals("Le script n'a pas répondu");
        System.out.println("ok");
    }
}
