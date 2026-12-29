package dev.noir.launcher;

import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** A plate of brushed metal with a polished rim; the reflections of the rim follow those of the picture behind. */
final class Metal extends Pane {
    private static final Set<Drawable> live = Collections.newSetFromMap(new WeakHashMap<Drawable, Boolean>());
    private static float turned;
    private static BitmapShader brushed;

    /** The light has moved (0 to 1, then over again). */
    static void light(float at) {
        if (Math.abs(at - turned) < 0.002f) return;
        turned = at;
        for (Drawable d : new ArrayList<>(live)) d.invalidateSelf();
    }

    private final boolean rim, bright;
    private final Paint skin = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), low = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix at = new Matrix();
    private final RectF r = new RectF();
    private LinearGradient shine;
    private float span;

    /** @param bright a pale plate: its rim is darker than itself in places */
    Metal(int top, int bottom, boolean rim, boolean bright, float radius) {
        super(top, bottom, 0, 0, radius);
        this.rim = rim;
        this.bright = bright;
        if (brushed == null) brushed = Wall.brushed(7);
        skin.setShader(brushed);
        line.setStyle(Paint.Style.STROKE);
        low.setStyle(Paint.Style.STROKE);
        low.setColor(bright ? 0x1F000000 : 0x66000000);
        if (rim) live.add(this);
    }

    private float thick = 1;
    @Override Pane worn(Theme t, int under) { thick = t.stroke; return super.worn(t, under); }

    private Tone tone = Tone.NONE;
    /** The colour of its reflections. */
    Metal lit(Tone k) { tone = k; return this; }
    @Override Pane toned(Tone k, boolean light) { super.toned(k, light); return lit(k); }

    @Override protected void onBoundsChange(Rect b) {
        super.onBoundsChange(b);
        if (!rim || box.isEmpty()) return;
        // dark and bright bands, as a chromed edge shows them
        span = Math.max(Ui.u(260), (box.width() + box.height()) * 0.62f);
        int[] c = bright ? new int[] { 0xFFFFFFFF, 0xFF8E979F, 0xFFE9EDF0, 0xFFFFFFFF, 0xFF77818A, 0xFFC4CBD1, 0xFFFFFFFF }
                : new int[] { 0xE6F4F7F9, 0xFF4A5158, 0xFF2B3036, 0xFFA9B2BA, 0xFF343A40, 0xFF5D656D, 0xE6F4F7F9 };
        for (int i = 0; i < c.length; i++) c[i] = tone.on(c[i]);
        shine = new LinearGradient(0, 0, span * 0.8f, span * 0.6f, c, new float[] { 0, 0.16f, 0.38f, 0.50f, 0.60f, 0.86f, 1 }, Shader.TileMode.REPEAT);
        line.setShader(shine);
    }

    @Override public void draw(Canvas c) {
        super.draw(c);
        if (!bare) c.drawRoundRect(box, radius, radius, skin);
        if (!rim || shine == null) return;
        float w = Math.max(1, Ui.u(1.8f * thick));
        at.setTranslate(box.left + span * turned, box.top);
        shine.setLocalMatrix(at);
        r.set(box.left + w * 1.5f, box.top + w * 1.5f, box.right - w * 1.5f, box.bottom - w * 1.5f);
        low.setStrokeWidth(w);
        c.drawRoundRect(r, Math.max(1, radius - w * 1.5f), Math.max(1, radius - w * 1.5f), low);
        r.set(box.left + w / 2, box.top + w / 2, box.right - w / 2, box.bottom - w / 2);
        line.setStrokeWidth(w);
        c.drawRoundRect(r, Math.max(1, radius - w / 2), Math.max(1, radius - w / 2), line);
    }

    @Override public void setAlpha(int a) { super.setAlpha(a); skin.setAlpha(a); line.setAlpha(a); }
}
