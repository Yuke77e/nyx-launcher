package dev.noir.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Choices side by side on a rail; the marker stretches to the one touched: its front leaves first, its back follows. */
final class Segments extends LinearLayout {
    interface Pick { void pick(int which); }

    private final TextView[] all;
    private final Drawable marker = Ui.pill(Ui.ACCENT, 0);
    private int on;
    private float left, right;
    private ValueAnimator run;

    Segments(Context c, String[] names, int on, float size, int padX, int padY, final Pick pick) {
        super(c);
        this.on = on;
        all = new TextView[names.length];
        setBackground(Ui.pill(0, Ui.PILL_EDGE));
        int p = Ui.u(4);
        setPadding(p, p, p, p);
        for (int i = 0; i < names.length; i++) {
            final int which = i;
            TextView t = all[i] = Ui.text(c, Ui.medium, size, i == on ? Ui.ON_ACCENT : Ui.TEXT_2);
            t.setText(names[i]);
            t.setPadding(padX, padY, padX, padY);
            t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { pick.pick(which); } });
            addView(t);
        }
    }

    TextView[] buttons() { return all; }

    /** Moves the marker there, then does what follows. */
    void select(final int to, final Runnable then) {
        final int from = on;
        on = to;
        if (run != null) run.cancel();
        if (from == to || from < 0 || to < 0 || !Motion.on() || getWidth() == 0 || !isShown()) {
            colours(to, to, 1);
            invalidate();
            if (then != null) then.run();
            return;
        }
        final float l0 = left, r0 = right, l1 = all[to].getLeft(), r1 = all[to].getRight();
        final boolean forward = l1 > l0;
        run = ValueAnimator.ofFloat(0, 1);
        run.setDuration(Motion.time(260));
        run.setInterpolator(null);
        run.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                float t = a.getAnimatedFraction(), first = Motion.EASE.getInterpolation(Math.min(1, t * 1.5f)), last = Motion.move().getInterpolation(Math.max(0, (t - 0.18f) / 0.82f));
                left = l0 + (l1 - l0) * (forward ? last : first);
                right = r0 + (r1 - r0) * (forward ? first : last);
                colours(from, to, Math.min(1, t * 2));
                invalidate();
            } });
        run.addListener(new AnimatorListenerAdapter() {
            private boolean cut;
            @Override public void onAnimationCancel(Animator a) { cut = true; }
            @Override public void onAnimationEnd(Animator a) { run = null; if (!cut && then != null) then.run(); } });
        run.start();
    }

    private void colours(int from, int to, float t) {
        for (int i = 0; i < all.length; i++)
            all[i].setTextColor(i == to ? Landscape.mix(Ui.TEXT_2, Ui.ON_ACCENT, t) : i == from ? Landscape.mix(Ui.ON_ACCENT, Ui.TEXT_2, t) : Ui.TEXT_2);
    }

    @Override protected void dispatchDraw(Canvas c) {
        if (on >= 0 && on < all.length) {
            if (run == null) { left = all[on].getLeft(); right = all[on].getRight(); }
            // a spring may go past the end of the rail: not further than its padding
            float l = Math.max(getPaddingLeft() / 2f, Math.min(left, right - Ui.u(12))), r = Math.min(getWidth() - getPaddingRight() / 2f, right);
            marker.setBounds(Math.round(l), getPaddingTop(), Math.round(r), getHeight() - getPaddingBottom());
            marker.draw(c);
        }
        super.dispatchDraw(c);
    }
}
