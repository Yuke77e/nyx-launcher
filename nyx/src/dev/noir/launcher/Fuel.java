package dev.noir.launcher;

import java.util.List;

/** The fill-up log: real consumption between two full tanks, and what it says about the estimate. Pure logic (tests/unit/F.java). */
final class Fuel {
    static final class Fill {
        long time;
        double litres, euros;
        /** odometer typed by the driver, 0 = not given */
        double odo;
        boolean full;
        /** Noir's own counters at that moment: distance, and distance and litres while the estimate ran */
        double km, estKm, estL;
    }

    /** What one full tank tells, going back to the full tank before it. */
    static final class Span {
        double distance, litres, euros, l100, per100;
        double estKm, estL;
    }

    static final double MIN_KM = 50;

    /** @param fills oldest first. @return null when the fill at i closes no usable span */
    static Span span(List<Fill> fills, int i) {
        Fill b = fills.get(i);
        if (!b.full) return null;
        int j = i - 1;
        while (j >= 0 && !fills.get(j).full) j--;
        if (j < 0) return null;
        Fill a = fills.get(j);
        Span s = new Span();
        for (int k = j + 1; k <= i; k++) { s.litres += fills.get(k).litres; s.euros += fills.get(k).euros; }
        s.distance = a.odo > 0 && b.odo > a.odo ? b.odo - a.odo : b.km - a.km;
        if (s.distance < MIN_KM) return null;
        s.l100 = s.litres * 100 / s.distance;
        if (s.l100 < 3 || s.l100 > 20) return null;      // a fill left out, or a typing mistake
        s.per100 = s.euros * 100 / s.distance;
        s.estKm = b.estKm - a.estKm;
        s.estL = b.estL - a.estL;
        return s;
    }

    /**
     * The estimate's new calibration from a span, or the old one when Noir saw too little of it.
     * One fill never moves it by more than 15 %.
     */
    static float calibrate(float cal, Span s) {
        if (s == null || s.estKm < MIN_KM || s.estKm < s.distance / 2 || s.estL <= 0) return cal;
        double ratio = s.l100 / (s.estL * 100 / s.estKm);
        ratio = Math.max(0.85, Math.min(1.15, ratio));
        return (float) Math.max(0.5, Math.min(1.5, cal * ratio));
    }

    /** Over all usable spans: { L/100, euros per 100 km }, or null. */
    static double[] average(List<Fill> fills) {
        double d = 0, l = 0, e = 0;
        for (int i = 0; i < fills.size(); i++) {
            Span s = span(fills, i);
            if (s != null) { d += s.distance; l += s.litres; e += s.euros; }
        }
        return d > 0 ? new double[] { l * 100 / d, e * 100 / d } : null;
    }

    /** Price of a litre at the last fill that had one, 0 when unknown. */
    static double price(List<Fill> fills) {
        for (int i = fills.size() - 1; i >= 0; i--) if (fills.get(i).euros > 0 && fills.get(i).litres > 0) return fills.get(i).euros / fills.get(i).litres;
        return 0;
    }
}
