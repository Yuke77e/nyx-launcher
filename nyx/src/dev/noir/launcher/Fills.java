package dev.noir.launcher;

import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Screens of the fill-up log: the "Pleins" tab, the entry pad and the home widget. */
final class Fills {
    final MainActivity m;
    Fills(MainActivity m) { this.m = m; }

    // ---- storage: prefs "fills", JSON array, oldest first

    static List<Fuel.Fill> parse(String text) {
        List<Fuel.Fill> a = new ArrayList<>();
        try {
            JSONArray j = new JSONArray(text);
            for (int i = 0; i < j.length(); i++) {
                JSONObject o = j.getJSONObject(i);
                Fuel.Fill f = new Fuel.Fill();
                f.time = o.getLong("t"); f.litres = o.getDouble("l"); f.euros = o.optDouble("e", 0); f.odo = o.optDouble("odo", 0);
                f.full = o.optBoolean("full", true); f.km = o.optDouble("km", 0); f.estKm = o.optDouble("ek", 0); f.estL = o.optDouble("el", 0);
                a.add(f);
            }
        } catch (Exception ignored) {}
        return a;
    }

    List<Fuel.Fill> load() { return parse(m.prefs.getString("fills", "[]")); }

    private void save(List<Fuel.Fill> a) {
        try {
            JSONArray j = new JSONArray();
            for (Fuel.Fill f : a) j.put(new JSONObject().put("t", f.time).put("l", f.litres).put("e", f.euros).put("odo", f.odo)
                    .put("full", f.full).put("km", f.km).put("ek", f.estKm).put("el", f.estL));
            m.prefs.edit().putString("fills", j.toString()).apply();
        } catch (Exception ignored) {}
    }

    // ---- fill-ups seen from the level in the tank: prefs "fillFound", waiting for the exact litres

    JSONArray found() { try { return new JSONArray(m.prefs.getString("fillFound", "[]")); } catch (Exception e) { return new JSONArray(); } }

    /** @return false when the driver has noted it already */
    boolean seen(int rise, int pct, long before) {
        List<Fuel.Fill> a = load();
        if (!a.isEmpty() && a.get(a.size() - 1).time > before) return false;
        try {
            JSONArray j = found();
            j.put(new JSONObject().put("t", System.currentTimeMillis()).put("l", Tank.litres(rise)).put("full", pct >= 90).put("odo", Math.max(0, Esp.km))
                    .put("km", Car.totalKm).put("ek", Car.estKm).put("el", Car.estL));
            while (j.length() > 5) j.remove(0);
            m.prefs.edit().putString("fillFound", j.toString()).apply();
        } catch (Exception e) { return false; }
        fillPage();
        return true;
    }

    private void forget(JSONObject one) {
        JSONArray j = found();
        for (int i = j.length() - 1; i >= 0; i--) if (j.optJSONObject(i).optLong("t") == one.optLong("t")) j.remove(i);
        m.prefs.edit().putString("fillFound", j.toString()).apply();
    }

    /** Stores a fill made now, or the one seen earlier; returns the message to show. */
    String add(double litres, double euros, double odo, boolean full) { return add(litres, euros, odo, full, null); }
    String add(double litres, double euros, double odo, boolean full, JSONObject was) {
        List<Fuel.Fill> a = load();
        Fuel.Fill f = new Fuel.Fill();
        f.time = System.currentTimeMillis();
        f.litres = litres; f.euros = euros; f.odo = odo; f.full = full;
        f.km = Car.totalKm; f.estKm = Car.estKm; f.estL = Car.estL;
        if (was != null) { f.time = was.optLong("t"); f.km = was.optDouble("km"); f.estKm = was.optDouble("ek"); f.estL = was.optDouble("el"); forget(was); }
        int at = a.size();
        while (at > 0 && a.get(at - 1).time > f.time) at--;
        a.add(at, f);
        save(a);
        Fuel.Span s = Fuel.span(a, at);
        if (s == null) return full && a.size() == 1 ? "Plein noté. La conso réelle arrive au prochain plein complet." : "Plein noté";
        String msg = num("Conso réelle : %.1f L/100", s.l100) + num(" sur %.0f km", s.distance);
        if (m.prefs.getBoolean("fillCal", true)) {
            float cal = Fuel.calibrate(Car.fuelCal, s);
            if (Math.abs(cal - Car.fuelCal) > 0.004f) {
                msg += "\nEstimation recalée : " + String.format(Locale.FRANCE, "%+d %%", Math.round((cal - 1) * 100));
                Car.fuelCal = cal;
                m.prefs.edit().putFloat("fuelCal", cal).apply();
            }
        }
        return msg;
    }

