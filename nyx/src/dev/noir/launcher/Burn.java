package dev.noir.launcher;

/**
 * Litres burnt, from what moving the car takes: air, tyres, speed gained, and turning the engine over.
 * This diesel gives no fuel rate, and its load figure (44 % at idle) says too little about the quantity injected.
 * Slopes are not seen: over a trip they mostly even out. No Android class in here (tests/unit/B.java).
 */
final class Burn {
    /** W203 estate, automatic, one driver: kg, tyres, drag area in m2, air in kg/m3 */
    static final double MASS = 1680, ROLL = 0.0115, DRAG = 0.31 * 2.12, AIR = 1.22;
    /** share of the diesel's energy that pushes the pistons; J in a litre */
    private static final double PUSH = 0.385, LITRE = 35.8e6;
    private static final double SWEPT = 2.148e-3;
    /** the speed comes in whole km/h: over a shorter time a change of speed is mostly rounding */
    private static final double SPAN = 4;
    private static final float[] SHIFT = { 18, 38, 60, 88 };

    private double time, metres, turns, first = -1, last;

    void cut() { time = metres = turns = 0; first = -1; }

    /** Engine speed in the gear the automatic would be in, when nobody tells it. */
    static double guess(double kmh, float k, float[] gears) {
        if (kmh < 3) return 0;
        int g = 0;
        while (g < SHIFT.length && kmh > SHIFT[g]) g++;
        return Math.max(900, kmh * k * gears[g]);
    }

    /** Litres per hour that the engine takes for itself: friction, oil and water pumps, alternator, the converter when stopped. */
    /** litres per hour over the last stretch, -1 before the first */
    double rate = -1;

    static double idle(double rpm, int water) { return rpm <= 0 ? 0 : fuel(own(rpm, water) + 700) * 3600; }

    private static double own(double rpm, int water) {
        double cold = water <= -40 ? 0 : Math.max(0, Math.min(1, (80 - water) / 80.0));
        return (1.1e5 + 0.2e5 * rpm / 1000) * (1 + 0.6 * cold) * SWEPT * rpm / 120;
    }

    /** Share of the engine's power that reaches the wheels: the converter slips at low speed, and is locked on the road. */
    private static double drive(double kmh) { return 0.70 + 0.19 * Math.max(0, Math.min(1, (kmh - 15) / 60)); }

    private static double fuel(double watts) { return Math.max(0, watts) / PUSH / LITRE; }

    /**
     * @param from,to speeds in km/h at both ends of the interval
     * @param rpm 0 = the engine is stopped
     * @param water in °C, -40 or less = unknown
     * @return litres of the stretch that this interval closes, 0 while one is open
     */
    double feed(double from, double to, double seconds, double rpm, int water) {
        if (first < 0) first = from / 3.6;
        last = to / 3.6;
        time += seconds;
        metres += (from + to) / 7.2 * seconds;
        turns += rpm * seconds;
        if (time < SPAN) return 0;
        double r = turns / time, v = metres / time, litres = 0;
        if (r > 0) {
            double wheels = metres / time * (MASS * 9.81 * ROLL + 0.5 * AIR * DRAG * v * v) + 0.53 * MASS * (last * last - first * first) / time;
            litres = fuel((wheels > 0 ? wheels / drive(v * 3.6) : wheels * drive(v * 3.6)) + own(r, water) + 700) * time;
        }
        rate = litres * 3600 / time;
        double end = last;
        cut();
        first = end;
        return litres;
    }
}
