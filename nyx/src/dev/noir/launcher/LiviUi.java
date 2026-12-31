package dev.noir.launcher;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** What Noir does with LIVI beyond guidance: the shortcut widget, destinations, day and night. */
final class LiviUi {
    static final String[] NIGHT_WHEN = { "Non", "Les phares", "Le soleil", "Mode nuit Nyx" };
    private final MainActivity m;
    private String sent = "";
    private long triedAt;
    private boolean sending, wasLinked;

    LiviUi(MainActivity m) { this.m = m; }

    private String token() { return m.prefs.getString("liviToken", ""); }

    List<Livi.Dest> dests() { return Livi.dests(m.prefs.getString("dests", "[]")); }

    private void saveDests(List<Livi.Dest> l) { m.prefs.edit().putString("dests", Livi.pack(l)).apply(); }

    // ---- orders

    /** A button was touched: id of an action, or d0, d1... for a destination. */
    void press(String id) {
        if (token().isEmpty()) { m.toast("Jeton LIVI à coller dans Réglages > LIVI"); return; }
        String[] order = Livi.order(id);
        if (order == null) {
            Livi.Dest d = dest(id);
            if (d == null) return;
            order = new String[] { "HMI/CurrentPage", Livi.route(d) };
        }
        String[] values = new String[order.length - 1];
        System.arraycopy(order, 1, values, 0, values.length);
        final boolean page = order[0].equals("HMI/CurrentPage");
        Livi.send(token(), order[0], values, m.ui, new Livi.Done() {
            @Override public void done(String error) {
                if (error != null) m.toast(error);
                else if (page && m.resumed) m.openLivi();
            }
        });
    }

    private Livi.Dest dest(String id) {
        if (!id.startsWith("d")) return null;
        List<Livi.Dest> l = dests();
        try {
            int i = Integer.parseInt(id.substring(1));
            return i >= 0 && i < l.size() ? l.get(i) : null;
        } catch (NumberFormatException e) { return null; }
    }

    String label(String id) {
        for (String[] a : Livi.ACTIONS) if (a[0].equals(id)) return a[1];
        Livi.Dest d = dest(id);
        return d == null ? null : d.name;
    }

    /** every button the widget can hold: destinations first */
    private String[][] choices() {
        List<String[]> l = new ArrayList<>();
        List<Livi.Dest> d = dests();
        for (int i = 0; i < d.size(); i++) l.add(new String[] { "d" + i, d.get(i).name });
        for (String[] a : Livi.ACTIONS) l.add(a);
        return l.toArray(new String[0][]);
    }

    /** CarPlay's map (or all of LIVI) in day or night, when what was chosen changes; called every 2 s. */
    void sync() {
        boolean linked = Nav.linked;
        if (linked && !wasLinked) sent = "";      // LIVI started again: tell it again
        wasLinked = linked;
        int when = m.prefs.getInt("cpNight", 0);
        if (when == 0 || token().isEmpty()) { sent = ""; return; }
        boolean night;
        if (when == 1) night = m.headlightOn;
        else if (when == 2) {
            long[] s = m.sunToday();
            long now = System.currentTimeMillis();
            night = s != null && (now < s[0] || now > s[1]);
        } else night = m.night.wanted();
        final String signal = m.prefs.getInt("cpNightAll", 0) == 1 ? "HMI/DayNightMode" : "HMI/Main/Map/DayNightMode";
        final String value = night ? "NIGHT" : "DAY";
        final String key = signal + value;
        if (sending || key.equals(sent) || !linked && System.currentTimeMillis() - triedAt < 15_000) return;
        sending = true;
        triedAt = System.currentTimeMillis();
        Livi.send(token(), signal, new String[] { value }, m.ui, new Livi.Done() {
            @Override public void done(String error) {
                sending = false;
                if (error == null) sent = key;
            }
        });
    }

    // ---- player widget, call and Siri

