package dev.noir.launcher;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Alerts, recorded runs, stopwatches, last-trip summary and settings backup: their screens and widgets. */
final class Extras {
    final MainActivity m;
    static final Alerts alerts = new Alerts();
    private static boolean summaryShown;
    static final CarWatch watched = new CarWatch();
    private static boolean watchLoaded;

    /** bulbs, levels, pads and windows, as the car tells them */
    final Esp.Watched carWatch = new Esp.Watched() { @Override public void car(boolean glass, java.util.Set<String> up) {
        if (!watchLoaded) { watchLoaded = true; watched.load(m.prefs.getString("carSaid", "")); }
        long t = android.os.SystemClock.elapsedRealtime();
        CarWatch.Say s;
        if (glass) {
            boolean[] panes = new boolean[4];
            for (int i = 0; i < 4; i++) panes[i] = up.contains(CarWatch.GLASS[i]);
            if (!up.contains("key") && refuel != null) refuel.stop();
            tell(watched.glass(panes, up.contains("key"), m.prefs.getBoolean("glassStop", true)));
            s = watched.rain(Esp.rain() > 0, t);
            if (m.prefs.getBoolean("glassRain", true)) tell(s);
        } else {
            watched.faults(up, t);
            tell(watched.due(t, System.currentTimeMillis(), CarWatch.AGAIN[Math.max(0, Math.min(3, m.prefs.getInt("carAgain", 2)))]));
            if (watched.dirty) { watched.dirty = false; m.prefs.edit().putString("carSaid", watched.save()).apply(); }
        }
    } };

    private static final Starts starts = new Starts();
    private static boolean startsLoaded;
    Starts starts() { if (!startsLoaded) { startsLoaded = true; starts.load(m.prefs.getString("starts", "")); } return starts; }
    final Esp.Started carStart = new Esp.Started() { @Override public void start(String line) {
        long now = System.currentTimeMillis();
        if (!starts().add(line, now)) return;
        m.prefs.edit().putString("starts", starts.save()).apply();
        if (!starts.weak(m.prefs.getFloat("alCrank", 9.5f)) || Math.abs(now - m.prefs.getLong("crankSaid", 0)) < 7 * 86_400_000L) return;
        m.prefs.edit().putLong("crankSaid", now).apply();
        alert("Batterie faible au démarrage", num("%.1f V au plus bas, deux fois de suite", starts.last().low), false);
    } };

    // ---- steering wheel buttons: prefs "wheelKeys"

    private boolean wheelAsk;
    final Esp.Started wheelKey = new Esp.Started() { @Override public void start(String line) {
        final String key = Wheel.key(line);
        if (key == null) return;
        if (wheelAsk && m.resumed) { wheelAsk = false; m.ui.removeCallbacks(wheelStop); wheelPick(key); return; }
        String act = Wheel.load(m.prefs.getString("wheelKeys", "")).get(key);
        if (act != null) wheelRun(act);
    } };
    private final Runnable wheelStop = new Runnable() { @Override public void run() { wheelAsk = false; m.toast("Aucun bouton reçu"); } };

    /** the iPhone link changed: the open page follows */
    final Runnable telChange = new Runnable() { @Override public void run() {
        if ("iPhone".equals(MainActivity.settingsPage) && m.settings != null && m.settings.getVisibility() == View.VISIBLE) m.fillSettings();
    } };

