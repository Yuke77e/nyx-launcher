package dev.noir.launcher;

import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Up to four home screens ("Ville", "Route"…): swipe between them, or let the speed choose the second. */
final class Homes {
    static final String[] DEFAULT_NAMES = { "Ville", "Route", "Écran 3", "Écran 4" };
    /** a new third or fourth screen: a tile to hold, to get into the editor */
    static final String MORE = "clock|2|1|3|2|\n";
    static final String SECOND = "values|0|0|4|2|speed,rpm,fuel,water,boost,batt\nchrono|4|0|3|2|0,1\nmedia|0|2|4|2|\nlasttrip|4|2|3|2|\n";
    static final int[] SPEEDS = { 0, 30, 50, 70, 90 };
    static final int[] BACK = { 10, 30, 60 };

    /** kept while the process lives: a theme change does not move the driver */
    static int page;

    final MainActivity m;
    private LinearLayout dots;

    Homes(MainActivity m) { this.m = m; }

    int count() { return Math.max(1, Math.min(DEFAULT_NAMES.length, m.prefs.getInt("homeCount", m.prefs.getBoolean("twoHomes", true) ? 2 : 1))); }

    boolean two() { return count() > 1; }

    /** Where the tiles of the screen in front are saved. */
    String key() { return page > 0 && page < count() ? "tiles" + (page + 1) : "tiles"; }

    String name(int i) { return m.prefs.getString("homeName" + i, DEFAULT_NAMES[i]); }

    void go(int to) {
        to = Math.max(0, Math.min(count() - 1, to));
        if (to == page) return;
        boolean forward = to > page;
        page = to;
        m.loadTiles();
        m.arriving = Motion.on();
        m.arrivingFrom = Ui.theme.rail ? forward ? 1 : -1 : 0;
        m.renderTiles();
        renderDots();
        if (m.grid != null && !Motion.on()) {
            m.grid.setTranslationX(Ui.u(forward ? 60 : -60));
            m.grid.setAlpha(0.3f);
            m.grid.animate().translationX(0).alpha(1f).setDuration(180).start();
        }
    }

    // ---- which screen is in front, at the foot of the home

    View buildDots() {
        dots = new LinearLayout(m);
        dots.setGravity(Gravity.CENTER);
        renderDots();
        return dots;
    }

    void renderDots() {
        if (dots == null) return;
        dots.removeAllViews();
        if (!two() || !m.prefs.getBoolean("homeDots", false)) return;
        for (int i = 0; i < count(); i++) {
            final int which = i;
            TextView t = Ui.text(m, Ui.medium, 12, i == page ? Ui.TEXT : Ui.TEXT_3);
            t.setText((i == page ? "●  " : "○  ") + name(i));
            t.setPadding(Ui.u(16), 0, Ui.u(16), 0);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { go(which); } });
            dots.addView(t, new LinearLayout.LayoutParams(-2, -1));
        }
    }

    // ---- swipe

    private float downX, downY;
    private boolean watching, taken;

    /** The 3D car and Android widgets use sideways drags themselves. */
    private boolean draggable(float x, float y) {
        if (m.grid == null) return false;
        int[] at = new int[2];
        m.grid.getLocationOnScreen(at);
        float gx = x - at[0], gy = y - at[1];
        if (gx < 0 || gy < 0 || gx > m.grid.getWidth() || gy > m.grid.getHeight()) return false;
        for (TileGrid.Tile t : m.tiles) {
            boolean own = t.type.equals("widget") || t.type.equals("car") && t.w >= 2 && t.h >= 2;
            // a finger along the hours of the weather looks at them
            boolean hours = t.type.equals("weather") && Ui.weatherLook != Vista.PLAIN && t.w >= 2 && t.h >= 2;
            if (!own && !hours) continue;
            float cw = m.grid.getWidth() / (float) TileGrid.COLS, ch = m.grid.getHeight() / (float) TileGrid.ROWS;
            if (gx >= t.x * cw && gx < (t.x + t.w) * cw && gy >= (t.y + (hours ? t.h * 0.72f : 0)) * ch && gy < (t.y + t.h) * ch) return false;
        }
        return true;
    }

    /** @return true when the gesture is a change of screen: the tiles under the finger must not get it. */
    boolean touch(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                taken = false;
                downX = e.getRawX(); downY = e.getRawY();
                watching = two() && m.atHome() && draggable(downX, downY);
                break;
            case MotionEvent.ACTION_MOVE:
                if (watching && !taken) {
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (Math.abs(dx) > Ui.u(120) && Math.abs(dx) > 2 * Math.abs(dy)) {
                        taken = true;
                        go(page + (dx < 0 ? 1 : -1));
                        auto = false;
                    }
                }
                break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                watching = false;
                break;
        }
        return taken;
    }

    // ---- by speed

    private boolean fast, auto;
    private long slowSince;
    private long touchedAt;

    void touched() { touchedAt = System.currentTimeMillis(); }

    /** Once a second: to "Route" when the speed passes the threshold, back after a while well under it. */
    void tick() {
        int over = m.prefs.getInt("homeSpeed", 0);
        long now = System.currentTimeMillis();
        if (over <= 0 || !two() || Bench.active || now - Car.speedAt() > MainActivity.CAR_STALE) return;
        if (Car.speed >= over) {
            slowSince = 0;
            // never under the driver's finger; asked once per passing, so a swipe back is respected
            if (!fast && m.atHome() && now - touchedAt > 5000) {
                fast = true;
                if (page == 0) { go(1); auto = true; }
            }
        } else if (Car.speed < over - 15) {
            if (slowSince == 0) slowSince = now;
            if (now - slowSince >= m.prefs.getInt("homeBack", 30) * 1000L && m.atHome() && now - touchedAt > 5000) {
                fast = false;
                if (auto) { auto = false; go(0); }
            }
        }
    }
}
