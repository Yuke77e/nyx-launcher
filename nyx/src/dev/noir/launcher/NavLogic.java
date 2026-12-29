package dev.noir.launcher;

/** What a CarPlay maneuver looks like and when to warn. Pure logic (tests/J.java). */
final class NavLogic {
    static final int TURN = 0, ROUNDABOUT = 1, ARRIVE = 2;

    static int shape(int code) {
        if (code == 6 || code == 7 || code == 19 || code >= 28 && code <= 46) return ROUNDABOUT;
        if (code == 10 || code == 12 || code == 24 || code == 25 || code == 27) return ARRIVE;
        return TURN;
    }

    /** Direction of the arrow in degrees, 0 ahead, negative to the left. Codes: LIVI's API.md. */
    static int angle(int code) {
        switch (code) {
            case 1: case 20: return -90;
            case 2: case 21: return 90;
            case 4: case 18: case 26: return -180;
            case 8: case 23: case 50: case 53: return 45;
            case 22: case 49: case 52: return -45;
            case 13: return -30;
            case 14: return 30;
            case 47: return -135;
            case 48: return 135;
            default: return 0;
        }
    }

    /** Which way out of a roundabout, 0 when the phone does not say. */
    static int exit(int code) { return code >= 28 && code <= 46 ? code - 27 : 0; }

    /** One warning per maneuver, when it gets nearer than the chosen distance. */
    static final class Warn {
        private String said = "";

        boolean check(boolean active, int code, String road, int metres, int limit) {
            if (!active) { said = ""; return false; }
            if (limit <= 0 || metres < 0 || code <= 0 || code == 3 || code == 5 || code == 11) return false;
            if (metres > limit) { if (metres > limit + 200) said = ""; return false; }
            String id = code + "|" + road;
            if (id.equals(said)) return false;
            said = id;
            return true;
        }
    }

    /** "2027-01-15T08:00:00Z", with or without fraction or offset; -1 when unreadable. */
    static long iso(String s) {
        if (s == null || s.length() < 19) return -1;
        try {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US);
            f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            long t = f.parse(s.substring(0, 19)).getTime();
            String rest = s.substring(19).replaceFirst("^\\.\\d+", "");
            if (rest.length() >= 6 && (rest.charAt(0) == '+' || rest.charAt(0) == '-')) {
                long off = (Integer.parseInt(rest.substring(1, 3)) * 60 + Integer.parseInt(rest.substring(4, 6))) * 60_000L;
                t -= rest.charAt(0) == '+' ? off : -off;
            }
            return t;
        } catch (Exception e) { return -1; }
    }

    static String metres(int m) {
        if (m < 0) return "";
        if (m < 1000) return (m < 100 ? m / 5 * 5 : m / 10 * 10) + " m";
        return String.format(java.util.Locale.FRANCE, m < 10_000 ? "%.1f km" : "%.0f km", m / 1000.0);
    }
}
