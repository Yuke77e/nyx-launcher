package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * A pane that bends what is behind it: near its rim the glass is rounded, and the light coming through is turned inwards.
 * What is behind is the picture of the home screens (Backdrop), known here as a small bitmap: the rim is drawn as a few
 * nested outlines, each showing that picture shrunk a little more towards the middle.
 */
final class Lens extends Pane {
    // ---- the picture behind

    private static Bitmap sheet;
    private static final Set<Drawable> live = Collections.newSetFromMap(new WeakHashMap<Drawable, Boolean>());

    /** The picture behind has changed; null: there is none. */
    static void behind(Bitmap b) {
        sheet = b;
        for (Drawable d : new ArrayList<>(live)) if (!(d instanceof Lens) || ((Lens) d).looks()) d.invalidateSelf();
    }

    /** All the panes there are. */
    static List<Lens> panes() {
        List<Lens> all = new ArrayList<>();
        for (Drawable d : live) if (d instanceof Lens) all.add((Lens) d);
        return all;
    }

    /** the user's settings: how much the glass blurs (0 to 1) and bends (1: as the theme does) */
    static float blur, bends = 1;

    /** The view a drawable is the background of, even inside another drawable. */
    static View host(Drawable d) {
        Drawable.Callback c = d.getCallback();
        while (c instanceof Drawable) c = ((Drawable) c).getCallback();
        return c instanceof View ? (View) c : null;
    }

    // ---- the pane

    private final int rim;
    private final float strength;
    private final Paint through = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix at = new Matrix();
    private final RectF r = new RectF();
    private Bitmap shown, own;
    private BitmapShader pic;
    private float ownX, ownY, ownW, ownH;
    private final int[] place = new int[2];

    /** @param rim colour of the light caught by the rim, at its brightest; 0: none
     *  @param strength how much it bends, 1 as usual, 0 not at all */
    Lens(int top, int bottom, int rim, float strength, float radius) {
        super(top, bottom, 0, 0, radius);
        this.rim = rim;
        this.strength = strength;
        through.setStyle(Paint.Style.STROKE);
        line.setStyle(Paint.Style.STROKE);
        live.add(this);
    }

    private float thick = 1;
    /** the graphics chip draws it with the ground (Backdrop): nothing is left to draw here but the colour of a cover */
    private boolean onChip;
    void onChip(boolean on) { if (on != onChip) { onChip = on; invalidateSelf(); } }
    boolean onChip() { return onChip; }

    /** it is drawn here, with what is behind it */
    private boolean looks() { return !onChip && !bare && own == null && strength > 0; }

    /** the chip can draw it: it bends, and nothing special is behind it */
    boolean plain() { return own == null && !bare && rim != 0 && strength > 0 && !box.isEmpty(); }

    /** What the chip needs to draw it with its corner at x, y. */
    void tell(float[] v, int a, float x, float y) {
        float hw = box.width() / 2, hh = box.height() / 2;
        v[a] = x + box.left + hw; v[a + 1] = y + box.top + hh; v[a + 2] = hw; v[a + 3] = hh;
        v[a + 4] = Math.min(radius, Math.min(hw, hh));
        v[a + 5] = bezel();
        v[a + 6] = strength * bends * 2.4f;
        v[a + 7] = blur;
        v[a + 8] = Ui.theme.film;
        v[a + 9] = Math.max(0.6f, Ui.u(thick));
        Passes.State.colour(head(), v, a + 10); v[a + 13] = (head() >>> 24) / 255f;
        Passes.State.colour(foot(), v, a + 14); v[a + 17] = (foot() >>> 24) / 255f;
    }

    private float bezel() { return Math.min(Ui.u(28), Math.min(box.width(), box.height()) * 0.24f); }
    @Override Pane worn(Theme t, int under) { thick = t.stroke; return super.worn(t, under); }

    /** For a picture of a theme: what is behind, and where it is around this pane. */
    Lens over(Bitmap b, float x, float y, float w, float h) { own = b; ownX = x; ownY = y; ownW = w; ownH = h; return this; }