    /** A control of the player widget: prev, play, next, quieter, louder, eq. */
    void player(String id) {
        if (id.equals("prev") || id.equals("play") || id.equals("next")) { press(id); return; }
        if (token().isEmpty()) { m.toast("Jeton LIVI à coller dans Réglages > LIVI"); return; }
        final LiviMedia.State s = LiviMedia.state;
        String signal, value;
        if (id.equals("eq")) {
            signal = "Media/EqProfile";
            value = nextEq(m.prefs.getString("eqProfiles", ""), s.eq);
            if (value == null) { m.toast("Profils à nommer dans Réglages > LIVI"); return; }
        } else {
            if (s.volume < 0) return;
            signal = "Media/Volume";
            int v = Math.max(0, Math.min(100, s.volume + (id.equals("louder") ? 5 : -5)));
            s.volume = v;
            value = String.valueOf(v);
        }
        Livi.send(token(), signal, new String[] { value }, m.ui, new Livi.Done() {
            @Override public void done(String error) { if (error != null) m.toast(error); }
        });
    }

    /** off, then each name in turn, then off again; null when no name is given */
    static String nextEq(String names, String now) {
        List<String> l = new ArrayList<>();
        for (String n : names.split(",")) if (!n.trim().isEmpty()) l.add(n.trim());
        if (l.isEmpty()) return null;
        int i = l.indexOf(now) + 1;
        return i < l.size() ? l.get(i) : "";
    }

    private View banner;
    private String bannerFor = "";

