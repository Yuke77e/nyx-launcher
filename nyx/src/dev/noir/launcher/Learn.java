package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Teaching the car's controls: kombi.py (on the unit, beside the ESP32) asks for each control to be moved in turn and finds
 * its signal on the CAN bus. It speaks in J:{...} lines on the same link as the rest and gives the names and the orders;
 * this screen only shows them. A lit dot is a control the car says is on right now.
 */
final class Learn {
    private static final class Item { String key, name, state = ""; int at, of; View dot; TextView word; }

    private final MainActivity a;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout layer;
    private LinearLayout list;
    private TextView info;
    private final List<Item> items = new ArrayList<Item>();
    private final Set<String> on = new HashSet<String>();
    private final List<String> queue = new ArrayList<String>();
    private String running;          // the control being taught
    private String deg = "";
    private boolean heard, can;
    // the order on screen
    private LinearLayout stage;
    private TextView name, order, count;
    private Bar bar;

    Learn(MainActivity a) { this.a = a; }

    boolean showing() { return layer != null; }

    boolean back() {
        if (layer == null) return false;
        if (running != null || !queue.isEmpty()) stop(); else hide();
        return true;
    }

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
        t.setText("Apprentissage des commandes");
        names.addView(t);
        info = Ui.text(a, Ui.regular, 17, Ui.TEXT_2);
        names.addView(info);
        head.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(pill("Tout apprendre", true, new Runnable() { @Override public void run() { all(); } }), gap());
        head.addView(pill("Réinitialiser", false, new Runnable() { @Override public void run() { Esp.send("learn reset"); } }), gap());
        head.addView(pill("Fermer", false, new Runnable() { @Override public void run() { hide(); } }), gap());
        col.addView(head);

