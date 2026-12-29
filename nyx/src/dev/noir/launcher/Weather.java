package dev.noir.launcher;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

import org.json.JSONObject;

/** Open-Meteo (no API key) plus an IP lookup when the unit has no location fix yet. */
final class Weather {
    double temp, min, max, wind;
    int code;
    boolean day = true;
    String city;
    /** Hour by hour for a week (from midnight), then day by day; null until fetched. */
    float[] hourTemp, hourRain, hourWind;
    int[] hourCode;
    float[] dayMin, dayMax, dayRain, rise, set;      // sunrise and sunset in hours of the day
    int[] dayCode;
    String date;                                     // first day, "2026-12-23"

    static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "NoirLauncher/1.0");
        try {
            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            return out.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    /** Returns {lat, lon} and the city name from the public IP, or null. */
    static Object[] ipLocation() {
        try {
            JSONObject j = new JSONObject(get("http://ip-api.com/json/?fields=status,lat,lon,city"));
            if (!"success".equals(j.optString("status"))) return null;
            return new Object[] { j.getDouble("lat"), j.getDouble("lon"), j.optString("city", null) };
        } catch (Exception e) {
            return null;
        }
    }

    static Weather fetch(double lat, double lon) throws Exception {
        String url = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f"
                + "&current=temperature_2m,weather_code,is_day,wind_speed_10m"
                + "&hourly=temperature_2m,weather_code,precipitation_probability,wind_speed_10m"
                + "&daily=temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max,sunrise,sunset&timezone=auto&forecast_days=7", lat, lon);
        JSONObject j = new JSONObject(get(url));
        JSONObject cur = j.getJSONObject("current");
        JSONObject daily = j.getJSONObject("daily");
        Weather w = new Weather();
        w.temp = cur.getDouble("temperature_2m");
        w.code = cur.getInt("weather_code");
        w.day = cur.optInt("is_day", 1) == 1;
        w.wind = cur.optDouble("wind_speed_10m", 0);
        w.max = daily.getJSONArray("temperature_2m_max").getDouble(0);
        w.min = daily.getJSONArray("temperature_2m_min").getDouble(0);
        try { w.ahead(j.getJSONObject("hourly"), daily); } catch (org.json.JSONException e) { w.hourTemp = null; w.dayMax = null; }
        return w;
    }

    private void ahead(JSONObject h, JSONObject d) throws org.json.JSONException {
        hourTemp = floats(h, "temperature_2m", 168); hourRain = floats(h, "precipitation_probability", 168); hourWind = floats(h, "wind_speed_10m", 168);
        hourCode = ints(floats(h, "weather_code", 168));
        dayMin = floats(d, "temperature_2m_min", 7); dayMax = floats(d, "temperature_2m_max", 7); dayRain = floats(d, "precipitation_probability_max", 7);
        dayCode = ints(floats(d, "weather_code", 7));
        rise = clock(d.getJSONArray("sunrise")); set = clock(d.getJSONArray("sunset"));
        date = d.getJSONArray("time").getString(0);
    }

    private static float[] floats(JSONObject o, String k, int most) throws org.json.JSONException {
        org.json.JSONArray a = o.getJSONArray(k);
        float[] r = new float[Math.min(most, a.length())];
        for (int i = 0; i < r.length; i++) r[i] = a.isNull(i) ? 0 : (float) a.getDouble(i);
        return r;
    }

    private static int[] ints(float[] f) { int[] r = new int[f.length]; for (int i = 0; i < r.length; i++) r[i] = Math.round(f[i]); return r; }

    /** "2026-12-23T08:41" to 8.68 */
    private static float[] clock(org.json.JSONArray a) throws org.json.JSONException {
        float[] r = new float[a.length()];
        for (int i = 0; i < r.length; i++) {
            String t = a.getString(i);
            int c = t.indexOf('T');
            r[i] = Integer.parseInt(t.substring(c + 1, c + 3)) + Integer.parseInt(t.substring(c + 4, c + 6)) / 60f;
        }
        return r;
    }

    /** Which hour of the table it is now (24 and more: the table is from yesterday), -1 without one. */
    float now(long ms) {
        if (hourTemp == null || date == null) return -1;
        try {
            long start = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date).getTime();
            float h = (ms - start) / 3600_000f;
            return h >= 0 && h < hourTemp.length ? h : -1;
        } catch (Exception e) { return -1; }
    }

    String describe() { return describe(code, day); }

    static String describe(int code, boolean day) {
        switch (code) {
            case 0: return day ? "Ensoleillé" : "Ciel clair";
            case 1: return day ? "Plutôt ensoleillé" : "Plutôt clair";
            case 2: return "Partiellement nuageux";
            case 3: return "Couvert";
            case 45: case 48: return "Brouillard";
            case 51: case 53: case 55: return "Bruine";
            case 56: case 57: return "Bruine verglaçante";
            case 61: return "Pluie faible";
            case 63: return "Pluie";
            case 65: return "Forte pluie";
            case 66: case 67: return "Pluie verglaçante";
            case 71: return "Neige faible";
            case 73: return "Neige";
            case 75: return "Forte neige";
            case 77: return "Grains de neige";
            case 80: case 81: return "Averses";
            case 82: return "Fortes averses";
            case 85: case 86: return "Averses de neige";
            case 95: return "Orage";
            case 96: case 99: return "Orage avec grêle";
            default: return "—";
        }
    }

    /** One line for the prefs cache, so the card is filled at once after a restart. */
    String encode() {
        String s = temp + ";" + min + ";" + max + ";" + wind + ";" + code + ";" + (day ? 1 : 0) + ";" + (city == null ? "" : city.replace(";", " "));
        if (hourTemp == null || dayMax == null) return s;
        return s + ";" + date + ";" + join(hourTemp) + ";" + join(hourRain) + ";" + join(hourWind) + ";" + join(hourCode) + ";" + join(dayMin) + ";" + join(dayMax)
                + ";" + join(dayRain) + ";" + join(dayCode) + ";" + join(rise) + ";" + join(set);
    }

    private static String join(float[] f) { StringBuilder b = new StringBuilder(); for (float v : f) b.append(b.length() > 0 ? "," : "").append(v); return b.toString(); }
    private static String join(int[] f) { float[] r = new float[f.length]; for (int i = 0; i < r.length; i++) r[i] = f[i]; return join(r); }
    private static float[] split(String s) { String[] p = s.split(","); float[] r = new float[p.length]; for (int i = 0; i < r.length; i++) r[i] = Float.parseFloat(p[i]); return r; }

    static Weather decode(String s) {
        if (s == null) return null;
        try {
            String[] p = s.split(";", -1);
            Weather w = new Weather();
            w.temp = Double.parseDouble(p[0]); w.min = Double.parseDouble(p[1]); w.max = Double.parseDouble(p[2]);
            w.wind = Double.parseDouble(p[3]); w.code = Integer.parseInt(p[4]); w.day = "1".equals(p[5]);
            w.city = p[6].isEmpty() ? null : p[6];
            if (p.length >= 18) {
                w.date = p[7]; w.hourTemp = split(p[8]); w.hourRain = split(p[9]); w.hourWind = split(p[10]); w.hourCode = ints(split(p[11]));
                w.dayMin = split(p[12]); w.dayMax = split(p[13]); w.dayRain = split(p[14]); w.dayCode = ints(split(p[15])); w.rise = split(p[16]); w.set = split(p[17]);
            }
            return w;
        } catch (Exception e) { return null; }
    }

    /** True when the road can be slippery: worth an accent warning on the card. */
    boolean icy() { return min <= 3 || (code >= 56 && code <= 77) || code == 85 || code == 86; }
}
