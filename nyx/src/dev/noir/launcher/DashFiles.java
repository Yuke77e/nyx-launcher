package dev.noir.launcher;

import android.graphics.BitmapFactory;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.List;

/** The photos and videos taken: a list, and each one on the whole screen. */
final class DashFiles {
    private final MainActivity m;
    private FrameLayout list, one;
    private MediaPlayer player;
    /** showing the journal of alerts rather than the photos and videos */
    private boolean journal;

    DashFiles(MainActivity m) { this.m = m; }

    private FrameLayout layer() {
        FrameLayout f = new FrameLayout(m);
        f.setBackgroundColor(0xFF000000);
        f.setClickable(true);
        ((FrameLayout) m.findViewById(android.R.id.content)).addView(f, new FrameLayout.LayoutParams(-1, -1));
        return f;
    }

    private static void drop(View v) { if (v != null && v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v); }

    /** true when it closed something */
    boolean back() {
        if (one != null) { closeOne(); show(); return true; }
        if (list != null) { drop(list); list = null; return true; }
        return false;
    }

    void hide() { closeOne(); drop(list); list = null; }

    void show(boolean alerts) { journal = alerts; show(); }

    private void show() {
        drop(list);
        list = layer();
        LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.u(40), Ui.u(24), Ui.u(40), Ui.u(100));
        List<File> l = journal ? DashClip.journalFiles() : DashClip.files();
        if (l.isEmpty()) col.addView(line("Rien pour l'instant", ""));
        else if (journal) {
            int right = 0, wrong = 0;
            for (File f : l) { if (f.getName().contains("_" + DashClip.RIGHT)) right++; else if (f.getName().contains("_" + DashClip.FALSE)) wrong++; }
            col.addView(line(l.size() + (l.size() > 1 ? " alertes" : " alerte"), "justes " + right + "   fausses " + wrong));
        }
        for (final File f : l) {
            boolean video = f.getName().endsWith(".mp4");
            boolean marked = f.getName().contains("_" + DashClip.RIGHT) || f.getName().contains("_" + DashClip.FALSE);
            View v = line(DashClip.title(f.getName()), journal ? marked ? "" : "à vérifier" : (DashClip.kept(f) ? "gardé   " : "") + (video ? "vidéo   " : "photo   ") + String.valueOf((f.length() / 100_000) / 10f).replace('.', ',') + " Mo");
            v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { open(f); } });
            col.addView(v, new LinearLayout.LayoutParams(-1, -2));
        }
        ScrollView s = new ScrollView(m);
        s.addView(col);
        list.addView(s, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout bar = bar(list);
        DashScreen.button(m, bar, "✕", new Runnable() { @Override public void run() { back(); } });
    }

    private View line(String left, String right) {
        LinearLayout r = new LinearLayout(m);
        r.setPadding(0, Ui.u(18), 0, Ui.u(18));
        TextView a = Ui.text(m, Ui.regular, 22, 0xFFF2F2F2), b = Ui.text(m, Ui.regular, 18, 0xFF9A9A9A);
        a.setText(left);
        b.setText(right);
        r.addView(a, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(b);
        return r;
    }

    private LinearLayout bar(FrameLayout f) {
        LinearLayout bar = new LinearLayout(m);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        p.setMargins(0, 0, Ui.u(20), Ui.u(20));
        f.addView(bar, p);
        return bar;
    }

    private void open(final File first) {
        closeOne();
        one = layer();
        final File[] f = {first};
        if (first.getName().endsWith(".jpg")) {
            ImageView v = new ImageView(m);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(first.getPath(), o);
            o.inSampleSize = Math.max(1, o.outWidth / 1920);
            o.inJustDecodeBounds = false;
            v.setImageBitmap(BitmapFactory.decodeFile(first.getPath(), o));
            one.addView(v, new FrameLayout.LayoutParams(-1, -1));
        } else one.addView(video(first), new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        LinearLayout bar = bar(one);
        if (journal) {
            for (final String mark : new String[]{DashClip.RIGHT, DashClip.FALSE}) {
                TextView t = DashScreen.button(m, bar, mark.equals(DashClip.RIGHT) ? "Juste" : "Fausse", new Runnable() { @Override public void run() {
                    DashClip.mark(f[0], mark);
                    closeOne();
                    show();
                } });
                if (first.getName().contains("_" + mark)) t.setBackground(Ui.pill(0xB0000000, 0xFFF2F2F2));
            }
        } else if (!first.getName().contains("_" + DashClip.BUTTON)) {
            final TextView[] k = new TextView[1];
            k[0] = DashScreen.button(m, bar, DashClip.kept(first) ? "Ne plus garder" : "Garder", new Runnable() { @Override public void run() {
                f[0] = DashClip.keep(f[0]);
                k[0].setText(DashClip.kept(f[0]) ? "Ne plus garder" : "Garder");
            } });
        }
        final TextView[] d = new TextView[1];
        d[0] = DashScreen.button(m, bar, "Supprimer", new Runnable() { @Override public void run() {
            if (!d[0].getText().toString().equals("Confirmer")) { d[0].setText("Confirmer"); return; }
            closeOne();
            if (!f[0].delete()) m.toast("Suppression impossible");
            show();
        } });
        DashScreen.button(m, bar, "✕", new Runnable() { @Override public void run() { back(); } });
    }

    private View video(final File f) {
        final FrameLayout box = new FrameLayout(m);
        final TextureView t = new TextureView(m);
        t.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) {
                try {
                    final MediaPlayer p = new MediaPlayer();
                    player = p;
                    p.setDataSource(f.getPath());
                    p.setSurface(new Surface(s));
                    p.setLooping(true);
                    p.setOnPreparedListener(new MediaPlayer.OnPreparedListener() { @Override public void onPrepared(MediaPlayer x) {
                        if (player != x) return;
                        float[] k = DashGl.fit(box.getWidth(), box.getHeight(), Math.max(1, x.getVideoWidth()), Math.max(1, x.getVideoHeight()), false);
                        t.setScaleX(k[0]);
                        t.setScaleY(k[1]);
                        x.start();
                    } });
                    p.setOnErrorListener(new MediaPlayer.OnErrorListener() { @Override public boolean onError(MediaPlayer x, int a, int b) { m.toast("Lecture impossible"); return true; } });
                    p.prepareAsync();
                } catch (Exception e) { DashLog.d("Lecture " + e); m.toast("Lecture impossible"); }
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) { }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { stop(); return true; }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { }
        });
        t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            try { if (player != null) { if (player.isPlaying()) player.pause(); else player.start(); } } catch (IllegalStateException ignored) { } } });
        box.addView(t, new FrameLayout.LayoutParams(-1, -1));
        return box;
    }

    private void stop() { MediaPlayer p = player; player = null; if (p != null) p.release(); }

    private void closeOne() { stop(); drop(one); one = null; }
}
