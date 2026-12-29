package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

/** The guidance widget. */
final class GuideView extends View {
    private final GuideArt art = new GuideArt();
    private final String parts;

    GuideView(Context c, String parts) {
        super(c);
        this.parts = parts;
    }

    /** -1 the theme's colour, -2 the accent, else one of the night colours. */
    private static int colour(String arg, String key, int def) {
        int c = NightSpec.num(arg, key, def);
        return c == -2 ? Ui.ACCENT : c < 0 || c >= NightItem.COLOURS.length ? Ui.TEXT : NightItem.COLOURS[c];
    }

    @Override protected void onDraw(Canvas c) {
        float pad = Math.min(Ui.u(18), Math.min(getWidth(), getHeight()) * .09f);
        String arg = GuideArt.upgrade(parts);
        art.draw(c, pad, pad, getWidth() - pad, getHeight() - pad, Nav.state, arg, colour(arg, "c", -1), Ui.TEXT_2, colour(arg, "ac", -1));
        postInvalidateDelayed(1000);
    }
}
