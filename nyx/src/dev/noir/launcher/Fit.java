package dev.noir.launcher;

import android.content.Context;
import android.text.Layout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.method.TransformationMethod;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextClock;
import android.widget.TextView;

/**
 * A line of text that draws in a little when its place is too narrow: first the space between letters, then their size;
 * only after that is it cut.
 */
class Fit extends TextView {
    private final Squeeze squeeze = new Squeeze(this);

    Fit(Context c) { super(c); }

    @Override protected void onDraw(android.graphics.Canvas c) { ghost(this, c); super.onDraw(c); }

    /** On a display of seven bars, or of points, those that are out can be made out behind the figures. */
    static void ghost(TextView v, android.graphics.Canvas c) {
        Layout l = v.getLayout();
        if (!Ui.theme.ghost || l == null) return;
        TextPaint p = new TextPaint(v.getPaint());
        p.setColor(faint(v.getCurrentTextColor()));
        for (int i = 0; i < l.getLineCount(); i++) {
            String all = out(l.getText().subSequence(l.getLineStart(i), l.getLineEnd(i)), v.getTypeface());
            if (all != null) c.drawText(all, v.getTotalPaddingLeft() + l.getLineLeft(i), v.getTotalPaddingTop() + l.getLineBaseline(i), p);
        }
    }

    static int faint(int colour) { return Landscape.alpha(colour | 0xFF000000, Ui.theme.dots ? 0.13f : Ui.isLight ? 0.07f : 0.075f); }

    /** The whole cell of each figure of these; null: this isn't such a display. */
    static String out(CharSequence s, android.graphics.Typeface f) {
        Theme t = Ui.theme;
        if (!t.ghost || t.figures != null || s.length() > 8 || (t.dots ? f != Ui.thin : f != Ui.light && f != Ui.semibold)) return null;
        StringBuilder all = new StringBuilder();
        boolean any = false;
        for (int j = 0; j < s.length(); j++) { char q = s.charAt(j); boolean d = q >= '0' && q <= '9' || t.dots && q == '-'; any |= d; all.append(d ? t.dots ? '\uE000' : '8' : q == ':' || q == ',' || q == '.' ? q : ' '); }
        return any ? all.toString() : null;
    }

    /** Lines that were cut by hand draw in together, rather than being cut again. */
    static void whole(TextView v) { if (v instanceof Fit) ((Fit) v).squeeze.whole = true; }

    /** A figure and its unit, side by side: the figure leaves the unit its place. */
    static final class Pair extends android.widget.LinearLayout {
        Pair(Context c) { super(c); }
        @Override protected void onMeasure(int ws, int hs) {
            if (getChildCount() == 2 && getChildAt(0) instanceof Fit && getChildAt(1) instanceof Fit && View.MeasureSpec.getMode(ws) != View.MeasureSpec.UNSPECIFIED) {
                Fit figure = (Fit) getChildAt(0), unit = (Fit) getChildAt(1);
                int left = View.MeasureSpec.getSize(ws) - getPaddingLeft() - getPaddingRight();
                if (unit.getVisibility() != GONE) left -= unit.squeeze.natural() + ((MarginLayoutParams) unit.getLayoutParams()).leftMargin;
                if (left != figure.squeeze.most) { figure.squeeze.most = left; figure.forceLayout(); }
            }
            super.onMeasure(ws, hs);
        }
    }

    @Override public void setTextSize(int unit, float size) { super.setTextSize(unit, size); if (squeeze != null) squeeze.sized(); }
    @Override public void setLetterSpacing(float s) { super.setLetterSpacing(s); if (squeeze != null) squeeze.sized(); }
    @Override public void requestLayout() { if (squeeze == null || !squeeze.busy) super.requestLayout(); }
    @Override protected void onMeasure(int ws, int hs) {
        if (View.MeasureSpec.getMode(ws) != View.MeasureSpec.UNSPECIFIED) squeeze.into(View.MeasureSpec.getSize(ws));
        super.onMeasure(ws, hs);
    }
    @Override protected void onTextChanged(CharSequence s, int start, int before, int after) {
        super.onTextChanged(s, start, before, after);
        // a view of a fixed width isn't measured again for a new text
        ViewGroup.LayoutParams p = getLayoutParams();
        if (squeeze != null && getWidth() > 0 && p != null && p.width != ViewGroup.LayoutParams.WRAP_CONTENT && squeeze.into(getWidth())) requestLayout();
    }

    /** The same for a clock. */
    static final class Clock extends TextClock {
        private final Squeeze squeeze = new Squeeze(this);
        Clock(Context c) { super(c); }
        @Override protected void onDraw(android.graphics.Canvas c) { ghost(this, c); super.onDraw(c); }
        @Override public void setTextSize(int unit, float size) { super.setTextSize(unit, size); if (squeeze != null) squeeze.sized(); }
        @Override public void setLetterSpacing(float s) { super.setLetterSpacing(s); if (squeeze != null) squeeze.sized(); }
        @Override public void requestLayout() { if (squeeze == null || !squeeze.busy) super.requestLayout(); }
        @Override protected void onMeasure(int ws, int hs) {
            if (View.MeasureSpec.getMode(ws) != View.MeasureSpec.UNSPECIFIED) squeeze.into(View.MeasureSpec.getSize(ws));
            super.onMeasure(ws, hs);
        }
    }

    private static final class Squeeze {
        private static final float LEAST = 0.74f;
        private final TextView v;
        /** as asked for */
        private float size, spacing;
        boolean busy, whole;
        /** no wider than this, whatever the room */
        int most = Integer.MAX_VALUE;

        Squeeze(TextView v) { this.v = v; size = v.getTextSize(); }

        void sized() { if (!busy) { size = v.getTextSize(); spacing = v.getLetterSpacing(); } }

        /** @return whether something changed */
        boolean into(int width) {
            CharSequence s = v.getText();
            int room = Math.min(most, width - v.getCompoundPaddingLeft() - v.getCompoundPaddingRight());
            boolean one = v.getMaxLines() == 1 || whole || v instanceof TextClock;
            if (!one || room <= 0 || s == null || s.length() == 0 || v.getEllipsize() == TextUtils.TruncateAt.MARQUEE) return set(size, spacing);
            s = seen(s);
            TextPaint p = asked();
            if (wide(s, p) <= room) return set(size, spacing);
            float close = Math.min(spacing, 0.02f);
            p.setLetterSpacing(close);
            float w = wide(s, p);
            return set(w <= room ? size : size * Math.max(LEAST, (room - 1) / w), close);
        }

        /** How wide it would be at the size asked for. */
        int natural() { CharSequence s = v.getText(); return s.length() == 0 ? 0 : (int) wide(seen(s), asked()); }

        private CharSequence seen(CharSequence s) { TransformationMethod how = v.getTransformationMethod(); return how == null ? s : how.getTransformation(s, v); }

        private TextPaint asked() {
            TextPaint p = new TextPaint(v.getPaint());
            p.setTextSize(size);
            p.setLetterSpacing(spacing);
            return p;
        }

        private static float wide(CharSequence s, TextPaint p) { return (float) Math.ceil(Layout.getDesiredWidth(s, p)); }

        private boolean set(float to, float space) {
            if (Math.abs(v.getTextSize() - to) < 0.05f && Math.abs(v.getLetterSpacing() - space) < 0.0005f) return false;
            busy = true;
            v.setTextSize(TypedValue.COMPLEX_UNIT_PX, to);
            v.setLetterSpacing(space);
            busy = false;
            return true;
        }
    }
}
