package dev.noir.launcher;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Everything the car says on its CAN bus, live: one tab per subject, then the raw frames. The names and the texts come from
 * kombi.py, so that a new value needs no new Nyx. "Chercher" shows only what moves when a control of the car is used, to give it a name.
 * A tap on a value says whether it is right. The frames can be written to a file.
 */
final class CanLive {
    private static final String RAW = "Trames", HUNT = "Chercher", MINE = "Mes signaux";
    private static final class Item { String key, group, name, value = "", state = ""; TextView view, word; }
    private static final class Frame { String hex = "", name = ""; TextView view; long[] at = new long[8]; }

    private final MainActivity a;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout layer;
    private LinearLayout tabs, list;
    private ScrollView scroll;
    private TextView info, rec, mark, again, ignore;
    private final Map<String, Item> items = new LinkedHashMap<String, Item>();
    private final Map<String, Frame> frames = new TreeMap<String, Frame>();
    private String tab = "";
    private JSONArray found = new JSONArray();      // the signals that moved: id, known name, frame, value, count
    private int quiet = 6;
    private boolean asking;
    private boolean heard, recording;

    CanLive(MainActivity a) { this.a = a; }

    boolean back() { if (layer == null) return false; hide(); return true; }

    void show() {
        if (layer != null) return;
        heard = false;
        layer = new FrameLayout(a);
        layer.setBackgroundColor(Ui.BG);
        layer.setClickable(true);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.u(40), Ui.u(28), Ui.u(40), 0);
        layer.addView(col);

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout names = new LinearLayout(a);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(a, Ui.light, 34, Ui.TEXT);
        t.setText("Valeurs en direct");
        names.addView(t);
        info = Ui.text(a, Ui.regular, 17, Ui.TEXT_2);
        names.addView(info);
        head.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
        mark = pill("Repère", false, new Runnable() { @Override public void run() { Esp.send("rec mark"); } });
        mark.setVisibility(View.GONE);
        head.addView(mark, gap());
        again = pill("Recommencer", true, new Runnable() { @Override public void run() { found = new JSONArray(); quiet = 6; Esp.send("hunt again"); fill(); } });
        ignore = pill("Ignorer tout ça", false, new Runnable() { @Override public void run() { found = new JSONArray(); Esp.send("hunt ignore"); fill(); } });
        head.addView(ignore, gap());
        head.addView(again, gap());
        rec = pill("Enregistrer", true, new Runnable() { @Override public void run() { Esp.send(recording ? "rec off" : "rec on"); } });
        head.addView(rec, gap());
        head.addView(pill("Fermer", false, new Runnable() { @Override public void run() { hide(); } }), gap());
        col.addView(head);

        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        tabs = new LinearLayout(a);
        hs.addView(tabs);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = Ui.u(18);
        col.addView(hs, tl);

