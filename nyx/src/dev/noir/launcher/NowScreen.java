package dev.noir.launcher;

import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/** What plays, on the whole screen, with the cover dimmed behind. A touch outside the controls brings Noir back. */
final class NowScreen {
    static final String DEFAULT = "p=cover,title,artist,bar,buttons";

    private final MainActivity m;
    private FrameLayout layer;
    private ImageView back;
    private Bitmap shown;

    NowScreen(MainActivity m) { this.m = m; }

    boolean showing() { return layer != null; }

    void show() {
        if (layer != null) return;
        layer = new FrameLayout(m);
        Ui.page(layer);
        layer.setClickable(true);
        back = new ImageView(m);
        back.setScaleType(ImageView.ScaleType.CENTER_CROP);
        back.setAlpha(.22f);
        shown = null;
        layer.addView(back, new FrameLayout.LayoutParams(-1, -1));
        LiviPlayer player = new LiviPlayer(m, m.prefs.getString("nowScreen", DEFAULT));
        player.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { hide(); } });
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-1, -1);
        pl.setMargins(Ui.u(40), Ui.u(60), Ui.u(40), Ui.u(30));
        layer.addView(player, pl);
        TextView livi = Ui.text(m, Ui.medium, 16, Ui.TEXT_2);
        livi.setText("LIVI");
        livi.setBackground(Ui.pill(0, Ui.PILL_EDGE));
        livi.setPadding(Ui.u(22), Ui.u(10), Ui.u(22), Ui.u(10));
        livi.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { hide(); m.openLivi(); } });
        FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        ll.setMargins(0, Ui.u(20), Ui.u(24), 0);
        layer.addView(livi, ll);
        ((FrameLayout) m.findViewById(android.R.id.content)).addView(layer, new FrameLayout.LayoutParams(-1, -1));
        refresh();
    }

    /** the cover behind follows the track */
    void refresh() {
        if (layer == null) return;
        Bitmap now = m.prefs.getBoolean("nowBackdrop", true) ? LiviMedia.cover : null;
        if (now == shown) return;
        shown = now;
        // shrunk to a few pixels then stretched: a soft blur that costs nothing
        back.setImageBitmap(now == null ? null : Bitmap.createScaledBitmap(now, 24, 24, true));
    }

    void hide() {
        if (layer == null) return;
        if (layer.getParent() != null) ((ViewGroup) layer.getParent()).removeView(layer);
        layer = null;
        back = null;
    }
}
