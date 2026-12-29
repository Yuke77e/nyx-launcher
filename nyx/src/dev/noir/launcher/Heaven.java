package dev.noir.launcher;

import android.content.SharedPreferences;
import android.graphics.Bitmap;

import java.util.Calendar;

/**
 * The sky outside, for the ground that follows the weather: its colours at this hour, how many clouds, what falls, where the
 * sun or the moon is. The theme Ciel also takes its accent from it. The user can ask for another sky than the real one.
 */
final class Heaven {
    static final String[] SKIES = { "Réel", "Soleil", "Nuages", "Pluie", "Neige", "Orage", "Brouillard" }, HOURS = { "Réelle", "Matin", "Midi", "Soir", "Nuit" };
    private static final int[] CODES = { -1, 0, 3, 63, 73, 95, 45 };
    private static int asked, askedHour;

    /** colours: top, middle and foot of the sky, disc, lit side of the clouds, their shaded side */
    private static final int[][] DARK = {
        { 0xFF05070F, 0xFF0B1226, 0xFF1B2743, 0xFFF4F1E4, 0xFF2B3550, 0xFF0E1424 },
        { 0xFF1C1A40, 0xFF7A3A5E, 0xFFF08A4E, 0xFFFFD9A0, 0xFFF0A080, 0xFF4A2E50 },
        { 0xFF0B2F5E, 0xFF1F5D96, 0xFF5E9ABF, 0xFFFFF1C4, 0xFFB4CCDE, 0xFF4C7096 },
        { 0xFF1F2B35, 0xFF364550, 0xFF5D6D77, 0xFFDDE6E8, 0xFF6C7D88, 0xFF2D3A44 },
        { 0xFF18222D, 0xFF2C3B48, 0xFF4E606C, 0xFFC8D4DA, 0xFF5E6E7A, 0xFF202B35 },
        { 0xFF232E3B, 0xFF3C4A59, 0xFF66767F, 0xFFE8EEF2, 0xFF728290, 0xFF323E4B },
        { 0xFF0B0D18, 0xFF1B1F31, 0xFF363A50, 0xFFC8CCE0, 0xFF454A62, 0xFF10131F },
        { 0xFF262C32, 0xFF3F474E, 0xFF656E75, 0xFFE8E6DE, 0xFF808990, 0xFF3E454C } };
    private static final int[][] LIGHT = {
        { 0xFF8FA0C4, 0xFFB3BFD9, 0xFFDDE0EA, 0xFFFFFFFF, 0xFFE8ECF5, 0xFFA6B2CE },
        { 0xFF9FA6DC, 0xFFF2B4AE, 0xFFFFDDB0, 0xFFFFB066, 0xFFFFE6D2, 0xFFC79BB4 },
        { 0xFF5EB2EE, 0xFF9BD3F4, 0xFFE6F4FA, 0xFFFFF0B8, 0xFFFFFFFF, 0xFFB9D3E6 },
        { 0xFFA3B4C0, 0xFFC0CDD5, 0xFFE2E9EC, 0xFFFFFFFF, 0xFFE6ECEF, 0xFF9FAFBA },
        { 0xFF94A5B3, 0xFFB2C0CA, 0xFFD5DDE2, 0xFFFFFFFF, 0xFFD8E0E5, 0xFF8898A6 },
        { 0xFFB4C2CE, 0xFFCEDAE2, 0xFFEEF3F6, 0xFFFFFFFF, 0xFFEEF3F7, 0xFFA9B7C4 },
        { 0xFF868CA6, 0xFFA3A8BE, 0xFFC9CCD9, 0xFFFFFFFF, 0xFFCDD0DD, 0xFF777D97 },
        { 0xFFC0C7CC, 0xFFD3D9DC, 0xFFE9ECEC, 0xFFFFF6DC, 0xFFEFF1F1, 0xFFB4BCC1 } };
    private static final int NIGHT = 0, EDGE = 1, DAY = 2, GREY = 3, RAIN = 4, SNOW = 5, STORM = 6, FOG = 7;

    /** accents of the theme Ciel, and what they run into, for each of these skies */
    private static final int[][] ACCENTS = {
        { 0xFFA9B8FF, 0xFFE9DFBE }, { 0xFFFFB07A, 0xFFF58FA8 }, { 0xFFFFD56B, 0xFF8FD0FF }, { 0xFFB9D0DC, 0xFFE6E2D4 },
        { 0xFF7FD0F2, 0xFFA9B8FF }, { 0xFFCDE9FF, 0xFFB7C6F5 }, { 0xFFC3AEFF, 0xFFFFE27A }, { 0xFFE4DCC6, 0xFFB9C6CC } };
    private static final int[][] ACCENTS_LIGHT = {
        { 0xFF3F4FA8, 0xFF7A6A3A }, { 0xFFA8442A, 0xFFA03A62 }, { 0xFF0B63A8, 0xFF9A6200 }, { 0xFF3B5566, 0xFF6B6048 },
        { 0xFF14587E, 0xFF45509A }, { 0xFF2F5C86, 0xFF56609A }, { 0xFF4C3E9A, 0xFF7E6300 }, { 0xFF4A555B, 0xFF6E6448 } };

    /** which of them the theme wears */
    static int worn = DAY;

