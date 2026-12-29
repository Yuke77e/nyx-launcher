package dev.noir.launcher;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * The engine's diagnosis, laid out like Caruspex (github.com/SenseiIssei/Caruspex, MIT) with Nyx's look: overview, faults,
 * what to do, check-up, the car seen through, self tests, live values, battery.
 */
final class Diag {
    private static final int AMBER = 0xFFE0A030;
    static final String[] LEVEL = { "Mineur", "Mineur", "Important", "Critique", "Critique" };

    private final MainActivity m;
    private FrameLayout layer, stage;
    private LinearLayout rail;
    XrayView car;
    private Obd.Faults last;
    private Health health;
    private Health.Watch seen = new Health.Watch();
    private int tab;
    /** the code being looked at, or "" */
    private String chosen = "";
    private String waiting;
    private boolean flashing, red, armed;
    /** end of the running check-up, 0 = none */
    private long checkUntil;
    private final Live live;
    private final float[] measured = { Float.NaN, Float.NaN, Float.NaN, Float.NaN };
    private int measuring = -1;
    /** the pages are made anew every second: never under a finger, its tap would be lost */
    private long touchedAt;

    Diag(MainActivity m) { this.m = m; live = new Live(m); }

    // ---- when each code was first seen: {"P0401": time}

    static JSONObject seen(SharedPreferences p) {
        try { return new JSONObject(p.getString("dtcSeen", "{}")); } catch (org.json.JSONException e) { return new JSONObject(); }
    }

    /** Notes a reading and gives the codes that were not there last time. */
    static List<String> note(SharedPreferences p, Obd.Faults f) {
        List<String> fresh = new ArrayList<>(), all = new ArrayList<>(f.stored);
        all.addAll(f.pending);
        if (!f.heard) return fresh;                        // no proper answer: says nothing about the codes
        JSONObject o = seen(p);
        List<String> gone = new ArrayList<>();
        for (Iterator<String> i = o.keys(); i.hasNext(); ) { String k = i.next(); if (!all.contains(k)) gone.add(k); }
        for (String k : gone) o.remove(k);
        try { for (String c : all) if (!o.has(c)) { o.put(c, f.at); fresh.add(c); } } catch (org.json.JSONException ignored) {}
        p.edit().putString("dtcSeen", o.toString()).apply();
        History.record(p, o, all, f.stored, f.at);
        return fresh;
    }

    /** the quiet look while driving */
    void watch() {
        Obd.watch = m.prefs.getInt("dtcWatch", 1);
        new Thread(new Runnable() { @Override public void run() { Dtc.load(m); } }).start();   // ready before the page opens
        Obd.watcher = new Obd.DtcSink() {
            @Override public void onDtc(Obd.Faults f) {
                List<String> fresh = note(m.prefs, f);
                if (fresh.isEmpty()) return;
                Dtc.load(m);
                Dtc.Info worst = null;
                for (String c : fresh) { Dtc.Info i = Dtc.info(c); if (worst == null || i.severity > worst.severity) worst = i; }
                String head = fresh.size() == 1 ? "Nouveau défaut moteur" : fresh.size() + " nouveaux défauts moteur", what = worst.code + " : " + worst.title;
                if (worst.severity >= 3) m.extras.critical(head, what);
                else m.extras.alert(head, what, false);
            }
        };
    }

