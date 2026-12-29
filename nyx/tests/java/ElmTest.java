package dev.noir.launcher;
import java.io.*; import java.util.*;
import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*;
/** the whole reading loop against a fake adapter: which questions are asked with and without the CAN */
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, shadows = { ElmTest.Sock.class })
public class ElmTest {
    static final List<String> asked = Collections.synchronizedList(new ArrayList<String>());
    static PipedOutputStream toApp; static PipedInputStream app; static volatile boolean mute;
    @Implements(android.bluetooth.BluetoothSocket.class) public static class Sock {
        @Implementation public void connect() { try { app = new PipedInputStream(9000); toApp = new PipedOutputStream(app); } catch (IOException e) { throw new RuntimeException(e); } }
        @Implementation public void close() {}
        @Implementation public InputStream getInputStream() { return app; }
        @Implementation public OutputStream getOutputStream() { return new OutputStream() {
            StringBuilder b = new StringBuilder();
            @Override public void write(int c) throws IOException {
                if (c != 13) { b.append((char) c); return; }
                String q = b.toString(); b.setLength(0); asked.add(q); if (mute) return;
                try { Thread.sleep(q.startsWith("01") ? 40 : 2); } catch (InterruptedException e) {}
                String a = q.equals("0100") ? "4100983B8013" : q.equals("0120") ? "412020000000" : q.equals("010C") ? "410C0C30" : q.equals("010D") ? "410D32" : q.equals("ATRV") ? "14.1V" : q.startsWith("01") ? "41" + q.substring(2) + "6060" : "OK";
                toApp.write((a + "\r>").getBytes()); toApp.flush(); } }; }
    }
    static Map<String, Integer> count() { Map<String, Integer> m = new TreeMap<>(); synchronized (asked) { for (String q : asked) { Integer n = m.get(q); m.put(q, n == null ? 1 : n + 1); } asked.clear(); } return m; }
    static void run(boolean can, int ms) throws Exception { long end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (can) { Map<String, Float> m = new HashMap<>(); m.put("v", 50f); m.put("rpm", 1650f); m.put("eau", 80f); Car.can(m); } Thread.sleep(100); LearnTest.idle(1); } }
    @Test public void go() throws Exception {
        android.bluetooth.BluetoothAdapter ad = android.bluetooth.BluetoothAdapter.getDefaultAdapter(); org.robolectric.shadows.ShadowBluetoothAdapter sh = Shadows.shadowOf(ad); sh.setEnabled(true);
        android.bluetooth.BluetoothDevice d = org.robolectric.shadows.ShadowBluetoothDevice.newInstance("00:11:22:33:44:55"); Shadows.shadowOf(d).setName("OBDII"); sh.setBondedDevices(Collections.singleton(d));
        Obd.watch = 0; Obd.start(null, null); for (int i = 0; i < 80 && !"connecté".equals(Obd.status); i++) run(false, 100);
        System.out.println("etat " + Obd.status + " capacites " + Obd.supportedList); count(); run(false, 3000); System.out.println("sans CAN " + Car.speedSource + " " + Car.speed + " " + count());
        run(true, 1000); count(); run(true, 3000); System.out.println("avec CAN " + Car.speedSource + " " + Car.water() + " obd frais " + Car.obdFresh() + " conso " + Car.fuelLh + " " + count());
        Obd.focus = Obd.SPRINT; run(true, 500); count(); run(true, 1500); System.out.println("chrono avec CAN " + count()); Obd.focus = Obd.NORMAL;
        run(false, 5000); System.out.println("CAN perdu " + Car.speedSource + " " + Car.speed + " eau " + Car.water()); System.out.println("fin " + Obd.status); Obd.stop();
    }
}
