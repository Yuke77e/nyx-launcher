package dev.noir.launcher;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Night screen: black, a few dim figures, nothing to distract. A touch brings Noir back. */
final class Night {
    static final String[] MODES = { "button", "lights", "sun", "sensor" };
    static final String DEFAULT_VALUES = "speed,clock";
    static final int[] DELAYS = { 10, 30, 60, 180 };
    final MainActivity m;
    private FrameLayout layer;
    private TileGrid grid;
    private View panel;
    private final List<TileGrid.Tile> items = new ArrayList<>();
    private TextView warning;
    private boolean editing;
    private long touchedAt = System.currentTimeMillis();
    /** text colour of the option rows: white on the night screen, the theme's on a home widget */
    private int ink = 0xFFF2F2F2;

    Night(MainActivity m) { this.m = m; }

    boolean showing() { return layer != null; }

    void touched() { touchedAt = System.currentTimeMillis(); }

    /** Should the automatic night screen be available right now? */
    private boolean dark() {
        String mode = m.prefs.getString("nightMode", "button");
        if (mode.equals("lights")) return m.headlightOn;
        if (mode.equals("sensor")) return Esp.lightKnown() ? Esp.dim() : m.headlightOn;
        if (mode.equals("sun")) {
            long[] s = m.sunToday();
            long now = System.currentTimeMillis();
            return s != null && (now < s[0] || now > s[1]);
        }
        return false;
    }

    /** Once a second while Noir is in front. */
    void tick() {
        if (layer != null) {
            // switched on by itself: it leaves with the night
            if (auto && !editing && !dark()) { kept = false; hide(); } else render();
            return;
        }
        if (!dark()) return;
        // never over something the driver is using: only from the home screen, after a while without a touch
        if (!m.atHome()) { touched(); return; }
        if (System.currentTimeMillis() - touchedAt >= m.prefs.getInt("nightDelay", 30) * 1000L) show(true);
    }

    private boolean auto, kept;

    /** Night mode is on, even while another app (LIVI) is in front of it. */
    boolean wanted() { return kept || dark(); }

    void load() {
        items.clear();
        String saved = m.prefs.getString("nightTiles", null);
        if (saved == null) saved = NightSpec.fromValues(m.prefs.getString("nightValues", DEFAULT_VALUES), m.prefs.getBoolean("nightBig", true));
        for (String l : saved.split("\n")) {
            TileGrid.Tile t = l.isEmpty() ? null : TileGrid.Tile.decode(l);
            if (t != null) items.add(t);
        }
    }

    private void save() {
        StringBuilder b = new StringBuilder();
        for (TileGrid.Tile t : items) b.append(t.encode()).append('\n');
        m.prefs.edit().putString("nightTiles", b.toString()).apply();
    }

    void show(boolean byItself) {
        if (layer != null) return;
        auto = byItself;
        kept = true;
        editing = false;
        open();
    }

    /** The same screen with handles: move, resize, delete, add, and a tap for the look of an element. */
    void edit() {
        if (layer != null) hide();
        auto = false;
        editing = true;
        open();
    }

