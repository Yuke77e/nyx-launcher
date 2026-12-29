package dev.noir.launcher;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds out which web API the dashcam speaks, where its live stream is and how to swap the front
 * and rear lens. Never sends a command that stops the recording, formats or deletes.
 */
final class DashCam {
    static final int UNKNOWN = 0, NOVATEK = 1, APP = 2, HISI = 3, AIT = 4;
    private static final String[] NAMES = {"RTSP", "Novatek", "App", "HiSilicon", "AIT"};
    static final String[] HOSTS = {"192.72.1.1", "192.168.1.254", "192.168.169.1", "192.168.0.1", "192.168.42.1", "192.168.1.1",
            "192.168.25.1", "192.168.10.1", "192.168.100.1"};

    final DashNet net;
    final String host;
    int kind = UNKNOWN;
    final List<String> urls = new ArrayList<String>();
    /** values accepted by the lens switch, in the camera's order */
    final List<String> lenses = new ArrayList<String>();

    DashCam(DashNet net, String host) { this.net = net; this.host = host; }

    String name() { return NAMES[kind]; }

    /** First address that answers, gateways first. */
    static DashCam find(DashNet net, List<String> gateways) {
        LinkedHashSet<String> hosts = new LinkedHashSet<String>(gateways);
        for (String h : HOSTS) hosts.add(h);
        for (String h : hosts) {
            boolean web = net.reachable(h, 80, 700), rtsp = net.reachable(h, 554, 700);
            DashLog.d(h + " : http " + web + ", rtsp " + rtsp);
            if (!web && !rtsp) continue;
            DashCam c = new DashCam(net, h);
            c.probe(web);
            return c;
        }
        return null;
    }

    private String ask(String path) {
        String r = net.get("http://" + host + path, 2500);
        DashLog.d(path + " -> " + (r == null ? "rien (" + net.code + ")" : tidy(r)));
        return r;
    }

    /** one line, without the Wi-Fi password: these lines end up in photos */
    private static String tidy(String s) {
        s = s.replaceAll("(?im)^([^=\\n]*(psk|passw|cryptokey|pwd)[^=\\n]*)=.*$", "$1=***").replaceAll("\\s+", " ").trim();
        return s.length() > 1500 ? s.substring(0, 1500) + "…" : s;
    }

    private static final String CGI = "/cgi-bin/Config.cgi?action=", LENS = "Camera.Preview.Source.1.Camid";

    /** AIT / SigmaStar cameras: "key=value" lines behind Config.cgi */
    private boolean ait(LinkedHashSet<String> u) {
        String r = ask(CGI + "get&property=Camera.Preview.*");
        if (r == null || !r.contains("Camera.")) r = ask(CGI + "get&property=Camera.Preview.RTSP.av");
        if (r == null || !r.contains("Camera.")) return false;
        kind = AIT;
        String av = value(r, "Camera.Preview.RTSP.av");
        // the picture kind the camera announces: 1 JPEG, 2 to 4 H.264 with or without sound
        String[] by = {"av4", "av1", "v1", "av2", "av4"};
        int k = av != null && av.matches("[1-4]") ? Integer.parseInt(av) : 0;
        String[] all = {by[k], "av4", "v1", "av2", "av1", "av3", "av5", "av6", "av7"};
        for (String p : all) u.add("rtsp://" + host + "/liveRTSP/" + p);
        lenses.add("front");
        lenses.add("rear");
        ask(CGI + "get&property=Camera.Menu.*");
        return true;
    }

    /** value of a "key=value" line, or null */
    static String value(String s, String key) {
        if (s == null) return null;
        Matcher m = Pattern.compile("(?m)^\\s*" + Pattern.quote(key) + "=([^\\r\\n]*)").matcher(s);
        return m.find() ? m.group(1).trim() : null;
    }

    private static boolean ok(String r) { return r != null && r.trim().startsWith("0"); }

    /** number of the lens the camera says it shows, or -1 */
    int shown() {
        return kind == AIT ? lenses.indexOf(String.valueOf(value(net.get("http://" + host + CGI + "get&property=" + LENS, 2000), LENS))) : -1;
    }

    /** When the lens command goes out: with the picture running, then opened again, or while it is closed. */
    static final int KEEP = 0, REOPEN = 1, CLOSED = 2, URL = 3;

    /** One manner of showing the rear. These cameras answer "OK" to anything, so only the picture tells which one works. */
    static final class Way {
        final int when;
        final String name, action, front, rear;
        Way(int when, String action, String front, String rear) {
            this.when = when; this.action = action; this.front = front; this.rear = rear;
            name = when == URL ? "flux " + rear : action + " " + rear + (when == KEEP ? "" : when == REOPEN ? " puis reprise" : " à l'arrêt");
        }
    }

    private static final Way[] AIT_WAYS = {
        // av4 front and av5 rear, both live at once, on a recorder of the same family (Wolfbox G930)
        new Way(URL, "", "", "av5"),
        new Way(REOPEN, "setcamid", "front", "rear"), new Way(CLOSED, "setcamid", "front", "rear"), new Way(KEEP, "setcamid", "front", "rear"),
        new Way(REOPEN, "set", "front", "rear"), new Way(CLOSED, "set", "front", "rear"),
        new Way(URL, "", "", "av3"), new Way(URL, "", "", "av1"), new Way(URL, "", "", "av2"), new Way(URL, "", "", "v1"), new Way(URL, "", "", "av6"), new Way(URL, "", "", "av7"), new Way(URL, "", "", "track2"),
        new Way(REOPEN, "setcamid", "0", "1"), new Way(REOPEN, "set", "0", "1")};

    /** empty when the lens command of this camera needs no search */
    Way[] ways() { return kind == AIT ? AIT_WAYS : new Way[0]; }

