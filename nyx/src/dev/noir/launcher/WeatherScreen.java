package dev.noir.launcher;

import android.view.ViewGroup;
import android.widget.FrameLayout;

/** The weather landscape on the whole screen. */
final class WeatherScreen {
    private final MainActivity m;
    WeatherView view;

    WeatherScreen(MainActivity m) { this.m = m; }

    boolean showing() { return view != null; }

    void show() {
        if (view != null) return;
        view = new WeatherView(m, true, new Runnable() { @Override public void run() { hide(); } });
        m.cover(view);
        ((FrameLayout) m.findViewById(android.R.id.content)).addView(view, new FrameLayout.LayoutParams(-1, -1));
        if (Motion.on()) {
            view.setAlpha(0);
            view.setScaleX(0.94f);
            view.setScaleY(0.94f);
            view.animate().alpha(1).scaleX(1).scaleY(1).setDuration(Motion.time(320)).setInterpolator(Motion.EASE).start();
        }
        if (System.currentTimeMillis() - m.weatherAt > 5 * 60_000L) m.refreshWeather();
    }

    void hide() {
        final WeatherView v = view;
        if (v == null) return;
        view = null;
        Runnable gone = new Runnable() { @Override public void run() { if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v); } };
        if (Motion.on()) v.animate().alpha(0).scaleX(0.96f).scaleY(0.96f).setDuration(180).withEndAction(gone).start(); else gone.run();
    }
}