    static void load(SharedPreferences p) {
        asked = Math.max(0, Math.min(SKIES.length - 1, p.getInt("skyShown", 0)));
        askedHour = Math.max(0, Math.min(HOURS.length - 1, p.getInt("skyHour", 0)));
        worn = mood(known(p));
        Theme.CIEL.sky(ACCENTS[worn], ACCENTS_LIGHT[worn]);
    }

    /** The sky changed since the theme took its colours from it. */
    static boolean changed(SharedPreferences p) { return at < 0 && mood(known(p)) != worn; }

    /** The last weather heard of, when it isn't too old. */
    private static Weather known(SharedPreferences p) {
        if (System.currentTimeMillis() - p.getLong("weatherCacheAt", 0) >= 6 * 3600_000L) return null;
        return Weather.decode(p.getString("weatherCache", null));
    }

    static int code(Weather w) {
        if (asked > 0) return CODES[asked];
        int c = w == null ? 1 : w.code, drops = Esp.rain();
        // rain on the windscreen says more than the forecast
        return drops > 0 && !Landscape.wet(c) && !Landscape.snowy(c) ? drops == 1 ? 61 : drops == 2 ? 63 : 65 : c;
    }

    private static float rise(Weather w) { return w != null && w.rise != null && w.rise.length > 0 ? w.rise[0] : 7.5f; }
    private static float set(Weather w) { return w != null && w.set != null && w.set.length > 0 ? w.set[0] : 19.5f; }

    /** a given hour, to make pictures; less than 0: the clock's */
    static float at = -1;

    static float hour(Weather w) {
        if (at >= 0) return at;
        if (askedHour > 0) return askedHour == 1 ? rise(w) + 0.35f : askedHour == 2 ? (rise(w) + set(w)) / 2 : askedHour == 3 ? set(w) - 0.25f : 23;
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f;
    }

    private static float bump(float v) { return (float) Math.exp(-v * v / 1.1f); }
    private static float edge(Weather w) { float h = hour(w); return Math.max(bump(h - rise(w)), bump(h - set(w))); }

    private static int weather(int c) { return Landscape.stormy(c) ? STORM : Landscape.snowy(c) ? SNOW : Landscape.wet(c) ? RAIN : c == 45 || c == 48 ? FOG : c == 3 ? GREY : DAY; }

    private static int mood(Weather w) {
        int k = weather(code(w));
        return k != DAY ? k : edge(w) > 0.5f ? EDGE : Landscape.daylight(hour(w), rise(w), set(w)) > 0.5f ? DAY : NIGHT;
    }

    static int[] hues(Weather w, boolean light) {
        int[][] of = light ? LIGHT : DARK;
        int c = code(w), k = weather(c);
        float d = Landscape.daylight(hour(w), rise(w), set(w)), e = edge(w);
        int[] q = Landscape.mix(Landscape.mix(of[NIGHT], of[DAY], d), of[EDGE], e * 0.96f);
        if (c == 2) q = Landscape.mix(q, of[GREY], 0.22f * d);
        // bad weather by night: the same colours, sunk into the night's
        if (k != DAY) q = Landscape.mix(q, Landscape.mix(of[NIGHT], of[k], (light ? 0.55f : 0.42f) + (light ? 0.45f : 0.58f) * d), 0.96f - 0.22f * e);
        return q;
    }

    /** What the chip is told of it (Passes.State.sky). */
    static void fill(float[] s, Weather w, boolean glass) {
        int c = code(w);
        float h = hour(w), rise = rise(w), set = set(w), d = Landscape.daylight(h, rise, set), fall = Landscape.fall(c);
        boolean sun = h > rise - 0.6f && h < set + 0.6f, fog = c == 45 || c == 48;
        s[0] = c == 0 ? 0.10f : c == 1 ? 0.36f : c == 2 ? 0.62f : fog ? 0.60f : 0.97f;
        s[1] = Landscape.wet(c) ? fall * (Landscape.stormy(c) ? 0.9f : 1) : 0;
        s[2] = Landscape.snowy(c) ? 0.25f + 0.75f * fall : 0;
        s[3] = Landscape.stormy(c) ? 1 : 0;
        s[4] = fog ? 0.95f : Landscape.wet(c) ? 0.12f : Landscape.snowy(c) ? 0.20f : 0;
        s[5] = Math.min(1, (float) (w == null ? 8 : w.wind) / 60f + (Landscape.stormy(c) ? 0.35f : 0));
        s[6] = (1 - d) * (1 - s[0] * s[0]) * (1 - s[4]);
        s[7] = sun ? 0 : 1;
        // from left to right, higher at noon, or in the middle of the night
        float way = sun ? (h - rise) / Math.max(1, set - rise) : (h > set ? h - set : h + 24 - set) / Math.max(1, 24 - set + rise);
        way = Math.max(0, Math.min(1, way));
        s[8] = 0.08f + 0.82f * way;
        s[9] = 0.86f - 0.66f * (float) Math.sin(Math.PI * (0.10f + 0.80f * way));
        s[10] = s[0] > 0.9f ? 0 : fog ? 0.45f : 1;
        s[11] = glass ? 1 : 0;
    }

    /** Without the chip: this sky, no clouds. */
    static Bitmap still(int[] q) {
        int w = 32, h = 180;
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            float v = y / (h - 1f);
            int c = v < 0.55f ? Landscape.mix(q[0], q[1], v / 0.55f) : Landscape.mix(q[1], q[2], (v - 0.55f) / 0.45f);
            for (int x = 0; x < w; x++) px[y * w + x] = c | 0xFF000000;
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true);
    }

    private Heaven() {}
}
