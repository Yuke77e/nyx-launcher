package dev.noir.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

/**
 * Nyx's mark over the whole screen while LIVI opens behind it at start-up: boot.sh sends the broadcast, starts LIVI,
 * then presses Home. LIVI cannot start without its window, so it is hidden instead. Gone after SHOWN, or at a touch.
 */
public final class Curtain extends BroadcastReceiver {
    static final long SHOWN = 11000;
    static View up;

    @Override public void onReceive(Context c, Intent i) { show(c.getApplicationContext()); }

    static void show(Context c) {
        if (up != null || !Over.allowed(c)) return;
        final FrameLayout black = new FrameLayout(c);
        black.setBackgroundColor(0xFF000000);
        Intro mark = new Intro(c);
        // the animation once per start: if Nyx has just played it, only the finished mark
        if (Intro.shown) mark.fixed = Intro.DRAW;
        Intro.shown = true;
        black.addView(mark, new FrameLayout.LayoutParams(-1, -1));
        final Runnable away = new Runnable() { @Override public void run() { remove(black); } };
        View.OnClickListener touch = new View.OnClickListener() { @Override public void onClick(View v) { away.run(); } };
        black.setOnClickListener(touch);
        mark.setOnClickListener(touch);
        if (!Over.put(black, Over.at(-1, -1, 0, 0, 0, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN))) return;
        up = black;
        new Handler(Looper.getMainLooper()).postDelayed(away, SHOWN);
    }

    private static void remove(View v) {
        if (up != v) return;
        up = null;
        try { ((WindowManager) v.getContext().getSystemService(Context.WINDOW_SERVICE)).removeView(v); } catch (Exception ignored) {}
    }
}
