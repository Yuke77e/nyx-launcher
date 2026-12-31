package dev.noir.launcher;

import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** The dashcam on the whole screen, its tile and its settings. */
final class DashScreen {
    private final MainActivity m;
    final DashFiles files;
    private FrameLayout layer;
    private DashPane pane;
    private TextView swap;
    private boolean byReverse;

    DashScreen(MainActivity m) { this.m = m; files = new DashFiles(m); }

    /** the back button; true when it closed something */
    boolean back() { if (files.back()) return true; if (layer == null) return false; hide(); return true; }

    boolean showing() { return layer != null; }

    void show() { show(0); }

    /** 0 = the picture, 1 = lines of the road view, 2 = lines and distances of the rear view */
    private void show(int calibrate) {
        hide();
        byReverse = Dash.reversing;
        Dash.seek();
        layer = new FrameLayout(m);
        layer.setBackgroundColor(0xFF000000);
        layer.setClickable(true);
        pane = new DashPane(m, false);
        layer.addView(pane, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout bar = new LinearLayout(m);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        if (calibrate == 2) {
            Dash.placing = true;
            if (!Dash.rear) Dash.show(true);
            pane.over.calibrate = true;
            place();
            button(bar, "Remettre", new Runnable() { @Override public void run() { DashMarks.reset(m.prefs); } });
            button(bar, "Terminé", new Runnable() { @Override public void run() { hide(); m.showSettings(true); m.openPage("Dashcam"); } });
        } else if (calibrate == 1) {
            if (Dash.rear) Dash.show(false);
            pane.over.calibrate = true;
            drag();
            shape();
            button(bar, "Terminé", new Runnable() { @Override public void run() { hide(); } });
        } else {
            swap = button(bar, "", new Runnable() { @Override public void run() { Dash.show(!Dash.rear); label(); } });
            label();
            button(bar, "Photo", new Runnable() { @Override public void run() { DashClip.event(DashClip.BUTTON, DashClip.PHOTO); } });
            button(bar, "Vidéo", new Runnable() { @Override public void run() { DashClip.event(DashClip.BUTTON, DashClip.VIDEO); } });
            button(bar, "Réglages", new Runnable() { @Override public void run() { hide(); m.showSettings(true); m.openPage("Dashcam"); } });
            button(bar, "✕", new Runnable() { @Override public void run() { hide(); } });
        }
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        bl.setMargins(0, 0, Ui.u(20), Ui.u(20));
        layer.addView(bar, bl);
        ((FrameLayout) m.findViewById(android.R.id.content)).addView(layer, new FrameLayout.LayoutParams(-1, -1));
    }

    private void label() { if (swap != null) swap.setText(Dash.rear ? "Avant" : "Arrière"); }

    private TextView button(LinearLayout bar, String s, Runnable r) { return button(m, bar, s, r); }

    static TextView button(MainActivity m, LinearLayout bar, String s, final Runnable r) {
        TextView t = Ui.text(m, Ui.medium, 20, 0xFFF2F2F2);
        t.setText(s);
        t.setBackground(Ui.pill(0xB0000000, 0x66FFFFFF));
        t.setPadding(Ui.u(28), Ui.u(16), Ui.u(28), Ui.u(16));
        t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = Ui.u(12);
        bar.addView(t, lp);
        return t;
    }

    /** the nearest of the three lines follows the finger */
    private void drag() {
        pane.setOnTouchListener(new View.OnTouchListener() {
            int held;
            @Override public boolean onTouch(View v, MotionEvent e) {
                float x = pane.over.fx(e.getX()), y = pane.over.fy(e.getY());
                float hz = m.prefs.getFloat("dashHorizon", .5f), va = m.prefs.getFloat("dashVanish", .5f), bo = m.prefs.getFloat("dashBonnet", .70f);
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    float dh = Math.abs(y - hz), dv = Math.abs(x - va), db = Math.abs(y - bo);
                    held = dv < .05f && dh < .15f ? 2 : dh < db ? 1 : 3;
                }
                if (held == 1) m.prefs.edit().putFloat("dashHorizon", Math.max(.2f, Math.min(bo - .15f, y))).remove("dashTilt").apply();
                if (held == 2) m.prefs.edit().putFloat("dashVanish", Math.max(.25f, Math.min(.75f, x))).apply();
                if (held == 3) m.prefs.edit().putFloat("dashBonnet", Math.max(hz + .15f, Math.min(1, y))).apply();
                return true;
            }
        });
    }