    @Override protected void onBoundsChange(Rect b) {
        super.onBoundsChange(b);
        if (rim == 0 || box.isEmpty()) return;
        // lit from the upper left; the light that went through gathers on the opposite side
        float d = Math.min(box.width(), box.height());
        int c = rim & 0xFFFFFF, a = rim >>> 24;
        if (Ui.theme.film > 0) {
            // a film of oil on the rim
            int[] film = { rim, Landscape.mix(rim, 0xFF9CB4FF, 0.6f), Landscape.mix(rim, 0xFFE79CFF, 0.6f), Landscape.mix(rim, 0xFFFFC79A, 0.6f), Landscape.mix(rim, 0xFF9FF0D6, 0.6f) };
            int[] much = { 90, 40, 26, 34, 64 };
            for (int i = 0; i < 5; i++) film[i] = film[i] & 0xFFFFFF | a * much[i] / 100 << 24;
            line.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom, film, null, Shader.TileMode.CLAMP));
            return;
        }
        line.setShader(new LinearGradient(box.left, box.top, box.left + d * 0.9f + (box.width() - d) * 0.5f, box.top + d * 0.9f + (box.height() - d) * 0.5f,
                new int[] { rim, c | a * 30 / 100 << 24, c | a * 14 / 100 << 24, c | a * 60 / 100 << 24 }, new float[] { 0, 0.32f, 0.62f, 1 }, Shader.TileMode.CLAMP));
    }

    /** How far the ray is turned at this share of the way from the rim (0) to the flat part (1), for a glass one unit thick. */
    static float turn(float t) {
        float q = 1 - Math.max(0.01f, t), up = 1 - q * q * q * q, high = (float) Math.sqrt(Math.sqrt(up));
        double slope = q * q * q / (high * high * high), in = Math.atan(slope), out = Math.asin(Math.sin(in) / 1.5);
        return (float) Math.tan(in - out) * (0.35f + 0.65f * high);
    }

    @Override public void draw(Canvas c) {
        if (onChip) { glowing(c); return; }
        Bitmap b = own != null ? own : sheet;
        if (!bare && b != null && strength > 0 && !box.isEmpty()) bend(c, b);
        super.draw(c);
        if (rim == 0) return;
        // a hairline of light, and its glow just inside
        float w = Math.max(1, Ui.u(1.3f * thick));
        for (int i = 0; i < 3; i++) {
            float in = i == 0 ? w / 2 : w * (0.5f + i * 1.6f), wide = i == 0 ? w : w * 2.2f;
            r.set(box.left + in, box.top + in, box.right - in, box.bottom - in);
            line.setStrokeWidth(wide);
            line.setAlpha(i == 0 ? 255 : i == 1 ? 52 : 26);
            c.drawRoundRect(r, Math.max(1, radius - in), Math.max(1, radius - in), line);
        }
    }

    /** Under a veil of this colour. */
    private static ColorFilter sunk(int veil) {
        float a = (veil >>> 24) / 255f, k = 1 - a;
        return new ColorMatrixColorFilter(new float[] { k, 0, 0, 0, a * (veil >> 16 & 255), 0, k, 0, 0, a * (veil >> 8 & 255), 0, 0, k, 0, a * (veil & 255), 0, 0, 0, 1, 0 });
    }

    private int veiled;

    private void bend(Canvas c, Bitmap b) {
        float x, y, w, h;
        int veil = 0;
        if (own != null) { x = ownX; y = ownY; w = ownW; h = ownH; }
        else {
            View v = host(this);
            if (v == null) return;
            for (ViewParent q = v.getParent(); q instanceof ViewGroup; q = q.getParent()) {
                ViewGroup g = (ViewGroup) q;
                if (g.getChildCount() > 0 && g.getChildAt(0) instanceof Backdrop) break;
                Drawable under = g.getBackground();
                if (under instanceof Page) { veil = ((Page) under).veil; break; }
                if (under instanceof ColorDrawable && ((ColorDrawable) under).getAlpha() == 255) return;      // the picture is hidden here
            }
            View root = v.getRootView();
            v.getLocationInWindow(place);
            x = -place[0]; y = -place[1]; w = root.getWidth(); h = root.getHeight();
        }
        if (w <= 0 || h <= 0) return;
        if (shown != b) { shown = b; pic = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); }
        float bezel = bezel(), thick = strength * bends * bezel * 5.5f, step = Math.max(1.5f, Ui.u(2)), cx = box.centerX(), cy = box.centerY();
        int n = Math.max(3, Math.round(bezel / step));
        step = bezel / n;
        through.setStrokeWidth(step + 1);
        if (veil != veiled) { veiled = veil; through.setColorFilter(veil == 0 ? null : sunk(veil)); }
        if (blur > 0 && Living.on()) {
            // the picture is small, so soft: as the chip draws it when the pane is at rest
            at.setScale(w / b.getWidth(), h / b.getHeight());
            at.postTranslate(x, y);
            pic.setLocalMatrix(at);
            through.setShader(pic);
            through.setStyle(Paint.Style.FILL);
            through.setAlpha(blur < 0.5f ? 140 : 255);
            c.drawRoundRect(box, radius, radius, through);
            through.setStyle(Paint.Style.STROKE);
            through.setAlpha(255);
        }
        for (int i = 0; i < n; i++) {
            float d = (i + 0.5f) * step, s = thick * turn(d / bezel);
            at.setScale(w / b.getWidth(), h / b.getHeight());
            at.postTranslate(x, y);
            at.postScale(1 / Math.max(0.3f, 1 - s / (box.width() / 2)), 1 / Math.max(0.3f, 1 - s / (box.height() / 2)), cx, cy);
            pic.setLocalMatrix(at);
            through.setShader(pic);
            r.set(box.left + d, box.top + d, box.right - d, box.bottom - d);
            c.drawRoundRect(r, Math.max(1, radius - d), Math.max(1, radius - d), through);
        }
    }

    @Override public void setAlpha(int a) { super.setAlpha(a); through.setAlpha(a); }

    /** The same picture, sunk in the ground colour: what stands behind a whole page. */
    static final class Page extends Drawable {
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final int veil;
        Page(int veil) { this.veil = veil; live.add(this); }
        @Override public void draw(Canvas c) {
            c.drawColor(Ui.BG);
            if (sheet == null) return;
            c.drawBitmap(sheet, null, getBounds(), p);
            c.drawColor(veil);
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
