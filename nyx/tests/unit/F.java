package dev.noir.launcher;
import java.util.*;
public class F {
    static void eq(String n, double a, double b) { if (Math.abs(a - b) > 0.01) throw new AssertionError(n + " " + a + " != " + b); System.out.println("ok " + n + " " + a); }
    static Fuel.Fill f(double l, double e, double odo, boolean full, double km, double estKm, double estL) {
        Fuel.Fill x = new Fuel.Fill(); x.litres = l; x.euros = e; x.odo = odo; x.full = full; x.km = km; x.estKm = estKm; x.estL = estL; return x; }
    public static void main(String[] z) {
        List<Fuel.Fill> a = new ArrayList<>();
        a.add(f(50, 85, 100000, true, 0, 0, 0));
        eq("first fill says nothing", Fuel.span(a, 0) == null ? 1 : 0, 1);
        a.add(f(20, 34, 0, false, 300, 300, 18));
        eq("partial closes nothing", Fuel.span(a, 1) == null ? 1 : 0, 1);
        a.add(f(28, 47.6, 100800, true, 790, 780, 46));
        Fuel.Span s = Fuel.span(a, 2);
        eq("distance from the odometer", s.distance, 800); eq("litres of both", s.litres, 48); eq("l100", s.l100, 6); eq("per100", s.per100, 10.2);
        eq("calibration", Fuel.calibrate(1f, s), 6 / (46 * 100.0 / 780));
        eq("seen too little", Fuel.calibrate(1f, mk(800, 6, 100, 6)), 1);
        eq("bounded", Fuel.calibrate(1f, mk(800, 9, 800, 40)), 1.15);
        eq("price", Fuel.price(a), 1.7);
        eq("average", Fuel.average(a)[0], 6);
        a.add(f(48, 80, 0, true, 1590, 1500, 90));
        eq("without odometer, Noir's distance", Fuel.span(a, 3).distance, 800);
        a.add(f(5, 9, 0, true, 2390, 2300, 130));
        eq("implausible", Fuel.span(a, 4) == null ? 1 : 0, 1);
    }
    static Fuel.Span mk(double d, double l100, double estKm, double estL) { Fuel.Span s = new Fuel.Span(); s.distance = d; s.l100 = l100; s.estKm = estKm; s.estL = estL; return s; }
}