    /** the command part of a way */
    boolean send(Way w, boolean back) {
        return w.when == URL || ok(ask(CGI + w.action + "&property=" + LENS + "&value=" + (back ? w.rear : w.front)));
    }

    /** address of the rear for a way by address; "#2" = second picture of the same stream */
    String address(Way w, String front) { return w.rear.equals("track2") ? front + "#2" : "rtsp://" + host + "/liveRTSP/" + w.rear; }

    /** after a search that tried odd values */
    void home() { ask(CGI + "set&property=" + LENS + "&value=front"); ask(CGI + "setcamid&property=" + LENS + "&value=front"); }

    void probe(boolean web) {
        LinkedHashSet<String> u = new LinkedHashSet<String>();
        if (web) {
            boolean known = ait(u);
            String r = known ? null : ask("/app/getproductinfo");
            String a = known ? null : ask("/app/getdeviceattr");
            if (known) {
                // nothing more to ask
            } else if (json(r) || json(a)) {
                kind = APP;
                ask("/app/enterrecorder");
                String media = ask("/app/getmediainfo");
                u.addAll(links(media));
                lenses.addAll(lensIndexes(ask("/app/getparamitems?param=switchcam")));
                ask("/app/getparamvalue?param=all");
                ask("/app/getcamerainfo");
            } else {
                r = ask("/?custom=1&cmd=3012");
                if (r != null && r.contains("<")) {
                    kind = NOVATEK;
                    String cmds = ask("/?custom=1&cmd=3002");
                    ask("/?custom=1&cmd=3014");
                    u.addAll(links(ask("/?custom=1&cmd=2019")));
                    ask("/?custom=1&cmd=2015&par=1");
                    if (cmds == null || cmds.contains("3028") || !cmds.contains("<Cmd>")) {
                        for (int i = 0; i < 4; i++) lenses.add("" + i);
                    }
                } else if ((r = ask("/cgi-bin/hisnet/getdeviceattr.cgi")) != null && r.contains("var ")) {
                    kind = HISI;
                }
            }
        }
        if (kind == NOVATEK) u.add("rtsp://" + host + "/xxxx.mov");
        if (kind == HISI) { u.add("rtsp://" + host + ":554/livestream/12"); u.add("rtsp://" + host + ":554/livestream/11"); }
        if (kind == UNKNOWN) { u.add("rtsp://" + host + "/liveRTSP/av4"); u.add("rtsp://" + host + "/liveRTSP/v1"); u.add("rtsp://" + host + "/liveRTSP/av1"); }
        if (kind != AIT) {
            u.add("rtsp://" + host + "/");
            u.add("rtsp://" + host + "/live/ch1");
            u.add("rtsp://" + host + "/live/tcp/ch1");
            u.add("rtsp://" + host + "/live");
            if (kind != APP) u.add("http://" + host + ":8192/");
        }
        urls.addAll(u);
        DashLog.d("Caméra " + name() + " sur " + host + ", optiques " + lenses);
    }

    boolean canSwitch() { return lenses.size() > 1; }

    /** Shows lens number i (0 = front on most models). Call off the UI thread. */
    boolean lens(int i) {
        if (i < 0 || i >= lenses.size()) return false;
        String v = lenses.get(i);
        if (kind == APP) return ask("/app/setparamvalue?param=switchcam&value=" + v) != null;
        if (kind == NOVATEK) return ask("/?custom=1&cmd=3028&par=" + v) != null;
        return false;
    }

    /** 1 recording, 0 stopped, -1 unknown. */
    int recording() {
        if (kind == AIT) {
            String v = value(net.get("http://" + host + CGI + "get&property=Camera.Preview.MJPEG.status.*", 2000), "Camera.Preview.MJPEG.status.record");
            return "Recording".equalsIgnoreCase(v) ? 1 : "Standby".equalsIgnoreCase(v) ? 0 : -1;
        }
        if (kind == APP) {
            String r = net.get("http://" + host + "/app/getparamvalue?param=rec", 2000);
            Matcher m = Pattern.compile("\"value\"\\s*:\\s*\"?(\\d+)").matcher(r == null ? "" : r);
            if (m.find()) return m.group(1).equals("0") ? 0 : 1;
        } else if (kind == NOVATEK) {
            String r = net.get("http://" + host + "/?custom=1&cmd=2016", 2000);
            Matcher m = Pattern.compile("<Value>\\s*(\\d+)").matcher(r == null ? "" : r);
            if (m.find()) return m.group(1).equals("0") ? 0 : 1;
        }
        return -1;
    }

    private static boolean json(String s) { return s != null && s.trim().startsWith("{"); }

    static List<String> links(String s) {
        List<String> out = new ArrayList<String>();
        if (s == null) return out;
        Matcher m = Pattern.compile("(rtsp|http)://[^\"<>\\s\\\\]+", Pattern.CASE_INSENSITIVE)
                .matcher(s.replace("\\/", "/"));
        while (m.find()) out.add(m.group());
        return out;
    }

    /** "index":[0,1] of the switchcam entry; falls back to counting its "items". */
    static List<String> lensIndexes(String s) {
        List<String> out = new ArrayList<String>();
        if (s == null || !s.contains("switchcam")) return out;
        Matcher m = Pattern.compile("\"index\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(s);
        if (m.find()) {
            for (String v : m.group(1).split(",")) { v = v.replace("\"", "").trim(); if (v.length() > 0) out.add(v); }
            return out;
        }
        m = Pattern.compile("\"items\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(s);
        if (m.find()) { int n = m.group(1).split(",").length; for (int i = 0; i < n; i++) out.add("" + i); }
        return out;
    }
}