    private static final String[] SHAPE = {"Largeur", "Hauteur caméra", "Caméra à droite", "Pare-chocs", "Angle"};
    private static final String[] KEY = {"dashWidth", "dashHeight", "dashOffset", "dashNose", "dashAngle"};
    private static final int[][] LIMIT = {{173, 1, 140, 220}, {130, 5, 90, 200}, {0, 5, -60, 60}, {180, 10, 80, 300}, {110, 5, 50, 150}};

    /** the car's measures, changed while looking at its shape on the road */
    private void shape() {
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.u(20), Ui.u(10), Ui.u(12), Ui.u(10));
        android.graphics.drawable.GradientDrawable back = new android.graphics.drawable.GradientDrawable();
        back.setColor(0xC0000000);
        back.setCornerRadius(Ui.u(22));
        box.setBackground(back);
        for (int i = 0; i < SHAPE.length; i++) {
            final int k = i;
            LinearLayout row = new LinearLayout(m);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.u(2), 0, Ui.u(2));
            TextView name = Ui.text(m, Ui.medium, 19, 0xFFF2F2F2);
            name.setText(SHAPE[i]);
            row.addView(name, new LinearLayout.LayoutParams(Ui.u(180), -2));
            final TextView value = Ui.text(m, Ui.semibold, 19, 0xFFF2F2F2);
            value.setGravity(Gravity.CENTER);
            value.setText(measure(k));
            for (int way = -1; way <= 1; way += 2) {
                final int by = way * LIMIT[k][1];
                if (way == 1) row.addView(value, new LinearLayout.LayoutParams(Ui.u(96), -2));
                button(row, way < 0 ? "−" : "+", new Runnable() { @Override public void run() {
                    m.prefs.edit().putInt(KEY[k], Math.max(LIMIT[k][2], Math.min(LIMIT[k][3], m.prefs.getInt(KEY[k], LIMIT[k][0]) + by))).apply();
                    value.setText(measure(k));
                } }).setPadding(Ui.u(28), Ui.u(12), Ui.u(28), Ui.u(12));
            }
            box.addView(row);
        }
        TextView help = Ui.text(m, Ui.regular, 17, 0xFFBBBBBB);
        help.setText("Un repère devant chaque roue, à 5 m :");
        box.addView(help);
        TextView more = Ui.text(m, Ui.regular, 17, 0xFFBBBBBB);
        more.setText("les traits verts doivent passer dessus.");
        box.addView(more);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        p.setMargins(0, Ui.u(16), Ui.u(16), 0);
        layer.addView(box, p);
    }

    private String measure(int k) {
        int v = m.prefs.getInt(KEY[k], LIMIT[k][0]);
        return v + (k == 4 ? "°" : " cm");
    }

    /** the lines and the distances of the rear view follow the finger */
    private void place() {
        pane.setOnTouchListener(new View.OnTouchListener() {
            int held = -1;
            @Override public boolean onTouch(View v, MotionEvent e) {
                float x = pane.over.fx(e.getX()), y = pane.over.fy(e.getY());
                DashMarks g = new DashMarks(m.prefs);
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) held = g.grip(x, y, Dash.aspect, Dash.flag("dashMarks", true), Dash.flag("dashGuides", true));
                else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && held >= 0) g.drag(m.prefs, held, x, y);
                return true;
            }
        });
    }

    void hide() {
        Dash.placing = false;
        if (layer == null) return;
        if (layer.getParent() != null) ((ViewGroup) layer.getParent()).removeView(layer);
        layer = null;
        pane = null;
        swap = null;
        if (Dash.running() && Dash.rear && !Dash.reversing) Dash.show(false);
    }

    void reverseDone() { if (byReverse) hide(); else label(); byReverse = false; }

    View tile() {
        FrameLayout f = new FrameLayout(m);
        View live = new DashPane(m, true);
        Ui.framed(live);
        f.addView(live, new FrameLayout.LayoutParams(-1, -1));
        Pane frame = Ui.frame();
        if (frame != null && frame.hold(Ui.u(200), Ui.u(200)) > 0) f.setBackground(Ui.card());
        Ui.roundClip(f, Ui.cardRadius());
        f.setForeground(Ui.edge());
        f.setOnClickListener(new View.OnClickListener() {
            /** a first touch waits for the second for a moment */
            private boolean waiting;
            private final Runnable once = new Runnable() { @Override public void run() {
                waiting = false;
                if (Dash.here) Dash.show(!Dash.rear); else Dash.seek();
            } };
            @Override public void onClick(View v) {
                m.ui.removeCallbacks(once);
                if (!Dash.running()) { m.showSettings(true); m.openPage("Dashcam"); }
                else if (waiting || m.prefs.getInt("dashTap", 0) == 1) { waiting = false; show(); }
                else { waiting = true; m.ui.postDelayed(once, android.view.ViewConfiguration.getDoubleTapTimeout()); }
            } });
        return f;
    }

    // ---------------------------------------------------------------- settings

    private void yesNo(String label, final String key, boolean def, final Runnable then) {
        m.choiceRow(label, new String[]{"Oui", "Non"}, m.prefs.getBoolean(key, def) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean(key, w == 0).apply(); if (then != null) then.run(); m.fillSettings(); } });
    }

    private void numbers(String label, final String key, int def, final int[] values, String[] names, final Runnable then) {
        int now = m.prefs.getInt(key, def), sel = -1;
        for (int i = 0; i < values.length; i++) if (values[i] == now) sel = i;
        m.choiceRow(label, names, sel, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt(key, values[w]).apply(); if (then != null) then.run(); m.fillSettings(); } });
    }

    private void step(String label, final String key, final int def, final int by, final int min, final int max) {
        m.choiceRow(label, new String[]{"−", "+"}, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                m.prefs.edit().putInt(key, Math.max(min, Math.min(max, m.prefs.getInt(key, def) + (w == 0 ? -by : by)))).apply(); m.fillSettings(); } });
    }

    void settings() {
        final Runnable lens = new Runnable() { @Override public void run() { Dash.lensChanged(); } };
        final Runnable floats = new Runnable() { @Override public void run() { DashFloat.resized(); } };
        final android.content.SharedPreferences p = m.prefs;

        m.section("Dashcam");
        yesNo("Dashcam", "dashOn", false, new Runnable() { @Override public void run() { if (p.getBoolean("dashOn", false)) Dash.start(); else Dash.stop(); } });
        final String ssid = p.getString("dashSsid", "");
        m.choiceRow("Wi-Fi de la dashcam", new String[]{ssid.isEmpty() ? "Choisir" : ssid, "Mot de passe"}, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { if (w == 0) network(); else ask("Mot de passe", "dashPass", "12345678"); } });
        if (Dash.running()) {
            numbers("Connexion", "dashJoin", DashWifi.AUTO, new int[]{DashWifi.AUTO, DashWifi.OFTEN, DashWifi.TOUCH}, new String[]{"Toute seule", "Plus rapide", "Au toucher"}, null);
            if (DashWifi.blind(m) && !Dash.here) m.choiceRow("Position nécessaire pour la voir", new String[]{"Autoriser"}, -1, new MainActivity.Choice() {
                @Override public void choose(int w) {
                    if (m.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                        m.requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
                    else try { m.startActivity(new android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)); }
                    catch (RuntimeException e) { m.toast("Activer la position dans les réglages Android"); }
                } });
            DashCam c = Dash.cam;
            String st = Dash.status();
            m.choiceRow("État", new String[]{st.isEmpty() ? "En direct" : st, "Diagnostic"}, -1, new MainActivity.Choice() {
                @Override public void choose(int w) { if (w == 1) report(); else { m.showSettings(false); show(); } } });
            if (c != null && c.lenses.size() > 2) {
                String[] n = new String[Math.min(6, c.lenses.size())];
                int[] v = new int[n.length];
                for (int i = 0; i < n.length; i++) { n[i] = "" + (i + 1); v[i] = i; }
                numbers("Vue avant", "dashFront", 0, v, n, lens);
                numbers("Vue arrière", "dashRear", 1, v, n, lens);
            } else m.choiceRow("Avant et arrière", new String[]{"Normal", "Inversés"}, p.getInt("dashFront", 0) == 0 ? 0 : 1, new MainActivity.Choice() {
                @Override public void choose(int w) { p.edit().putInt("dashFront", w).putInt("dashRear", 1 - w).apply(); Dash.lensChanged(); m.fillSettings(); } });
        }
        if (Dash.running() && Dash.cam != null && Dash.cam.ways().length > 0) {
            final int n = Dash.cam.ways().length, now = p.getInt("dashRearWay", -1);
            m.choiceRow("Caméra arrière : " + (now < 0 ? "à trouver, à l'arrêt" : "méthode " + (now + 1) + " sur " + n), new String[]{"Chercher", "Suivante"}, -1, new MainActivity.Choice() {
                @Override public void choose(int w) {
                    m.showSettings(false);
                    show();
                    if (w == 0) Dash.searchRear();
                    else { p.edit().putInt("dashRearWay", (now + 1) % n).apply(); Dash.show(true); Dash.lensChanged(); }
                    label();
                } });
            String own = p.getString("dashUrl", "");
            m.choiceRow("Flux vidéo : " + (own.isEmpty() ? "auto" : own), new String[]{"Choisir"}, -1, new MainActivity.Choice() { @Override public void choose(int w) { streams(); } });
        }
        final Runnable again = new Runnable() { @Override public void run() { Dash.reopen(); } };
        numbers("Transport de l'image", "dashTransport", 0, new int[]{0, 1, 2}, new String[]{"Auto", "TCP", "UDP"}, again);
        yesNo("Image continue malgré les pertes", "dashGoOn", true, again);
        numbers("Retour automatique à l'avant", "dashBack", 30, new int[]{10, 30, 0}, new String[]{"10 s", "30 s", "Jamais"}, null);
        numbers("Appui sur le widget", "dashTap", 0, new int[]{0, 1}, new String[]{"Autre caméra", "En grand"}, null);
        yesNo("Petite image par-dessus CarPlay", "dashMini", false, floats);
        if (p.getBoolean("dashMini", false)) numbers("Taille de la petite image", "dashMiniSize", 1, new int[]{0, 1, 2}, new String[]{"Petite", "Moyenne", "Grande"}, floats);
        if (!DashFloat.allowed()) m.choiceRow("Autorisation « Superposition »", new String[]{"Autoriser"}, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.startup.askOverlay(); } });

        m.section("Caméra de recul");
        yesNo("Dashcam arrière en marche arrière", "dashReverse", true, null);
        yesNo("Image en miroir", "dashMirror", true, null);
        numbers("Rester après la marche arrière", "dashHold", 3, new int[]{0, 3, 8}, new String[]{"Non", "3 s", "8 s"}, null);
        yesNo("Lignes de guidage", "dashGuides", true, null);
        if (p.getBoolean("dashGuides", true)) {
            step("Largeur en bas : " + p.getInt("dashGuideW", DashMarks.WIDTH) + " %", "dashGuideW", DashMarks.WIDTH, 2, 20, 100);
            step("Largeur en haut : " + p.getInt("dashGuideT", DashMarks.NARROW) + " % du bas", "dashGuideT", DashMarks.NARROW, 2, 10, 100);
            step("Haut des lignes : " + p.getInt("dashGuideH", DashMarks.TOP) + " %", "dashGuideH", DashMarks.TOP, 2, 20, 80);
            step("Bas des lignes : " + (100 - p.getInt("dashGuideB", DashMarks.BOTTOM)) + " %", "dashGuideB", DashMarks.BOTTOM, -2, 60, 100);
            step("Décalage des lignes : " + p.getInt("dashGuideX", 0) + " %", "dashGuideX", 0, 1, -30, 30);
        }
        yesNo("Les lignes suivent le volant" + (Esp.steerKnown() ? "" : " (angle à apprendre dans Voiture)"), "dashBend", true, null);
        if (p.getBoolean("dashBend", true)) step("Courbure : " + p.getInt("dashBendBy", 100) + " %", "dashBendBy", 100, 10, 50, 180);
        yesNo("Repères de distance", "dashMarks", true, null);
        if (p.getBoolean("dashMarks", true)) for (int i = 0; i < 3; i++) {
            final int k = i;
            m.choiceRow("Repère " + (i + 1) + " : " + DashMarks.metres(p.getInt("dashMarkD" + i, DashMarks.METRES[i])), new String[]{"−", "+"}, -1, new MainActivity.Choice() {
                @Override public void choose(int w) { DashMarks.distance(p, k, w == 0 ? -5 : 5); m.fillSettings(); } });
        }
        if (p.getBoolean("dashGuides", true) || p.getBoolean("dashMarks", true)) m.choiceRow("Placer sur l'image", new String[]{"Régler", "Remettre"}, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                if (w == 1) { DashMarks.reset(p); m.fillSettings(); return; }
                if (!Dash.running()) { m.toast("Activer d'abord la dashcam"); return; }
                m.showSettings(false);
                show(2);
            } });
        yesNo("Distances des radars sur l'image", "dashRadar", true, null);
        yesNo("Lire les radars en R et sous 10 km/h", "radarAuto", true, new Runnable() { @Override public void run() { Esp.radarAuto(p.getBoolean("radarAuto", true)); } });
        m.choiceRow("Tester sans la voiture", new String[]{"Essayer"}, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                if (!Dash.running()) { m.toast("Activer d'abord la dashcam"); return; }
                if (!Dash.here) { m.toast("Dashcam absente"); return; }
                m.showSettings(false);
                Dash.reverse(true);
                m.ui.postDelayed(new Runnable() { @Override public void run() { if (!Car.camera) Dash.reverse(false); } }, 8000);
            } });

        m.section("Photos et vidéos");
        m.choiceRow("Déjà prises", new String[]{"Voir"}, -1, new MainActivity.Choice() { @Override public void choose(int w) { files.show(false); } });
        String[] what = {"Non", "Photo", "Vidéo", "Les deux"};
        int[] each = {0, 1, 2, 3};
        numbers("Freinage d'urgence", "dashOnBrake", 2, each, what, null);
        if (p.getInt("dashOnBrake", 2) > 0) numbers("Force du freinage", "dashForce", 1, new int[]{0, 1, 2}, new String[]{"Moyenne", "Forte", "Très forte"}, null);
        numbers("Alerte de collision", "dashOnCrash", 2, each, what, null);
        numbers("Alerte piéton et vélo", "dashOnPerson", 2, each, what, null);
        numbers("Autres alertes", "dashOnOther", 0, each, what, null);
        yesNo("Bouton par-dessus CarPlay", "dashKey", false, floats);
        if (p.getBoolean("dashKey", false)) numbers("Ce bouton prend", "dashOnButton", 3, new int[]{1, 2, 3}, new String[]{"Photo", "Vidéo", "Les deux"}, null);
        numbers("Vidéo : avant l'événement", "dashBefore", 10, new int[]{5, 10, 20, 30}, new String[]{"5 s", "10 s", "20 s", "30 s"}, null);
        numbers("Vidéo : après", "dashAfter", 10, new int[]{5, 10, 20, 30}, new String[]{"5 s", "10 s", "20 s", "30 s"}, null);
        numbers("Place pour les prises automatiques", "dashRoom", 1000, new int[]{500, 1000, 2000, 5000}, new String[]{"500 Mo", "1 Go", "2 Go", "5 Go"}, null);

        m.section("Aide à la conduite");
        yesNo("Analyse de la route", "dashAdas", true, null);
        if (p.getBoolean("dashAdas", true)) {
            numbers("Alerte de collision", "dashCrash", 2, new int[]{0, 1, 2, 3}, new String[]{"Non", "Tardive", "Normale", "Précoce"}, null);
            yesNo("Alerte piéton et vélo", "dashPerson", true, null);
            numbers("Distance trop courte (dès 50 km/h)", "dashGap", 9, new int[]{0, 6, 9, 13, 20}, new String[]{"Non", "0,6 s", "0,9 s", "1,3 s", "2 s"}, null);
            numbers("Sortie de voie", "dashLane", 60, new int[]{0, 50, 60, 80}, new String[]{"Non", "Dès 50", "Dès 60", "Dès 80 km/h"}, null);
            yesNo("La voiture devant redémarre", "dashGo", true, null);
            yesNo("Son des alertes", "dashSound", true, null);
            yesNo("Alertes par-dessus CarPlay", "dashOver", true, null);
            yesNo("Dessiner les lignes de la voie", "dashLines", true, null);
            numbers("Encadrer", "dashBoxes", 1, new int[]{0, 1, 2}, new String[]{"Rien", "Devant moi", "Tout"}, null);
            yesNo("Détection au loin (plus de calcul)", "dashFar", true, null);
            yesNo("Horizon ajusté en roulant", "dashAuto", true, null);
            yesNo("Photographier chaque alerte", "dashJournal", true, null);
            m.choiceRow("Journal des alertes", new String[]{"Voir"}, -1, new MainActivity.Choice() { @Override public void choose(int w) { files.show(true); } });
            m.choiceRow("Gabarit et calibrage", new String[]{"Régler", "Remettre"}, -1, new MainActivity.Choice() {
                @Override public void choose(int w) {
                    if (w == 1) { for (String k : new String[]{"dashHorizon", "dashVanish", "dashBonnet", "dashWidth", "dashHeight", "dashOffset", "dashNose", "dashAngle", "dashTilt", "dashAuto"}) p.edit().remove(k).apply(); m.fillSettings(); return; }
                    m.showSettings(false); show(1); } });
        }
    }

    private void streams() {
        m.toast("Recherche des flux…");
        new Thread("dash-streams") { @Override public void run() {
            final List<String> l = Dash.streams();
            m.ui.post(new Runnable() { @Override public void run() {
                if (m.isFinishing()) return;
                if (l.isEmpty()) { m.toast("Aucun flux trouvé"); return; }
                List<String> n = new ArrayList<String>(l);
                n.add(0, "Auto");
                m.pickFromList("Flux vidéo", n.toArray(new String[0]), new MainActivity.MenuPick() {
                    @Override public void pick(int w) {
                        m.prefs.edit().putString("dashUrl", w == 0 ? "" : l.get(w - 1).split(" ")[0]).apply();
                        Dash.reopen();
                        m.fillSettings();
                    } });
            } });
        } }.start();
    }

    private void network() {
        final List<String> l = Dash.wifiAround();
        if (l.isEmpty()) { m.toast("Aucun réseau vu, réessaie dans quelques secondes"); return; }
        List<String> names = new ArrayList<String>(l);
        names.add("Écrire le nom");
        m.pickFromList("Wi-Fi de la dashcam", names.toArray(new String[0]), new MainActivity.MenuPick() {
            @Override public void pick(int w) {
                if (w >= l.size()) { ask("Nom du réseau", "dashSsid", ""); return; }
                m.prefs.edit().putString("dashSsid", l.get(w)).apply();
                Dash.restart();
                m.fillSettings();
            } });
    }

    private void ask(String title, final String key, String def) {
        final android.widget.EditText e = new android.widget.EditText(m);
        e.setSingleLine(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        e.setText(m.prefs.getString(key, def));
        android.app.AlertDialog d = new android.app.AlertDialog.Builder(m, android.R.style.Theme_Material_Dialog_Alert).setTitle(title).setView(e)
                .setPositiveButton("OK", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface x, int w) {
                        m.prefs.edit().putString(key, e.getText().toString().trim()).apply();
                        Dash.restart();
                        m.fillSettings();
                    } }).setNegativeButton("Annuler", null).create();
        m.track(d);
        d.show();
    }

    private void report() {
        String all = Dash.report();
        try {
            java.io.File f = new java.io.File(m.getExternalFilesDir(null), "dashcam.txt");
            java.io.FileOutputStream o = new java.io.FileOutputStream(f);
            o.write(all.getBytes("UTF-8"));
            o.close();
        } catch (Exception ignored) { }
        final FrameLayout f = new FrameLayout(m);
        f.setBackgroundColor(0xFF000000);
        f.setClickable(true);
        TextView t = Ui.text(m, Ui.regular, 15, 0xFFDDDDDD);
        t.setSingleLine(false);
        t.setEllipsize(null);
        t.setText(all);
        t.setPadding(Ui.u(24), Ui.u(20), Ui.u(24), Ui.u(90));
        ScrollView s = new ScrollView(m);
        s.addView(t);
        f.addView(s, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout bar = new LinearLayout(m);
        button(bar, "✕", new Runnable() { @Override public void run() { ((ViewGroup) f.getParent()).removeView(f); } });
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        bl.setMargins(0, 0, Ui.u(20), Ui.u(20));
        f.addView(bar, bl);
        ((FrameLayout) m.findViewById(android.R.id.content)).addView(f, new FrameLayout.LayoutParams(-1, -1));
    }
}
