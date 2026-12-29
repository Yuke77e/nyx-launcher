package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

/**
 * Home screen grid: children are placed on COLS x ROWS cells (see {@link Tile}).
 * In edit mode the grid handles all touches itself: drag a tile to move it, drag the
 * bottom-right handle to resize, tap the round x to delete, tap an empty cell to add.
 */
final class TileGrid extends ViewGroup {
    static final int COLS = 7, ROWS = 4;

    interface Listener {
        void onGridSized();
        /** Tap on an empty cell in edit mode. */
        void onCellTapped(int col, int row);
        void onTileTapped(Tile t, View v);
        void onTileDelete(Tile t);
        /** Free and inside the grid (ignoring t itself)? */
        boolean canPlace(Tile t, int x, int y, int w, int h);
        int minW(Tile t);
        int minH(Tile t);
        /** t was moved or resized (already applied). */
        void onTileChanged(Tile t);
    }

    static final class Tile {
        String type, arg;
        /** size, colour and card on a home screen (HomeLook); empty: as usual */
        String look = "";
        int x, y, w, h;
        Tile(String type, int x, int y, int w, int h, String arg) {
            this.type = type; this.x = x; this.y = y; this.w = w; this.h = h; this.arg = arg == null ? "" : arg;
        }
        String encode() { return type + "|" + x + "|" + y + "|" + w + "|" + h + "|" + arg + (look.isEmpty() ? "" : "|" + look); }
        static Tile decode(String s) {
            String[] p = s.split("\\|", -1);
            if (p.length < 5) return null;
            try {
                Tile t = new Tile(p[0], Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]),
                        Integer.parseInt(p[4]), p.length > 5 ? p[5] : "");
                if (p.length > 6) t.look = p[6];
                return t;
            } catch (NumberFormatException e) { return null; }
        }
        boolean overlaps(int ox, int oy, int ow, int oh) {
            return x < ox + ow && ox < x + w && y < oy + oh && oy < y + h;
        }
    }

    static final class LP extends ViewGroup.LayoutParams {
        final Tile tile;
        LP(Tile t) { super(MATCH_PARENT, MATCH_PARENT); tile = t; }
    }

    final int gap;
    boolean editing;
    Listener listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private int lastW, lastH;

    // drag state
    private static final int NONE = 0, BODY = 1, RESIZE = 2, DELETE = 3, EMPTY = 4;
    private int mode = NONE;
    private boolean dragging;
    private View dragView;
    private Tile dragTile;
    private float downX, downY;
    private int tx, ty, tw, th;      // target cells while dragging
    private boolean targetOk;

    TileGrid(Context c) {
        super(c);
        gap = Ui.u(Ui.gap);
        setWillNotDraw(false);
    }

    float cellW() { return (getWidth() + gap) / (float) COLS; }
    float cellH() { return (getHeight() + gap) / (float) ROWS; }

    /** Pixel size a tile of w x h cells gets. */
    int pxW(int w) { return Math.round(w * cellW() - gap); }
    int pxH(int h) { return Math.round(h * cellH() - gap); }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        setMeasuredDimension(w, h);
        float cw = (w + gap) / (float) COLS, ch = (h + gap) / (float) ROWS;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            Tile t = ((LP) v.getLayoutParams()).tile;
            // from rounded edges, so that the last row never ends a pixel outside and loses its border
            v.measure(MeasureSpec.makeMeasureSpec(Math.round((t.x + t.w) * cw - gap) - Math.round(t.x * cw), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.round((t.y + t.h) * ch - gap) - Math.round(t.y * ch), MeasureSpec.EXACTLY));
        }
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        float cw = cellW(), ch = cellH();
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            Tile tile = ((LP) v.getLayoutParams()).tile;
            int left = Math.round(tile.x * cw), top = Math.round(tile.y * ch);
            v.layout(left, top, left + v.getMeasuredWidth(), top + v.getMeasuredHeight());
        }
        if ((r - l != lastW || b - t != lastH) && listener != null) {
            lastW = r - l; lastH = b - t;
            post(new Runnable() { @Override public void run() { listener.onGridSized(); } });
        }
    }

    private boolean occupied(int col, int row) {
        for (int i = 0; i < getChildCount(); i++) {
            Tile t = ((LP) getChildAt(i).getLayoutParams()).tile;
            if (t.overlaps(col, row, 1, 1)) return true;
        }
        return false;
    }

    private void cellRect(int x, int y, int w, int h) {
        float cw = cellW(), ch = cellH();
        rf.set(x * cw, y * ch, x * cw + w * cw - gap, y * ch + h * ch - gap);
    }

    /** Empty cells: faint rounded squares with a "+". */
    @Override protected void onDraw(Canvas c) {
        if (!editing) return;
        float cw = cellW(), ch = cellH(), rad = Ui.u(22), arm = Math.min(cw, ch) * 0.12f;
        for (int i = 0; i < COLS; i++)
            for (int j = 0; j < ROWS; j++) {
                if (occupied(i, j)) continue;
                cellRect(i, j, 1, 1);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1, Ui.u(1.5f)));
                paint.setColor(Ui.TEXT_3);
                paint.setAlpha(110);
                c.drawRoundRect(rf, rad, rad, paint);
                paint.setAlpha(170);
                paint.setStrokeWidth(Math.max(2, Ui.u(2.5f)));
                float mx = rf.centerX(), my = rf.centerY();
                c.drawLine(mx - arm, my, mx + arm, my, paint);
                c.drawLine(mx, my - arm, mx, my + arm, paint);
            }
        paint.setAlpha(255);
    }

    /** Badges over the tiles (delete x, resize handle) and the drop preview. */
    @Override protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        if (!editing) return;
        float br = Ui.u(24);
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (dragging && v == dragView) continue;
            drawBadges(c, v.getLeft() + v.getTranslationX(), v.getTop() + v.getTranslationY(),
                    v.getRight() + v.getTranslationX(), v.getBottom() + v.getTranslationY(), br);
        }
        if (dragging) {
            cellRect(tx, ty, tw, th);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(2, Ui.u(3)));
            paint.setColor(targetOk ? Ui.TEXT : 0xFFC3202B);
            c.drawRoundRect(rf, Ui.u(26), Ui.u(26), paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(targetOk ? Ui.TEXT : 0xFFC3202B);
            paint.setAlpha(40);
            c.drawRoundRect(rf, Ui.u(26), Ui.u(26), paint);
            paint.setAlpha(255);
            if (mode == RESIZE) {
                paint.setColor(Ui.TEXT);
                paint.setTextSize(Ui.u(30));
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface(Ui.medium);
                c.drawText(tw + " × " + th, rf.centerX(), rf.centerY() + Ui.u(10), paint);
            }
        }
    }

    private void drawBadges(Canvas c, float l, float t, float r, float b, float br) {
        // delete: round badge on the top-right corner
        // (whole at the edges of the grid)
        float cx = Math.min(r - br * 0.6f, getWidth() - br - 1), cy = Math.max(t + br * 0.6f, br + 1);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFC3202B);
        c.drawCircle(cx, cy, br, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setStrokeWidth(Math.max(2, Ui.u(3.5f)));
        paint.setStrokeCap(Paint.Cap.ROUND);
        float a = br * 0.38f;
        c.drawLine(cx - a, cy - a, cx + a, cy + a, paint);
        c.drawLine(cx - a, cy + a, cx + a, cy - a, paint);
        // resize: accent badge with a diagonal arrow on the bottom-right corner
        float hx = cx, hy = Math.min(b - br * 0.6f, getHeight() - br - 1);
        paint.setColor(Ui.ACCENT);
        c.drawCircle(hx, hy, br, paint);
        paint.setColor(Ui.ON_ACCENT);
        float s = br * 0.42f;
        c.drawLine(hx - s, hy - s, hx + s, hy + s, paint);
        c.drawLine(hx + s, hy + s, hx + s - s * 0.8f, hy + s, paint);
        c.drawLine(hx + s, hy + s, hx + s, hy + s - s * 0.8f, paint);
        c.drawLine(hx - s, hy - s, hx - s + s * 0.8f, hy - s, paint);
        c.drawLine(hx - s, hy - s, hx - s, hy - s + s * 0.8f, paint);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) { return editing; }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!editing || listener == null) return false;
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                mode = EMPTY; dragging = false; dragView = null; dragTile = null;
                downX = x; downY = y;
                float hit = Ui.u(24) * 1.9f;   // generous touch zone for the badges
                for (int i = getChildCount() - 1; i >= 0; i--) {
                    View v = getChildAt(i);
                    if (x < v.getLeft() - hit / 2 || x > v.getRight() + hit / 3
                            || y < v.getTop() - hit / 3 || y > v.getBottom() + hit / 3) continue;
                    boolean right = x > v.getRight() - hit;
                    if (right && y < v.getTop() + hit) mode = DELETE;
                    else if (right && y > v.getBottom() - hit) mode = RESIZE;
                    else if (x >= v.getLeft() && x <= v.getRight() && y >= v.getTop() && y <= v.getBottom()) mode = BODY;
                    else continue;
                    dragView = v; dragTile = ((LP) v.getLayoutParams()).tile;
                    break;
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (dragTile == null || mode == DELETE) return true;
                float dx = x - downX, dy = y - downY;
                if (!dragging && Math.hypot(dx, dy) > Ui.u(14)) {
                    dragging = true;
                    dragView.bringToFront();
                    dragView.setAlpha(0.75f);
                }
                if (!dragging) return true;
                float cw = cellW(), ch = cellH();
                Tile t = dragTile;
                if (mode == BODY) {
                    dragView.setTranslationX(dx); dragView.setTranslationY(dy);
                    tw = t.w; th = t.h;
                    tx = clamp(Math.round(t.x + dx / cw), 0, COLS - t.w);
                    ty = clamp(Math.round(t.y + dy / ch), 0, ROWS - t.h);
                } else {
                    tx = t.x; ty = t.y;
                    tw = clamp(Math.round(t.w + dx / cw), listener.minW(t), COLS - t.x);
                    th = clamp(Math.round(t.h + dy / ch), listener.minH(t), ROWS - t.y);
                }
                targetOk = listener.canPlace(t, tx, ty, tw, th);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP: {
                Tile t = dragTile;
                View v = dragView;
                int m = mode;
                boolean wasDrag = dragging;
                dragging = false; dragTile = null; dragView = null; mode = NONE;
                if (v != null) { v.setTranslationX(0); v.setTranslationY(0); v.setAlpha(1f); }
                if (wasDrag && t != null) {
                    if (targetOk && (tx != t.x || ty != t.y || tw != t.w || th != t.h)) {
                        t.x = tx; t.y = ty; t.w = tw; t.h = th;
                        listener.onTileChanged(t);
                    } else { requestLayout(); invalidate(); }
                    return true;
                }
                invalidate();
                if (Math.hypot(x - downX, y - downY) > Ui.u(14)) return true;
                if (m == DELETE) listener.onTileDelete(t);
                else if (m == BODY || m == RESIZE) listener.onTileTapped(t, v);
                else {
                    int col = (int) (x / cellW()), row = (int) (y / cellH());
                    if (col >= 0 && col < COLS && row >= 0 && row < ROWS && !occupied(col, row))
                        listener.onCellTapped(col, row);
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                if (dragView != null) { dragView.setTranslationX(0); dragView.setTranslationY(0); dragView.setAlpha(1f); }
                dragging = false; dragTile = null; dragView = null; mode = NONE;
                invalidate();
                return true;
        }
        return true;
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}
