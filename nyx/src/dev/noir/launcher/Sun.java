package dev.noir.launcher;

import java.util.Calendar;
import java.util.TimeZone;

/** Sunrise / sunset (NOAA almanac method, zenith 90.833°), good to a minute or two. */
final class Sun {
    /** Returns {sunrise, sunset} in epoch millis for the local day of {@code now}, or null in polar day/night. */
    static long[] times(double lat, double lon, long now) {
        Calendar local = Calendar.getInstance();
        local.setTimeInMillis(now);
        int n = local.get(Calendar.DAY_OF_YEAR);
        Double rise = ut(n, lat, lon, true), set = ut(n, lat, lon, false);
        if (rise == null || set == null) return null;
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH));
        long day = utc.getTimeInMillis();
        long r = day + (long) (rise * 3600000L), s = day + (long) (set * 3600000L);
        if (s < r) s += 86400000L;
        return new long[] { r, s };
    }

    private static Double ut(int n, double lat, double lon, boolean rising) {
        double lngHour = lon / 15.0;
        double t = n + ((rising ? 6 : 18) - lngHour) / 24.0;
        double m = 0.9856 * t - 3.289;
        double l = norm(m + 1.916 * sin(m) + 0.020 * sin(2 * m) + 282.634);
        double ra = norm(Math.toDegrees(Math.atan(0.91764 * Math.tan(Math.toRadians(l)))));
        ra = (ra + (Math.floor(l / 90) * 90 - Math.floor(ra / 90) * 90)) / 15.0;
        double sinDec = 0.39782 * sin(l), cosDec = Math.cos(Math.asin(sinDec));
        double cosH = (Math.cos(Math.toRadians(90.833)) - sinDec * sin(lat)) / (cosDec * Math.cos(Math.toRadians(lat)));
        if (cosH > 1 || cosH < -1) return null;
        double h = Math.toDegrees(Math.acos(cosH));
        if (rising) h = 360 - h;
        double tt = h / 15.0 + ra - 0.06571 * t - 6.622;
        double u = (tt - lngHour) % 24;
        return u < 0 ? u + 24 : u;
    }

    private static double sin(double deg) { return Math.sin(Math.toRadians(deg)); }
    private static double norm(double deg) { deg %= 360; return deg < 0 ? deg + 360 : deg; }

    private Sun() {}
}
