package dev.noir.launcher;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

/** The guidance on the whole screen: white on black, nothing else. A touch brings Noir back. */
final class NavScreen {
    static final String DEFAULT = "p=arrow,dist,road,lanes,current,eta,left;pos=1;c=0";

    private final MainActivity m;
    private FrameLayout layer;
    private boolean opened, wasActive;

    NavScreen(MainActivity m) { this.m = m; }

    boolean showing() { return layer != null; }

    void show() {
        if (layer != null) return;
        layer = new FrameLayout(m);
        layer.setBackgroundColor(0xFF000000);
        layer.setClickable(true);
        layer.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { hide(); } });
        FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(-1, -1);
        gl.setMargins(Ui.u(40), Ui.u(60), Ui.u(40), Ui.u(30));
        layer.addView(new GuideView(m, m.prefs.getString("navScreen", DEFAULT)), gl);
        TextView livi = Ui.text(m, Ui.medium, 16, 0xFFBBBBBB);
        livi.setText("Carte");
        livi.setBackground(Ui.pill(0, 0x44FFFFFF));
        livi.setPadding(Ui.u(22), Ui.u(10), Ui.u(22), Ui.u(10));
        livi.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { hide(); m.openLivi(); } });
        FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        ll.setMargins(0, Ui.u(20), Ui.u(24), 0);
        layer.addView(livi, ll);
        ((FrameLayout) m.findViewById(android.R.id.content)).addView(layer, new FrameLayout.LayoutParams(-1, -1));
    }

    void hide() {
        if (layer == null) return;
        if (layer.getParent() != null) ((ViewGroup) layer.getParent()).removeView(layer);
        layer = null;
        opened = false;
    }

    /** With "open by itself": when a route starts, from the home screen; it leaves when the route ends. */
    void watch(boolean active) {
        if (active && !wasActive && m.prefs.getBoolean("navOpen", false) && m.resumed && m.atHome()) { show(); opened = true; }
        if (!active && wasActive && opened) hide();
        wasActive = active;
    }
}
