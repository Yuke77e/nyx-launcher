package dev.noir.launcher;

import android.content.Context;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The look of one tile of the home screens: size of its content, colour, card. Saved in the tile's own "look" field,
 * apart from what it shows. Also the "Grand affichage" tile: one figure, the time, the date or a text, filling it.
 */
final class HomeLook {
    static final int[] SIZES = { 75, 90, 100, 115 };
    static final String[] SIZE_NAMES = { "Très petit", "Petit", "Normal", "Grand" };
    static final String[] CARD_NAMES = { "Comme les autres", "Contour", "Pleine", "Teintée", "Sans" };

    final MainActivity m;

    HomeLook(MainActivity m) { this.m = m; }

    private static int size(TileGrid.Tile t) { return NightSpec.num(t.look, "s", 100); }
    private static int colour(TileGrid.Tile t) { return Math.max(0, Math.min(NightItem.COLOURS.length - 1, NightSpec.num(t.look, "c", 0))); }
    private static int card(TileGrid.Tile t) { return Math.max(0, Math.min(CARD_NAMES.length - 1, NightSpec.num(t.look, "f", 0))); }

    static boolean carded(TileGrid.Tile t) { return card(t) != 0; }

    /** The 3D view is its own surface: it can't be zoomed or tinted. */
    private static boolean solid(TileGrid.Tile t) { return !t.type.equals("car") && !t.type.equals("dash"); }

    /** How much larger than usual the content is drawn. */
    static float zoom(TileGrid.Tile t) { return solid(t) ? Math.max(50, Math.min(200, size(t))) / 100f : 1; }

    /** Puts the tile's view v into its frame with the look asked for. */
    void place(ViewGroup frame, View v, TileGrid.Tile t) {
        int colour = solid(t) ? colour(t) : 0, card = card(t);
        float zoom = zoom(t);
        // a colour tints what is drawn, so the card goes behind it, out of reach
        if (card != 0 || colour != 0 && v.getBackground() != null) {
            frame.setBackground(background(card, colour));
            v.setBackground(null);
            // a picture hides the card asked for: only its edge can be seen
            if (v.getForeground() != null && card != 0) v.setForeground(card == 1 ? Ui.outline(Math.max(1, Ui.u(1.5f)), edge(colour)) : null);
        }
        View in = v;
        if (zoom != 1) {
            Zoom z = new Zoom(m, zoom);
            z.addView(v);
            in = z;
        }
        if (colour != 0) {
            Paint p = new Paint();
            p.setColorFilter(tint(NightItem.COLOURS[colour], Ui.isLight));
            in.setLayerType(View.LAYER_TYPE_HARDWARE, p);
        }
        frame.addView(in, new android.widget.FrameLayout.LayoutParams(-1, -1));
    }

    /** White things take the colour (on the light theme: black things do). */
    private static ColorMatrixColorFilter tint(int colour, boolean light) {
        float[] c = { (colour >> 16 & 255) / 255f, (colour >> 8 & 255) / 255f, (colour & 255) / 255f };
        float[] x = new float[20];
        for (int i = 0; i < 3; i++) {
            x[i * 5 + i] = light ? 1 - c[i] : c[i];
            if (light) x[i * 5 + 4] = c[i] * 255;
        }
        x[18] = 1;
        return new ColorMatrixColorFilter(new ColorMatrix(x));
    }

    private static int edge(int colour) { return colour == 0 ? Ui.PILL_EDGE : NightItem.COLOURS[colour] & 0x99FFFFFF; }

    private static Drawable background(int card, int colour) {
        if (card == 0) return Ui.card();
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(Ui.cardRadius());
        if (card == 1) {
            g.setColor(Ui.BG);
            g.setStroke(Math.max(1, Ui.u(1.5f)), edge(colour));
        } else if (card == 2) g.setColor(Ui.CARD_TINT);
        else if (card == 3) g.setColor((colour == 0 ? Ui.ACCENT : NightItem.COLOURS[colour]) & 0x00FFFFFF | 0x2E000000);
        else g.setColor(0);
        return g;
    }

    /** Lays its child out smaller or larger, then stretches it to the frame: text, drawings and touches alike. */
    static final class Zoom extends ViewGroup {
        private final float zoom;
        Zoom(Context c, float zoom) { super(c); this.zoom = zoom; }