    private void wheelRun(String act) {
        if (act.startsWith("cp:")) { m.livi.press(act.substring(3)); return; }
        if (act.equals("cam")) { if (!Dash.peek()) m.toast("Dashcam coupée dans les réglages"); return; }
        if (act.equals("clip")) { DashClip.button(); return; }
        if (m.resumed) {
            if (act.equals("swap")) m.openLivi(); else if (act.equals("night") && m.night.showing()) m.night.hide(); else wheelAct(act);
        } else m.getApplicationContext().startActivity(new android.content.Intent(m, MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("wheel", act));
    }

    /** Nyx is in front */
    void wheelAct(String act) {
        if (act.equals("dash")) m.dashScreen.show();
        else if (act.equals("night")) m.night.show(false);
        else if (act.equals("car")) m.showCar(true);
        else if (act.equals("now")) m.nowScreen.show();
    }

    private void wheelPick(final String key) {
        final java.util.List<String[]> l = new java.util.ArrayList<>();
        l.add(new String[] { "", "Rien" });
        for (String[] a : Wheel.OWN) l.add(a);
        for (String[] a : Livi.ACTIONS) l.add(new String[] { "cp:" + a[0], "CarPlay : " + a[1] });
        String[] names = new String[l.size()];
        for (int i = 0; i < names.length; i++) names[i] = l.get(i)[1];
        m.pickFromList(Wheel.name(key), names, new MainActivity.MenuPick() { @Override public void pick(int w) {
            java.util.Map<String, String> k = Wheel.load(m.prefs.getString("wheelKeys", ""));
            if (w == 0) k.remove(key); else k.put(key, l.get(w)[0]);
            m.prefs.edit().putString("wheelKeys", Wheel.save(k)).apply();
            m.fillSettings();
        } });
    }

    private void wheelSettings() {
        m.section("Boutons du volant");
        m.choiceRow("Régler un bouton", new String[] { "Appuyer dessus" }, -1, new MainActivity.Choice() { @Override public void choose(int w) {
            if (!Esp.linked()) { m.toast("L'ESP32 n'est pas entendu"); return; }
            wheelAsk = true;
            m.ui.removeCallbacks(wheelStop);
            m.ui.postDelayed(wheelStop, 15_000);
            m.toast("Appuyer sur le bouton du volant, brièvement ou une seconde");
        } });
        for (final java.util.Map.Entry<String, String> e : Wheel.load(m.prefs.getString("wheelKeys", "")).entrySet()) {
            String what = e.getValue();
            for (String[] a : Wheel.OWN) if (a[0].equals(what)) what = a[1];
            for (String[] a : Livi.ACTIONS) if (("cp:" + a[0]).equals(what)) what = "CarPlay : " + a[1];
            m.choiceRow(Wheel.name(e.getKey()), new String[] { what }, -1, new MainActivity.Choice() { @Override public void choose(int w) { wheelPick(e.getKey()); } });
        }
    }

    static final Cold cold = new Cold();
    private static final Forgot forgot = new Forgot();
    private static Refuel refuel;
    private long averageAt;

    /** cold engine, fill-ups, and the average the cluster may show */
    private void engineWatch(long now) {
        long t = android.os.SystemClock.elapsedRealtime();
        int rpm = now - Car.lastRpm < 3000 ? Car.rpm : -1;
        Gauge.cold = cold.limit(Car.water(), t, m.prefs.getInt("coldRpm", 2500), Gauge.RED_FROM);
        if (cold.over(rpm, Gauge.cold, t) && m.prefs.getBoolean("coldBeep", false)) alert("Moteur froid", "Eau à " + Car.water() + " °C", false);
        if (Car.canFresh()) {
            int f = forgot.check(Car.speed, Car.handbrake, Lamps.has(Lamps.LEFT), Lamps.has(Lamps.RIGHT), t, m.prefs.getBoolean("forgotBrake", true), m.prefs.getInt("forgotTurn", 500));
            if (f == Forgot.BRAKE) alert("Frein à main serré", "À desserrer avant de continuer", true);
            else if (f != Forgot.NONE) alert("Clignotant resté allumé", f == Forgot.LEFT ? "À gauche" : "À droite", false);
        }
        if (refuel == null) { refuel = new Refuel(); refuel.ref = m.prefs.getInt("tankRef", -1); refuel.refAt = m.prefs.getLong("tankRefAt", 0); }
        long before = refuel.refAt;
        int rise = refuel.feed(MainActivity.tankLive() ? Esp.fuel : -1, now - Car.speedAt() < 5000 ? Car.speed : -1, t, now);
        if (refuel.dirty) { refuel.dirty = false; m.prefs.edit().putInt("tankRef", refuel.ref).putLong("tankRefAt", refuel.refAt).apply(); }
        if (rise > 0 && m.prefs.getBoolean("fillAuto", true) && m.fills.seen(rise, refuel.ref, before))
            alert("Plein repéré", num("Environ %.0f L, à compléter dans Voiture, Pleins", Tank.litres(rise)), false);
        if (now - averageAt > 10_000 && (m.prefs.getString("idleA", "eau") + m.prefs.getString("idleB", "volt")).contains("conso") && Car.tripL100() > 0) {
            averageAt = now;
            Esp.send(String.format(Locale.US, "conso %.1f", Car.tripL100()));
        }
    }

    private static final String[] IDLE = { "", "eau", "volt", "ext", "auto", "conso" };
    private void engineSettings() {
        m.section("Compteur sans musique");
        idleRow("En grand", "idleA", "eau", "Nyx");
        if (!m.prefs.getString("idleA", "eau").isEmpty()) idleRow("En petit dessous", "idleB", "volt", "Rien");
        m.section("Moteur froid");
        intRow("Zone orange du compte-tours à partir de", "coldRpm", 2500, new int[] { 0, 2000, 2500, 3000 }, 0, " tr/min");
        if (m.prefs.getInt("coldRpm", 2500) > 0) m.choiceRow("Alerte si le régime y reste", new String[] { "Oui", "Non" }, m.prefs.getBoolean("coldBeep", false) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("coldBeep", w == 0).apply(); m.fillSettings(); } });
    }
    private void idleRow(String label, final String pref, String def, String none) {
        m.choiceRow(label, new String[] { none, "Eau", "Batterie", "Dehors", "Autonomie", "Conso du trajet" }, Math.max(0, java.util.Arrays.asList(IDLE).indexOf(m.prefs.getString(pref, def))), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putString(pref, IDLE[w]).apply(); Esp.idle(m.prefs); m.fillSettings(); } });
    }

    private void tell(CarWatch.Say s) {
        if (s == null) return;
        if (s.serious) critical(s.title, s.words); else alert(s.title, s.words, false);
    }

    Extras(MainActivity m) { this.m = m; }

    private File dir() { return new File(m.getFilesDir(), "essais"); }
    private static String date(String pattern, long t) { return new java.text.SimpleDateFormat(pattern, Locale.FRANCE).format(new java.util.Date(t)); }
    private static String cap(String s) { return s.substring(0, 1).toUpperCase(Locale.FRANCE) + s.substring(1); }
    private static String num(String fmt, float v) { return String.format(Locale.FRANCE, fmt, v); }

    void attach() {
        loadRanges();
        Car.chrono.sink = new Chrono.Sink() {
            @Override public void onResult(int which, float seconds, float margin) { chronoResult(which, seconds, margin); }
        };
        if (Car.essai != null || Car.chronoArmed) { m.ui.removeCallbacks(ticker); m.ui.post(ticker); }
    }

    void detach() { m.ui.removeCallbacks(ticker); }

    // ------------------------------------------------------------------ small builders

    private TextView button(String text, boolean main, View.OnClickListener l) {
        TextView t = Ui.text(m, Ui.medium, 16, main ? Ui.ON_ACCENT : Ui.TEXT);
        t.setText(text);
        t.setGravity(Gravity.CENTER);
        t.setBackground(main ? Ui.pill(Ui.ACCENT, 0) : Ui.pill(0, Ui.PILL_EDGE));
        t.setPadding(Ui.u(18), Ui.u(11), Ui.u(18), Ui.u(11));
        if (l != null) t.setOnClickListener(l);
        return t;
    }

    private void buttonState(TextView t, String text, boolean main) {
        t.setText(text);
        t.setTextColor(main ? Ui.ON_ACCENT : Ui.TEXT);
        t.setBackground(main ? Ui.pill(Ui.ACCENT, 0) : Ui.pill(0, Ui.PILL_EDGE));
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

    interface Multi { void done(List<String> chosen); }

    /** Full-screen list: tap to add or remove, the numbers give the order. options = { key, label }. */
    void multi(String title, final String[][] options, String current, final int max, final Multi cb) {
        final List<String> sel = new ArrayList<>();
        for (String k : current.split(",")) for (String[] o : options) if (o[0].equals(k) && !sel.contains(k)) sel.add(k);
        final FrameLayout root = (FrameLayout) m.findViewById(android.R.id.content);
        final FrameLayout layer = new FrameLayout(m);
        Ui.page(layer);
        layer.setClickable(true);
        LinearLayout col = column();
        col.setPadding(Ui.u(40), Ui.u(26), Ui.u(40), 0);
        LinearLayout head = new LinearLayout(m);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tt = column();
        TextView h = Ui.text(m, Ui.light, 34, Ui.TEXT);
        h.setText(title);
        tt.addView(h);
        head.addView(tt, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(button("Annuler", false, new View.OnClickListener() {
            @Override public void onClick(View v) { root.removeView(layer); }
        }));
        TextView ok = button("Valider", true, new View.OnClickListener() {
            @Override public void onClick(View v) { root.removeView(layer); cb.done(sel); }
        });
        LinearLayout.LayoutParams okl = new LinearLayout.LayoutParams(-2, -2);
        okl.leftMargin = Ui.u(12);
        head.addView(ok, okl);
        col.addView(head);
        ScrollView sv = new ScrollView(m);
        final LinearLayout list = column();
        final Runnable[] fill = new Runnable[1];
        fill[0] = new Runnable() {
            @Override public void run() {
                list.removeAllViews();
                for (final String[] o : options) {
                    int pos = sel.indexOf(o[0]);
                    TextView r = Ui.text(m, Ui.regular, 21, pos >= 0 ? Ui.TEXT : Ui.TEXT_2);
                    r.setText((pos >= 0 ? (pos + 1) + ".   " : "○   ") + o[1]);
                    r.setPadding(Ui.u(10), Ui.u(16), Ui.u(10), Ui.u(16));
                    r.setBackground(Ui.pressable(null, Ui.u(12)));
                    r.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            if (!sel.remove(o[0])) { if (sel.size() >= max) sel.remove(sel.size() - 1); sel.add(o[0]); }
                            fill[0].run();
                        }
                    });
                    list.addView(r, new LinearLayout.LayoutParams(-1, -2));
                }
            }
        };
        fill[0].run();
        sv.addView(list);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        layer.addView(col, new FrameLayout.LayoutParams(-1, -1));
        m.cover(layer);
        root.addView(layer, new FrameLayout.LayoutParams(-1, -1));
    }

    private static String join(List<String> a) {
        StringBuilder b = new StringBuilder();
        for (String s : a) { if (b.length() > 0) b.append(','); b.append(s); }
        return b.toString();
    }

    // ------------------------------------------------------------------ alerts

    static final int[] HOT = { 0, 95, 100, 105, 110 };
    static final float[] CHARGE = { 0, 12.5f, 12.8f, 13.0f, 13.2f };
    static final float[] WEAK = { 0, 11.5f, 11.8f, 12.0f, 12.2f };
    static final int[] FROST = { -100, 0, 1, 2, 3, 4 };

    private long watchedAt;
    private View banner;

    void loadThresholds() {
        alerts.hotFrom = m.prefs.getInt("alHot", 105);
        alerts.chargeUnder = m.prefs.getFloat("alCharge", 12.8f);
        alerts.batteryUnder = m.prefs.getFloat("alBattery", 11.8f);
        alerts.frostFrom = m.prefs.getInt("alFrost", 3);
    }

    /** Called with every car value, on screen or behind another app. */
    void watch() {
        long now = System.currentTimeMillis();
        if (now - watchedAt < 900 || Bench.active) return;
        watchedAt = now;
        speedWatch(now);
        engineWatch(now);
        loadThresholds();
        float volts = Car.volts() > 0 ? Car.volts() : now - m.batteryAt < 5000 ? m.batteryV : -1;
        int running = now - Car.lastRpm < 5000 ? (Car.rpm > 400 ? 1 : Car.rpm == 0 ? 0 : -1) : -1;
        if (LiviLink.engine(android.os.SystemClock.elapsedRealtime(), running == 1)) LiviLink.send(m.prefs, "engine", null);
        double ext = Double.NaN;
        if (Esp.linked() && !Float.isNaN(Esp.ext)) ext = Esp.ext;
        else if (m.lastWeather != null && now - m.weatherAt < 2 * 3600_000L) ext = m.lastWeather.temp;
        int a = alerts.check(now, Car.water(), volts, running, ext);
        float[] bar = { Esp.tyre(0), Esp.tyre(1), Esp.tyre(2), Esp.tyre(3) };
        int soft = alerts.tyre(bar, m.prefs.getInt("tyreFront", 22) / 10f, m.prefs.getInt("tyreRear", 24) / 10f);
        if (soft >= 0) critical(XrayParts.NAMES[XrayParts.TYRE + soft] + " dégonflé", num("%.1f bar", bar[soft]));
        if (a == Alerts.HOT) critical("Moteur très chaud", "Liquide de refroidissement à " + Car.water() + " °C");
        else if (a == Alerts.CHARGE) critical("La batterie ne charge pas", num("%.1f V moteur tournant", volts));
        else if (a == Alerts.BATTERY) alert("Batterie faible", num("%.1f V moteur coupé", volts), false);
        else if (a == Alerts.FROST) alert("Risque de verglas", num("%.0f °C dehors", (float) ext), false);
    }

    static final int[] NAV_AT = { 0, 50, 100, 200, 300, 500, 1000 };
    static final int[] NAV_AGAIN = { 0, 30, 50, 100 };
    static final int[] NAV_FOR = { 5, 10, 20, 0 };
    private static final NavLogic.Warn navAgain = new NavLogic.Warn();
    private static final NavLogic.Warn navWarn = new NavLogic.Warn();

    /** A warning when the next maneuver gets close. */
    void navWatch() {
        Nav.State s = Nav.state;
        int at = m.prefs.getInt("navAt", 300);
        boolean first = navWarn.check(s.active, s.code, s.road, s.metres, at);
        boolean again = navAgain.check(s.active, s.code, s.road, s.metres, at > 0 ? m.prefs.getInt("navAgain", 0) : 0);
        if (!first && !again) return;
        if (!m.resumed && !m.prefs.getBoolean("navEverywhere", false)) return;
        if (m.prefs.getBoolean("navSound", true)) tone();
        String what = s.text.isEmpty() ? s.road : s.text;
        show(s.distance, what.isEmpty() ? "Prochaine manœuvre" : what, false);
        int stay = m.prefs.getInt("navFor", 10);
        m.ui.removeCallbacks(dropBanner);
        if (stay > 0) m.ui.postDelayed(dropBanner, stay * 1000L);
    }

    static final int[] LIMITS = { 0, 30, 50, 70, 80, 90, 110, 120, 130, 140 };
    static final int[] REPEATS = { 0, 10, 30 };
    private static final Boot.SpeedWarn speedWarn = new Boot.SpeedWarn();

    private void speedWatch(long now) {
        int v = now - Car.speedAt() < 5000 ? Car.speed : -1;
        int limit = m.prefs.getInt("speedLimit", 0);
        if (speedWarn.check(now, v, limit, m.prefs.getInt("speedRepeat", 0) * 1000L)) speedAlert(v, limit);
    }

    void speedAlert(int v, int limit) {
        tone();
        if (m.prefs.getBoolean("speedBanner", true)) show("Vitesse", v + " km/h, seuil " + limit, true);
    }

    void beep() {
        if (m.prefs.getBoolean("alSound", true)) tone();
    }

    private void tone() {
        try {
            final ToneGenerator g = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90);
            g.startTone(ToneGenerator.TONE_PROP_BEEP2);
            m.ui.postDelayed(new Runnable() { @Override public void run() { g.release(); } }, 800);
        } catch (RuntimeException ignored) {}
    }

    /** overheating, no charge, a flat tyre, a serious fault: shown over CarPlay too when the unit allows it */
    void critical(String title, String detail) {
        beep();
        if (!m.resumed && m.prefs.getBoolean("alOver", true) && Over.show(m, title, detail)) return;
        show(title, detail, true);
    }

    void alert(String title, String detail, boolean serious) {
        beep();
        show(title, detail, serious);
    }

    private void show(String title, String detail, boolean serious) {
        if (!m.resumed) { if (!Over.show(m, title, detail, serious, serious ? 30_000 : 8000)) Toast.makeText(m.getApplicationContext(), title + " : " + detail, Toast.LENGTH_LONG).show(); return; }
        hideBanner();
        LinearLayout c = Over.notice(m, title, detail, serious);
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hideBanner(); }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        ((FrameLayout) m.findViewById(android.R.id.content)).addView(c, lp);
        banner = c;
        Motion.pop(c);
        m.ui.removeCallbacks(dropBanner);
        m.ui.postDelayed(dropBanner, serious ? 30_000 : 12_000);
    }

    private final Runnable dropBanner = new Runnable() { @Override public void run() { hideBanner(); } };

    void hideBanner() {
        if (banner != null && banner.getParent() != null) ((ViewGroup) banner.getParent()).removeView(banner);
        banner = null;
    }

    // ------------------------------------------------------------------ recording and stopwatches

    static final int[] ESSAI_MIN = { 1, 2, 5, 10 };

    private long armedAt;

    private void focus() {
        Obd.focus = Car.essai != null ? Obd.RECORD : Car.chronoArmed ? Obd.SPRINT : Obd.NORMAL;
    }

    void toggleRecording() {
        if (Car.essai == null) {
            if (Bench.active) { m.toast("Arrêter d'abord le banc d'essai"); return; }
            Essai e = new Essai();
            e.start = System.currentTimeMillis();
            Car.essai = e;
            focus();
            Obd.kick();
            if (System.currentTimeMillis() - Obd.lastObd > 10_000) m.toast("OBD non connecté : l'essai attend les valeurs");
        } else {
            Essai e = Car.essai;
            Car.essai = null;
            focus();
            if (e.size() >= 2) {
                try { e.save(dir()); shownRun = e.start; } catch (Exception x) { m.toast("Essai non enregistré : " + x.getMessage()); }
            } else m.toast("Essai vide : rien n'a été reçu de l'OBD");
        }
        m.ui.removeCallbacks(ticker);
        m.ui.post(ticker);
        fillPage();
        fillTiles();
    }

    void toggleChrono() {
        Car.chronoArmed = !Car.chronoArmed;
        Car.chrono.reset();
        armedAt = System.currentTimeMillis();
        focus();
        if (Car.chronoArmed) Obd.kick();
        m.ui.removeCallbacks(ticker);
        m.ui.post(ticker);
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            long now = System.currentTimeMillis();
            if (Car.essai != null && now - Car.essai.start > m.prefs.getInt("essaiMax", 5) * 60_000L) toggleRecording();
            // never left reading the speed alone for ever
            if (Car.chronoArmed && armedAt > 0 && now - armedAt > 10 * 60_000L) toggleChrono();
            renderLive();
            m.ui.removeCallbacks(this);      // toggling from inside has posted it already
            if (Car.essai != null || Car.chronoArmed) m.ui.postDelayed(this, Car.chronoArmed ? 100 : 500);
        }
    };

    static final int[][] DEFAULT_RANGES = { { 0, 100 }, { 80, 120 } };

    void loadRanges() {
        for (int i = 0; i < 2; i++) {
            int a = m.prefs.getInt("chr" + i + "From", DEFAULT_RANGES[i][0]), b = m.prefs.getInt("chr" + i + "To", DEFAULT_RANGES[i][1]);
            if (a != Car.chrono.from[i] || b != Car.chrono.to[i]) Car.chrono.set(i, a, b);
        }
    }

    static String range(int i) { return Car.chrono.from[i] + "-" + Car.chrono.to[i]; }

    /** Pick the start speed then the end speed of one stopwatch. */
    void editRange(final int i, final Runnable after) {
        final String[] a = new String[16];
        for (int k = 0; k < a.length; k++) a[k] = k == 0 ? "Départ arrêté" : "À partir de " + k * 10 + " km/h";
        m.pickFromList("Chrono " + (i + 1) + " : départ", a, new MainActivity.MenuPick() {
            @Override public void pick(int which) {
                final int start = which * 10;
                final List<Integer> ends = new ArrayList<>();
                for (int v = start + 10; v <= 200; v += 10) ends.add(v);
                String[] b = new String[ends.size()];
                for (int k = 0; k < b.length; k++) b[k] = "Jusqu'à " + ends.get(k) + " km/h";
                m.pickFromList("Chrono " + (i + 1) + " : arrivée", b, new MainActivity.MenuPick() {
                    @Override public void pick(int w) {
                        m.prefs.edit().putInt("chr" + i + "From", start).putInt("chr" + i + "To", ends.get(w)).apply();
                        loadRanges();
                        after.run();
                    }
                });
            }
        });
    }

    private JSONObject times() {
        try { return new JSONObject(m.prefs.getString("chrono", "{}")); }
        catch (Exception e) { return new JSONObject(); }
    }

    /** { last, best, margin of the last } of a range, NaN when never timed. */
    private float[] timesOf(String key) {
        JSONArray a = times().optJSONArray(key);
        if (a == null) return new float[] { Float.NaN, Float.NaN, 0 };
        return new float[] { (float) a.optDouble(0), (float) a.optDouble(1), (float) a.optDouble(2) };
    }

    private void chronoResult(int which, float seconds, float margin) {
        if (Bench.active) return;
        try {
            JSONObject o = times();
            String key = range(which);
            JSONArray old = o.optJSONArray(key);
            double best = old == null ? seconds : Math.min(seconds, old.optDouble(1, seconds));
            o.put(key, new JSONArray().put(Math.round(seconds * 10) / 10.0).put(Math.round(best * 10) / 10.0).put(Math.round(margin * 10) / 10.0));
            m.prefs.edit().putString("chrono", o.toString()).apply();
        } catch (Exception ignored) {}
        alert(range(which) + " km/h : " + num("%.1f s", seconds), num("à ± %.1f s près", Math.max(0.1f, margin)), false);
        renderLive();
    }

    // ---- what the stopwatch and recording widgets and the page show

    private final class ChronoCell {
        TextView label, value, note;
        int which;
        void render() {
            float run = Car.chrono.elapsed(which, System.currentTimeMillis());
            float[] t = timesOf(range(which));
            label.setText(range(which) + " km/h");
            if (run >= 0 && Car.chronoArmed) { value.setText(num("%.1f", run)); value.setTextColor(Ui.ACCENT); }
            else { value.setText(Float.isNaN(t[0]) ? "--" : num("%.1f", t[0])); value.setTextColor(Ui.TEXT); }
            note.setText(Float.isNaN(t[1]) ? "secondes" : num("meilleur %.1f s", t[1]));
        }
    }

    private ChronoCell chronoCell(LinearLayout row, int which, float size) {
        ChronoCell c = new ChronoCell();
        c.which = which;
        LinearLayout col = column();
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        c.label = Ui.label(m, "", Ui.TEXT_2);
        Ui.size(c.label, 13);
        col.addView(c.label, new LinearLayout.LayoutParams(-2, -2));
        c.value = Ui.text(m, Ui.light, size, Ui.TEXT);
        col.addView(c.value, below(-2, -2, 4));
        c.note = Ui.text(m, Ui.medium, 13, Ui.TEXT_3);
        col.addView(c.note, below(-2, -2, 2));
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        return c;
    }

    private String chronoButton() { return Car.chronoArmed ? "Arrêter le chrono" : "Armer le chrono"; }

    private String recordButton() {
        if (Car.essai == null) return "Démarrer un essai";
        long s = (System.currentTimeMillis() - Car.essai.start) / 1000;
        return "Arrêter  ·  " + s / 60 + ":" + String.format(Locale.FRANCE, "%02d", s % 60);
    }

    // ------------------------------------------------------------------ car panel tab "Essais"

    private LinearLayout runList;
    private TextView recordBtn, chronoBtn, runTitle, runFigures, compareBtn;
    private final List<ChronoCell> pageCells = new ArrayList<>();
    private final TextView[] chips = new TextView[Essai.N];
    private Curve pageCurve;
    private long shownRun, comparedRun;
    private boolean comparing;

    View buildPage() {
        LinearLayout row = new LinearLayout(m);
        LinearLayout left = column();

        LinearLayout chrono = column();
        chrono.setBackground(Ui.card());
        chrono.setPadding(Ui.u(16), Ui.u(12), Ui.u(16), Ui.u(12));
        LinearLayout cells = new LinearLayout(m);
        pageCells.clear();
        for (int i = 0; i < 2; i++) {
            final int which = i;
            ChronoCell c = chronoCell(cells, i, 40);
            pageCells.add(c);
            ((View) c.label.getParent()).setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { editRange(which, new Runnable() { @Override public void run() { renderLive(); fillTiles(); } }); }
            });
        }
        chrono.addView(cells);
        chronoBtn = button(chronoButton(), false, new View.OnClickListener() {
            @Override public void onClick(View v) { toggleChrono(); renderLive(); }
        });
        chrono.addView(chronoBtn, below(-1, -2, 10));
        left.addView(chrono, new LinearLayout.LayoutParams(-1, -2));

        recordBtn = button(recordButton(), true, new View.OnClickListener() {
            @Override public void onClick(View v) { toggleRecording(); }
        });
        left.addView(recordBtn, below(-1, -2, 12));
        ScrollView sv = new ScrollView(m);
        sv.setVerticalScrollBarEnabled(false);
        runList = column();
        sv.addView(runList, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams svl = new LinearLayout.LayoutParams(-1, 0, 1f);
        svl.topMargin = Ui.u(10);
        left.addView(sv, svl);
        row.addView(left, new LinearLayout.LayoutParams(Ui.u(360), -1));

        LinearLayout det = column();
        det.setBackground(Ui.card());
        det.setPadding(Ui.u(22), Ui.u(14), Ui.u(20), Ui.u(14));
        runTitle = Ui.text(m, Ui.medium, 21, Ui.TEXT);
        det.addView(runTitle);
        LinearLayout cr = new LinearLayout(m);
        for (int i = 0; i < Essai.N; i++) {
            final int which = i;
            chips[i] = button(Essai.NAMES[i], false, new View.OnClickListener() {
                @Override public void onClick(View v) { m.prefs.edit().putInt("essaiShown", which).apply(); fillPage(); }
            });
            Ui.size(chips[i], 14);
            chips[i].setPadding(Ui.u(13), Ui.u(8), Ui.u(13), Ui.u(8));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
            l.rightMargin = Ui.u(7);
            cr.addView(chips[i], l);
        }
        det.addView(cr, below(-2, -2, 10));
        pageCurve = new Curve(m);
        pageCurve.empty = "Démarrer un essai, moteur tournant et OBD connecté";
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, 0, 1f);
        cl.topMargin = Ui.u(8);
        det.addView(pageCurve, cl);
        runFigures = Ui.text(m, Ui.medium, 16, Ui.TEXT_2);
        runFigures.setSingleLine(false);
        det.addView(runFigures, below(-1, -2, 8));
        LinearLayout acts = new LinearLayout(m);
        compareBtn = button("Comparer", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                comparing = !comparing;
                comparedRun = 0;
                if (comparing) {
                    for (long s : Essai.list(dir())) if (s < shownRun) { comparedRun = s; break; }
                    if (comparedRun == 0) for (long s : Essai.list(dir())) if (s != shownRun) { comparedRun = s; break; }
                    if (comparedRun == 0) { comparing = false; m.toast("Il faut deux essais"); }
                }
                fillPage();
            }
        });
        acts.addView(compareBtn);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2);
        al.leftMargin = Ui.u(10);
        acts.addView(button("Exporter CSV", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Essai e = Essai.load(dir(), shownRun);
                if (e == null) { m.toast("Aucun essai"); return; }
                export("noir-essai-" + date("yyyy-MM-dd-HHmm", e.start) + ".csv", "text/csv", e.csv());
            }
        }), al);
        LinearLayout.LayoutParams dl2 = new LinearLayout.LayoutParams(-2, -2);
        dl2.leftMargin = Ui.u(10);
        acts.addView(button("Supprimer", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!Essai.file(dir(), shownRun).exists()) return;
                confirm("Supprimer l'essai du " + date("d MMM à HH:mm", shownRun) + " ?", new Runnable() {
                    @Override public void run() { Essai.file(dir(), shownRun).delete(); shownRun = 0; comparing = false; fillPage(); fillTiles(); }
                });
            }
        }), dl2);
        det.addView(acts, below(-2, -2, 10));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, -1, 1f);
        dl.leftMargin = Ui.u(14);
        row.addView(det, dl);
        return row;
    }

    void fillPage() {
        if (runList == null) return;
        final List<Long> all = Essai.list(dir());
        if (!all.contains(shownRun)) shownRun = all.isEmpty() ? 0 : all.get(0);
        if (comparing && (!all.contains(comparedRun) || comparedRun == shownRun)) { comparing = false; comparedRun = 0; }
        runList.removeAllViews();
        for (final long s : all) {
            TextView r = Ui.text(m, Ui.medium, 17, s == shownRun ? Ui.TEXT : Ui.TEXT_2);
            r.setText(cap(date("EEE d MMM, HH:mm", s)) + (comparing && s == comparedRun ? "   (comparé)" : ""));
            r.setPadding(Ui.u(18), Ui.u(12), Ui.u(14), Ui.u(12));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setCornerRadius(Ui.r(16));
            g.setColor(s == shownRun ? Ui.SELECTED : Ui.CARD);
            g.setStroke(Math.max(1, Ui.u(1)), Ui.CARD_EDGE);
            r.setBackground(Ui.pressable(g, Ui.u(16)));
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (comparing && s != shownRun) comparedRun = s; else shownRun = s;
                    fillPage();
                }
            });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            rl.bottomMargin = Ui.u(8);
            runList.addView(r, rl);
        }
        buttonState(compareBtn, comparing ? "Fin de la comparaison" : "Comparer", false);
        renderPageCurve();
        renderLive();
    }

    /** The run in progress, or the chosen one. */
    private Essai current() {
        return Car.essai != null ? Car.essai : shownRun != 0 ? Essai.load(dir(), shownRun) : null;
    }

    private Essai pageRun;
    private long pageRunId;

    private void renderPageCurve() {
        int k = Math.max(0, Math.min(Essai.N - 1, m.prefs.getInt("essaiShown", Essai.BOOST)));
        for (int i = 0; i < Essai.N; i++) buttonState(chips[i], Essai.NAMES[i], i == k);
        // a stored run is read from its file once, not at every refresh
        if (Car.essai != null) { pageRun = Car.essai; pageRunId = -1; }
        else if (pageRunId != shownRun) { pageRun = current(); pageRunId = shownRun; }
        Essai a = pageRun, b = comparing && Car.essai == null ? Essai.load(dir(), comparedRun) : null;
        pageCurve.clear();
        if (a == null) { runTitle.setText("Essais"); runFigures.setText("Chaque essai garde régime, turbo, air, vitesse, charge et températures."); return; }
        pageCurve.add(a.times(), a.column(k), Ui.ACCENT, Essai.FMT[k]);
        if (b != null) pageCurve.add(b.times(), b.column(k), Ui.TEXT_2, Essai.FMT[k]);
        runTitle.setText(Car.essai != null ? "Essai en cours" : cap(date("EEEE d MMMM, HH:mm", a.start)));
        String s = figures(a, k);
        if (b != null) s = "Rouge : " + s + "\nGris (" + date("d MMM HH:mm", b.start) + ") : " + figures(b, k);
        if (b != null && Ui.ACCENT != Ui.RED) s = s.replace("Rouge :", "Clair :");
        runFigures.setText(s);
    }

    private static String figures(Essai e, int k) {
        float[] r = e.range(k);
        String d = num("durée %.0f s", e.seconds());
        if (r == null) return d + "   ·   valeur jamais reçue";
        return "min " + num(Essai.FMT[k], r[0]) + "   ·   max " + num(Essai.FMT[k], r[1]) + " " + Essai.UNITS[k] + "   ·   " + d;
    }

    private void renderLive() {
        if (recordBtn != null) {
            recordBtn.setText(recordButton());
            buttonState(chronoBtn, chronoButton(), Car.chronoArmed);
            for (ChronoCell c : pageCells) c.render();
            if (Car.essai != null && m.carTab == 4 && m.carPanel != null && m.carPanel.getVisibility() == View.VISIBLE) renderPageCurve();
        }
        for (ChronoCell c : tileCells) c.render();
        for (int i = 0; i < tileRecord.size(); i++) buttonState(tileRecord.get(i), recordButton(), Car.essai == null);
        for (TextView t : tileChronoBtn) buttonState(t, chronoButton(), Car.chronoArmed);
        if (Car.essai != null) for (int i = 0; i < tileCurves.size(); i++) drawTileCurve(tileCurves.get(i), tileKeys.get(i), Car.essai);
    }

    // ------------------------------------------------------------------ home widgets

    private final List<ChronoCell> tileCells = new ArrayList<>();
    private final List<TextView> tileRecord = new ArrayList<>(), tileChronoBtn = new ArrayList<>();
    private final List<Curve> tileCurves = new ArrayList<>();
    private final List<String> tileKeys = new ArrayList<>();

    void clearTiles() { tileCells.clear(); tileRecord.clear(); tileChronoBtn.clear(); tileCurves.clear(); tileKeys.clear(); }

    private void fillTiles() {
        boolean any = false;
        for (TileGrid.Tile t : m.tiles) any |= t.type.equals("essai") || t.type.equals("chrono") || t.type.equals("lasttrip");
        if (any) m.renderTiles();
    }

    private LinearLayout card(TileGrid.Tile t) {
        LinearLayout c = column();
        c.setBackground(Ui.card());
        int pad = Ui.u(t.h == 1 ? 14 : 20);
        c.setPadding(pad, Ui.u(t.h == 1 ? 10 : 14), pad, Ui.u(t.h == 1 ? 10 : 14));
        return c;
    }

    private void openPage() { m.showCar(true); m.selectCarTab(4); }

    static final String ESSAI_DEFAULT = "boost";

    private void drawTileCurve(Curve c, String keys, Essai e) {
        c.clear();
        if (e == null) return;
        int i = 0;
        for (String k : keys.split(",")) {
            int col = Essai.key(k);
            c.add(e.times(), e.column(col), i++ == 0 ? Ui.ACCENT : Ui.TEXT_2, Essai.FMT[col]);
        }
    }

    View essaiTile(TileGrid.Tile t) {
        LinearLayout c = card(t);
        c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openPage(); } });
        String keys = t.arg.isEmpty() ? ESSAI_DEFAULT : t.arg;
        // the names carry the colour of their curve
        android.text.SpannableStringBuilder title = new android.text.SpannableStringBuilder(Ui.theme.labelCaps() ? "ESSAI" : "Essai");
        int n = 0;
        for (String k : keys.split(",")) {
            title.append("  ·  ");
            int from = title.length();
            title.append(Ui.theme.labelCaps() ? Essai.NAMES[Essai.key(k)].toUpperCase(Locale.FRANCE) : Essai.NAMES[Essai.key(k)]);
            title.setSpan(new android.text.style.ForegroundColorSpan(n++ == 0 ? Ui.ACCENT : Ui.TEXT_2), from, title.length(), 0);
        }
        TextView label = Ui.label(m, "", Ui.TEXT_2);
        label.setAllCaps(false);
        label.setText(title);
        c.addView(label);
        Curve curve = new Curve(m);
        curve.separate = keys.contains(",");
        curve.empty = "Aucun essai";
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, 0, 1f);
        cl.topMargin = Ui.u(6);
        c.addView(curve, cl);
        List<Long> all = Essai.list(dir());
        drawTileCurve(curve, keys, Car.essai != null ? Car.essai : all.isEmpty() ? null : Essai.load(dir(), all.get(0)));
        tileCurves.add(curve);
        tileKeys.add(keys);
        TextView b = button(recordButton(), Car.essai == null, new View.OnClickListener() {
            @Override public void onClick(View v) { toggleRecording(); }
        });
        c.addView(b, below(-1, -2, 8));
        tileRecord.add(b);
        return c;
    }

    View chronoTile(TileGrid.Tile t) {
        LinearLayout c = card(t);
        c.setGravity(Gravity.CENTER);
        c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { openPage(); } });
        LinearLayout cells = new LinearLayout(m);
        String which = t.arg.isEmpty() ? "0,1" : t.arg;
        for (String k : which.split(",")) {
            ChronoCell cell = chronoCell(cells, "1".equals(k) ? 1 : 0, t.h == 1 ? 34 : t.w >= 3 ? 58 : 46);
            if (t.h == 1) cell.note.setVisibility(View.GONE);
            cell.render();
            tileCells.add(cell);
        }
        c.addView(cells, new LinearLayout.LayoutParams(-1, -2));
        TextView b = button(chronoButton(), Car.chronoArmed, new View.OnClickListener() {
            @Override public void onClick(View v) { toggleChrono(); renderLive(); }
        });
        if (t.h == 1) { Ui.size(b, 13); b.setPadding(0, Ui.u(5), 0, Ui.u(5)); }
        c.addView(b, below(-1, -2, t.h == 1 ? 4 : 14));
        tileChronoBtn.add(b);
        return c;
    }

    // ---- last trip

    static final String[][] TRIP_VALUES = {
            { "km", "Distance" }, { "time", "Durée" }, { "avg", "Vitesse moyenne" }, { "max", "Vitesse max" },
            { "fuel", "Conso moyenne" }, { "litres", "Carburant brûlé" }, { "cost", "Coût estimé" }, { "curve", "Courbe de vitesse" } };
    static final String TRIP_DEFAULT = "km,time,avg,fuel,curve";

    /** The newest finished trip in the journal, or null. */
    JSONObject lastTrip() {
        JSONArray j = m.journal();
        for (int i = 0; i < j.length(); i++) {
            JSONObject o = j.optJSONObject(i);
            if (o != null && o.optLong("start") != Car.tripStart) return o;
        }
        return null;
    }

    /** value, unit, label */
    private String[] tripValue(JSONObject o, String k) {
        double km = o.optDouble("km"), fuel = o.optDouble("fuel");
        if (k.equals("cost")) {
            double e = m.fills.cost(fuel);
            return new String[] { e >= 0 ? num("%.2f", (float) e) : "--", "€", "Coût ≈" };
        }
        long ms = o.optLong("ms"), min = ms / 60_000;
        switch (k) {
            case "km": return new String[] { num(km < 100 ? "%.1f" : "%.0f", (float) km), "km", "Distance" };
            case "time": return min >= 60 ? new String[] { min / 60 + ":" + String.format(Locale.FRANCE, "%02d", min % 60), "h", "Durée" }
                    : new String[] { String.valueOf(min), "min", "Durée" };
            case "avg": return new String[] { ms > 60_000 ? String.valueOf(Math.round(km / (ms / 3_600_000.0))) : "--", "km/h", "Moyenne" };
            case "max": return new String[] { String.valueOf(o.optInt("max")), "km/h", "Max" };
            case "fuel": return new String[] { km >= 1 && fuel > 0 ? num("%.1f", (float) (fuel * 100 / km)) : "--", "L/100", "Conso ≈" };
            case "litres": return new String[] { fuel > 0 ? num("%.1f", (float) fuel) : "--", "L", "Carburant ≈" };
        }
        return new String[] { "--", "", k };
    }

    /** Figures in rows of up to three, then the speed curve if chosen. */
    private void tripContent(LinearLayout c, JSONObject o, String keys, float size, int perRow) {
        List<String> figs = new ArrayList<>();
        boolean curve = false;
        for (String k : keys.split(",")) if (k.equals("curve")) curve = true; else if (!k.isEmpty()) figs.add(k);
        LinearLayout row = null;
        for (int i = 0; i < figs.size(); i++) {
            if (i % perRow == 0) { row = new LinearLayout(m); c.addView(row, below(-1, -2, 10)); }
            String[] v = tripValue(o, figs.get(i));
            MainActivity.Stat s = m.stat(v[2], size);
            s.set(v[0], v[1]);
            s.v.setSingleLine(true);
            s.centre();
            row.addView(s.root, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        if (row != null) for (int i = figs.size() % perRow; i > 0 && i < perRow; i++) row.addView(new View(m), new LinearLayout.LayoutParams(0, 1, 1f));
        JSONArray cv = o.optJSONArray("curve");
        if (curve && cv != null && cv.length() > 1) {
            float[] t = new float[cv.length()], v = new float[cv.length()];
            for (int k = 0; k < t.length; k++) { t[k] = k; v[k] = (float) cv.optDouble(k); }
            Curve cu = new Curve(m);
            cu.separate = true;
            cu.add(t, v, Ui.ACCENT, "%.0f");
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, 0, 1f);
            l.topMargin = Ui.u(8);
            c.addView(cu, l);
        }
    }

    View tripTile(TileGrid.Tile t) {
        LinearLayout c = card(t);
        c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { m.showCar(true); m.selectCarTab(3); } });
        JSONObject o = lastTrip();
        c.addView(Ui.label(m, o == null ? "Dernier trajet" : "Trajet · " + date(t.w >= 3 ? "EEE d, HH:mm" : "EEE d", o.optLong("start")), Ui.TEXT_2));
        if (o == null) {
            TextView h = Ui.text(m, Ui.medium, 16, Ui.TEXT_3);
            h.setText("Aucun trajet terminé");
            c.addView(h, below(-2, -2, 10));
            return c;
        }
        String keys = t.arg.isEmpty() ? TRIP_DEFAULT : t.arg;
        if (t.h == 1) keys = keys.replace("curve", "");
        int perRow = t.w >= 4 ? 4 : t.w >= 3 ? 3 : 2;
        if (t.h == 1) {   // one line only: as many figures as the width takes
            StringBuilder b = new StringBuilder();
            int n = 0;
            for (String k : keys.split(",")) if (!k.isEmpty() && n < perRow) { b.append(k).append(','); n++; }
            keys = b.toString();
        }
        tripContent(c, o, keys, t.h == 1 ? 24 : t.w >= 3 ? 30 : 26, perRow);
        return c;
    }

    /** A tap on one of these widgets in edit mode. */
    boolean configure(final TileGrid.Tile t) {
        final Runnable save = new Runnable() { @Override public void run() { m.saveTiles(); m.renderTiles(); } };
        if (t.type.equals("essai")) {
            String[][] o = new String[Essai.N][];
            for (int i = 0; i < Essai.N; i++) o[i] = new String[] { Essai.KEYS[i], Essai.NAMES[i] };
            multi("Courbes du widget Essai", o, t.arg.isEmpty() ? ESSAI_DEFAULT : t.arg, 2, new Multi() {
                @Override public void done(List<String> c) { t.arg = join(c); save.run(); }
            });
        } else if (t.type.equals("guide")) {
            m.night.guideOptions(t, save);
        } else if (t.type.equals("livi")) {
            m.livi.configure(t, save);
        } else if (t.type.equals("livimedia")) {
            m.livi.configurePlayer(t, save);
        } else if (t.type.equals("compass")) {
            multi("Widget Boussole", Compass.PARTS, t.arg.isEmpty() ? Compass.DEFAULT_PARTS : t.arg, Compass.PARTS.length, new Multi() {
                @Override public void done(List<String> c) { t.arg = join(c); save.run(); }
            });
        } else if (t.type.equals("lasttrip")) {
            multi("Widget Dernier trajet", TRIP_VALUES, t.arg.isEmpty() ? TRIP_DEFAULT : t.arg, TRIP_VALUES.length, new Multi() {
                @Override public void done(List<String> c) { t.arg = join(c); save.run(); }
            });
        } else if (t.type.equals("chrono")) {
            m.pickFromList("Widget Chrono", new String[] { "Montrer les deux chronos", "Seulement " + range(0) + " km/h", "Seulement " + range(1) + " km/h",
                    "Changer les vitesses du chrono 1 (" + range(0) + ")", "Changer les vitesses du chrono 2 (" + range(1) + ")" }, new MainActivity.MenuPick() {
                @Override public void pick(int w) {
                    if (w >= 3) editRange(w - 3, save);
                    else { t.arg = w == 0 ? "0,1" : w == 1 ? "0" : "1"; save.run(); }
                }
            });
        } else if (t.type.equals("fills")) {
            multi("Widget Carnet de pleins", Fills.VALUES, t.arg.isEmpty() ? Fills.DEFAULT_VALUES : t.arg, Fills.VALUES.length, new Multi() {
                @Override public void done(List<String> c) { t.arg = join(c); save.run(); }
            });
        } else return false;
        return true;
    }

    // ---- the card shown at start

    private View summary;
    private final Runnable dropSummary = new Runnable() { @Override public void run() { hideSummary(); } };

    void hideSummary() {
        if (summary != null && summary.getParent() != null) ((ViewGroup) summary.getParent()).removeView(summary);
        summary = null;
    }

    /** Once per start of the launcher, and again when a new trip begins. */
    void offerSummary(boolean again) {
        if (again) summaryShown = false;
        if (summaryShown || !m.resumed || !m.prefs.getBoolean("sumOn", true)) return;
        JSONObject o = lastTrip();
        summaryShown = true;
        if (o != null) showSummary(o);
    }

    void showSummary(JSONObject o) {
        hideSummary();
        LinearLayout c = column();
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Ui.MENU_BG);
        bg.setCornerRadius(Ui.r(26));
        bg.setStroke(Math.max(1, Ui.u(1.5f)), Ui.PILL_EDGE);
        c.setBackground(bg);
        c.setPadding(Ui.u(30), Ui.u(20), Ui.u(30), Ui.u(20));
        c.setElevation(Ui.u(12));
        c.addView(Ui.label(m, "Dernier trajet · " + date("EEEE d, HH:mm", o.optLong("start")), Ui.TEXT_2));
        String keys = m.prefs.getString("sumValues", TRIP_DEFAULT);
        int figs = 0;
        for (String k : keys.split(",")) if (!k.isEmpty() && !k.equals("curve")) figs++;
        tripContent(c, o, keys, 34, figs == 4 ? 4 : 3);
        c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { hideSummary(); } });
        boolean curve = keys.contains("curve");
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.u(640), curve ? Ui.u(400) : -2, Gravity.CENTER);
        ((FrameLayout) m.findViewById(android.R.id.content)).addView(c, lp);
        summary = c;
        m.ui.removeCallbacks(dropSummary);
        int sec = m.prefs.getInt("sumSec", 12);
        if (sec > 0) m.ui.postDelayed(dropSummary, sec * 1000L);
    }

    // ------------------------------------------------------------------ exports, backup, settings

    void export(String name, String mime, String text) {
        try {
            Backup.write(m, name, mime, text);
            m.toast(android.os.Build.VERSION.SDK_INT >= 29 ? "Enregistré : Download/Noir/" + name : "Enregistré : " + name);
        } catch (Exception e) { m.toast("Échec : " + e.getMessage()); }
    }

    void exportTrips() {
        JSONArray j = m.journal();
        if (j.length() == 0) { m.toast("Aucun trajet à exporter"); return; }
        StringBuilder sb = new StringBuilder("départ;fin;distance (km);durée (min);moyenne (km/h);max (km/h);carburant estimé (L);L/100 estimés\n");
        for (int i = 0; i < j.length(); i++) {
            JSONObject o = j.optJSONObject(i);
            if (o == null) continue;
            double km = o.optDouble("km"), fuel = o.optDouble("fuel");
            long ms = o.optLong("ms");
            sb.append(date("dd/MM/yyyy HH:mm", o.optLong("start"))).append(';')
                    .append(date("dd/MM/yyyy HH:mm", o.optLong("end"))).append(';')
                    .append(num("%.1f", (float) km)).append(';').append(ms / 60_000).append(';')
                    .append(ms > 60_000 ? String.valueOf(Math.round(km / (ms / 3_600_000.0))) : "").append(';')
                    .append(o.optInt("max")).append(';')
                    .append(fuel > 0 ? num("%.2f", (float) fuel) : "").append(';')
                    .append(km >= 1 && fuel > 0 ? num("%.1f", (float) (fuel * 100 / km)) : "").append('\n');
        }
        export("noir-trajets-" + date("yyyy-MM-dd-HHmm", System.currentTimeMillis()) + ".csv", "text/csv", "\uFEFF" + sb);
    }

    void confirm(String question, final Runnable yes) {
        m.track(new AlertDialog.Builder(m, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setMessage(question)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Oui", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { yes.run(); }
                }).show());
    }

    private void backup(boolean history) {
        try {
            String name = "noir-sauvegarde-" + date("yyyy-MM-dd-HHmm", System.currentTimeMillis()) + ".json";
            Uri u = Backup.write(m, name, "application/json", Backup.pack(m.prefs, history));
            m.prefs.edit().putString("backupUri", u.toString()).apply();
            m.toast("Sauvegardé : Download/Noir/" + name);
        } catch (Exception e) { m.toast("Sauvegarde impossible : " + e.getMessage()); }
    }

    void restore(final Uri u) {
        confirm("Remplacer les réglages actuels par ceux de cette sauvegarde ?", new Runnable() {
            @Override public void run() {
                try (java.io.InputStream in = m.getContentResolver().openInputStream(u)) {
                    Backup.unpack(m.prefs, Backup.read(in));
                    Fills.estimateRenewed(m.prefs);
                    Car.fuelCal = m.prefs.getFloat("fuelCal", 1f);
                    Car.gearK = m.prefs.getFloat("gearK", Car.gearK);
                    m.toast("Réglages restaurés");
                    m.loadTiles();
                    m.recreate();
                } catch (Exception e) { m.toast("Restauration impossible : " + e.getMessage()); }
            }
        });
    }

    private void chooseBackup() {
        for (String action : new String[] { "android.intent.action.OPEN_DOCUMENT", Intent.ACTION_GET_CONTENT }) {
            try {
                m.startActivityForResult(new Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), MainActivity.REQ_RESTORE);
                return;
            } catch (Exception ignored) {}
        }
        m.toast("Ce poste n'a pas de sélecteur de fichiers");
    }

    private static int at(float[] a, float v) {
        for (int i = 0; i < a.length; i++) if (Math.abs(a[i] - v) < 0.01f) return i;
        return -1;
    }

    private static int at(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return -1;
    }

    private void intRow(String label, final String pref, int def, final int[] values, int off, String unit) {
        String[] names = new String[values.length];
        for (int i = 0; i < values.length; i++) names[i] = values[i] == off ? "Non" : values[i] + unit;
        m.choiceRow(label, names, at(values, m.prefs.getInt(pref, def)), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt(pref, values[w]).apply(); loadThresholds(); m.fillSettings(); }
        });
    }

    private void voltRow(String label, final String pref, float def, final float[] values) {
        String[] names = new String[values.length];
        for (int i = 0; i < values.length; i++) names[i] = values[i] == 0 ? "Non" : num("%.1f V", values[i]);
        m.choiceRow(label, names, at(values, m.prefs.getFloat(pref, def)), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putFloat(pref, values[w]).apply(); loadThresholds(); m.fillSettings(); }
        });
    }

    /** The guidance values as they arrive, to photograph or keep when something is missing. */
    private void showRaw() {
        final android.widget.FrameLayout root = (android.widget.FrameLayout) m.findViewById(android.R.id.content);
        final LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        Ui.page(col);
        col.setClickable(true);
        col.setPadding(Ui.u(30), Ui.u(16), Ui.u(30), Ui.u(16));
        LinearLayout head = new LinearLayout(m);
        head.setGravity(Gravity.END);
        final TextView close = Ui.text(m, Ui.medium, 18, Ui.TEXT);
        close.setText("Fermer");
        close.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        close.setPadding(Ui.u(24), Ui.u(12), Ui.u(24), Ui.u(12));
        head.addView(close);
        col.addView(head);
        final TextView text = Ui.text(m, Ui.regular, 16, Ui.TEXT);
        text.setSingleLine(false);
        android.widget.ScrollView sv = new android.widget.ScrollView(m);
        sv.addView(text);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        final Runnable fill = new Runnable() {
            @Override public void run() {
                text.setText(Nav.raw.isEmpty() ? "Rien reçu" : Nav.raw);
                m.ui.postDelayed(this, 1000);
            }
        };
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { m.ui.removeCallbacks(fill); root.removeView(col); }
        });
        root.addView(col, new android.widget.FrameLayout.LayoutParams(-1, -1));
        fill.run();
    }

    void note(String text) {
        TextView t = Ui.text(m, Ui.regular, 16, Ui.TEXT_2);
        t.setText(text);
        t.setPadding(0, Ui.u(8), 0, Ui.u(4));
        m.settingsBody.addView(t);
    }

    private void homeSettings() {
        m.section("Écrans d'accueil");
        m.choiceRow("Widgets de l'accueil", new String[] { "Modifier" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.showSettings(false); m.setEditing(true); } });
        m.choiceRow("Disposition de l'écran affiché", new String[] { "Réinitialiser" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().remove(m.homes.key()).commit(); m.recreate(); } });
        m.choiceRow("Nombre d'écrans", new String[] { "1", "2", "3", "4" }, m.homes.count() - 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("homeCount", w + 1).commit(); Homes.page = 0; m.recreate(); } });
        if (!m.homes.two()) return;
        m.choiceRow("Noms en bas de l'accueil", new String[] { "Non", "Oui" }, m.prefs.getBoolean("homeDots", false) ? 1 : 0, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("homeDots", w == 1).apply(); m.homes.renderDots(); m.fillSettings(); } });
        String[] screens = new String[m.homes.count()];
        for (int i = 0; i < screens.length; i++) screens[i] = m.homes.name(i);
        m.choiceRow("Noms", screens, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { rename(w); } });
        String[] names = new String[Homes.SPEEDS.length];
        for (int i = 0; i < names.length; i++) names[i] = i == 0 ? "Non" : Homes.SPEEDS[i] + " km/h";
        m.choiceRow("Passer tout seul sur « " + m.homes.name(1) + " » au-dessus de", names, at(Homes.SPEEDS, m.prefs.getInt("homeSpeed", 0)), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("homeSpeed", Homes.SPEEDS[w]).apply(); m.fillSettings(); } });
        if (m.prefs.getInt("homeSpeed", 0) > 0)
            m.choiceRow("Revenir après avoir ralenti pendant", new String[] { "10 s", "30 s", "1 min" }, at(Homes.BACK, m.prefs.getInt("homeBack", 30)), new MainActivity.Choice() {
                @Override public void choose(int w) { m.prefs.edit().putInt("homeBack", Homes.BACK[w]).apply(); m.fillSettings(); } });
    }

    private void rename(final int which) {
        final android.widget.EditText e = new android.widget.EditText(m);
        e.setSingleLine(true);
        e.setText(m.homes.name(which));
        e.setSelectAllOnFocus(true);
        m.track(new AlertDialog.Builder(m, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Nom de l'écran " + (which + 1))
                .setView(e)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String t = e.getText().toString().trim();
                        if (t.length() == 0) return;
                        m.prefs.edit().putString("homeName" + which, t.length() > 14 ? t.substring(0, 14) : t).apply();
                        m.homes.renderDots();
                        m.fillSettings();
                        m.applyBars();
                    }
                }).show());
    }

    private void calibrateAlt() {
        if (!Compass.altKnown()) { m.toast("Pas encore de position GPS"); return; }
        final android.widget.EditText e = new android.widget.EditText(m);
        e.setSingleLine(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        e.setText(String.valueOf(Math.round(Compass.rawAlt + m.prefs.getInt("altOffset", -48))));
        e.setSelectAllOnFocus(true);
        m.track(new AlertDialog.Builder(m, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Altitude réelle ici, en mètres")
                .setView(e)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            int real = Integer.parseInt(e.getText().toString().trim());
                            m.prefs.edit().putInt("altOffset", (int) Math.round(real - Compass.rawAlt)).apply();
                            m.renderTiles();
                        } catch (NumberFormatException ignored) {}
                        m.applyBars();
                    }
                }).show());
    }

    private void nightSettings() {
        m.section("Mode nuit");
        final int mode = java.util.Arrays.asList(Night.MODES).indexOf(m.prefs.getString("nightMode", "button"));
        m.choiceRow("Il s'allume", new String[] { "Au bouton", "Phares", "Coucher au lever", "Capteur" }, Math.max(0, mode), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putString("nightMode", Night.MODES[w]).apply(); m.fillSettings(); } });
        if (mode > 0) {
            m.choiceRow("Après", new String[] { "10 s", "30 s", "1 min", "3 min" }, at(Night.DELAYS, m.prefs.getInt("nightDelay", 30)), new MainActivity.Choice() {
                @Override public void choose(int w) { m.prefs.edit().putInt("nightDelay", Night.DELAYS[w]).apply(); m.fillSettings(); } });
        }
        m.choiceRow("Engrenage du dock", new String[] { "Les deux", "Voiture", "Réglages" }, m.prefs.getInt("gearTo", 0), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("gearTo", w).commit(); m.recreate(); } });
        m.choiceRow("Bouton lune dans le dock", new String[] { "Oui", "Non" }, m.prefs.getBoolean("nightDock", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.setPref("nightDock", w == 0); } });
        m.choiceRow("Disposition", new String[] { "Modifier", "Voir" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { if (w == 0) m.night.edit(); else m.night.show(false); }
        });
        m.choiceRow("Couleur", NightItem.COLOUR_NAMES, m.prefs.getInt("nightColour", 0), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("nightColour", w).apply(); m.fillSettings(); } });
        m.choiceRow("Luminosité des chiffres", new String[] { "Faible", "Moyenne", "Forte" }, m.prefs.getInt("nightLevel", 1), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("nightLevel", w).apply(); m.fillSettings(); } });
        m.choiceRow("Baisser aussi le rétroéclairage", new String[] { "Oui", "Non" }, m.prefs.getBoolean("nightBacklight", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("nightBacklight", w == 0).apply(); m.fillSettings(); } });
    }

    private void sensorSettings() {
        m.section("Capteurs pluie et lumière");
        note(Esp.lightKnown() || Esp.rain() >= 0
                ? "Reçu : " + (Esp.lightKnown() ? Esp.dim() ? "sombre" : "jour" : "pas de lumière") + (Esp.rain() < 0 ? "" : ", pluie niveau " + Esp.rain())
                : "Rien reçu : il faut l'ESP32. En attendant, le thème et le mode nuit « Capteur » suivent les phares.");
        m.choiceRow("Baisser l'écran de Nyx quand il fait sombre", new String[] { "Non", "Oui" }, m.prefs.getBoolean("sensorDim", false) ? 1 : 0, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("sensorDim", w == 1).apply(); m.fillSettings(); } });
        if (m.prefs.getBoolean("sensorDim", false)) {
            final int[] levels = { 15, 35, 60 };
            m.choiceRow("Jusqu'à", new String[] { "15 %", "35 %", "60 %" }, at(levels, m.prefs.getInt("sensorLevel", 35)), new MainActivity.Choice() {
                @Override public void choose(int w) { m.prefs.edit().putInt("sensorLevel", levels[w]).apply(); m.fillSettings(); } });
        }
    }

    void settings() {
        sensorSettings();
        engineSettings();
        wheelSettings();
        Tel.settings(m);
        m.section("Alertes");
        intRow("Moteur trop chaud à partir de", "alHot", 105, HOT, 0, " °C");
        voltRow("La batterie ne charge pas sous", "alCharge", 12.8f, CHARGE);
        voltRow("Batterie faible moteur coupé sous", "alBattery", 11.8f, WEAK);
        voltRow("Batterie faible au démarrage sous", "alCrank", 9.5f, new float[] { 0, 9f, 9.5f, 10f });
        m.choiceRow("Frein à main serré en roulant", new String[] { "Oui", "Non" }, m.prefs.getBoolean("forgotBrake", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("forgotBrake", w == 0).apply(); m.fillSettings(); } });
        intRow("Clignotant oublié après", "forgotTurn", 500, new int[] { 0, 300, 500, 1000 }, 0, " m");
        intRow("Verglas à partir de", "alFrost", 3, FROST, -100, " °C");
        m.choiceRow("Ampoules, niveaux et plaquettes", new String[] { "Non", "Chaque semaine", "Chaque jour", "À chaque départ" }, Math.max(0, Math.min(3, m.prefs.getInt("carAgain", 2))), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("carAgain", w).apply(); m.fillSettings(); } });
        m.choiceRow("Vitre ouverte en coupant le contact", new String[] { "Oui", "Non" }, m.prefs.getBoolean("glassStop", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("glassStop", w == 0).apply(); m.fillSettings(); } });
        m.choiceRow("Vitre ouverte quand il pleut", new String[] { "Oui", "Non" }, m.prefs.getBoolean("glassRain", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("glassRain", w == 0).apply(); m.fillSettings(); } });
        Diag.settings(m);
        m.choiceRow("Alertes critiques par-dessus CarPlay" + (Over.allowed(m) ? "" : " (autorisation à donner)"), new String[] { "Oui", "Non" }, m.prefs.getBoolean("alOver", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                m.prefs.edit().putBoolean("alOver", w == 0).apply();
                if (w == 0 && !Over.allowed(m)) m.startup.askOverlay();
                m.fillSettings();
            } });
        m.choiceRow("Son des alertes et du chrono", new String[] { "Oui", "Non" }, m.prefs.getBoolean("alSound", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("alSound", w == 0).apply(); m.fillSettings(); beep(); } });
        m.choiceRow("Exemple d'alerte", new String[] { "Essayer" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                beep();
                String t = "Moteur très chaud", d = "Exemple : liquide de refroidissement à 108 °C";
                if (!m.prefs.getBoolean("alOver", true) || !Over.show(m, t, d)) show(t, d, true);
            } });

        m.section("Guidage CarPlay");
        String[] dist = new String[NAV_AT.length];
        for (int i = 0; i < dist.length; i++) dist[i] = NAV_AT[i] == 0 ? "Non" : NAV_AT[i] + " m";
        m.choiceRow("Alerte avant la manœuvre", dist, at(NAV_AT, m.prefs.getInt("navAt", 300)), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("navAt", NAV_AT[w]).apply(); m.fillSettings(); } });
        if (m.prefs.getInt("navAt", 300) > 0) {
            String[] ag = new String[NAV_AGAIN.length];
            for (int i = 0; i < ag.length; i++) ag[i] = NAV_AGAIN[i] == 0 ? "Non" : NAV_AGAIN[i] + " m";
            m.choiceRow("Rappel juste avant", ag, at(NAV_AGAIN, m.prefs.getInt("navAgain", 0)), new MainActivity.Choice() {
                @Override public void choose(int w) { m.prefs.edit().putInt("navAgain", NAV_AGAIN[w]).apply(); m.fillSettings(); } });
            m.choiceRow("L'alerte reste", new String[] { "5 s", "10 s", "20 s", "Au toucher" }, at(NAV_FOR, m.prefs.getInt("navFor", 10)), new MainActivity.Choice() {
                @Override public void choose(int w) { m.prefs.edit().putInt("navFor", NAV_FOR[w]).apply(); m.fillSettings(); } });
            m.choiceRow("Avec un bip", new String[] { "Oui", "Non" }, m.prefs.getBoolean("navSound", true) ? 0 : 1, new MainActivity.Choice() {
                @Override public void choose(int w) { m.prefs.edit().putBoolean("navSound", w == 0).apply(); m.fillSettings(); } });
            m.choiceRow("Aussi quand une autre appli est à l'écran", new String[] { "Non", "Oui" }, m.prefs.getBoolean("navEverywhere", false) ? 1 : 0, new MainActivity.Choice() {
                @Override public void choose(int w) { m.prefs.edit().putBoolean("navEverywhere", w == 1).apply(); m.fillSettings(); } });
        }
        m.choiceRow("Toucher le widget ouvre", new String[] { "L'écran de guidage", "La carte (LIVI)" }, m.prefs.getInt("navTap", 0), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("navTap", w).apply(); m.fillSettings(); } });
        m.choiceRow("Écran de guidage au départ d'un trajet", new String[] { "Non", "Oui" }, m.prefs.getBoolean("navOpen", false) ? 1 : 0, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("navOpen", w == 1).apply(); m.fillSettings(); } });
        m.choiceRow("Écran de guidage", new String[] { "Régler", "Voir" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                if (w == 1) { m.navScreen.show(); return; }
                final TileGrid.Tile t = new TileGrid.Tile("guide", 0, 0, 1, 1, m.prefs.getString("navScreen", NavScreen.DEFAULT));
                m.night.guideOptions(t, new Runnable() { @Override public void run() { m.prefs.edit().putString("navScreen", t.arg).apply(); } });
            }
        });
        m.choiceRow("Ce que LIVI envoie", new String[] { "Voir" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { showRaw(); } });
        note(Nav.linked ? "LIVI répond." : "LIVI ne répond pas pour l'instant.");

        m.livi.settings();

        m.section("Alerte de vitesse");
        String[] lim = new String[LIMITS.length];
        for (int i = 0; i < lim.length; i++) lim[i] = LIMITS[i] == 0 ? "Non" : String.valueOf(LIMITS[i]);
        m.choiceRow("Bip au-dessus de (km/h)", lim, at(LIMITS, m.prefs.getInt("speedLimit", 0)), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("speedLimit", LIMITS[w]).apply(); m.fillSettings(); } });
        if (m.prefs.getInt("speedLimit", 0) > 0) {
            m.choiceRow("Rebiper", new String[] { "Une seule fois", "Toutes les 10 s", "Toutes les 30 s" }, at(REPEATS, m.prefs.getInt("speedRepeat", 0)), new MainActivity.Choice() {
                @Override public void choose(int w) { m.prefs.edit().putInt("speedRepeat", REPEATS[w]).apply(); m.fillSettings(); } });
            m.choiceRow("Avec le bandeau à l'écran", new String[] { "Oui", "Non" }, m.prefs.getBoolean("speedBanner", true) ? 0 : 1, new MainActivity.Choice() {
                @Override public void choose(int w) { m.prefs.edit().putBoolean("speedBanner", w == 0).apply(); m.fillSettings(); } });
            m.choiceRow("Écouter et voir", new String[] { "Essayer" }, -1, new MainActivity.Choice() {
                @Override public void choose(int w) { int l = m.prefs.getInt("speedLimit", 0); speedAlert(l + 4, l); } });
        }

        m.section("Boussole et altitude");
        m.choiceRow("Altitude", new String[] { "Caler" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { calibrateAlt(); } });

        m.startup.settings();

        m.section("Essais et chrono");
        String[] mins = new String[ESSAI_MIN.length];
        for (int i = 0; i < mins.length; i++) mins[i] = ESSAI_MIN[i] + " min";
        m.choiceRow("Un essai s'arrête tout seul après", mins, at(ESSAI_MIN, m.prefs.getInt("essaiMax", 5)), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("essaiMax", ESSAI_MIN[w]).apply(); m.fillSettings(); } });
        m.choiceRow("Vitesses des chronos", new String[] { range(0) + " km/h", range(1) + " km/h" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { editRange(w, new Runnable() { @Override public void run() { m.fillSettings(); renderLive(); fillTiles(); } }); } });

        m.section("Dernier trajet");
        m.choiceRow("Résumé au démarrage", new String[] { "Oui", "Non" }, m.prefs.getBoolean("sumOn", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("sumOn", w == 0).apply(); m.fillSettings(); } });
        final int[] secs = { 6, 12, 30, 0 };
        m.choiceRow("Le résumé se ferme", new String[] { "6 s", "12 s", "30 s", "Au toucher" }, at(secs, m.prefs.getInt("sumSec", 12)), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("sumSec", secs[w]).apply(); m.fillSettings(); } });
        m.choiceRow("Ce que montre le résumé", new String[] { "Choisir", "Voir" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                if (w == 1) {
                    JSONObject o = lastTrip();
                    if (o == null) m.toast("Aucun trajet terminé"); else showSummary(o);
                } else multi("Résumé au démarrage", TRIP_VALUES, m.prefs.getString("sumValues", TRIP_DEFAULT), TRIP_VALUES.length, new Multi() {
                    @Override public void done(List<String> c) { m.prefs.edit().putString("sumValues", join(c)).apply(); }
                });
            }
        });

        m.section("Carnet de pleins");
        m.choiceRow("Saisie", new String[] { "Le prix payé", "Le prix du litre" }, m.prefs.getBoolean("fillPerLitre", false) ? 1 : 0, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("fillPerLitre", w == 1).apply(); m.fillSettings(); } });
        m.choiceRow("Repérer les pleins avec la jauge", new String[] { "Oui", "Non" }, m.prefs.getBoolean("fillAuto", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("fillAuto", w == 0).apply(); m.fillSettings(); } });
        m.choiceRow("Recaler la conso estimée", new String[] { "Oui", "Non" }, m.prefs.getBoolean("fillCal", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("fillCal", w == 0).apply(); m.fillSettings(); } });

        homeSettings();
        nightSettings();

        m.section("Sauvegarde");
        m.choiceRow("Sauvegarder dans Download/Noir", new String[] { "Réglages seuls", "Avec le journal" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { backup(w == 1); } });
        boolean has = m.prefs.getString("backupUri", null) != null;
        m.choiceRow("Restaurer", has ? new String[] { "Dernière sauvegarde", "Choisir un fichier" } : new String[] { "Choisir un fichier" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                if (has() && w == 0) restore(Uri.parse(m.prefs.getString("backupUri", ""))); else chooseBackup();
            }
            private boolean has() { return m.prefs.getString("backupUri", null) != null; }
        });
    }
}