    /** which way of estimating a trip was counted with: 2 = Burn */
    static final int ESTIMATE = 2;

    /** The estimate changed: what corrected the old one is dropped, and the fills compare it from here on. */
    static void estimateRenewed(android.content.SharedPreferences p) {
        if (p.getInt("estimate", 1) == ESTIMATE) return;
        p.edit().putInt("estimate", ESTIMATE).remove("fuelCal").apply();
        compareFromHere(p);
    }

    /** The full tanks noted so far say nothing about the estimate as it is now. */
    private static void compareFromHere(android.content.SharedPreferences p) {
        try {
            JSONArray j = new JSONArray(p.getString("fills", "[]"));
            for (int i = 0; i < j.length(); i++) j.getJSONObject(i).put("ek", Car.estKm).put("el", Car.estL);
            p.edit().putString("fills", j.toString()).apply();
        } catch (Exception ignored) {}
    }

    /** The trip, now or the last, long enough to be held against the car's own figure; null when none. */
    JSONObject toCompare() {
        try {
            if (Car.tripKm >= 20) return usable(m.currentTripJson());
            JSONArray j = m.journal();
            for (int i = 0; i < j.length(); i++) if (j.getJSONObject(i).optDouble("km") >= 20) return usable(j.getJSONObject(i));
        } catch (Exception ignored) {}
        return null;
    }

    private static JSONObject usable(JSONObject o) { return o.optInt("est") == ESTIMATE && o.optDouble("fuel", 0) > 0 && o.optDouble("cal", 0) > 0 ? o : null; }

    /** Asks what the car's own computer shows for that trip, and sets the estimate to it. */
    void compare(final JSONObject trip) {
        final String[] l = new String[91];
        for (int i = 0; i < l.length; i++) l[i] = num("%.1f L/100", 3 + i / 10f);
        m.pickFromList("Conso affichée par la voiture", l, new MainActivity.MenuPick() {
            @Override public void pick(int w) {
                double mine = trip.optDouble("fuel") * 100 / trip.optDouble("km") / trip.optDouble("cal");
                float was = Car.fuelCal;
                Car.fuelCal = (float) Math.max(0.5, Math.min(1.5, (3 + w / 10.0) / mine));
                Car.tripFuelL *= Car.fuelCal / was;
                compareFromHere(m.prefs);
                m.prefs.edit().putFloat("fuelCal", Car.fuelCal).apply();
                m.toast(String.format(Locale.FRANCE, "Estimation recalée : %+d %%", Math.round((Car.fuelCal - 1) * 100)));
                m.fillSettings();
            }
        });
    }

    /** Estimated cost in euros of that many litres, -1 while no price is known. */
    double cost(double litres) {
        double p = Fuel.price(load());
        return p > 0 && litres > 0 ? p * litres : -1;
    }

    private static String num(String fmt, double v) { return String.format(Locale.FRANCE, fmt, v); }
    private static String date(String pattern, long t) { return new java.text.SimpleDateFormat(pattern, Locale.FRANCE).format(new java.util.Date(t)); }

    // ---- figures the tab and the widget show

    static final String[][] VALUES = {
            { "l100", "Conso réelle (dernier plein)" }, { "avg", "Conso moyenne" }, { "price", "Prix du litre" },
            { "per100", "Coût aux 100 km" }, { "month", "Dépense du mois" }, { "monthl", "Litres du mois" }, { "since", "Km depuis le plein" },
            { "last", "Dernier plein" } };
    static final String DEFAULT_VALUES = "l100,price,month,since";

