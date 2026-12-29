package dev.noir.launcher;

/** Fuel in the tank: from the percentage sent by the ESP32 to litres and range. No Android class in here, so it can be tested on a PC. */
final class Tank {
    /** litres; change it for your car */
    static final float LITRES = 62f;
    /** shown in the accent colour from here down, percent */
    static final int LOW = 13;
    /** distance needed before a range is worth showing, km */
    static final double ENOUGH_KM = 20;

    static float litres(int pct) { return LITRES * pct / 100f; }

    /** Level as shown on screen, without its unit; "--" when unknown. */
    static String value(int pct, boolean inLitres) {
        return pct < 0 ? "--" : String.valueOf(inLitres ? Math.round(litres(pct)) : pct);
    }

    /** @param l100 usual consumption, 0 or less when unknown. Rounded down to 10 km, -1 when unknown. */
    static int range(int pct, float l100) {
        if (pct < 0 || l100 <= 0f) return -1;
        return (int) (litres(pct) * 100f / l100 / 10f) * 10;
    }

    /** Consumption over several trips, -1 when they are too short or make no sense. */
    static float average(double km, double litres) {
        if (km < ENOUGH_KM || litres <= 0) return -1f;
        double l = litres * 100 / km;
        return l < 2.5 || l > 25 ? -1f : (float) l;
    }

    private Tank() {}
}