    private void open() {
        load();
        layer = new FrameLayout(m);
        layer.setBackgroundColor(0xFF000000);
        layer.setClickable(true);
        if (!editing) layer.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { touched(); kept = false; hide(); }
        });
        grid = new TileGrid(m);
        grid.editing = editing;
        grid.listener = listener;
        FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(-1, -1);
        gl.setMargins(Ui.u(24), Ui.u(editing ? 84 : 24), Ui.u(24), Ui.u(24));
        layer.addView(grid, gl);
        layer.setClipChildren(false);   // the badges of the editor stick out of the grid
        fill();
        if (editing) layer.addView(bar(), new FrameLayout.LayoutParams(-1, Ui.u(80), Gravity.TOP));
        warning = Ui.text(m, Ui.medium, 24, Ui.RED);
        FrameLayout.LayoutParams wl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        wl.bottomMargin = Ui.u(8);
        layer.addView(warning, wl);
        ((FrameLayout) m.findViewById(android.R.id.content)).addView(layer, new FrameLayout.LayoutParams(-1, -1));
        backlight(!editing && m.prefs.getBoolean("nightBacklight", true) ? 0.05f : -1f);
        render();
    }

    private void fill() {
        grid.removeAllViews();
        for (TileGrid.Tile t : items) grid.addView(element(t), new TileGrid.LP(t));
    }

    /** The player and the shortcuts are the real controls; in the editor they are only drawn. */
    private View element(TileGrid.Tile t) {
        boolean player = t.type.equals("player"), shortcuts = t.type.equals("shortcuts");
        if (editing || !player && !shortcuts) return new NightItem(m, t, editing);
        TileGrid.Tile look = new TileGrid.Tile(t.type, t.x, t.y, t.w, t.h, t.arg);
        // white unless a colour was chosen: the theme's own would not show on black with the light theme
        if (NightSpec.num(look.arg, "c", -1) < 0 && Ui.isLight) look.arg = NightSpec.set(look.arg, "c", "0");
        if (player) return new LiviPlayer(m, look.arg);
        View v = m.livi.tile(look, grid.pxW(t.w) > 0 ? grid.pxW(t.w) : Ui.u(177 * t.w), grid.pxH(t.h) > 0 ? grid.pxH(t.h) : Ui.u(180 * t.h));
        v.setBackground(null);
        return v;
    }

    void hide() {
        if (layer == null) return;
        closePanel();
        if (layer.getParent() != null) ((ViewGroup) layer.getParent()).removeView(layer);
        layer = null;
        grid = null;
        editing = false;
        backlight(m.baseBrightness());
        touched();
    }

    /** Back button: the options of an element first, then the screen. */
    void back() {
        if (panel != null) closePanel(); else { kept = false; hide(); }
    }

    /** -1 = whatever the unit is set to. Some head units ignore this. */
    private void backlight(float level) {
        WindowManager.LayoutParams p = m.getWindow().getAttributes();
        p.screenBrightness = level;
        m.getWindow().setAttributes(p);
    }

    void render() {
        if (layer == null) return;
        for (int i = 0; i < grid.getChildCount(); i++) grid.getChildAt(i).invalidate();
        // an open door matters whatever the hour
        warning.setText(!editing && Car.anyOpen() ? Car.openSummary() : "");
    }

    // ------------------------------------------------------------------ editor

    private final TileGrid.Listener listener = new TileGrid.Listener() {
        @Override public void onGridSized() {}
        @Override public void onCellTapped(int col, int row) { add(col, row); }
        @Override public void onTileTapped(TileGrid.Tile t, View v) { options(t); }
        @Override public void onTileDelete(TileGrid.Tile t) { items.remove(t); save(); fill(); }
        @Override public boolean canPlace(TileGrid.Tile t, int x, int y, int w, int h) {
            if (x < 0 || y < 0 || x + w > TileGrid.COLS || y + h > TileGrid.ROWS) return false;
            for (TileGrid.Tile o : items) if (o != t && o.overlaps(x, y, w, h)) return false;
            return true;
        }
        @Override public int minW(TileGrid.Tile t) { return 1; }
        @Override public int minH(TileGrid.Tile t) { return 1; }
        @Override public void onTileChanged(TileGrid.Tile t) { save(); grid.requestLayout(); render(); }
    };

    /** key, label: everything the night screen can show. */
    private List<String[]> kinds() {
        List<String[]> l = new ArrayList<>();
        l.add(new String[] { "clock", "Heure" });
        l.add(new String[] { "date", "Date" });
        for (String[] x : MainActivity.METRICS) l.add(x);
        l.add(new String[] { "compass", "Boussole" });
        l.add(new String[] { "guide", "Guidage CarPlay" });
        l.add(new String[] { "music", "Morceau en cours" });
        l.add(new String[] { "player", "Musique CarPlay" });
        l.add(new String[] { "shortcuts", "Raccourcis CarPlay" });
        l.add(new String[] { "weather", "Température météo" });
        l.add(new String[] { "text", "Mon texte" });
        return l;
    }

    private String kindName(String type) {
        for (String[] k : kinds()) if (k[0].equals(type)) return k[1];
        return type;
    }

    private interface Picked { void kind(String key); }

    private void pickKind(final Picked cb) {
        final List<String[]> k = kinds();
        String[] names = new String[k.size()];
        for (int i = 0; i < names.length; i++) names[i] = k.get(i)[1];
        m.pickFromList("Éléments à afficher", names, new MainActivity.MenuPick() {
            @Override public void pick(int which) { cb.kind(k.get(which)[0]); }
        });
    }

    /** At the tapped cell, or in the first free one when col is -1. */
    private void add(int col, int row) {
        for (int y = 0; col < 0 && y < TileGrid.ROWS; y++)
            for (int x = 0; x < TileGrid.COLS; x++) if (listener.canPlace(null, x, y, 1, 1)) { col = x; row = y; break; }
        if (col < 0) { m.toast("Plus de place : réduis ou retire un élément"); return; }
        final int cx = col, cy = row;
        pickKind(new Picked() {
            @Override public void kind(String key) {
                // as large as it fits, up to 3 x 2
                int w = 1, h = 1;
                while (w < 3 && listener.canPlace(null, cx, cy, w + 1, h)) w++;
                while (h < 2 && listener.canPlace(null, cx, cy, w, h + 1)) h++;
                TileGrid.Tile t = new TileGrid.Tile(key, cx, cy, w, h, "");
                items.add(t);
                save();
                fill();
                render();
                if (key.equals("text")) editText(t);
            }
        });
    }

    private TextView pill(String text, boolean on, View.OnClickListener l) {
        TextView t = Ui.text(m, Ui.medium, 16, on ? Ui.ON_ACCENT : ink);
        t.setText(text);
        t.setGravity(Gravity.CENTER);
        t.setBackground(on ? Ui.pill(Ui.ACCENT, 0) : Ui.pill(0, ink == 0xFFF2F2F2 ? 0x55FFFFFF : Ui.PILL_EDGE));
        t.setPadding(Ui.u(18), Ui.u(10), Ui.u(18), Ui.u(10));
        t.setOnClickListener(l);
        return t;
    }

    private void addPill(LinearLayout row, String text, boolean on, View.OnClickListener l) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = Ui.u(10);
        row.addView(pill(text, on, l), lp);
    }

    private View bar() {
        LinearLayout row = new LinearLayout(m);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.u(24), Ui.u(10), Ui.u(24), 0);
        TextView h = Ui.text(m, Ui.light, 24, 0xFFF2F2F2);
        h.setText("Mode nuit");
        row.addView(h, new LinearLayout.LayoutParams(0, -2, 1f));
        addPill(row, "+ Ajouter", false, new View.OnClickListener() { @Override public void onClick(View v) { add(-1, -1); } });
        addPill(row, "Modèles", false, new View.OnClickListener() { @Override public void onClick(View v) { presets(); } });
        addPill(row, "Terminer", true, new View.OnClickListener() { @Override public void onClick(View v) { hide(); m.fillSettings(); } });
        return row;
    }

    private void presets() {
        m.pickFromList("Partir d'un modèle (remplace l'écran actuel)", NightSpec.PRESETS, new MainActivity.MenuPick() {
            @Override public void pick(int which) {
                m.prefs.edit().putString("nightTiles", NightSpec.preset(which)).apply();
                load();
                fill();
                render();
            }
        });
    }

    private void closePanel() {
        if (panel == null) return;
        if (panel.getParent() != null) ((ViewGroup) panel.getParent()).removeView(panel);
        panel = null;
    }

    private void editText(final TileGrid.Tile t) {
        final android.widget.EditText e = new android.widget.EditText(m);
        e.setSingleLine(true);
        e.setText(NightSpec.get(t.arg, "x", ""));
        new android.app.AlertDialog.Builder(m, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Texte à afficher")
                .setView(e)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("OK", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        String s = e.getText().toString().trim();
                        t.arg = NightSpec.set(t.arg, "x", s.length() == 0 ? "Texte" : s);
                        save();
                        render();
                        if (panel != null) options(t);
                        m.applyBars();
                    }
                }).show();
    }

    /** One line of choices; values[i] is written under key in the element. */
    private void choice(LinearLayout col, final TileGrid.Tile t, String label, final String key, int def, String[] names, final int[] values) {
        choice(col, t, label, key, def, names, values, new Runnable() { @Override public void run() { save(); render(); options(t); } });
    }

    private void choice(LinearLayout col, final TileGrid.Tile t, String label, final String key, int def, String[] names, final int[] values, final Runnable changed) {
        LinearLayout row = new LinearLayout(m);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.u(8), 0, Ui.u(8));
        TextView h = Ui.text(m, Ui.regular, 19, ink);
        h.setText(label);
        row.addView(h, new LinearLayout.LayoutParams(0, -2, 1f));
        int now = NightSpec.num(t.arg, key, def);
        for (int i = 0; i < names.length; i++) {
            final int value = values[i];
            addPill(row, names[i], now == value, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    t.arg = NightSpec.set(t.arg, key, String.valueOf(value));
                    changed.run();
                }
            });
        }
        col.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    /** What the guidance shows, in which order, and how: for a night element and a home widget alike. */
    private void guideChoices(LinearLayout col, final TileGrid.Tile t, final Runnable changed) {
        LinearLayout row = new LinearLayout(m);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.u(8), 0, Ui.u(8));
        TextView h = Ui.text(m, Ui.regular, 19, ink);
        h.setText("Contenu et ordre");
        row.addView(h, new LinearLayout.LayoutParams(0, -2, 1f));
        addPill(row, "Choisir", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                m.extras.multi("Guidage", GuideArt.PARTS, GuideArt.parts(t.arg), GuideArt.PARTS.length, new Extras.Multi() {
                    @Override public void done(List<String> c) {
                        StringBuilder b = new StringBuilder();
                        for (String s : c) b.append(b.length() > 0 ? "," : "").append(s);
                        t.arg = NightSpec.set(t.arg, "p", b.toString());
                        changed.run();
                    }
                });
            }
        });
        col.addView(row, new LinearLayout.LayoutParams(-1, -2));
        choice(col, t, "Place de la flèche", "pos", 0, new String[] { "Auto", "Gauche", "Haut", "Droite" }, new int[] { 0, 1, 2, 3 }, changed);
        choice(col, t, "Taille de la flèche", "as", 100, new String[] { "Petite", "Moyenne", "Grande" }, new int[] { 60, 80, 100 }, changed);
        String[] names = new String[NightItem.COLOUR_NAMES.length + 1];
        int[] values = new int[names.length];
        names[0] = "Comme le texte"; values[0] = -9;
        for (int i = 1; i < names.length; i++) { names[i] = NightItem.COLOUR_NAMES[i - 1]; values[i] = i - 1; }
        choice(col, t, "Couleur de la flèche", "ac", -9, names, values, changed);
        choice(col, t, "Taille du texte", "ts", 100, new String[] { "Petit", "Normal", "Grand" }, new int[] { 75, 100, 135 }, changed);
    }

    /** Options of a guidance widget on the home screen. */
    void guideOptions(final TileGrid.Tile t, final Runnable saved) {
        final FrameLayout root = (FrameLayout) m.findViewById(android.R.id.content);
        final android.widget.ScrollView sv = new android.widget.ScrollView(m);
        sv.setBackgroundColor(Ui.BG);
        sv.setClickable(true);
        final LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.u(40), Ui.u(18), Ui.u(40), Ui.u(24));
        sv.addView(col);
        t.arg = GuideArt.upgrade(t.arg);
        final Runnable[] fill = new Runnable[1];
        fill[0] = new Runnable() {
            @Override public void run() {
                ink = Ui.TEXT;
                col.removeAllViews();
                LinearLayout head = new LinearLayout(m);
                head.setGravity(Gravity.CENTER_VERTICAL);
                TextView h = Ui.text(m, Ui.light, 32, Ui.TEXT);
                h.setText("Guidage");
                head.addView(h, new LinearLayout.LayoutParams(0, -2, 1f));
                addPill(head, "OK", true, new View.OnClickListener() { @Override public void onClick(View v) { root.removeView(sv); } });
                col.addView(head);
                Runnable changed = new Runnable() { @Override public void run() { saved.run(); fill[0].run(); } };
                guideChoices(col, t, changed);
                choice(col, t, "Couleur du texte", "c", -1, new String[] { "Thème", "Accent", "Blanc", "Rouge", "Ambre", "Vert", "Bleu", "Violet" },
                        new int[] { -1, -2, 0, 1, 2, 3, 4, 5 }, changed);
                choice(col, t, "Épaisseur", "w", 0, new String[] { "Fine", "Normale", "Grasse" }, new int[] { 0, 1, 2 }, changed);
                choice(col, t, "Alignement", "a", 1, new String[] { "Gauche", "Centre", "Droite" }, new int[] { 0, 1, 2 }, changed);
                ink = 0xFFF2F2F2;
            }
        };
        fill[0].run();
        root.addView(sv, new FrameLayout.LayoutParams(-1, -1));
    }

    /** Full-screen options of one element, with the element itself as a preview. */
    private void options(final TileGrid.Tile t) {
        int scroll = panel == null ? 0 : panel.getScrollY();
        closePanel();
        android.widget.ScrollView sv = new android.widget.ScrollView(m);
        sv.setBackgroundColor(0xFF000000);
        sv.setClickable(true);
        LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.u(40), Ui.u(18), Ui.u(40), Ui.u(24));
        LinearLayout head = new LinearLayout(m);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView h = Ui.text(m, Ui.light, 32, 0xFFF2F2F2);
        h.setText(kindName(t.type));
        head.addView(h, new LinearLayout.LayoutParams(0, -2, 1f));
        addPill(head, "Changer d'élément", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                pickKind(new Picked() {
                    @Override public void kind(String key) { t.type = key; save(); fill(); render(); options(t); }
                });
            }
        });
        if (t.type.equals("text")) addPill(head, "Écrire", false, new View.OnClickListener() { @Override public void onClick(View v) { editText(t); } });
        addPill(head, "OK", true, new View.OnClickListener() { @Override public void onClick(View v) { closePanel(); } });
        col.addView(head);
        col.addView(new NightItem(m, t, true), new LinearLayout.LayoutParams(Ui.u(420), Ui.u(170)));

        if (t.type.equals("player") || t.type.equals("shortcuts")) {
            addPill(head, "Régler", false, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Runnable changed = new Runnable() { @Override public void run() { save(); fill(); } };
                    if (t.type.equals("player")) m.livi.configurePlayer(t, changed); else m.livi.configure(t, changed);
                }
            });
            sv.addView(col);
            panel = sv;
            layer.addView(sv, new FrameLayout.LayoutParams(-1, -1));
            return;
        }
        String[] colours = new String[NightItem.COLOUR_NAMES.length + 1];
        int[] cv = new int[colours.length];
        colours[0] = "Général"; cv[0] = -1;
        for (int i = 1; i < colours.length; i++) { colours[i] = NightItem.COLOUR_NAMES[i - 1]; cv[i] = i - 1; }
        choice(col, t, "Couleur", "c", -1, colours, cv);
        choice(col, t, "Luminosité", "l", -1, new String[] { "Générale", "Faible", "Moyenne", "Forte" }, new int[] { -1, 0, 1, 2 });
        choice(col, t, "Épaisseur", "w", 0, new String[] { "Fine", "Normale", "Grasse" }, new int[] { 0, 1, 2 });
        choice(col, t, "Taille dans sa case", "s", 100, new String[] { "Petite", "Moyenne", "Pleine" }, new int[] { 60, 80, 100 });
        if (NightItem.isMetric(t.type)) {
            if (NightItem.scale(t.type) != null) choice(col, t, "Forme", "g", 0, new String[] { "Chiffres", "Cadran", "Barre" }, new int[] { 0, 1, 2 });
            choice(col, t, "Titre au-dessus", "t", 0, new String[] { "Non", "Oui" }, new int[] { 0, 1 });
            choice(col, t, "Unité", "u", 1, new String[] { "Non", "Oui" }, new int[] { 0, 1 });
        }
        if (t.type.equals("guide")) guideChoices(col, t, new Runnable() { @Override public void run() { save(); render(); options(t); } });
        if (t.type.equals("clock")) choice(col, t, "Secondes", "sec", 0, new String[] { "Non", "Oui" }, new int[] { 0, 1 });
        if (!t.type.equals("compass") && !t.type.equals("guide")) choice(col, t, "Alignement", "a", 1, new String[] { "Gauche", "Centre", "Droite" }, new int[] { 0, 1, 2 });
        sv.addView(col);
        panel = sv;
        layer.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        sv.scrollTo(0, scroll);
    }
}