    /** value, unit, label */
    String[] value(String k, List<Fuel.Fill> a) {
        Fuel.Span s = null;
        for (int i = a.size() - 1; i >= 0 && s == null; i--) s = Fuel.span(a, i);
        double[] avg = Fuel.average(a);
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(java.util.Calendar.DAY_OF_MONTH, 1); c.set(java.util.Calendar.HOUR_OF_DAY, 0); c.set(java.util.Calendar.MINUTE, 0);
        double me = 0, ml = 0;
        for (Fuel.Fill f : a) if (f.time >= c.getTimeInMillis()) { me += f.euros; ml += f.litres; }
        Fuel.Fill last = a.isEmpty() ? null : a.get(a.size() - 1);
        double price = Fuel.price(a);
        switch (k) {
            case "l100": return new String[] { s == null ? "--" : num("%.1f", s.l100), "L/100", "Conso réelle" };
            case "avg": return new String[] { avg == null ? "--" : num("%.1f", avg[0]), "L/100", "Moyenne" };
            case "price": return new String[] { price > 0 ? num("%.3f", price) : "--", "€/L", "Prix" };
            case "per100": return new String[] { s == null || s.per100 <= 0 ? "--" : num("%.2f", s.per100), "€", "Aux 100 km" };
            case "month": return new String[] { num("%.0f", me), "€", "Dépense du mois" };
            case "monthl": return new String[] { num("%.0f", ml), "L", "Litres du mois" };
            case "since": return new String[] { last == null ? "--" : num("%.0f", Math.max(0, Car.totalKm - last.km)), "km", "Depuis le plein" };
            case "last": return new String[] { last == null ? "--" : num("%.1f", last.litres), "L", last == null ? "Dernier plein" : "Le " + date("d MMM", last.time) };
        }
        return new String[] { "--", "", k };
    }

    // ---- tab

    private LinearLayout list, figures;
    private Curve curve;