    /** After every reading of LIVI: the call and Siri banner. */
    void mediaChanged() {
        LiviMedia.State s = LiviMedia.state;
        String what = s.call && m.prefs.getBoolean("callBanner", true) ? "call" : s.siri && m.prefs.getBoolean("siriBanner", false) ? "siri" : "";
        if (what.equals(bannerFor)) return;
        if (banner != null && banner.getParent() != null) ((android.view.ViewGroup) banner.getParent()).removeView(banner);
        banner = null;
        bannerFor = what;
        if (what.isEmpty()) return;
        LinearLayout c = new LinearLayout(m);
        c.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(Ui.MENU_BG);
        bg.setCornerRadius(Ui.r(26));
        bg.setStroke(Math.max(2, Ui.u(2)), Ui.PILL_EDGE);
        c.setBackground(bg);
        c.setClickable(true);
        c.setPadding(Ui.u(30), Ui.u(14), Ui.u(14), Ui.u(14));
        TextView t = Ui.text(m, Ui.medium, 24, Ui.TEXT);
        t.setText(what.equals("call") ? "Appel en cours" : "Siri écoute");
        t.setPadding(0, 0, Ui.u(16), 0);
        c.addView(t);
        if (what.equals("call") && !token().isEmpty()) {
            TextView b = Ui.text(m, Ui.medium, 20, Ui.ON_ACCENT);
            b.setText("Raccrocher");
            b.setBackground(Ui.pill(Ui.ACCENT, 0));
            b.setPadding(Ui.u(24), Ui.u(12), Ui.u(24), Ui.u(12));
            b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { press("reject"); } });
            c.addView(b);
        }
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = Ui.u(26);
        c.setElevation(Ui.u(10));
        ((android.widget.FrameLayout) m.findViewById(android.R.id.content)).addView(c, lp);
        banner = c;
    }

    /** Whether LIVI's music and call signals need reading. */
    /** Music, calls and Siri read from LIVI, over one connection that LIVI writes into. */
    boolean mediaOn() { return m.prefs.getBoolean("liviMedia", true); }

    /** the player is somewhere in Noir */
    private boolean onScreen() {
        if (m.nowScreen.showing() || m.night.showing()) return true;
        for (TileGrid.Tile t : m.tiles) if (t.type.equals("livimedia")) return true;
        return false;
    }

    /** Where the track that LIVI plays is, as the phone told it; -1 unknown. Android's own figure for LIVI is worth nothing: LIVI gives
     *  it none, and Android then counts the time since the last play or pause, up to the length of the track. */
    long at(String title) {
        LiviMedia.State s = LiviMedia.state;
        return mediaOn() && title != null && title.trim().equalsIgnoreCase(s.title.trim()) ? s.at(android.os.SystemClock.elapsedRealtime()) : -1;
    }

    private boolean wantsMedia() {
        // nothing of it can show while another app is in front: LIVI is left alone to play
        if (!m.resumed || !mediaOn()) return false;
        if (m.prefs.getBoolean("callBanner", true) || m.prefs.getBoolean("siriBanner", false)) return true;
        if (onScreen()) return true;
        // the music tile shows where the track is
        return m.mediaTitle != null && m.controller != null && MainActivity.LIVI.equals(m.controller.getPackageName());
    }

    View playerTile(final TileGrid.Tile t) {
        LiviPlayer v = new LiviPlayer(m, t.arg);
        v.setBackground(Ui.card());
        v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) {
            if (m.prefs.getInt("playerTap", 0) == 1) m.openLivi(); else m.nowScreen.show(); } });
        return v;
    }

    void configurePlayer(final TileGrid.Tile t, final Runnable save) {
        m.pickFromList("Musique CarPlay", new String[] { "Contenu et ordre", "Taille du texte", "Couleur" }, new MainActivity.MenuPick() {
            @Override public void pick(int w) {
                if (w == 0) m.extras.multi("Contenu", LiviPlayer.PARTS, LiviPlayer.parts(t.arg), LiviPlayer.PARTS.length, new Extras.Multi() {
                    @Override public void done(List<String> c) {
                        StringBuilder b = new StringBuilder();
                        for (String s : c) b.append(b.length() > 0 ? "," : "").append(s);
                        t.arg = NightSpec.set(t.arg, "p", b.toString());
                        save.run();
                    }
                });
                else if (w == 1) option(t, save, "Taille du texte", "ts", new String[] { "Petit", "Normal", "Grand", "Très grand" }, new int[] { 80, 100, 130, 170 });
                else option(t, save, "Couleur", "c", new String[] { "Thème", "Accent", "Blanc", "Rouge", "Ambre", "Vert", "Bleu", "Violet" },
                        new int[] { -1, -2, 0, 1, 2, 3, 4, 5 });
            }
        });
    }

    // ---- car values to LIVI

    static final String[][] FEED = { { "speed", "Vitesse" }, { "rpm", "Régime moteur" }, { "ext", "Température extérieure" },
            { "fuel", "Carburant" }, { "volts", "Tension batterie" }, { "odo", "Kilométrage" } };

    private void feed() {
        String chosen = m.prefs.getString("liviFeed", "");
        if (chosen.isEmpty() || token().isEmpty() || !Nav.linked || Bench.active) return;
        org.json.JSONObject o = new org.json.JSONObject();
        long now = System.currentTimeMillis();
        try {
            for (String k : chosen.split(",")) {
                if (k.equals("speed") && Car.speed >= 0 && now - Car.speedAt() < 5000) o.put("Vehicle.Speed", Car.speed);
                if (k.equals("rpm") && Car.rpm >= 0 && now - Car.lastRpm < 5000) o.put("Vehicle.Powertrain.CombustionEngine.Speed", Car.rpm);
                if (k.equals("ext") && Esp.linked() && !Float.isNaN(Esp.ext)) o.put("Vehicle.Exterior.AirTemperature", Math.round(Esp.ext * 10) / 10.0);
                if (k.equals("fuel") && MainActivity.tankLive()) o.put("Vehicle.Powertrain.FuelSystem.RelativeLevel", Esp.fuel);
                if (k.equals("volts") && Car.volts() > 0) o.put("Vehicle.LowVoltageBattery.CurrentVoltage", Math.round(Car.volts() * 10) / 10.0);
                if (k.equals("odo") && Esp.km > 0) o.put("Vehicle.TraveledDistance", Esp.km * 1000L);
            }
        } catch (org.json.JSONException ignored) {}
        if (o.length() > 0) Livi.feed(token(), o.toString());
    }

    /** Once a second while Noir is alive. */
    void tick() {
        LiviMedia.want(wantsMedia());
        if (!mediaOn()) { LiviMedia.state = new LiviMedia.State(); LiviMedia.cover = null; mediaChanged(); }
        sync();
        feed();
    }

    // ---- the shortcut widget

    static final String DEFAULT_BUTTONS = "siri,maps,waze,spotify";

    private String buttons(String arg) {
        String b = NightSpec.get(arg, "b", "");
        if (!b.isEmpty()) return b;
        String all = "";
        for (int i = 0; i < Math.min(2, dests().size()); i++) all += "d" + i + ",";
        return all + DEFAULT_BUTTONS;
    }

    View tile(final TileGrid.Tile t, int pw, int ph) {
        List<String> ids = new ArrayList<>();
        for (String id : buttons(t.arg).split(",")) if (label(id) != null) ids.add(id);
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.card());
        box.setPadding(Ui.u(6), Ui.u(6), Ui.u(6), Ui.u(6));
        int n = Math.max(1, ids.size());
        int cols = NightSpec.num(t.arg, "cols", 0);
        if (cols == 0) {   // cells about twice as wide as high
            float best = -1;
            for (int c = 1; c <= n; c++) {
                int r = (n + c - 1) / c;
                float cw = (float) pw / c, ch = (float) ph / r, score = Math.min(cw / 2.2f, ch);
                if (score > best) { best = score; cols = c; }
            }
        }
        int rows = (n + cols - 1) / cols;
        int colour = NightSpec.num(t.arg, "c", -1);
        int ink = colour == -2 ? Ui.ACCENT : colour < 0 || colour >= NightItem.COLOURS.length ? Ui.TEXT : NightItem.COLOURS[colour];
        float size = 20f * NightSpec.num(t.arg, "ts", 100) / 100f;
        int k = 0;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(m);
            for (int c = 0; c < cols; c++, k++) {
                TextView b = Ui.text(m, Ui.medium, size, ink);
                b.setGravity(Gravity.CENTER);
                b.setSingleLine(false);
                b.setMaxLines(2);
                b.setEllipsize(android.text.TextUtils.TruncateAt.END);
                b.setPadding(Ui.u(6), 0, Ui.u(6), 0);
                if (k < ids.size()) {
                    final String id = ids.get(k);
                    b.setText(label(id));
                    b.setBackground(Ui.pressable(Ui.pill(0, Ui.PILL_EDGE), Ui.u(18)));
                    b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { press(id); } });
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
                lp.setMargins(Ui.u(5), Ui.u(5), Ui.u(5), Ui.u(5));
                row.addView(b, lp);
            }
            box.addView(row, new LinearLayout.LayoutParams(-1, 0, 1f));
        }
        return box;
    }

    /** Long press on the widget: which buttons, then how they look. */
    void configure(final TileGrid.Tile t, final Runnable save) {
        m.pickFromList("Raccourcis CarPlay", new String[] { "Boutons et ordre", "Colonnes", "Taille du texte", "Couleur" }, new MainActivity.MenuPick() {
            @Override public void pick(int w) {
                if (w == 0) {
                    String[][] o = choices();
                    m.extras.multi("Boutons", o, buttons(t.arg), o.length, new Extras.Multi() {
                        @Override public void done(List<String> c) {
                            StringBuilder b = new StringBuilder();
                            for (String s : c) b.append(b.length() > 0 ? "," : "").append(s);
                            t.arg = NightSpec.set(t.arg, "b", b.toString());
                            save.run();
                        }
                    });
                } else if (w == 1) option(t, save, "Colonnes", "cols", new String[] { "Auto", "1", "2", "3", "4", "6" }, new int[] { 0, 1, 2, 3, 4, 6 });
                else if (w == 2) option(t, save, "Taille du texte", "ts", new String[] { "Petit", "Normal", "Grand", "Très grand" }, new int[] { 80, 100, 130, 170 });
                else {
                    String[] names = { "Thème", "Accent", "Blanc", "Rouge", "Ambre", "Vert", "Bleu", "Violet" };
                    option(t, save, "Couleur", "c", names, new int[] { -1, -2, 0, 1, 2, 3, 4, 5 });
                }
            }
        });
    }

    private void option(final TileGrid.Tile t, final Runnable save, String title, final String key, String[] names, final int[] values) {
        m.pickFromList(title, names, new MainActivity.MenuPick() {
            @Override public void pick(int w) { t.arg = NightSpec.set(t.arg, key, String.valueOf(values[w])); save.run(); }
        });
    }

    // ---- settings

    void settings() {
        m.section("LIVI");
        m.choiceRow("Jeton", token().isEmpty() ? new String[] { "Coller" } : new String[] { "Coller", "Effacer", "Tester" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                if (w == 0) paste();
                else if (w == 1) { m.prefs.edit().remove("liviToken").apply(); m.fillSettings(); }
                else test();
            }
        });
        note(token().isEmpty() ? "Dans LIVI : Settings > General > Connections > API, créer le jeton puis Copy token." : "Jeton enregistré.");
        final List<Livi.Dest> l = dests();
        for (int i = 0; i < l.size(); i++) {
            final int at = i;
            Livi.Dest d = l.get(i);
            m.choiceRow(d.name + "  ·  " + Livi.APPS[d.app], new String[] { "Modifier", "Supprimer" }, -1, new MainActivity.Choice() {
                @Override public void choose(int w) {
                    if (w == 0) edit(at);
                    else { List<Livi.Dest> x = dests(); x.remove(at); saveDests(x); m.renderTiles(); m.renderDock(); m.fillSettings(); }
                }
            });
        }
        if (l.size() < 8) m.choiceRow("Destination", new String[] { "Ajouter" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { edit(-1); } });
        m.choiceRow("CarPlay en mode nuit avec", NIGHT_WHEN, m.prefs.getInt("cpNight", 0), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("cpNight", w).apply(); m.fillSettings(); } });
        m.choiceRow("Musique et appels lus dans LIVI", new String[] { "Non", "Oui" }, mediaOn() ? 1 : 0, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("liviMedia", w == 1).apply(); m.fillSettings(); } });
        note("Coupé par défaut : la lecture continue de LIVI peut faire saccader le son.");
        reconnect();
        final String eq = m.prefs.getString("eqProfiles", "");
        m.choiceRow("Profils d'égaliseur" + (eq.isEmpty() ? "" : "  ·  " + eq), new String[] { "Écrire" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { eqNames(); } });
        m.choiceRow("Bannière pendant un appel", new String[] { "Oui", "Non" }, m.prefs.getBoolean("callBanner", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("callBanner", w == 0).apply(); m.fillSettings(); } });
        m.choiceRow("Bannière quand Siri écoute", new String[] { "Non", "Oui" }, m.prefs.getBoolean("siriBanner", false) ? 1 : 0, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("siriBanner", w == 1).apply(); m.fillSettings(); } });
        m.choiceRow("Toucher la musique CarPlay ouvre", new String[] { "L'écran En écoute", "LIVI" }, m.prefs.getInt("playerTap", 0), new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putInt("playerTap", w).apply(); m.fillSettings(); } });
        m.choiceRow("Écran En écoute", new String[] { "Régler", "Voir" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                if (w == 1) { m.nowScreen.show(); return; }
                final TileGrid.Tile t = new TileGrid.Tile("livimedia", 0, 0, 1, 1, m.prefs.getString("nowScreen", NowScreen.DEFAULT));
                configurePlayer(t, new Runnable() { @Override public void run() { m.prefs.edit().putString("nowScreen", t.arg).apply(); } });
            }
        });
        m.choiceRow("Pochette en fond d'En écoute", new String[] { "Oui", "Non" }, m.prefs.getBoolean("nowBackdrop", true) ? 0 : 1, new MainActivity.Choice() {
            @Override public void choose(int w) { m.prefs.edit().putBoolean("nowBackdrop", w == 0).apply(); m.fillSettings(); } });
        final String dock = m.prefs.getString("dockLivi", "");
        m.choiceRow("Boutons CarPlay dans le dock", new String[] { "Choisir" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                String[][] o = choices();
                m.extras.multi("Boutons du dock", o, dock, 6, new Extras.Multi() {
                    @Override public void done(List<String> c) {
                        StringBuilder b = new StringBuilder();
                        for (String s : c) b.append(b.length() > 0 ? "," : "").append(s);
                        m.prefs.edit().putString("dockLivi", b.toString()).apply();
                        m.renderDock();
                        m.fillSettings();
                    }
                });
            }
        });
        final String chosen = m.prefs.getString("liviFeed", "");
        int count = chosen.isEmpty() ? 0 : chosen.split(",").length;
        m.choiceRow("Valeurs voiture envoyées à LIVI  ·  " + (count == 0 ? "aucune" : count), new String[] { "Choisir" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                m.extras.multi("Envoyé à LIVI", FEED, chosen, FEED.length, new Extras.Multi() {
                    @Override public void done(List<String> c) {
                        StringBuilder b = new StringBuilder();
                        for (String s : c) b.append(b.length() > 0 ? "," : "").append(s);
                        m.prefs.edit().putString("liviFeed", b.toString()).apply();
                        m.fillSettings();
                    }
                });
            }
        });
        if (m.prefs.getInt("cpNight", 0) > 0)
            m.choiceRow("Ce qui passe en sombre", new String[] { "La carte", "Tout LIVI" }, m.prefs.getInt("cpNightAll", 0), new MainActivity.Choice() {
                @Override public void choose(int w) { m.prefs.edit().putInt("cpNightAll", w).apply(); sent = ""; m.fillSettings(); } });
    }

    /** LIVI started again by itself, see LiviLink */
    private void reconnect() {
        pick("Relancer LIVI au démarrage", "liviStart", 1, new String[] { "Non", "Contact et moteur", "Contact", "Moteur" }, null);
        String[] away = new String[LiviLink.AWAY.length];
        for (int i = 0; i < away.length; i++) away[i] = LiviLink.AWAY[i] == 0 ? "Non" : "Après " + LiviLink.AWAY[i] + " s";
        pick("Relancer LIVI si CarPlay se coupe", "liviAway", 20, away, LiviLink.AWAY);
        pick("Relancer aussi le Bluetooth sans téléphone", "liviBt", 1, new String[] { "Non", "Oui" }, null);
        pick("Après la relance", "liviBack", 1, new String[] { "Rester sur LIVI", "Revenir où j'étais" }, null);
        final boolean there = LiviLink.state != null;
        m.choiceRow("LIVI" + (there ? LiviLink.state.contains(" carplay=1 ") ? "  ·  CarPlay connecté" : "  ·  CarPlay coupé" : ""),
                new String[] { "Redémarrer" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) {
                LiviLink.send(m.prefs, "restart", new LiviLink.Done() {
                    @Override public void done(String s) { m.toast(s == null ? "Script zbt.py à mettre à jour" : "LIVI redémarre"); } });
            }
        });
        if (!there) note("Il faut le nouveau script zbt.py sur le poste.");
        pick("Lancer le script au démarrage du poste", "bootScript", 1, new String[] { "Non", "Oui" }, null);
        m.choiceRow("CarPlay ne démarre pas", new String[] { "Réparer", "Tout relancer" }, -1, new MainActivity.Choice() {
            @Override public void choose(int w) { Repair.ask(m, w == 1); } });
        if (System.currentTimeMillis() - askedAt > 5000) {
            askedAt = System.currentTimeMillis();
            final String before = LiviLink.state;
            LiviLink.send(m.prefs, "", new LiviLink.Done() {
                @Override public void done(String s) {
                    if (shown(before) != shown(s) && m.settingsBody != null && m.settingsBody.isShown()) m.fillSettings(); } });
        }
    }

    private long askedAt;

    private static int shown(String s) { return s == null ? 0 : s.contains(" carplay=1 ") ? 2 : 1; }

    private void pick(String title, final String key, int normal, String[] names, final int[] values) {
        int now = m.prefs.getInt(key, normal), sel = values == null ? now : -1;
        if (values != null) for (int i = 0; i < values.length; i++) if (values[i] == now) sel = i;
        m.choiceRow(title, names, sel, new MainActivity.Choice() {
            @Override public void choose(int w) {
                m.prefs.edit().putInt(key, values == null ? w : values[w]).apply();
                LiviLink.send(m.prefs, "", null);
                m.fillSettings();
            }
        });
    }

    private void note(String text) {
        TextView t = Ui.text(m, Ui.regular, 16, Ui.TEXT_2);
        t.setSingleLine(false);
        t.setText(text);
        t.setPadding(0, Ui.u(8), 0, Ui.u(4));
        m.settingsBody.addView(t);
    }

    private void paste() {
        ClipboardManager c = (ClipboardManager) m.getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData d = c.getPrimaryClip();
        CharSequence s = d == null || d.getItemCount() == 0 ? null : d.getItemAt(0).getText();
        String token = s == null ? "" : s.toString().trim();
        if (!token.matches("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")) { m.toast("Pas de jeton dans le presse-papiers"); return; }
        m.prefs.edit().putString("liviToken", token).apply();
        sent = "";
        m.fillSettings();
    }

    /** a harmless write: ask LIVI for the page it already shows the phone on */
    private void test() {
        Livi.send(token(), "HMI/CurrentPage", new String[] { "/settings" }, m.ui, new Livi.Done() {
            @Override public void done(String error) { m.toast(error == null ? "Le jeton fonctionne" : error); }
        });
    }

    private void edit(final int at) {
        final List<Livi.Dest> l = dests();
        final Livi.Dest d = at < 0 ? new Livi.Dest(l.isEmpty() ? "Maison" : l.size() == 1 ? "Travail" : "", "", 0) : l.get(at);
        LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.u(24), Ui.u(8), Ui.u(24), 0);
        final EditText name = field(col, "Nom", d.name), address = field(col, "Adresse", d.address);
        new AlertDialog.Builder(m, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Destination")
                .setView(col)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface x, int w) {
                        d.name = name.getText().toString().trim();
                        d.address = address.getText().toString().trim();
                        if (d.name.isEmpty() || d.address.isEmpty()) return;
                        m.pickFromList("Ouvrir avec", Livi.APPS, new MainActivity.MenuPick() {
                            @Override public void pick(int app) {
                                d.app = app;
                                if (at < 0) l.add(d);
                                saveDests(l);
                                m.renderTiles();
                                m.fillSettings();
                                m.applyBars();
                            }
                        });
                    }
                }).show();
    }

    private void eqNames() {
        LinearLayout col = new LinearLayout(m);
        col.setPadding(Ui.u(24), Ui.u(8), Ui.u(24), 0);
        final EditText e = field(col, "Noms tels que dans LIVI, séparés par des virgules", m.prefs.getString("eqProfiles", ""));
        new AlertDialog.Builder(m, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Profils d'égaliseur")
                .setView(col)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface x, int w) {
                        m.prefs.edit().putString("eqProfiles", e.getText().toString().trim()).apply();
                        m.fillSettings();
                        m.applyBars();
                    }
                }).show();
    }

    private EditText field(LinearLayout col, String hint, String value) {
        EditText e = new EditText(m);
        e.setSingleLine(true);
        e.setHint(hint);
        e.setText(value);
        col.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }
}