        ScrollView sv = new ScrollView(a);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, Ui.u(14), 0, Ui.u(24));
        sv.addView(list);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        stage = new LinearLayout(a);
        stage.setOrientation(LinearLayout.VERTICAL);
        stage.setGravity(Gravity.CENTER);
        stage.setBackgroundColor(Ui.BG);
        stage.setClickable(true);
        stage.setPadding(Ui.u(80), Ui.u(40), Ui.u(80), Ui.u(40));
        stage.setVisibility(View.GONE);
        name = Ui.text(a, Ui.regular, 26, Ui.TEXT_2);
        name.setGravity(Gravity.CENTER);
        stage.addView(name, new LinearLayout.LayoutParams(-1, -2));
        order = Ui.text(a, Ui.medium, 58, Ui.TEXT);
        order.setSingleLine(false);
        order.setMaxLines(3);
        order.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-1, Ui.u(260));
        stage.addView(order, ol);
        bar = new Bar(a);
        stage.addView(bar, new LinearLayout.LayoutParams(Ui.u(640), Ui.u(14)));
        count = Ui.text(a, Ui.regular, 20, Ui.TEXT_2);
        count.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = Ui.u(18);
        stage.addView(count, cl);
        LinearLayout foot = new LinearLayout(a);
        foot.setGravity(Gravity.CENTER);
        foot.addView(pill("Passer", false, new Runnable() { @Override public void run() { skip(); } }), gap());
        foot.addView(pill("Arrêter", false, new Runnable() { @Override public void run() { stop(); } }), gap());
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2);
        fl.topMargin = Ui.u(36);
        stage.addView(foot, fl);
        layer.addView(stage, new FrameLayout.LayoutParams(-1, -1));

        ((ViewGroup) a.findViewById(android.R.id.content)).addView(layer, new FrameLayout.LayoutParams(-1, -1));
        Esp.onLearn = new Esp.Told() { @Override public void line(final String json) {
            ui.post(new Runnable() { @Override public void run() { told(json); } }); } };
        Esp.kick();
        fill();
        ask.run();
    }

    void hide() {
        if (layer == null) return;
        if (running != null) Esp.send("learn stop");
        ui.removeCallbacks(ask); ui.removeCallbacks(next); ui.removeCallbacks(lost);
        Esp.onLearn = null;
        running = null; queue.clear();
        ((ViewGroup) layer.getParent()).removeView(layer);
        layer = null;
    }

    /** until the daemon has answered */
    private final Runnable ask = new Runnable() { @Override public void run() {
        if (layer == null) return;
        if (!Esp.connected()) heard = false;
        if (!heard) Esp.send("learn list");
        header();
        ui.postDelayed(this, 2000);
    } };

    private void header() {
        info.setText(!Esp.connected() ? "L'ESP32 n'est pas relié au poste (programme kombi.py)" : !can ? "Le CAN est silencieux : mets le contact" : "Voiture à l'arrêt, contact mis");
        info.setTextColor(Esp.connected() && can ? Ui.TEXT_2 : Ui.ACCENT);
    }

    private void all() {
        if (!ready()) return;
        queue.clear();
        for (Item i : items) queue.add(i.key);
        next.run();
    }

    private boolean ready() {
        if (System.currentTimeMillis() - Car.speedAt() < 5000 && Car.speed > 3) { a.toast("À l'arrêt seulement"); return false; }
        header();
        return can && Esp.connected();
    }

    private final Runnable next = new Runnable() { @Override public void run() {
        ui.removeCallbacks(this);
        if (layer == null) return;
        if (queue.isEmpty()) { running = null; stage.setVisibility(View.GONE); fill(); return; }
        teach(queue.remove(0));
    } };

    private void teach(String key) {
        running = key;
        for (Item i : items) if (i.key.equals(key)) name.setText(i.name);
        order.setText("");
        count.setText("");
        bar.off();
        stage.setVisibility(View.VISIBLE);
        Esp.send("learn start " + key);
        ui.removeCallbacks(lost);
        ui.postDelayed(lost, 8000);
    }

    /** the daemon went away in the middle */
    private final Runnable lost = new Runnable() { @Override public void run() {
        if (layer == null || running == null) return;
        failed("Le programme du poste ne répond plus");
    } };

    private void failed(String why) {
        queue.clear();
        running = null;
        bar.off();
        order.setText(why);
        order.setTextColor(Ui.TEXT);
        count.setText("");
        ui.removeCallbacks(lost);
        ui.postDelayed(next, 3500);
    }

    private void skip() {
        ui.removeCallbacks(lost);
        Esp.send("learn stop");
        next.run();
    }

    private void stop() { queue.clear(); skip(); }

    void told(String json) {
        if (layer == null) return;
        try {
            JSONObject o = new JSONObject(json);
            String t = o.getString("t");
            if (t.equals("list")) {
                heard = true;
                can = o.optInt("can") == 1;
                items.clear();
                JSONArray l = o.getJSONArray("items");
                for (int i = 0; i < l.length(); i++) {
                    JSONObject q = l.getJSONObject(i);
                    Item it = new Item();
                    it.key = q.getString("k"); it.name = q.getString("n"); it.state = q.optString("s"); it.at = q.optInt("p"); it.of = q.optInt("c");
                    items.add(it);
                }
                header();
                fill();
            } else if (t.equals("now")) {
                on.clear();
                JSONArray l = o.getJSONArray("on");
                for (int i = 0; i < l.length(); i++) on.add(l.getString(i));
                deg = o.has("deg") ? o.getInt("deg") + "°" : "";
                can = true;
                states();
            } else if (t.equals("step") && o.getString("k").equals(running)) {
                boolean go = o.optInt("on") == 1;
                int ms = o.getInt("ms");
                order.setText(o.getString("m"));
                order.setTextColor(go ? Ui.ACCENT : Ui.TEXT);
                count.setText(o.getInt("i") + " / " + o.getInt("of"));
                bar.run(ms, go ? Ui.ACCENT : Ui.TEXT);
                ui.removeCallbacks(lost);
                ui.postDelayed(lost, ms + 6000);
            } else if (t.equals("res") && o.getString("k").equals(running)) {
                ui.removeCallbacks(lost);
                String s = o.getString("s");
                for (Item i : items) if (i.key.equals(running)) { if (!s.equals("no") || i.state.isEmpty()) i.state = s; if (!s.equals("no")) { i.at = o.optInt("p"); i.of = o.optInt("c"); } }
                running = null;
                bar.off();
                order.setText(o.getString("m"));
                order.setTextColor(Ui.TEXT);
                count.setText("");
                ui.postDelayed(next, s.equals("no") ? 3500 : 2000);
            } else if (t.equals("err")) {
                if (o.getString("m").startsWith("Le CAN")) can = false;
                if (running != null) failed(o.getString("m"));
            }
        } catch (Exception ignored) { }       // a cut line
    }

    private void fill() {
        if (layer == null) return;
        list.removeAllViews();
        LinearLayout row = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % 2 == 0) { row = new LinearLayout(a); list.addView(row, new LinearLayout.LayoutParams(-1, -2)); }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.u(72), 1f);
            lp.topMargin = Ui.u(8);
            if (i % 2 > 0) lp.leftMargin = Ui.u(12);
            row.addView(card(items.get(i)), lp);
        }
        if (items.size() % 2 > 0) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1f); lp.leftMargin = Ui.u(12); row.addView(new View(a), lp); }
        states();
    }

    private View card(final Item it) {
        LinearLayout c = new LinearLayout(a);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(Ui.u(24), 0, Ui.u(24), 0);
        c.setBackground(Ui.pressable(Ui.card(), Ui.cardRadius()));
        it.dot = new View(a);
        c.addView(it.dot, new LinearLayout.LayoutParams(Ui.u(16), Ui.u(16)));
        TextView n = Ui.text(a, Ui.medium, 21, Ui.TEXT);
        n.setText(it.name);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1f);
        nl.leftMargin = Ui.u(18);
        c.addView(n, nl);
        it.word = Ui.text(a, Ui.regular, 18, Ui.TEXT_2);
        c.addView(it.word);
        if (it.of > 1) {                 // several signals followed the control: the next one, when this one is wrong
            TextView o = Ui.text(a, Ui.medium, 16, Ui.TEXT);
            o.setText("Signal suivant");
            o.setBackground(Ui.pill(0, Ui.PILL_EDGE));
            o.setPadding(Ui.u(18), Ui.u(10), Ui.u(18), Ui.u(10));
            o.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { Esp.send("learn next " + it.key); } });
            c.addView(o, gap());
        }
        c.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            if (!ready()) return;
            queue.clear();
            teach(it.key);
        } });
        return c;
    }

    private void states() {
        for (Item i : items) {
            if (i.dot == null) continue;
            boolean lit = on.contains(i.key);
            i.dot.setBackground(lit ? Ui.pill(Ui.ACCENT, 0) : Ui.pill(0, Ui.PILL_EDGE));
            String s = i.state.equals("ok") ? "Confirmé" : i.state.equals("new") ? i.of > 1 ? "Appris, " + i.at + " sur " + i.of : "Appris" : i.state.equals("no") ? "Introuvable" : "À vérifier";
            i.word.setText(i.key.equals("st") && deg.length() > 0 ? deg + "  ·  " + s : s);
            i.word.setTextColor(i.state.equals("no") ? Ui.ACCENT : i.state.isEmpty() ? Ui.TEXT_3 : Ui.TEXT_2);
        }
    }

    private LinearLayout.LayoutParams gap() { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.leftMargin = Ui.u(12); return l; }

    private View pill(String s, boolean main, final Runnable r) {
        TextView o = Ui.text(a, Ui.medium, 18, main ? Ui.ON_ACCENT : Ui.TEXT);
        o.setText(s);
        o.setBackground(main ? Ui.pill(Ui.ACCENT, 0) : Ui.pill(0, Ui.PILL_EDGE));
        o.setPadding(Ui.u(26), Ui.u(14), Ui.u(26), Ui.u(14));
        o.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { r.run(); } });
        return o;
    }

    /** The time left for an order. */
    private static final class Bar extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private long from; private int ms, color;
        Bar(Context c) { super(c); }
        void run(int ms, int color) { this.ms = ms; this.color = color; from = SystemClock.uptimeMillis(); invalidate(); }
        void off() { ms = 0; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            if (ms == 0) return;
            float left = 1f - (SystemClock.uptimeMillis() - from) / (float) ms, h = getHeight(), w = getWidth();
            p.setColor(Ui.PILL_EDGE);
            c.drawRoundRect(0, 0, w, h, h / 2, h / 2, p);
            if (left <= 0) return;
            p.setColor(color);
            c.drawRoundRect(0, 0, Math.max(h, w * left), h, h / 2, h / 2, p);
            postInvalidateOnAnimation();
        }
    }
}