    static void settings(final MainActivity m) {
        m.choiceRow("Chercher de nouveaux défauts moteur", new String[] { "Non", "Au démarrage", "Toutes les 10 min" }, m.prefs.getInt("dtcWatch", 1), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("dtcWatch", w).apply(); Obd.watch = w; m.fillSettings(); } });
        m.choiceRow("Le diagnostic s'ouvre sur", TABS, m.prefs.getInt("diagTab", 0), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("diagTab", w).apply(); m.fillSettings(); } });
        m.choiceRow("Valeurs sur la vue rayons X", new String[] { "Oui", "Non" }, m.prefs.getBoolean("diagValues", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("diagValues", w == 0).apply(); m.fillSettings(); } });
        final String[] bars = { "2,0", "2,2", "2,4", "2,6", "2,8", "3,0" };
        for (final String[] e : new String[][] { { "Pneus avant, pression voulue", "tyreFront", "22" }, { "Pneus arrière, pression voulue", "tyreRear", "24" } })
            m.choiceRow(e[0], bars, (m.prefs.getInt(e[1], Integer.parseInt(e[2])) - 20) / 2, new MainActivity.Choice() {
                @Override public void choose(int w) { m.prefs.edit().putInt(e[1], 20 + 2 * w).apply(); m.fillSettings(); } });
        m.choiceRow("Démo du diagnostic, avec de faux défauts", new String[] { "Lancer" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.diag.demo(); } });
    }

    // ---- the screen

    static final int HOME = 0, FAULTS = 1, TODO = 2, CHECKUP = 3, XRAY = 4, TESTS = 5, LIVE = 6, BATTERY = 7;
    static final String[] TABS = { "Accueil", "Défauts", "Que faire ?", "Bilan", "Rayons X", "Contrôles", "En direct", "Batterie" };
    private static final String[] ICONS = { "M4 11 L12 4 L20 11 M6 10 L6 20 L18 20 L18 10", "M12 4 L21 19 L3 19 Z M12 10 L12 14 M12 16.6 L12 16.8",
            "M4 6 L6 8 L9 4 M13 6 L20 6 M4 14 L6 16 L9 12 M13 14 L20 14 M4 21 L20 21", "M3 12 L8 12 L10 6 L14 18 L16 12 L21 12",
            "M12 3 L20 7.5 L20 16.5 L12 21 L4 16.5 L4 7.5 Z M4 7.5 L12 12 L20 7.5 M12 12 L12 21", "M12 3 L19 6 L19 12 L12 21 L5 12 L5 6 Z M9 11 L11 13.5 L15 9",
            "M5 20 L5 13 M10 20 L10 6 M15 20 L15 10 M20 20 L20 4", "M3 8 L19 8 L19 17 L3 17 Z M21.5 11 L21.5 14 M11 10 L8 12.7 L13.5 12.7 L10.5 15.5" };

    void show() {
        if (layer != null) return;
        Demo.on = false;
        past = false;
        Dtc.load(m);
        last = null; health = null; waiting = null; chosen = "";
        seen = new Health.Watch();
        checkUntil = 0; measuring = -1; armed = false; flashing = red = false;
        java.util.Arrays.fill(measured, Float.NaN);
        live.clear();
        tab = m.prefs.getInt("diagTab", 0);
        sel = 0;
        layer = new FrameLayout(m) {
            @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) { touchedAt = System.currentTimeMillis(); return super.dispatchTouchEvent(e); }
        };
        layer.setBackgroundColor(Ui.BG);
        layer.setClickable(true);
        m.cover(layer);
        LinearLayout all = new LinearLayout(m);
        rail = column();
        rail.setPadding(Ui.u(18), Ui.u(18), Ui.u(10), Ui.u(18));
        all.addView(rail, new LinearLayout.LayoutParams(Ui.u(226), -1));
        stage = new FrameLayout(m);
        all.addView(stage, new LinearLayout.LayoutParams(0, -1, 1f));
        layer.addView(all, new FrameLayout.LayoutParams(-1, -1));
        car = new XrayView(m);
        car.pick = new XrayView.Pick() { @Override public void zone(int z) { picked(z); } };
        ((FrameLayout) m.findViewById(android.R.id.content)).addView(layer, new FrameLayout.LayoutParams(-1, -1));
        m.ui.postDelayed(tick, 1000);
        read(false);
        open(tab);
    }

    boolean hide() {
        if (layer == null) return false;
        m.ui.removeCallbacks(tick);
        Obd.onlyVolts(null, 0);
        ((FrameLayout) layer.getParent()).removeView(layer);
        car.release();
        layer = null; car = null;
        Demo.on = false;
        return true;
    }

    /** back goes to the overview first */
    boolean back() {
        if (layer == null) return false;
        if (past) { past = false; fill(); return true; }
        if (tab == HOME || tab == m.prefs.getInt("diagTab", 0)) return hide();
        open(HOME);
        return true;
    }

    private static boolean linked() { return Demo.on || Obd.status.equals("connecté"); }

    /** the fault history is shown in place of the faults */
    private boolean past;
    private boolean plugged;                              // an adapter was already there when the demo started

    void demo() {
        if (layer == null) show();
        plugged = Obd.status.equals("connecté");
        restart(true);
        open(HOME);
    }

    private void restart(boolean demo) {
        Demo.on = demo;
        Demo.t = 0;
        last = null; health = null; waiting = null; chosen = "";
        seen = new Health.Watch();
        checkUntil = 0; measuring = -1; settled = 0; sel = 0;
        java.util.Arrays.fill(measured, Float.NaN);
        live.clear();
        int[] none = new int[XrayParts.ZONES];
        java.util.Arrays.fill(none, -1);
        car.faults(none);
        car.focus = 0;
        read(false);
    }

    private void read(boolean clearing) {
        if (Demo.on) { got(Demo.faults(clearing)); return; }
        if (!linked()) { waiting = null; fill(); return; }
        if (clearing) History.clearing(m.prefs);
        waiting = clearing ? "Effacement en cours" : "Lecture en cours";
        fill();
        final FrameLayout mine = layer;
        Obd.DtcSink s = new Obd.DtcSink() {
            @Override public void onDtc(Obd.Faults f) {
                if (layer != mine) return;
                note(m.prefs, f);
                got(f);
            }
        };
        if (clearing) Obd.clearDtc(s); else Obd.readDtc(s);
    }

    void got(Obd.Faults f) {
        waiting = null;
        last = f;
        chosen = "";                                       // the most serious one first
        int worst = -1;
        for (String c : f.stored) if (Dtc.info(c).severity > worst) { worst = Dtc.info(c).severity; chosen = c; }
        if (worst < 0) for (String c : f.pending) if (Dtc.info(c).severity > worst) { worst = Dtc.info(c).severity; chosen = c; }
        if (f.error != null) m.toast(f.error);
        sample();
        weigh();
        fill();
    }

    private void weigh() {
        if (last == null) return;
        for (int i = 0; i < 4; i++) seen.tyres[i] = Demo.tyre(i);
        seen.front = m.prefs.getInt("tyreFront", 22) / 10f;
        seen.rear = m.prefs.getInt("tyreRear", 24) / 10f;
        health = Health.of(last, seen);
        int[] bad = new int[XrayParts.ZONES];
        java.util.Arrays.fill(bad, -1);
        for (Health.Item i : health.found) if (i.zone > 0 && i.level > Health.GOOD) bad[i.zone] = Math.max(bad[i.zone], i.code.isEmpty() ? i.level : sure(i.code));
        if (car != null) car.faults(bad);
    }

    /** how serious a code reads on screen: one that is not confirmed yet never shows red */
    private int sure(String code) {
        int s = Dtc.info(code).severity;
        return last != null && last.pending.contains(code) && !last.stored.contains(code) ? Math.min(2, s) : s;
    }

    private long settled;
    private void sample() {
        if (!linked() || measuring >= 0 || System.currentTimeMillis() < settled) return;      // cranking says nothing about the alternator
        seen.add(Demo.rpm(), Demo.coolant(), Demo.intake(), Demo.volts(), Demo.runtime());
        live.sample(System.currentTimeMillis());
    }

    private final Runnable tick = new Runnable() { @Override public void run() {
        if (layer == null) return;
        if (Demo.on) {
            Demo.t++;
            if (!plugged && Obd.status.equals("connecté")) restart(false);      // the real car takes over
        }
        sample();
        boolean end = checkUntil != 0 && System.currentTimeMillis() > checkUntil;
        if (end) checkUntil = 0;
        if (end || last != null && waiting == null) weigh();
        boolean busy = System.currentTimeMillis() - touchedAt < 700;
        if (end) fill();
        else if (busy) { if (tab == LIVE) live.refresh(); }
        else if (tab == HOME || tab == CHECKUP && checkUntil != 0) fill();
        else if (tab == LIVE) live.refresh();
        else if (tab == XRAY) values();
        else if (tab == BATTERY && measuring < 0) fill();
        m.ui.postDelayed(this, 1000);
    } };

    void open(int t) {
        if (layer == null) return;
        tab = t; armed = false; past = false;
        seenSel = -1;
        car.solid = car.aim = false;
        if (t == XRAY) { car.home(true); if (!chosen.isEmpty()) car.focus = Dtc.zone(Dtc.info(chosen)); }
        fill();
    }

    private void picked(int zone) {
        if (tab == HOME) { sel = zone >= XrayParts.TYRE ? XrayParts.WHEELS : Math.max(0, zone); fill(); return; }
        if (tab == FAULTS) { open(XRAY); return; }
        if (zone <= 0) { car.home(true); fill(); return; }
        for (Health.Item i : faultItems()) if (i.zone == zone) { chosen = i.code; break; }
        car.go(zone, .62f, true);
        fill();
    }

    private List<Health.Item> faultItems() {
        List<Health.Item> l = new ArrayList<>();
        if (health != null) for (Health.Item i : health.found) if (!i.code.isEmpty() || i.zone > 0 && i.level > Health.GOOD) l.add(i);
        return l;
    }

    /** clearing needs a second tap within 4 s */
    private void clear() {
        if (!linked()) { m.toast("OBD non connecté"); return; }
        if (armed) { armed = false; read(true); return; }
        armed = true;
        fill();
        m.toast("Toucher encore pour effacer (moteur coupé, contact mis)");
        m.ui.postDelayed(new Runnable() { @Override public void run() { if (armed) { armed = false; fill(); } } }, 4000);
    }

    private void ask() {
        final EditText e = new EditText(m);
        e.setSingleLine(true);
        e.setHint("P0401");
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        m.track(new android.app.AlertDialog.Builder(m, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Code défaut")
                .setView(e)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Chercher", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) { look(e.getText().toString()); } }).show());
    }

    void look(String typed) {
        String c = typed.trim().toUpperCase(Locale.ROOT);
        if (c.matches("[0-9A-F]{4}")) c = "P" + c;
        if (!c.matches("[PCBU][0-3][0-9A-F]{3}")) { m.toast("Un code a la forme P0401"); return; }
        if (layer == null) return;
        chosen = c;
        open(FAULTS);
    }

    // ---- pages

    private void fill() {
        if (layer == null) return;
        menu();
        int[] at = new int[keep.size()];
        for (int i = 0; i < at.length; i++) at[i] = keep.get(i).getScrollY();
        keep.clear();
        for (int i = stage.getChildCount() - 1; i >= 0; i--) if (stage.getChildAt(i) != car) stage.removeViewAt(i);
        car.reading = waiting != null || checkUntil != 0;
        car.showLabels = tab == XRAY || tab == HOME;
        car.turns = tab == XRAY || tab == HOME;
        if (tab == XRAY || tab == HOME || tab == FAULTS && !past) { if (car.getParent() == null) stage.addView(car); }
        else if (car.getParent() != null) stage.removeView(car);
        String was = page;
        page = tab + chosen;
        switch (tab) {
            case HOME: home(); break;
            case FAULTS: if (past) past(); else faults(); break;
            case TODO: todo(); break;
            case CHECKUP: checkup(); break;
            case XRAY: xray(); break;
            case TESTS: tests(); break;
            case LIVE: live(); break;
            default: battery();
        }
        if (page.equals(was)) for (int i = 0; i < keep.size() && i < at.length; i++) {      // the same page again: stay where the finger left it
            final ScrollView s = keep.get(i);
            final int y = at[i];
            if (y > 0) s.post(new Runnable() { @Override public void run() { s.scrollTo(0, y); } });
        }
    }
    private final List<ScrollView> keep = new ArrayList<>();
    private String page = "";

    private void menu() {
        rail.removeAllViews();
        if (Demo.on) {
            TextView q = Ui.text(m, Ui.semibold, 16, Ui.ON_ACCENT);
            q.setText("Démo  ·  quitter");
            q.setGravity(Gravity.CENTER);
            q.setPadding(0, Ui.u(9), 0, Ui.u(10));
            q.setBackground(Ui.pill(Ui.ACCENT, 0));
            q.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { restart(false); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.u(8);
            rail.addView(q, lp);
        }
        int n = last == null ? 0 : last.stored.size() + last.pending.size();
        for (int i = 0; i <= TABS.length; i++) {
            final int k = i;
            boolean end = i == TABS.length, on = i == tab;
            LinearLayout r = new LinearLayout(m);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(Ui.u(16), 0, Ui.u(12), 0);
            r.setBackground(card(on ? Ui.CARD : 0, on ? Ui.PILL_EDGE : 0, 18));
            r.addView(new Icon(end ? "M6 6 L18 18 M18 6 L6 18" : ICONS[i], on ? Ui.ACCENT : Ui.TEXT_2), new LinearLayout.LayoutParams(Ui.u(26), Ui.u(26)));
            TextView t = Ui.text(m, on ? Ui.semibold : Ui.medium, 19, on ? Ui.TEXT : Ui.TEXT_2);
            t.setText(end ? "Fermer" : TABS[i]);
            t.setPadding(Ui.u(14), 0, 0, 0);
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            if (i == FAULTS && n > 0) {
                TextView b = Ui.text(m, Ui.semibold, 15, Ui.ON_ACCENT);
                b.setText("" + n);
                b.setGravity(Gravity.CENTER);
                b.setBackground(Ui.pill(Ui.ACCENT, 0));
                r.addView(b, new LinearLayout.LayoutParams(Ui.u(26), Ui.u(26)));
            }
            r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (k == TABS.length) hide(); else open(k); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1f);
            lp.bottomMargin = Ui.u(4);
            rail.addView(r, lp);
        }
    }

    /** where the car stands on this page, in units of the 1054 x 720 stage */
    private void stand(int x, int y, int w, int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.u(w), Ui.u(h));
        lp.leftMargin = Ui.u(x); lp.topMargin = Ui.u(y);
        car.setLayoutParams(lp);
    }

    private LinearLayout box(int x, int y, int w, int h) {
        LinearLayout l = column();
        put(l, x, y, w, h);
        return l;
    }
    private void put(View v, int x, int y, int w, int h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w < 0 ? -1 : Ui.u(w), h < 0 ? -1 : Ui.u(h));
        lp.leftMargin = Ui.u(x); lp.topMargin = Ui.u(y);
        if (w < 0) lp.rightMargin = Ui.u(28);
        stage.addView(v, lp);
    }

    private int count(int urgency) { int n = 0; for (Health.Item i : list()) if (i.urgency == urgency) n++; return n; }
    private List<Health.Item> list() { return health == null ? new ArrayList<Health.Item>() : Health.todo(health, last, flashing, red); }
    private String verdict() {
        if (health == null) return "";
        if (last != null && !last.heard) return "Pas de réponse claire du calculateur";
        return count(Health.STOP) > 0 ? "Gravité critique" : count(Health.SOON) > 0 ? "Gravité importante" : count(Health.LATER) > 0 ? "Gravité mineure" : "Tout va bien";
    }
    private int tone() { return count(Health.STOP) > 0 ? Ui.ACCENT : count(Health.SOON) > 0 ? AMBER : GREEN; }
    private static final int GREEN = 0xFF4CAF78;
    private static int level(int l) { return l <= Health.NOTE ? GREEN : l == Health.WARN ? AMBER : Ui.ACCENT; }
    private static final String[] URGENCY = { "Critique", "Important", "Mineur" };

    /** nothing read yet, or no real answer */
    private boolean deaf() { return waiting != null || health == null || last == null || !last.heard; }

    private String state() { return waiting != null ? waiting : !linked() ? "OBD non connecté" : checkUntil != 0 ? "Bilan en cours" : last == null ? "" : verdict(); }

    // ---- overview

    /** the part picked on the home page, 0 for the whole car */
    private int sel, seenSel = -1;

    private static final int[] CHIPS = { 0, XrayParts.ENGINE, XrayParts.INTAKE, XrayParts.TURBO, XrayParts.INJECTION, XrayParts.IGNITION,
            XrayParts.COOLING, XrayParts.TANK, XrayParts.EXHAUST, XrayParts.GEARBOX, XrayParts.ELECTRICS, XrayParts.WHEELS };

    private static boolean within(Health.Item i, int zone) { return i.zone == zone || zone == XrayParts.WHEELS && i.zone >= XrayParts.TYRE; }

    private String chip(int z) { return z == 0 ? "Voiture" : z == XrayParts.IGNITION ? "Préchauffage" : z == XrayParts.GEARBOX ? "Boîte" : z == XrayParts.WHEELS ? "Roues et pneus" : XrayParts.NAMES[z]; }

    private void home() {
        stand(0, 96, sel == 0 ? 1054 : 660, 420);
        car.solid = sel == 0;
        car.aim = true;
        if (sel != seenSel) {
            seenSel = sel;
            if (sel == 0) { car.focus = 0; car.look(230f, 12f, 1f, 0, .7f, 0, false); }
            else car.go(sel, 1f, true);
        }

        LinearLayout l = box(20, 16, 560, 90);
        if (!m.carName().isEmpty()) para(l, m.carName(), 34, Ui.TEXT, 0, Ui.light);
        LinearLayout s = new LinearLayout(m);
        s.setGravity(Gravity.CENTER_VERTICAL);
        s.addView(dot(deaf() ? Ui.TEXT_3 : tone()), dotSize());
        int n = last == null ? 0 : last.stored.size() + last.pending.size();
        TextView t = Ui.text(m, Ui.medium, 18, Ui.TEXT);
        t.setText(waiting != null || last == null || !last.heard ? state() : n == 0 ? "Aucun défaut moteur" : n == 1 ? "1 défaut en mémoire" : n + " défauts en mémoire");
        s.addView(t);
        if (!linked()) {
            s.addView(gap(16));
            TextView d = button("Voir la démo", false, new Runnable() { @Override public void run() { demo(); } });
            d.setPadding(Ui.u(16), Ui.u(6), Ui.u(16), Ui.u(8));
            s.addView(d);
        }
        l.addView(s);
        LinearLayout b = new LinearLayout(m);
        b.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        TextView check = button("Vérifier la voiture", true, new Runnable() { @Override public void run() { start(); } }), find = button("Chercher un code", false, new Runnable() { @Override public void run() { ask(); } });
        check.measure(0, 0); find.measure(0, 0);
        // with wide letters they share the place
        boolean tight = check.getMeasuredWidth() + find.getMeasuredWidth() > Ui.u(534 - 82 - 26);
        if (tight) for (TextView x : new TextView[] { check, find }) { x.setPadding(Ui.u(14), x.getPaddingTop(), Ui.u(14), x.getPaddingBottom()); x.setGravity(Gravity.CENTER); }
        b.addView(check, tight ? new LinearLayout.LayoutParams(0, -2, 1.15f) : new LinearLayout.LayoutParams(-2, -2));
        b.addView(gap(12));
        b.addView(find, tight ? new LinearLayout.LayoutParams(0, -2, 1f) : new LinearLayout.LayoutParams(-2, -2));
        b.addView(gap(14));
        Ring ring = new Ring(deaf() ? -1 : health.score, deaf() ? 0 : health.worst());
        ring.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { open(CHECKUP); } });
        b.addView(ring, new LinearLayout.LayoutParams(Ui.u(82), Ui.u(82)));
        put(b, 500, 16, 534, 82);

        if (sel != 0) part();

        LinearLayout what = new LinearLayout(m);
        what.setGravity(Gravity.CENTER_VERTICAL);
        what.setPadding(Ui.u(24), 0, Ui.u(20), 0);
        what.setBackground(card(Ui.CARD, Ui.CARD_EDGE, 22));
        LinearLayout c = column();
        List<Health.Item> todo = list();
        para(c, deaf() ? state().isEmpty() ? "Que faire ?" : state() : verdict(), 21, Ui.TEXT, 0, Ui.medium);
        if (!deaf() && !todo.isEmpty()) one(c, todo.get(0).title, 16, Ui.TEXT_2, 2);
        what.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
        for (int u = 0; !deaf() && u < 3; u++) {
            int k = count(u);
            TextView p = Ui.text(m, Ui.medium, 16, k == 0 ? Ui.TEXT_3 : Ui.TEXT);
            p.setText(k + "  " + URGENCY[u]);
            p.setPadding(Ui.u(16), Ui.u(8), Ui.u(16), Ui.u(8));
            p.setBackground(Ui.pill(0, k == 0 ? Ui.PILL_EDGE : u == 0 ? Ui.ACCENT : u == 1 ? AMBER : GREEN));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = Ui.u(10);
            what.addView(p, lp);
        }
        what.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { open(TODO); } });
        put(what, 20, 522, 1014, 74);

        LinearLayout tiles = new LinearLayout(m);
        boolean on = linked();
        tile(tiles, "Batterie", on && Demo.volts() > 0 ? String.format(Locale.FRANCE, "%.1f", Demo.volts()) : "--", "V", BATTERY);
        tile(tiles, "Eau", on && Demo.coolant() > -100 ? "" + Demo.coolant() : "--", "°C", LIVE);
        tile(tiles, "Depuis l'effacement", last != null && last.kmClear >= 0 ? "" + last.kmClear : "--", "km", TESTS);
        int done = 0;
        if (last != null) for (String[] x : last.tests) if (!x[1].isEmpty()) done++;
        tile(tiles, "Autocontrôles", last == null || last.tests.isEmpty() ? "--" : done + "/" + last.tests.size(), "", TESTS);
        put(tiles, 20, 606, 1014, 98);
        values();
    }

    /** to the part before or after, or back to the whole car */
    private TextView step(String sign, final int by) {
        TextView b = button(sign, false, new Runnable() { @Override public void run() {
            int at = 1;
            for (int i = 1; i < CHIPS.length; i++) if (CHIPS[i] == sel) at = i;
            sel = by == 0 ? 0 : CHIPS[(at - 1 + by + CHIPS.length - 1) % (CHIPS.length - 1) + 1];
            fill();
        } });
        b.setPadding(Ui.u(16), Ui.u(7), Ui.u(16), Ui.u(9));
        return b;
    }

    /** what is known about the picked part */
    private void part() {
        LinearLayout l = column();
        put(scroll(l), 668, 108, 366, 404);
        LinearLayout h = new LinearLayout(m);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(step("‹", -1));
        TextView name = Ui.text(m, Ui.medium, 22, Ui.TEXT);
        name.setText(chip(sel));
        name.setGravity(Gravity.CENTER);
        h.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
        h.addView(step("›", 1));
        h.addView(gap(10));
        h.addView(step("✕", 0));
        l.addView(h);
        String v = "";
        if (sel == XrayParts.WHEELS) {
            float[] bar = { Demo.tyre(0), Demo.tyre(1), Demo.tyre(2), Demo.tyre(3) };
            if (Float.isNaN(bar[0] + bar[1] + bar[2] + bar[3])) v = "Pression : pas de capteurs";
            else v = String.format(Locale.FRANCE, "Avant %.1f et %.1f bar · arrière %.1f et %.1f bar", bar[0], bar[1], bar[2], bar[3]);
        } else if (linked()) {
            if (sel == XrayParts.COOLING && Demo.coolant() > -100) v = "Eau " + Demo.coolant() + " °C";
            else if (sel == XrayParts.ELECTRICS && Demo.volts() > 0) v = String.format(Locale.FRANCE, "Tension %.1f V", Demo.volts());
            else if (sel == XrayParts.ENGINE && Demo.rpm() >= 0) v = "Régime " + Demo.rpm() + " tr/min";
            else if (sel == XrayParts.INJECTION && Demo.railBar() > 0) v = "Rampe " + Demo.railBar() + " bar";
            else if (sel == XrayParts.INTAKE && Demo.intake() > -100) v = "Air " + Demo.intake() + " °C";
            else if (sel == XrayParts.TURBO && !Float.isNaN(Demo.boostBar())) v = String.format(Locale.FRANCE, "Suralimentation %.1f bar", Math.max(0, Demo.boostBar()));
        }
        if (!v.isEmpty()) para(l, v, 18, Ui.TEXT_2, 4, Ui.regular);
        l.addView(new View(m), new LinearLayout.LayoutParams(-1, Ui.u(12)));
        int k = 0;
        if (health != null) for (Health.Item i : health.found) if (within(i, sel) && i.level > Health.GOOD) { row(l, i.code, i.title, "", i.code.isEmpty() ? i.level : sure(i.code)); k++; }
        if (k == 0) row(l, "", last != null && last.heard ? "Rien à signaler" : state(), "", last != null && last.heard ? -1 : 0);
    }

    private void lost(LinearLayout to, Health.Item i) {
        LinearLayout r = new LinearLayout(m);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Ui.u(6), 0, Ui.u(6));
        r.addView(dot(level(i.level)), dotSize());
        TextView t = Ui.text(m, Ui.regular, 18, Ui.TEXT);
        t.setText(i.code.isEmpty() ? i.title : i.code + "  " + i.title);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView p = Ui.text(m, Ui.medium, 17, Ui.TEXT_2);
        p.setText(i.lost() == 0 ? "" : "−" + i.lost());
        p.setPadding(Ui.u(12), 0, 0, 0);
        r.addView(p);
        to.addView(r);
    }

    private void tile(LinearLayout row, String name, String value, String unit, final int to) {
        LinearLayout c = column();
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(Ui.u(22), 0, Ui.u(16), 0);
        c.setBackground(card(Ui.CARD, Ui.CARD_EDGE, 22));
        one(c, name, 16, Ui.TEXT_2, 0);
        LinearLayout v = new LinearLayout(m);
        v.setPadding(0, Ui.u(5), 0, 0);
        TextView a = Ui.text(m, Ui.medium, 30, value.equals("--") ? Ui.TEXT_3 : Ui.TEXT);
        a.setText(value);
        v.addView(a);
        TextView u = Ui.text(m, Ui.regular, 17, Ui.TEXT_2);
        u.setText(value.equals("--") ? "" : " " + unit);
        v.addView(u);
        c.addView(v);
        c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { open(to); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
        if (row.getChildCount() > 0) lp.leftMargin = Ui.u(12);
        row.addView(c, lp);
    }

    // ---- faults

    private LinearLayout title(String s) {
        LinearLayout h = new LinearLayout(m);
        h.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Ui.text(m, Ui.light, 32, Ui.TEXT);
        t.setText(s);
        h.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        put(h, 20, 18, -1, 52);
        return h;
    }
    private void tool(LinearLayout h, String name, boolean strong, Runnable act) { h.addView(gap(12)); h.addView(button(name, strong, act)); }

    private void faults() {
        LinearLayout h = title("Défauts");
        tool(h, "Historique", false, new Runnable() { @Override public void run() { past = true; fill(); } });
        tool(h, "Chercher un code", false, new Runnable() { @Override public void run() { ask(); } });
        tool(h, "Relire", false, new Runnable() { @Override public void run() { read(false); } });
        tool(h, armed ? "Confirmer" : "Effacer", armed, new Runnable() { @Override public void run() { clear(); } });
        LinearLayout l = column();
        put(scroll(l), 20, 86, 400, -1);
        if (waiting != null || last == null || !last.heard) row(l, "", state(), "", 0);
        else if (last.stored.isEmpty() && last.pending.isEmpty()) row(l, "", "Aucun défaut moteur", "", -1);
        if (last != null) {
            List<String> codes = new ArrayList<>(last.stored);
            for (String c : last.pending) if (!codes.contains(c)) codes.add(c);
            java.util.Collections.sort(codes, new java.util.Comparator<String>() { @Override public int compare(String x, String y) { return sure(y) - sure(x); } });
            for (String c : codes) row(l, c, Dtc.describe(c), last.stored.contains(c) ? LEVEL[Dtc.info(c).severity] : "Pas encore confirmé", sure(c));
        }
        stand(436, 80, 600, 230);
        LinearLayout d = column();
        put(scroll(d), 448, 322, -1, -1);
        int zone = chosen.isEmpty() ? 0 : Dtc.zone(Dtc.info(chosen));
        car.focus = zone;
        car.look(270f, 9f, 1f, 0, .7f, 0, false);
        if (!chosen.isEmpty()) code(d, Dtc.info(chosen), zone);
    }

    private void past() {
        LinearLayout h = title("Historique");
        tool(h, "‹ Défauts", false, new Runnable() { @Override public void run() { past = false; fill(); } });
        LinearLayout l = column();
        put(scroll(l), 20, 90, -1, -1);
        List<History.Entry> all = Demo.on ? History.demo() : History.read(m.prefs);
        if (all.isEmpty()) row(l, "", "Aucun défaut enregistré", "", 0);
        for (History.Entry e : all) {
            Dtc.Info i = Dtc.info(e.code);
            LinearLayout r = new LinearLayout(m);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(Ui.u(22), Ui.u(14), Ui.u(22), Ui.u(15));
            r.setBackground(card(Ui.CARD, Ui.CARD_EDGE, 20));
            r.addView(dot(e.to == 0 ? colour(e.sure ? i.severity : Math.min(2, i.severity)) : Ui.TEXT_3), dotSize());
            LinearLayout c = column();
            para(c, e.code + "  " + i.title, 19, Ui.TEXT, 0, Ui.medium);
            String when = day(e.from) + (e.km < 0 ? "" : "  ·  " + (e.about ? "≈ " : "") + String.format(Locale.FRANCE, "%,d", e.km) + " km");
            para(c, when, 17, Ui.TEXT_2, 5, Ui.regular);
            r.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
            if (e.back) {
                TextView b = Ui.text(m, Ui.medium, 15, Ui.TEXT);
                b.setText("Revenu");
                b.setPadding(Ui.u(14), Ui.u(5), Ui.u(14), Ui.u(6));
                b.setBackground(Ui.pill(0, AMBER));
                r.addView(b);
            }
            TextView st = Ui.text(m, Ui.medium, 17, e.to == 0 ? Ui.TEXT : Ui.TEXT_2);
            st.setText(e.to == 0 ? "Présent" : (e.cleared ? "Effacé le " : "Disparu le ") + day(e.to));
            st.setGravity(Gravity.END);
            r.addView(st, new LinearLayout.LayoutParams(Ui.u(220), -2));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.u(10);
            l.addView(r, lp);
        }
    }

    private static CharSequence day(long at) { return android.text.format.DateFormat.format("d/MM/yy", at); }

    private void row(LinearLayout to, final String code, String text, String level, int severity) {
        LinearLayout r = new LinearLayout(m);
        r.setPadding(Ui.u(18), Ui.u(14), Ui.u(18), Ui.u(14));
        boolean on = !code.isEmpty() && code.equals(chosen);
        r.setBackground(card(Ui.CARD, on ? Ui.TEXT_2 : Ui.CARD_EDGE, 20));
        View bar = new View(m);
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(Ui.r(3));
        d.setColor(severity < 0 ? GREEN : code.isEmpty() && severity == 0 ? Ui.TEXT_3 : colour(severity));
        bar.setBackground(d);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.u(5), -1);
        bl.rightMargin = Ui.u(16);
        r.addView(bar, bl);
        LinearLayout c = column();
        if (!code.isEmpty()) {
            LinearLayout top = new LinearLayout(m);
            TextView k = Ui.text(m, Ui.semibold, 21, Ui.TEXT);
            k.setText(code);
            top.addView(k, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView l = Ui.text(m, Ui.medium, 15, severity >= 3 ? Ui.TEXT : Ui.TEXT_2);
            l.setText(level);
            top.addView(l);
            c.addView(top);
        }
        para(c, text, code.isEmpty() ? 20 : 17, code.isEmpty() ? Ui.TEXT : Ui.TEXT_2, 2, Ui.regular);
        r.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
        if (!code.isEmpty()) r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            chosen = code;
            if (tab == HOME) { open(FAULTS); return; }
            if (tab == XRAY) car.go(Dtc.zone(Dtc.info(code)), .62f, true);
            fill();
        } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.u(10);
        to.addView(r, lp);
    }

    static int colour(int severity) { return severity >= 3 ? Ui.ACCENT : severity == 2 ? AMBER : GREEN; }      // red critical, amber soon, green no hurry

    private void code(LinearLayout d, Dtc.Info i, int zone) {
        LinearLayout top = new LinearLayout(m);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView k = Ui.text(m, Ui.light, 36, Ui.TEXT);
        k.setText(i.code);
        top.addView(k);
        TextView p = Ui.text(m, Ui.medium, 16, Ui.TEXT);
        p.setText(LEVEL[sure(i.code)]);
        p.setPadding(Ui.u(16), Ui.u(7), Ui.u(16), Ui.u(7));
        p.setBackground(Ui.pill(0, colour(sure(i.code))));
        top.addView(gap(18));
        top.addView(p);
        d.addView(top);
        para(d, i.title, 21, Ui.TEXT, 4, Ui.regular);
        String under = i.area + (i.cost.isEmpty() ? "" : (i.area.isEmpty() ? "" : "  ·  ") + i.cost);
        if (!under.isEmpty()) para(d, under, 17, Ui.TEXT_2, 4, Ui.regular);
        if (last != null && (last.stored.contains(i.code) || last.pending.contains(i.code))) {
            long at = Demo.on ? 0 : seen(m.prefs).optLong(i.code);
            if (at > 0) para(d, "Vu depuis le " + android.text.format.DateFormat.format("d/MM 'à' HH:mm", at), 16, Ui.TEXT_2, 4, Ui.regular);
        }
        LinearLayout b = column();
        b.setPadding(Ui.u(20), Ui.u(14), Ui.u(20), Ui.u(16));
        b.setBackground(card(Ui.CARD, colour(sure(i.code)), 20));
        para(b, "Puis-je rouler ?", 18, Ui.TEXT, 0, Ui.semibold);
        para(b, sure(i.code) < i.severity ? Dtc.ADVICE[sure(i.code)] : i.advice, 18, Ui.TEXT, 5, Ui.regular);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.u(14);
        d.addView(b, lp);
        head(d, "Où regarder");
        String where = Dtc.where(i);
        para(d, XrayParts.NAMES[zone] + (where.isEmpty() ? "" : " : " + where.substring(0, 1).toLowerCase(Locale.FRANCE) + where.substring(1)), 18, Ui.TEXT, 4, Ui.regular);
        points(d, "Causes probables", i.causes);
        points(d, "À vérifier", i.checks);
        if (last != null && i.code.equals(last.frozen) && !last.frame.isEmpty()) {
            head(d, "Quand il est apparu");
            for (String[] v : last.frame) pair(d, v[0], v[1], Ui.TEXT);
        }
    }

    // ---- what to do

    private void todo() {
        title("Que faire ?");
        LinearLayout top = new LinearLayout(m);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.u(24), 0, Ui.u(18), 0);
        top.setBackground(card(Ui.CARD, Ui.CARD_EDGE, 22));
        top.addView(dot(deaf() ? Ui.TEXT_3 : tone()), dotSize());
        TextView v = Ui.text(m, Ui.medium, 24, Ui.TEXT);
        v.setText(state());
        top.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(toggle("Voyant moteur qui clignote", flashing, new Runnable() { @Override public void run() { flashing = !flashing; fill(); } }));
        top.addView(gap(10));
        top.addView(toggle("Voyant rouge", red, new Runnable() { @Override public void run() { red = !red; fill(); } }));
        put(top, 20, 84, -1, 84);
        LinearLayout cols = new LinearLayout(m);
        List<Health.Item> l = list();
        for (int u = 0; u < 3; u++) {
            LinearLayout c = column();
            int n = 0;
            for (Health.Item i : l) if (i.urgency == u) n++;
            LinearLayout h = new LinearLayout(m);
            h.setGravity(Gravity.CENTER_VERTICAL);
            h.setPadding(Ui.u(4), 0, Ui.u(6), Ui.u(12));
            TextView t = Ui.text(m, Ui.medium, 20, Ui.TEXT);
            t.setText(URGENCY[u]);
            h.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView k = Ui.text(m, Ui.semibold, 22, n == 0 ? Ui.TEXT_3 : u == 0 ? Ui.ACCENT : u == 1 ? AMBER : GREEN);
            k.setText("" + n);
            h.addView(k);
            c.addView(h);
            LinearLayout in = column();
            for (Health.Item i : l) if (i.urgency == u) point(in, i, u);
            c.addView(scroll(in), new LinearLayout.LayoutParams(-1, 0, 1f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
            if (u > 0) lp.leftMargin = Ui.u(16);
            cols.addView(c, lp);
        }
        put(cols, 20, 190, -1, -1);
    }

    private void point(LinearLayout to, final Health.Item i, int urgency) {
        LinearLayout c = column();
        c.setPadding(Ui.u(18), Ui.u(16), Ui.u(18), Ui.u(18));
        c.setBackground(card(Ui.CARD, urgency == 0 ? Ui.ACCENT : urgency == 1 ? AMBER : Ui.CARD_EDGE, 20));
        if (!i.code.isEmpty()) para(c, i.code, 17, urgency == 0 ? Ui.ACCENT : urgency == 1 ? AMBER : Ui.TEXT_2, 0, Ui.semibold);
        para(c, i.title, 19, Ui.TEXT, 2, Ui.medium);
        if (!i.why.isEmpty()) para(c, i.why, 17, Ui.TEXT_2, 6, Ui.regular);
        if (!i.advice.isEmpty()) para(c, i.advice, 17, Ui.TEXT, 6, Ui.regular);
        if (!i.cost.isEmpty()) para(c, "Environ " + i.cost, 17, Ui.TEXT, 8, Ui.medium);
        if (!i.code.isEmpty()) {
            c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { chosen = i.code; open(FAULTS); } });
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.u(12);
        to.addView(c, lp);
    }

    // ---- check-up

    private void start() {
        if (!linked()) { m.toast("OBD non connecté"); return; }
        seen = new Health.Watch();
        checkUntil = System.currentTimeMillis() + 30_000;
        read(false);
        open(CHECKUP);
    }

    private void checkup() {
        LinearLayout h = title("Bilan");
        long left = checkUntil == 0 ? 0 : Math.max(1, (checkUntil - System.currentTimeMillis() + 999) / 1000);
        tool(h, left > 0 ? "Encore " + left + " s" : "Lancer, 30 secondes", left == 0, new Runnable() { @Override public void run() { if (checkUntil == 0) start(); } });
        LinearLayout l = box(20, 90, 320, -1);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.addView(new Ring(deaf() ? -1 : health.score, deaf() ? 0 : health.worst()), new LinearLayout.LayoutParams(Ui.u(270), Ui.u(270)));
        TextView t = para(l, state(), 21, Ui.TEXT, 14, Ui.medium);
        t.setGravity(Gravity.CENTER);
        if (health != null) {
            t = para(l, health.checks + " vérifications faites", 17, Ui.TEXT_2, 6, Ui.regular);
            t.setGravity(Gravity.CENTER);
            if (!health.skipped.isEmpty()) {
                StringBuilder s = new StringBuilder("Pas vérifié : ");
                for (int i = 0; i < health.skipped.size(); i++) s.append(i > 0 ? ", " : "").append(health.skipped.get(i).substring(0, 1).toLowerCase(Locale.FRANCE)).append(health.skipped.get(i).substring(1));
                t = para(l, s.toString(), 16, Ui.TEXT_2, 14, Ui.regular);
                t.setGravity(Gravity.CENTER);
            }
        }
        LinearLayout f = column();
        put(scroll(f), 372, 90, -1, -1);
        if (health != null) for (final Health.Item i : health.found) {
            LinearLayout r = new LinearLayout(m);
            r.setPadding(Ui.u(20), Ui.u(15), Ui.u(20), Ui.u(16));
            r.setBackground(card(Ui.CARD, Ui.CARD_EDGE, 20));
            LinearLayout.LayoutParams dl = dotSize();
            dl.topMargin = Ui.u(7);
            r.addView(dot(level(i.level)), dl);
            LinearLayout c = column();
            para(c, i.code.isEmpty() ? i.title : i.code + "  " + i.title, 19, Ui.TEXT, 0, Ui.medium);
            if (!i.why.isEmpty()) para(c, i.why, 17, Ui.TEXT_2, 4, Ui.regular);
            if (!i.advice.isEmpty()) para(c, i.advice, 17, Ui.TEXT, 4, Ui.regular);
            r.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView p = Ui.text(m, Ui.medium, 18, Ui.TEXT_2);
            p.setText(i.lost() == 0 ? "" : "−" + i.lost());
            p.setPadding(Ui.u(14), 0, 0, 0);
            r.addView(p);
            if (!i.code.isEmpty()) r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { chosen = i.code; open(FAULTS); } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.u(10);
            f.addView(r, lp);
        }
    }

    // ---- the car seen through

    private int tour = -1;
    private void xray() {
        boolean strip = linked() && m.prefs.getBoolean("diagValues", true);
        stand(0, 8, 750, strip ? 600 : 704);
        if (strip) readings();
        car.bringToFront();
        LinearLayout l = column();
        put(scroll(l), 762, 24, -1, -1);
        List<Health.Item> bad = faultItems();
        for (Health.Item i : bad) row(l, i.code, i.title, "", i.code.isEmpty() ? i.level : sure(i.code));
        if (bad.isEmpty()) row(l, "", waiting != null || last == null || !last.heard ? state() : "Aucun défaut moteur", "", last != null && last.heard ? -1 : 0);
        if (bad.size() > 1) l.addView(button("Faire le tour", true, new Runnable() { @Override public void run() { tour = 0; m.ui.removeCallbacks(around); around.run(); } }));
        head(l, "Afficher");
        LinearLayout two = null;
        for (int i = 0; i < XrayParts.LAYERS.length; i++) {
            final int k = i;
            TextView t = toggle(XrayParts.LAYERS[i], car.layers[i], new Runnable() { @Override public void run() { car.layers[k] = !car.layers[k]; car.redraw(); fill(); } });
            Ui.size(t, 14);
            t.setPadding(0, t.getPaddingTop(), 0, t.getPaddingBottom());
            if (i % 2 == 0) {
                two = new LinearLayout(m);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                rp.topMargin = Ui.u(8);
                l.addView(two, rp);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i % 2 == 1) lp.leftMargin = Ui.u(8);
            two.addView(t, lp);
        }
        values();
    }

    /** from one part at fault to the next, 4 s each */
    private final Runnable around = new Runnable() { @Override public void run() {
        List<Health.Item> bad = faultItems();
        if (layer == null || tab != XRAY || tour < 0) return;
        if (tour >= bad.size()) { tour = -1; car.home(true); return; }
        chosen = bad.get(tour).code;
        car.go(bad.get(tour).zone, .55f, true);
        tour++;
        fill();
        m.ui.postDelayed(this, 4000);
    } };

    /** what the label of a finding without a code says */
    private String shown(Health.Item i) {
        if (!i.value.isEmpty()) return i.value;
        if (i.zone == XrayParts.COOLING && Demo.coolant() > -100) return Demo.coolant() + " °C";
        return i.zone == XrayParts.ELECTRICS && Demo.volts() > 0 ? String.format(Locale.FRANCE, "%.1f V", Demo.volts()) : "";
    }

    private void readings() {
        LinearLayout row = new LinearLayout(m);
        row.setBackground(card(Ui.CARD, Ui.CARD_EDGE, 22));
        row.setGravity(Gravity.CENTER_VERTICAL);
        String[][] v = { { "Eau", Demo.coolant() > -100 ? Demo.coolant() + " °C" : "--" }, { "Batterie", Demo.volts() > 0 ? String.format(Locale.FRANCE, "%.1f V", Demo.volts()) : "--" },
                { "Régime", Demo.rpm() >= 0 ? "" + Demo.rpm() : "--" }, { "Turbo", Float.isNaN(Demo.boostBar()) ? "--" : String.format(Locale.FRANCE, "%.1f bar", Math.max(0, Demo.boostBar())) },
                { "Rampe", Demo.railBar() > 0 ? Demo.railBar() + " bar" : "--" }, { "Air", Demo.intake() > -100 ? Demo.intake() + " °C" : "--" } };
        for (String[] o : v) {
            LinearLayout c = column();
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView n = Ui.text(m, Ui.regular, 16, Ui.TEXT_2);
            n.setText(o[0]);
            n.setGravity(Gravity.CENTER);
            c.addView(n, new LinearLayout.LayoutParams(-1, -2));
            TextView x = Ui.text(m, Ui.medium, 22, Ui.TEXT);
            x.setText(o[1]);
            x.setGravity(Gravity.CENTER);
            c.addView(x, new LinearLayout.LayoutParams(-1, -2));
            row.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        put(row, 20, 616, 724, 86);
    }

    private void values() {
        List<XrayView.Tag> t = new ArrayList<>();
        List<Integer> taken = new ArrayList<>();
        for (Health.Item i : faultItems()) {
            if (taken.contains(i.zone)) continue;
            taken.add(i.zone);
            t.add(new XrayView.Tag(i.zone, XrayParts.NAMES[i.zone], i.code.isEmpty() ? shown(i) : i.code, i.code.isEmpty() ? i.level : sure(i.code)));
        }
        car.tags(t);
    }

    // ---- self tests

    private void tests() {
        LinearLayout h = title("Contrôles");
        tool(h, "Relire", false, new Runnable() { @Override public void run() { read(false); } });
        LinearLayout l = column();
        put(scroll(l), 20, 90, 400, -1);
        Obd.Faults f = last;
        if (waiting != null || f == null || !f.heard) row(l, "", state(), "", 0);
        if (f == null) return;
        if (f.lamp >= 0) pair(l, "Voyant moteur", f.lamp == 1 ? "Allumé" : "Éteint", f.lamp == 1 ? Ui.ACCENT : Ui.TEXT);
        if (f.lamp == 1 && f.kmLamp >= 0) pair(l, "Allumé depuis", f.kmLamp + " km", Ui.TEXT);
        if (f.kmClear >= 0) pair(l, "Depuis l'effacement", f.kmClear + " km", Ui.TEXT);
        if (f.starts >= 0) pair(l, "Mises en température", "" + f.starts, Ui.TEXT);
        if (f.volts > 0) pair(l, "Batterie", String.format(Locale.FRANCE, "%.1f V", f.volts), Ui.TEXT);
        para(l, "Moteur seulement avec ce boîtier", 16, Ui.TEXT_2, 20, Ui.regular);
        LinearLayout r = column();
        put(scroll(r), 456, 90, -1, -1);
        for (int pass = 0; pass < 2; pass++) for (String[] t : f.tests) {        // what is left to do comes first
            boolean done = !t[1].isEmpty();
            if (done != (pass == 1)) continue;
            LinearLayout c = column();
            c.setPadding(Ui.u(20), Ui.u(14), Ui.u(20), Ui.u(15));
            c.setBackground(card(Ui.CARD, done ? Ui.CARD_EDGE : AMBER, 20));
            LinearLayout top = new LinearLayout(m);
            TextView a = Ui.text(m, Ui.medium, 19, Ui.TEXT);
            a.setText(t[0]);
            top.addView(a, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView b = Ui.text(m, Ui.medium, 17, done ? GREEN : AMBER);
            b.setText(done ? "Terminé" : "En attente");
            top.addView(b);
            c.addView(top);
            if (!done) para(c, Health.drive(t[0]), 17, Ui.TEXT_2, 6, Ui.regular);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.u(10);
            r.addView(c, lp);
        }
    }

    // ---- live values

    private void live() {
        LinearLayout h = title("En direct");
        tool(h, "Remettre à zéro", false, new Runnable() { @Override public void run() { live.clear(); live.refresh(); } });
        View c = live.chart();
        c.setBackground(card(Ui.CARD, Ui.CARD_EDGE, 22));
        put(c, 20, 84, -1, 216);
        put(scroll(live.table()), 20, 308, -1, -1);
        live.refresh();
    }

    // ---- battery

    private void battery() {
        title("Batterie et alternateur");
        LinearLayout l = box(20, 100, 340, 420);
        l.setGravity(Gravity.CENTER);
        l.setBackground(card(Ui.CARD, Ui.CARD_EDGE, 22));
        l.addView(new Volts(linked() ? Demo.volts() : -1), new LinearLayout.LayoutParams(Ui.u(290), Ui.u(290)));
        if (!linked()) para(l, "OBD non connecté", 18, Ui.TEXT_2, 6, Ui.regular).setGravity(Gravity.CENTER);
        LinearLayout s = column();
        put(scroll(s), 384, 100, -1, -1);
        if (!Demo.on) starts(s);
        for (int i = 0; i < 4; i++) {
            final int k = i;
            LinearLayout r = new LinearLayout(m);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(Ui.u(22), Ui.u(16), Ui.u(20), Ui.u(17));
            Health.Item v = Float.isNaN(measured[i]) ? null : Health.battery(i, measured[i]);
            r.setBackground(card(Ui.CARD, v == null || v.level == Health.GOOD ? Ui.CARD_EDGE : level(v.level), 20));
            LinearLayout c = column();
            para(c, i + 1 + ". " + Health.STEP[i], 19, Ui.TEXT, 0, Ui.medium);
            if (v == null) para(c, Health.HOW[i], 17, Ui.TEXT_2, 4, Ui.regular);
            else {
                para(c, v.title, 18, level(v.level), 4, Ui.medium);
                if (!v.advice.isEmpty()) para(c, v.advice, 17, Ui.TEXT_2, 3, Ui.regular);
            }
            r.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
            if (v != null) { TextView t = Ui.text(m, Ui.medium, 26, Ui.TEXT); t.setText(String.format(Locale.FRANCE, "%.1f V", measured[i])); t.setPadding(Ui.u(16), 0, Ui.u(4), 0); r.addView(t); }
            r.addView(gap(14));
            r.addView(button(measuring == i ? i == 1 ? "Démarrez" : "Mesure" : v == null ? "Mesurer" : "Refaire", measuring == i, new Runnable() { @Override public void run() { measure(k); } }));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Ui.u(12);
            s.addView(r, lp);
        }
    }

    /** the lowest voltage of each start, noted by itself through the ESP32 */
    private void starts(LinearLayout to) {
        java.util.List<Starts.Start> a = m.extras.starts().all;
        LinearLayout c = column();
        c.setPadding(Ui.u(22), Ui.u(16), Ui.u(20), Ui.u(17));
        c.setBackground(card(Ui.CARD, Ui.CARD_EDGE, 20));
        para(c, "Démarrages", 19, Ui.TEXT, 0, Ui.medium);
        if (a.isEmpty()) para(c, "Le prochain démarrage sera noté ici.", 17, Ui.TEXT_2, 4, Ui.regular);
        else {
            Starts.Start l = a.get(a.size() - 1);
            Health.Item v = Health.battery(1, l.low);
            para(c, String.format(Locale.FRANCE, "%.1f V au plus bas", l.low) + (l.low < 12 ? "   ·   " + v.title : ""), 18, level(v.level), 4, Ui.medium);
            para(c, new java.text.SimpleDateFormat("d MMM HH:mm", Locale.FRANCE).format(new java.util.Date(l.time)) + String.format(Locale.FRANCE, "   ·   %.1f V avant   ·   %.1f s", l.before, l.sec)
                    + (l.water > -41 ? "   ·   eau " + l.water + " °C" : ""), 17, Ui.TEXT_2, 3, Ui.regular);
            if (a.size() > 1) {
                int n = Math.min(60, a.size());
                float[] x = new float[n], y = new float[n];
                for (int i = 0; i < n; i++) { x[i] = i; y[i] = a.get(a.size() - n + i).low; }
                Curve k = new Curve(m);
                k.plain = true;
                k.low = 6;
                k.add(x, y, Ui.ACCENT, "%.1f");
                LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-1, Ui.u(130));
                kl.topMargin = Ui.u(10);
                c.addView(k, kl);
            }
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.u(12);
        to.addView(c, lp);
    }

    private static final int[] FOR = { 4000, 12000, 6000, 6000 };
    private void measure(final int step) {
        if (measuring >= 0) return;
        if (!linked()) { m.toast("OBD non connecté"); return; }
        measuring = step;
        final List<Float> got = new ArrayList<>();
        final FrameLayout mine = layer;
        if (Demo.on) got.add(Demo.BATTERY[step]);
        else Obd.onlyVolts(new Obd.VoltSink() { @Override public void volts(float v) { got.add(v); } }, FOR[step]);
        fill();
        m.ui.postDelayed(new Runnable() { @Override public void run() {
            if (layer != mine) return;
            measuring = -1;
            settled = System.currentTimeMillis() + 8000;      // time for a fresh voltage
            measured[step] = weigh(step, got);
            if (got.isEmpty()) m.toast("Le boîtier n'a pas donné la tension");
            fill();
        } }, FOR[step] + 900);
    }

    /** cranking keeps the lowest, the others the middle one, which a stray reading can't move */
    static float weigh(int step, List<Float> got) {
        if (got.isEmpty()) return Float.NaN;
        List<Float> l = new ArrayList<>(got);
        java.util.Collections.sort(l);
        return step == 1 ? l.get(0) : l.get(l.size() / 2);
    }

    // ---- bits

    private LinearLayout column() { LinearLayout l = new LinearLayout(m); l.setOrientation(LinearLayout.VERTICAL); return l; }

    private ScrollView scroll(LinearLayout in) {
        ScrollView s = new ScrollView(m);
        s.setVerticalScrollBarEnabled(false);
        s.setVerticalFadingEdgeEnabled(true);      // shows that there is more below
        s.setFadingEdgeLength(Ui.u(44));
        in.setPadding(0, 0, 0, Ui.u(24));
        s.addView(in);
        keep.add(s);
        return s;
    }

    private static android.graphics.drawable.Drawable card(int fill, int edge, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(Ui.r(radius));
        if (edge != 0) g.setStroke(Math.max(1, Ui.u(1.5f)), edge);
        return Ui.pressable(g, Ui.u(radius));
    }

    private View gap(int w) { View v = new View(m); v.setLayoutParams(new LinearLayout.LayoutParams(Ui.u(w), 1)); return v; }
    private View dot(int colour) {
        View v = new View(m);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(colour);
        v.setBackground(d);
        return v;
    }
    private static LinearLayout.LayoutParams dotSize() { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(Ui.u(12), Ui.u(12)); l.rightMargin = Ui.u(14); return l; }

    private TextView button(String name, boolean strong, final Runnable act) {
        TextView b = Ui.text(m, Ui.medium, 18, strong ? Ui.ON_ACCENT : Ui.TEXT);
        b.setText(name);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.pill(strong ? Ui.ACCENT : 0, strong ? 0 : Ui.PILL_EDGE));
        b.setPadding(Ui.u(22), Ui.u(13), Ui.u(22), Ui.u(13));
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { act.run(); } });
        return b;
    }

    private TextView toggle(String name, boolean on, final Runnable act) {
        TextView b = button(name, false, act);
        Ui.size(b, 17);
        b.setTextColor(on ? Ui.TEXT : Ui.TEXT_2);
        b.setBackground(Ui.pill(0, on ? Ui.TEXT_2 : Ui.PILL_EDGE));      // red is for faults
        return b;
    }

    private TextView para(LinearLayout to, String s, float size, int colour, int above, android.graphics.Typeface face) {
        TextView t = Ui.text(m, face, size, colour);
        t.setSingleLine(false);
        t.setEllipsize(null);
        t.setText(s);
        t.setPadding(0, Ui.u(above), 0, 0);
        to.addView(t);
        return t;
    }

    private void one(LinearLayout to, String s, float size, int colour, int above) {
        TextView t = Ui.text(m, Ui.regular, size, colour);
        t.setText(s);
        t.setPadding(0, Ui.u(above), 0, 0);
        to.addView(t);
    }

    private void head(LinearLayout to, String s) {
        TextView t = Ui.label(m, s, Ui.ACCENT);
        t.setPadding(0, Ui.u(22), 0, Ui.u(4));
        to.addView(t);
    }

    private void points(LinearLayout to, String title, String[] l) {
        if (l.length == 0) return;
        head(to, title);
        for (String s : l) {
            LinearLayout r = new LinearLayout(m);
            TextView d = Ui.text(m, Ui.regular, 18, Ui.TEXT_2);
            d.setText("·");
            r.addView(d, new LinearLayout.LayoutParams(Ui.u(20), -2));
            TextView t = Ui.text(m, Ui.regular, 18, Ui.TEXT);
            t.setSingleLine(false);
            t.setText(s);
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            r.setPadding(0, Ui.u(5), 0, Ui.u(3));
            to.addView(r);
        }
    }

    private void pair(LinearLayout to, String name, String value, int colour) {
        LinearLayout r = new LinearLayout(m);
        r.setPadding(0, Ui.u(9), 0, Ui.u(9));
        TextView a = Ui.text(m, Ui.regular, 19, Ui.TEXT_2);
        a.setText(name);
        r.addView(a, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView b = Ui.text(m, Ui.medium, 19, colour);
        b.setText(value);
        r.addView(b);
        to.addView(r);
    }

    /** line drawings on a 24 x 24 grid: "M x y" moves, "L x y" draws, "Z" closes */
    private final class Icon extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String d;
        Icon(String d, int colour) { super(m); this.d = d; p.setColor(colour); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); }
        @Override protected void onDraw(Canvas c) {
            float k = getWidth() / 24f;
            p.setStrokeWidth(1.8f * k);
            Path q = new Path();
            String[] t = d.split(" ");
            for (int i = 0; i < t.length; i++) {
                char o = t[i].charAt(0);
                if (o == 'Z') { q.close(); continue; }
                float x = Float.parseFloat(t[i].substring(1)) * k, y = Float.parseFloat(t[++i]) * k;
                if (o == 'M') q.moveTo(x, y); else q.lineTo(x, y);
            }
            c.drawPath(q, p);
        }
    }

    /** the mark out of 100 */
    private final class Ring extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int score, worst;
        Ring(int score, int worst) { super(m); this.score = score; this.worst = worst; }
        @Override protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight()), k = s * .065f, r = s / 2 - k, x = getWidth() / 2f, y = getHeight() / 2f;
            RectF o = new RectF(x - r, y - r, x + r, y + r);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(k);
            p.setColor(Ui.TRACK);
            c.drawArc(o, 0, 360, false, p);
            p.setColor(level(worst));
            if (score >= 0) c.drawArc(o, -90, Math.max(6f, 3.6f * score), false, p);
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Ui.light);
            p.setTextSize(s * .34f);
            p.setColor(score < 0 ? Ui.TEXT_3 : Ui.TEXT);
            c.drawText(score < 0 ? "--" : "" + score, x, y + s * .12f, p);
        }
    }

    /** voltage on an arc from 11 to 16 V, with the good stretches marked */
    private final class Volts extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float v;
        Volts(float v) { super(m); this.v = v; }
        private float at(float x) { return 150 + 240 * (Math.max(11f, Math.min(16f, x)) - 11f) / 5f; }
        @Override protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight()), k = s * .06f, r = s / 2 - k * 1.6f, x = getWidth() / 2f, y = getHeight() / 2f + k;
            RectF o = new RectF(x - r, y - r, x + r, y + r);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(k);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(Ui.TRACK);
            c.drawArc(o, 150, 240, false, p);
            int col = v < 11.9f || v > 15.5f ? Ui.ACCENT : v < 12.4f || v > 13f && v < 13.2f || v > 15f ? AMBER : GREEN;
            if (v > 0) { p.setColor(col); c.drawArc(o, 150, Math.max(1, at(v) - 150), false, p); }
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Ui.medium);
            p.setTextSize(s * .055f);
            p.setColor(Ui.TEXT_2);
            for (int i = 11; i <= 16; i++) { double a = Math.toRadians(at(i)); float q = r - k * 1.7f; c.drawText("" + i, x + (float) Math.cos(a) * q, y + (float) Math.sin(a) * q + s * .02f, p); }
            p.setTypeface(Ui.light);
            p.setTextSize(s * .24f);
            p.setColor(v > 0 ? Ui.TEXT : Ui.TEXT_3);
            c.drawText(v > 0 ? String.format(Locale.FRANCE, "%.1f", v) : "--", x, y + s * .09f, p);
            p.setTypeface(Ui.medium);
            p.setTextSize(s * .07f);
            p.setColor(Ui.TEXT_2);
            c.drawText("V", x, y + s * .22f, p);
        }
    }
}