        scroll = new ScrollView(a);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, Ui.u(8), 0, Ui.u(24));
        scroll.addView(list);
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        ((ViewGroup) a.findViewById(android.R.id.content)).addView(layer, new FrameLayout.LayoutParams(-1, -1));
        Esp.onLearn = new Esp.Told() { @Override public void line(final String json) {
            ui.post(new Runnable() { @Override public void run() { told(json); } }); } };
        Esp.kick();
        header(null);
        fill();
        ask.run();
    }

    void hide() {
        if (layer == null) return;
        ui.removeCallbacks(ask); ui.removeCallbacks(fade);
        if (tab.equals(HUNT)) { Esp.send("hunt off"); tab = ""; }
        Esp.send("live off");             // a recording goes on: it is stopped by its own button
        Esp.onLearn = null;
        ((ViewGroup) layer.getParent()).removeView(layer);
        layer = null;
        items.clear(); frames.clear();
    }

    /** kombi.py stops by itself when this is not said again */
    private final Runnable ask = new Runnable() { @Override public void run() {
        if (layer == null) return;
        if (!Esp.connected()) { heard = false; header(null); }
        want();
        ui.postDelayed(this, heard ? 4000 : 1500);
    } };

    private void want() { Esp.send((tab.equals(RAW) ? "live raw" : "live on") + (heard ? "" : " new")); if (tab.equals(HUNT)) Esp.send("hunt on"); }

    private void header(String text) {
        boolean ok = Esp.connected();
        info.setText(!ok ? "L'ESP32 n'est pas relié au poste (programme kombi.py)" : text != null ? text : tab.equals(HUNT) ? quiet > 0 ? "Laisse tout au repos, ne touche à rien : " + quiet + " s" : "Actionne une seule commande, trois fois, puis touche le signal qui a suivi" : "Toucher une valeur : juste, fausse, à vérifier");
        info.setTextColor(ok ? Ui.TEXT_2 : Ui.ACCENT);
    }

    void told(String json) {
        if (layer == null) return;
        try {
            JSONObject o = new JSONObject(json);
            String t = o.getString("t");
            if (t.equals("def")) {
                boolean first = items.isEmpty();
                List<String> old = new ArrayList<String>(items.keySet()), keys = new ArrayList<String>();
                heard = true;
                JSONArray l = o.getJSONArray("v");
                for (int i = 0; i < l.length(); i++) {
                    JSONArray q = l.getJSONArray(i);
                    Item it = items.get(q.getString(0));
                    keys.add(q.getString(0));
                    if (it == null) items.put(q.getString(0), it = new Item());
                    it.key = q.getString(0); it.group = q.getString(1); it.name = q.getString(2); it.state = q.getString(3);
                }
                if (first) { if (tab.isEmpty() && l.length() > 0) tab = l.getJSONArray(0).getString(1); header(null); fill(); }
                else if (!old.equals(keys)) { items.keySet().retainAll(keys); if (tab.equals(MINE) && !has(MINE)) tab = HUNT; fill(); }
            } else if (t.equals("val")) {
                JSONObject v = o.getJSONObject("v");
                for (Iterator<String> i = v.keys(); i.hasNext(); ) { String k = i.next(); Item it = items.get(k); if (it != null) { it.value = v.getString(k); state(it); } }
                JSONArray g = o.getJSONArray("gone");
                for (int i = 0; i < g.length(); i++) { Item it = items.get(g.getString(i)); if (it != null) { it.value = ""; state(it); } }
            } else if (t.equals("raw")) {
                JSONArray g = o.getJSONArray("gone");
                boolean moved = g.length() > 0;
                for (int i = 0; i < g.length(); i++) frames.remove(g.getString(i));
                JSONObject v = o.getJSONObject("v");
                long now = System.currentTimeMillis();
                for (Iterator<String> i = v.keys(); i.hasNext(); ) {
                    String k = i.next(), hex = v.getJSONArray(k).getString(0);
                    Frame f = frames.get(k);
                    if (f == null) { frames.put(k, f = new Frame()); f.name = v.getJSONArray(k).getString(1); moved = true; }
                    else for (int b = 0; b < 8 && b * 3 + 2 <= hex.length(); b++) if (!f.hex.regionMatches(b * 3, hex, b * 3, 2)) f.at[b] = now;
                    f.hex = hex;
                }
                if (!tab.equals(RAW)) return;
                if (moved) fill(); else for (Frame f : frames.values()) paint(f, now);
                ui.removeCallbacks(fade); ui.postDelayed(fade, 1600);
            } else if (t.equals("hunt")) {
                if (!tab.equals(HUNT)) return;
                boolean same = (quiet > 0) == (o.getInt("wait") > 0) && found.length() == o.getJSONArray("v").length();
                quiet = o.getInt("wait");
                found = o.getJSONArray("v");
                header(null);
                if (!asking || !same) fill();
            } else if (t.equals("named")) {
                a.toast(o.optInt("ok") == 1 ? "Signal enregistré" : "Ce signal ne convient pas à cette valeur");
            } else if (t.equals("rec")) {
                recording = o.optInt("on") == 1;
                rec.setText(recording ? "Arrêter" : "Enregistrer");
                mark.setVisibility(recording ? View.VISIBLE : View.GONE);
                int s = o.optInt("s"), m = o.optInt("m");
                String f = o.optString("f");
                header(recording ? "Enregistrement " + s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60 + (m > 0 ? "  ·  repère " + m : "") : f.isEmpty() ? null : "Fichier : " + f);
            }
        } catch (Exception ignored) { }       // a cut line
    }

    private final Runnable fade = new Runnable() { @Override public void run() {
        if (layer == null || !tab.equals(RAW)) return;
        for (Frame f : frames.values()) paint(f, System.currentTimeMillis()); } };

    private void fill() {
        if (layer == null) return;
        tabs.removeAllViews();
        List<String> groups = new ArrayList<String>();
        for (Item i : items.values()) { i.view = i.word = null; if (!groups.contains(i.group)) groups.add(i.group); }
        for (Frame f : frames.values()) f.view = null;
        if (!groups.isEmpty()) { groups.add(0, HUNT); groups.add(RAW); }
        boolean hunt = tab.equals(HUNT);
        rec.setVisibility(hunt ? View.GONE : View.VISIBLE);
        again.setVisibility(hunt ? View.VISIBLE : View.GONE);
        ignore.setVisibility(hunt && found.length() > 0 ? View.VISIBLE : View.GONE);
        for (final String g : groups) {
            TextView p = pill(g, g.equals(tab), new Runnable() { @Override public void run() {
                if (g.equals(tab)) return;
                if (tab.equals(HUNT)) Esp.send("hunt off");
                found = new JSONArray(); quiet = 6;
                tab = g; header(null); frames.clear(); want(); fill(); scroll.scrollTo(0, 0); } });
            LinearLayout.LayoutParams lp = gap();
            if (tabs.getChildCount() == 0) lp.leftMargin = 0;
            tabs.addView(p, lp);
        }
        list.removeAllViews();
        List<View> cards = new ArrayList<View>();
        boolean raw = tab.equals(RAW);
        if (hunt) for (int i = 0; i < found.length(); i++) { JSONArray q = found.optJSONArray(i); if (q != null) cards.add(card(q)); }
        else if (raw) for (Map.Entry<String, Frame> e : frames.entrySet()) cards.add(card(e.getKey(), e.getValue()));
        else for (Item i : items.values()) if (i.group.equals(tab)) cards.add(card(i));
        if (hunt && cards.isEmpty()) {
            TextView t = Ui.text(a, Ui.light, 26, Ui.TEXT_2);
            t.setText(quiet > 0 ? "Nyx repère ce qui bouge tout seul" : "Rien n'a bougé pour l'instant");
            t.setGravity(Gravity.CENTER);
            list.addView(t, new LinearLayout.LayoutParams(-1, Ui.u(320)));
        }
        int n = raw || hunt ? 2 : 3;
        LinearLayout row = null;
        for (int i = 0; i < cards.size() || i % n > 0; i++) {
            if (i % n == 0) { row = new LinearLayout(a); list.addView(row, new LinearLayout.LayoutParams(-1, -2)); }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.u(raw ? 62 : 92), 1f);
            lp.topMargin = Ui.u(10);
            if (i % n > 0) lp.leftMargin = Ui.u(12);
            row.addView(i < cards.size() ? cards.get(i) : new View(a), lp);
        }
    }

    private boolean has(String group) { for (Item i : items.values()) if (i.group.equals(group)) return true; return false; }

    /** a signal that moved: what it is when known, else where it is */
    private View card(final JSONArray q) {
        final String sig = q.optString(0), known = q.optString(1);
        LinearLayout c = new LinearLayout(a);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(Ui.u(22), 0, Ui.u(22), 0);
        c.setBackground(Ui.pressable(Ui.card(), Ui.cardRadius()));
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        TextView n = Ui.text(a, Ui.medium, 22, Ui.TEXT);
        n.setText(known.isEmpty() ? "Signal inconnu" : known);
        l.addView(n);
        TextView w = Ui.text(a, Ui.regular, 16, Ui.TEXT_2);
        String[] s = sig.split("\\.");
        int many = q.optInt(4);
        w.setText(s[0] + (q.optString(2).isEmpty() ? "" : " " + q.optString(2)) + ", octet " + s[1] + (s[2].equals("FF") ? "" : ", bit " + s[2]) + "  ·  " + many + (many > 1 ? " changements" : " changement"));
        l.addView(w);
        c.addView(l, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView v = Ui.text(a, Ui.medium, 24, known.isEmpty() ? Ui.ACCENT : Ui.TEXT);
        v.setText(q.optString(3));
        c.addView(v);
        c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { name(sig, known); } });
        return c;
    }

    /** a name typed by the user, or one of the values marked as wrong, which then follows this signal */
    private void name(final String sig, String known) {
        final List<Item> wrong = new ArrayList<Item>();
        for (Item i : items.values()) if (i.state.equals("no")) wrong.add(i);
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(Ui.u(24), Ui.u(8), Ui.u(24), 0);
        final EditText e = new EditText(a);
        e.setSingleLine(true);
        e.setHint("Par exemple : siège chauffant");
        e.setText(known);
        e.setSelectAllOnFocus(true);
        l.addView(e);
        final AlertDialog[] box = new AlertDialog[1];
        if (!wrong.isEmpty()) {
            TextView t = Ui.text(a, Ui.regular, 17, Ui.TEXT_2);
            t.setText("Ou remplace une valeur marquée fausse :");
            t.setPadding(0, Ui.u(14), 0, 0);
            l.addView(t);
            LinearLayout row = null;
            for (int i = 0; i < wrong.size() && i < 6; i++) {
                final Item it = wrong.get(i);
                if (i % 2 == 0) { row = new LinearLayout(a); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = Ui.u(10); l.addView(row, p); }
                row.addView(pill(it.name, false, new Runnable() { @Override public void run() { Esp.send("hunt is " + sig + " " + it.key); box[0].dismiss(); } }), gap());
            }
        }
        asking = true;
        box[0] = new AlertDialog.Builder(a, AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Quelle est cette commande ?").setView(l)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Enregistrer", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) {
                    String s = e.getText().toString().replace('\n', ' ').trim();
                    if (!s.isEmpty()) Esp.send("hunt name " + sig + " " + s); } }).create();
        box[0].setOnDismissListener(new DialogInterface.OnDismissListener() { @Override public void onDismiss(DialogInterface d) { asking = false; } });
        a.track(box[0]);
        box[0].show();
    }

    private View card(final Item it) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(Ui.u(22), 0, Ui.u(22), 0);
        c.setBackground(Ui.pressable(Ui.card(), Ui.cardRadius()));
        LinearLayout top = new LinearLayout(a);
        TextView n = Ui.text(a, Ui.regular, 17, Ui.TEXT_2);
        n.setText(it.name);
        top.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
        it.word = Ui.text(a, Ui.medium, 16, Ui.TEXT_2);
        top.addView(it.word);
        c.addView(top);
        it.view = Ui.text(a, Ui.medium, 27, Ui.TEXT);
        c.addView(it.view);
        c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            if (it.value.isEmpty()) return;
            it.state = it.state.isEmpty() ? "ok" : it.state.equals("ok") ? "no" : "";
            Esp.send("live set " + it.key + " " + (it.state.isEmpty() ? "-" : it.state));
            state(it);
        } });
        if (it.group.equals(MINE)) c.setOnLongClickListener(new View.OnLongClickListener() { @Override public boolean onLongClick(View v) {
            AlertDialog d = new AlertDialog.Builder(a, AlertDialog.THEME_DEVICE_DEFAULT_DARK).setTitle("Supprimer « " + it.name + " » ?").setNegativeButton("Annuler", null)
                    .setPositiveButton("Supprimer", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface x, int w) { Esp.send("hunt drop " + it.key); } }).create();
            a.track(d); d.show();
            return true; } });
        state(it);
        return c;
    }

    private void state(Item it) {
        if (it.view == null) return;
        it.view.setText(it.value.isEmpty() ? "Pas reçu" : it.value);
        it.view.setTextColor(it.value.isEmpty() ? Ui.TEXT_3 : Ui.TEXT);
        it.word.setText(it.state.equals("ok") ? "Juste" : it.state.equals("no") ? "Faux" : "");
        it.word.setTextColor(it.state.equals("no") ? Ui.ACCENT : Ui.TEXT_2);
    }

    private View card(String id, Frame f) {
        LinearLayout c = new LinearLayout(a);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(Ui.u(20), 0, Ui.u(20), 0);
        c.setBackground(Ui.card());
        TextView i = Ui.text(a, Ui.medium, 19, Ui.TEXT);
        i.setText(id);
        c.addView(i, new LinearLayout.LayoutParams(Ui.u(56), -2));
        TextView n = Ui.text(a, Ui.regular, 16, Ui.TEXT_2);
        n.setText(f.name);
        c.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
        f.view = Ui.text(a, android.graphics.Typeface.MONOSPACE, 17, Ui.TEXT_3);
        c.addView(f.view);
        paint(f, System.currentTimeMillis());
        return c;
    }

    /** the bytes that moved a moment ago stand out */
    private void paint(Frame f, long now) {
        if (f.view == null) return;
        SpannableString s = new SpannableString(f.hex);
        for (int b = 0; b < 8 && b * 3 + 2 <= f.hex.length(); b++)
            if (now - f.at[b] < 1500) s.setSpan(new ForegroundColorSpan(Ui.TEXT), b * 3, b * 3 + 2, 0);
        f.view.setText(s);
    }

    private LinearLayout.LayoutParams gap() { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.leftMargin = Ui.u(12); return l; }

    private TextView pill(String s, boolean main, final Runnable r) {
        TextView o = Ui.text(a, Ui.medium, 18, main ? Ui.ON_ACCENT : Ui.TEXT);
        o.setText(s);
        o.setBackground(main ? Ui.pill(Ui.ACCENT, 0) : Ui.pill(0, Ui.PILL_EDGE));
        o.setPadding(Ui.u(24), Ui.u(14), Ui.u(24), Ui.u(14));
        o.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } });
        return o;
    }
}