    View buildPage() {
        LinearLayout row = new LinearLayout(m);
        LinearLayout left = column();
        left.addView(button("+  Ajouter un plein", true, new View.OnClickListener() {
            @Override public void onClick(View v) { entry(); }
        }), new LinearLayout.LayoutParams(-1, -2));
        ScrollView sv = new ScrollView(m);
        sv.setVerticalScrollBarEnabled(false);
        list = column();
        sv.addView(list, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams svl = new LinearLayout.LayoutParams(-1, 0, 1f);
        svl.topMargin = Ui.u(10); svl.bottomMargin = Ui.u(10);
        left.addView(sv, svl);
        left.addView(button("Exporter en CSV", false, new View.OnClickListener() {
            @Override public void onClick(View v) { export(); }
        }), new LinearLayout.LayoutParams(-1, -2));
        row.addView(left, new LinearLayout.LayoutParams(Ui.u(360), -1));

        LinearLayout det = column();
        det.setBackground(Ui.card());
        det.setPadding(Ui.u(24), Ui.u(16), Ui.u(20), Ui.u(16));
        figures = column();
        det.addView(figures);
        TextView sub = Ui.text(m, Ui.medium, 14, Ui.TEXT_2);
        sub.setText("Conso réelle de plein en plein, en L/100");
        det.addView(sub, below(-2, -2, 18));
        curve = new Curve(m);
        curve.empty = "Deux pleins complets au moins";
        curve.plain = true;
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, 0, 1f);
        cl.topMargin = Ui.u(8);
        det.addView(curve, cl);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, -1, 1f);
        dl.leftMargin = Ui.u(14);
        row.addView(det, dl);
        return row;
    }

    void fillPage() {
        if (list == null) return;
        final List<Fuel.Fill> a = load();
        list.removeAllViews();
        if (a.isEmpty() && found().length() == 0) {
            TextView t = Ui.text(m, Ui.medium, 16, Ui.TEXT_2);
            t.setSingleLine(false);
            t.setText("Noter chaque plein à la pompe. Entre deux pleins complets, Nyx calcule la vraie consommation.");
            t.setPadding(Ui.u(8), Ui.u(8), Ui.u(8), Ui.u(8));
            list.addView(t);
        }
        JSONArray waiting = found();
        for (int i = waiting.length() - 1; i >= 0; i--) {
            final JSONObject one = waiting.optJSONObject(i);
            TextView t = Ui.text(m, Ui.medium, 17, Ui.TEXT);
            t.setText(date("d MMM", one.optLong("t")) + num("   ·   environ %.0f L, à compléter", one.optDouble("l")));
            t.setPadding(Ui.u(18), Ui.u(16), Ui.u(14), Ui.u(16));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setCornerRadius(Ui.r(16));
            g.setColor(Ui.CARD);
            g.setStroke(Math.max(1, Ui.u(1.5f)), Gauge.AMBER);
            t.setBackground(Ui.pressable(g, Ui.u(16)));
            t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { entry(one); } });
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
            tl.bottomMargin = Ui.u(8);
            list.addView(t, tl);
        }
        for (int i = a.size() - 1; i >= 0; i--) {
            final int idx = i;
            final Fuel.Fill f = a.get(i);
            Fuel.Span s = Fuel.span(a, i);
            LinearLayout r = column();
            r.setPadding(Ui.u(18), Ui.u(10), Ui.u(14), Ui.u(10));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setCornerRadius(Ui.r(16));
            g.setColor(Ui.CARD);
            g.setStroke(Math.max(1, Ui.u(1)), Ui.CARD_EDGE);
            r.setBackground(Ui.pressable(g, Ui.u(16)));
            TextView t1 = Ui.text(m, Ui.medium, 17, Ui.TEXT);
            t1.setText(date("d MMM yyyy", f.time) + num("   ·   %.1f L", f.litres) + (f.euros > 0 ? num("   ·   %.2f €", f.euros) : ""));
            r.addView(t1);
            TextView t2 = Ui.text(m, Ui.regular, 14, Ui.TEXT_2);
            t2.setText((f.full ? "plein complet" : "appoint") + (s != null ? num("   ·   %.1f L/100", s.l100) : "")
                    + (f.odo > 0 ? num("   ·   %.0f km", f.odo) : ""));
            r.addView(t2, below(-2, -2, 4));
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    m.extras.confirm("Supprimer le plein du " + date("d MMM", f.time) + " ?", new Runnable() {
                        @Override public void run() { List<Fuel.Fill> b = load(); if (idx < b.size()) b.remove(idx); save(b); fillPage(); m.renderTiles(); }
                    });
                }
            });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            rl.bottomMargin = Ui.u(8);
            list.addView(r, rl);
        }
        figures.removeAllViews();
        figureRows(figures, "l100,avg,price,per100,month,monthl,since,last", a, 34, 4);
        List<Float> l100 = new ArrayList<>();
        for (int i = 0; i < a.size(); i++) { Fuel.Span s = Fuel.span(a, i); if (s != null) l100.add((float) s.l100); }
        curve.clear();
        if (l100.size() == 1) l100.add(l100.get(0));
        if (!l100.isEmpty()) {
            float[] t = new float[l100.size()], v = new float[l100.size()];
            for (int i = 0; i < t.length; i++) { t[i] = i; v[i] = l100.get(i); }
            curve.add(t, v, Ui.ACCENT, "%.1f");
        }
    }

    private void figureRows(LinearLayout into, String keys, List<Fuel.Fill> a, float size, int perRow) {
        LinearLayout row = null;
        int n = 0;
        for (String k : keys.split(",")) {
            if (k.isEmpty()) continue;
            if (n % perRow == 0) { row = new LinearLayout(m); into.addView(row, below(-1, -2, n == 0 ? 6 : 14)); }
            String[] v = value(k, a);
            MainActivity.Stat s = m.stat(v[2], size);
            s.set(v[0], v[1]);
            s.v.setSingleLine(true);
            row.addView(s.root, new LinearLayout.LayoutParams(0, -2, 1f));
            n++;
        }
        for (int i = n % perRow; i > 0 && i < perRow; i++) row.addView(new View(m), new LinearLayout.LayoutParams(0, 1, 1f));
    }

    private void export() {
        List<Fuel.Fill> a = load();
        if (a.isEmpty()) { m.toast("Aucun plein à exporter"); return; }
        StringBuilder sb = new StringBuilder("\uFEFFdate;litres;prix (€);prix du litre;kilométrage;plein complet;L/100 réels\n");
        for (int i = 0; i < a.size(); i++) {
            Fuel.Fill f = a.get(i);
            Fuel.Span s = Fuel.span(a, i);
            sb.append(date("dd/MM/yyyy HH:mm", f.time)).append(';').append(num("%.2f", f.litres)).append(';')
                    .append(f.euros > 0 ? num("%.2f", f.euros) : "").append(';').append(f.euros > 0 ? num("%.3f", f.euros / f.litres) : "").append(';')
                    .append(f.odo > 0 ? num("%.0f", f.odo) : "").append(';').append(f.full ? "oui" : "non").append(';')
                    .append(s != null ? num("%.1f", s.l100) : "").append('\n');
        }
        m.extras.export("noir-pleins-" + date("yyyy-MM-dd-HHmm", System.currentTimeMillis()) + ".csv", "text/csv", sb.toString());
    }

    // ---- entry: a big keypad, easier at the pump than the Android keyboard

    private FrameLayout layer;

    boolean closeEntry() {
        if (layer == null || layer.getParent() == null) return false;
        ((android.view.ViewGroup) layer.getParent()).removeView(layer);
        layer = null;
        return true;
    }

    void entry() { entry(null); }
    /** @param was a fill-up seen by itself, or null */
    void entry(final JSONObject was) {
        closeEntry();
        final boolean perLitre = m.prefs.getBoolean("fillPerLitre", false);
        final String[] labels = { was == null ? "Litres" : num("Litres (environ %.0f)", was.optDouble("l")), perLitre ? "Prix du litre (€)" : "Prix payé (€)", "Kilométrage (facultatif)" };
        final StringBuilder[] text = { new StringBuilder(), new StringBuilder(), new StringBuilder() };
        final int[] at = { 0 };
        final boolean[] full = { was == null || was.optBoolean("full") };
        if (was != null && was.optInt("odo") > 0) text[2].append(was.optInt("odo"));
        layer = new FrameLayout(m);
        Ui.page(layer);
        layer.setClickable(true);
        LinearLayout col = column();
        col.setPadding(Ui.u(40), Ui.u(24), Ui.u(40), Ui.u(24));
        LinearLayout head = new LinearLayout(m);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(m, Ui.light, 36, Ui.TEXT);
        title.setText(was == null ? "Nouveau plein" : "Plein du " + date("d MMM", was.optLong("t")));
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        if (was != null) {
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-2, -2);
            il.rightMargin = Ui.u(12);
            head.addView(button("Ce n'est pas un plein", false, new View.OnClickListener() { @Override public void onClick(View v) { forget(was); closeEntry(); fillPage(); } }), il);
        }
        head.addView(button("Annuler", false, new View.OnClickListener() { @Override public void onClick(View v) { closeEntry(); } }));
        col.addView(head);

        LinearLayout body = new LinearLayout(m);
        LinearLayout fields = column();
        final TextView[] boxes = new TextView[3], names = new TextView[3];
        final TextView fullBtn = button("", false, null), saveBtn = button("Enregistrer", true, null);
        final Runnable show = new Runnable() {
            @Override public void run() {
                for (int i = 0; i < 3; i++) {
                    boxes[i].setText(text[i].length() == 0 ? "—" : text[i].toString());
                    android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                    g.setCornerRadius(Ui.r(18));
                    g.setStroke(Math.max(1, Ui.u(i == at[0] ? 2.5f : 1)), i == at[0] ? Ui.ACCENT : Ui.PILL_EDGE);
                    ((View) boxes[i].getParent()).setBackground(g);
                }
                fullBtn.setText(full[0] ? "Plein complet : oui" : "Plein complet : non (appoint)");
            }
        };
        for (int i = 0; i < 3; i++) {
            final int which = i;
            LinearLayout box = column();
            box.setPadding(Ui.u(22), Ui.u(10), Ui.u(22), Ui.u(10));
            names[i] = Ui.label(m, labels[i], Ui.TEXT_2);
            box.addView(names[i]);
            boxes[i] = Ui.text(m, Ui.light, 40, Ui.TEXT);
            box.addView(boxes[i], below(-2, -2, 4));
            box.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { at[0] = which; show.run(); } });
            fields.addView(box, below(-1, -2, i == 0 ? 0 : 12));
        }
        fullBtn.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { full[0] = !full[0]; show.run(); } });
        fields.addView(fullBtn, below(-1, -2, 14));
        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                double l = number(text[0]), price = number(text[1]), odo = number(text[2]);
                if (l <= 0 || l > 90) { m.toast("Indique les litres (90 au maximum)"); return; }
                double euros = perLitre ? price * l : price;
                if (euros < 0 || euros > 400 || perLitre && price > 4) { m.toast("Prix à vérifier"); return; }
                String msg = add(l, Math.round(euros * 100) / 100.0, odo, full[0], was);
                closeEntry();
                m.toast(msg);
                fillPage();
                m.renderTiles();
            }
        });
        fields.addView(saveBtn, below(-1, -2, 12));
        body.addView(fields, new LinearLayout.LayoutParams(Ui.u(520), -2));

        LinearLayout pad = column();
        String[][] pads = { { "7", "8", "9" }, { "4", "5", "6" }, { "1", "2", "3" }, { ",", "0", "⌫" } };
        for (String[] line : pads) {
            LinearLayout r = new LinearLayout(m);
            for (final String k : line) {
                TextView b = button(k, false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        StringBuilder s = text[at[0]];
                        if (k.equals("⌫")) { if (s.length() > 0) s.setLength(s.length() - 1); }
                        else if (k.equals(",")) { if (at[0] != 2 && s.indexOf(",") < 0) s.append(s.length() == 0 ? "0," : ","); }
                        else if (s.length() < 7) s.append(k);
                        show.run();
                    }
                });
                Ui.size(b, 34);
                LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, -1, 1f);
                bl.leftMargin = Ui.u(12);
                r.addView(b, bl);
            }
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, 0, 1f);
            rl.topMargin = Ui.u(12);
            pad.addView(r, rl);
        }
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(0, -1, 1f);
        pl.leftMargin = Ui.u(28);
        body.addView(pad, pl);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, 0, 1f);
        bl.topMargin = Ui.u(18);
        col.addView(body, bl);
        layer.addView(col, new FrameLayout.LayoutParams(-1, -1));
        ((FrameLayout) m.findViewById(android.R.id.content)).addView(layer, new FrameLayout.LayoutParams(-1, -1));
        show.run();
    }

    private static double number(StringBuilder s) {
        try { return Double.parseDouble(s.toString().replace(',', '.')); }
        catch (NumberFormatException e) { return 0; }
    }

    // ---- widget

    View tile(TileGrid.Tile t) {
        LinearLayout c = column();
        c.setBackground(Ui.card());
        int pad = Ui.u(t.h == 1 ? 14 : 20);
        c.setPadding(pad, Ui.u(t.h == 1 ? 10 : 14), pad, Ui.u(t.h == 1 ? 10 : 14));
        c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { m.showCar(true); m.selectCarTab(5); } });
        c.addView(Ui.label(m, "Carburant", Ui.TEXT_2));
        int chosen = 0;
        for (String k : (t.arg.isEmpty() ? DEFAULT_VALUES : t.arg).split(",")) if (!k.isEmpty()) chosen++;
        // up to four figures on a tall tile: two by two, large
        int perRow = t.h >= 2 && chosen <= 4 ? 2 : t.w >= 4 ? 4 : t.w >= 3 ? 3 : 2;
        int max = t.h == 1 ? perRow : perRow * (t.h >= 3 ? 3 : 2);
        StringBuilder keys = new StringBuilder();
        int n = 0;
        for (String k : (t.arg.isEmpty() ? DEFAULT_VALUES : t.arg).split(",")) if (!k.isEmpty() && n < max) { keys.append(k).append(','); n++; }
        figureRows(c, keys.toString(), load(), t.h == 1 ? 24 : 30, perRow);
        if (t.h >= 2) {
            c.addView(new View(m), new LinearLayout.LayoutParams(1, 0, 1f));
            c.addView(button("+  Plein", false, new View.OnClickListener() { @Override public void onClick(View v) { entry(); } }), new LinearLayout.LayoutParams(-1, -2));
        }
        return c;
    }

    // ---- small builders

    private TextView button(String text, boolean main, View.OnClickListener l) {
        TextView t = Ui.text(m, Ui.medium, 17, main ? Ui.ON_ACCENT : Ui.TEXT);
        t.setText(text);
        t.setGravity(Gravity.CENTER);
        t.setBackground(main ? Ui.pill(Ui.ACCENT, 0) : Ui.pill(0, Ui.PILL_EDGE));
        t.setPadding(Ui.u(18), Ui.u(12), Ui.u(18), Ui.u(12));
        if (l != null) t.setOnClickListener(l);
        return t;
    }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    private LinearLayout.LayoutParams below(int w, int h, int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(w, h);
        l.topMargin = Ui.u(top);
        return l;
    }
}