        @Override protected void onMeasure(int w, int h) {
            int pw = MeasureSpec.getSize(w), ph = MeasureSpec.getSize(h);
            setMeasuredDimension(pw, ph);
            for (int i = 0; i < getChildCount(); i++)
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(Math.round(pw / zoom), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(Math.round(ph / zoom), MeasureSpec.EXACTLY));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
                v.setPivotX(0);
                v.setPivotY(0);
                v.setScaleX(zoom);
                v.setScaleY(zoom);
            }
        }
    }

    // ------------------------------------------------------------------ menu (tap on a tile in the editor)

    private void save() { m.saveTiles(); m.renderTiles(); }

    private static boolean hasContent(String type) {
        for (String k : new String[] { "app", "nav", "car", "values", "big", "essai", "guide", "livi", "livimedia", "compass", "lasttrip", "chrono", "fills" })
            if (k.equals(type)) return true;
        return false;
    }

    void menu(final TileGrid.Tile t) {
        final List<String> labels = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        if (hasContent(t.type)) add(labels, acts, "Contenu", new Runnable() { @Override public void run() { content(t); } });
        if (solid(t)) {
            add(labels, acts, "Taille du contenu : " + SIZE_NAMES[nearest(size(t))], new Runnable() { @Override public void run() {
                pick(t, "Taille du contenu", "s", SIZE_NAMES, SIZES); } });
            add(labels, acts, "Couleur : " + (colour(t) == 0 ? "D'origine" : NightItem.COLOUR_NAMES[colour(t)]), new Runnable() { @Override public void run() {
                String[] names = NightItem.COLOUR_NAMES.clone();
                names[0] = "D'origine";
                int[] values = new int[names.length];
                for (int i = 0; i < values.length; i++) values[i] = i;
                pick(t, "Couleur", "c", names, values); } });
        }
        add(labels, acts, "Carte : " + CARD_NAMES[card(t)], new Runnable() { @Override public void run() {
            pick(t, "Carte", "f", CARD_NAMES, new int[] { 0, 1, 2, 3, 4 }); } });
        add(labels, acts, "Même apparence pour tous les widgets de cet écran", new Runnable() { @Override public void run() {
            for (TileGrid.Tile o : m.tiles) o.look = t.look;
            save(); } });
        if (!t.look.isEmpty()) add(labels, acts, "Apparence d'origine", new Runnable() { @Override public void run() {
            t.look = ""; save(); menu(t); } });
        m.pickFromList(m.tileLabel(t), labels.toArray(new String[0]), new MainActivity.MenuPick() {
            @Override public void pick(int which) { acts.get(which).run(); }
        });
    }

    private static void add(List<String> labels, List<Runnable> acts, String label, Runnable act) { labels.add(label); acts.add(act); }

    private static int nearest(int size) {
        int best = 0;
        for (int i = 1; i < SIZES.length; i++) if (Math.abs(SIZES[i] - size) < Math.abs(SIZES[best] - size)) best = i;
        return best;
    }

    private void pick(final TileGrid.Tile t, String title, final String key, String[] names, final int[] values) {
        m.pickFromList(title, names, new MainActivity.MenuPick() {
            @Override public void pick(int which) {
                t.look = NightSpec.set(t.look, key, String.valueOf(values[which]));
                save();
                menu(t);     // back to the list, to set something else
            }
        });
    }

    private void content(final TileGrid.Tile t) {
        if (t.type.equals("app") || t.type.equals("nav")) {
            m.pickApp(new MainActivity.AppPick() { @Override public void picked(MainActivity.App a) { t.arg = a.key(); save(); } });
        } else if (t.type.equals("car") || t.type.equals("values")) m.pickCarValues(t);
        else if (t.type.equals("big")) bigOptions(t);
        else m.extras.configure(t);
    }

    // ------------------------------------------------------------------ "Grand affichage"

    static String what(TileGrid.Tile t) { return NightSpec.get(t.arg, "k", "speed"); }

    View big(final TileGrid.Tile t) {
        // drawn by the night screen's element, in the day's colours
        TileGrid.Tile look = new TileGrid.Tile(what(t), t.x, t.y, t.w, t.h, NightSpec.set(NightSpec.set(t.arg, "c", "0"), "l", "2"));
        NightItem v = new NightItem(m, look, false);
        v.ink = Ui.TEXT;
        v.setBackground(Ui.card());
        return v;
    }

    private List<String[]> bigKinds() {
        List<String[]> l = new ArrayList<>();
        l.add(new String[] { "clock", "Heure" });
        l.add(new String[] { "date", "Date" });
        for (String[] x : MainActivity.METRICS) l.add(x);
        l.add(new String[] { "weather", "Température météo" });
        l.add(new String[] { "text", "Mon texte" });
        return l;
    }

    private void bigOptions(final TileGrid.Tile t) {
        final boolean title = NightSpec.num(t.arg, "t", 0) == 1;
        final int style = NightSpec.num(t.arg, "g", 0);
        List<String> labels = new ArrayList<>();
        labels.add("Quoi afficher");
        if (NightItem.isMetric(what(t))) {
            labels.add("Titre : " + (title ? "Oui" : "Non"));
            if (NightItem.scale(what(t)) != null) labels.add("Style : " + new String[] { "Chiffre", "Cadran", "Barre" }[style % 3]);
        }
        if (what(t).equals("text")) labels.add("Changer le texte");
        m.pickFromList("Grand affichage", labels.toArray(new String[0]), new MainActivity.MenuPick() {
            @Override public void pick(int which) {
                if (which == 0) { pickWhat(t); return; }
                if (what(t).equals("text")) { text(t); return; }
                if (which == 1) t.arg = NightSpec.set(t.arg, "t", title ? "0" : "1");
                else t.arg = NightSpec.set(t.arg, "g", String.valueOf((style + 1) % 3));
                save();
                bigOptions(t);
            }
        });
    }

    void pickWhat(final TileGrid.Tile t) {
        final List<String[]> k = bigKinds();
        String[] names = new String[k.size()];
        for (int i = 0; i < names.length; i++) names[i] = k.get(i)[1];
        m.pickFromList("Éléments à afficher", names, new MainActivity.MenuPick() {
            @Override public void pick(int which) {
                String key = k.get(which)[0];
                t.arg = NightSpec.set(t.arg, "k", key);
                save();
                if (key.equals("text")) text(t);
            }
        });
    }

    private void text(final TileGrid.Tile t) {
        final android.widget.EditText e = new android.widget.EditText(m);
        e.setSingleLine(true);
        e.setText(NightSpec.get(t.arg, "x", ""));
        m.track(new android.app.AlertDialog.Builder(m, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Mon texte")
                .setView(e)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("OK", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        t.arg = NightSpec.set(t.arg, "x", e.getText().toString().replace(';', ',').replace('|', '/').replace('\n', ' ').trim());
                        save();
                        m.applyBars();
                    }
                }).show());
    }
}
