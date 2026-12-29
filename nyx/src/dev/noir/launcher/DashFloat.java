package dev.noir.launcher;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

/** What the dashcam shows above the other apps (CarPlay): the rear when reversing, the alerts, a small picture. */
final class DashFloat {
    private static View back, note, key;
    private static DashPane mini;
    /** the rear was closed with a touch: not again before the next reverse */
    private static boolean shut;

    private DashFloat() { }

    static boolean allowed() {
        if (Dash.app == null) return false;
        if (Build.VERSION.SDK_INT < 23) return true;
        try { return (Boolean) Class.forName("android.provider.Settings").getMethod("canDrawOverlays", Context.class).invoke(null, Dash.app); }
        catch (Exception e) { return false; }
    }

    private static WindowManager wm() { return (WindowManager) Dash.app.getSystemService(Context.WINDOW_SERVICE); }

    private static WindowManager.LayoutParams at(int w, int h, int flags) {
        return new WindowManager.LayoutParams(w, h, Build.VERSION.SDK_INT >= 26 ? 2038 : WindowManager.LayoutParams.TYPE_PHONE,
                flags | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
    }

    private static boolean add(View v, WindowManager.LayoutParams p) {
        try { wm().addView(v, p); return true; } catch (RuntimeException e) { DashLog.d("Superposition " + e); return false; }
    }

    private static void remove(View v) { if (v != null) try { wm().removeViewImmediate(v); } catch (RuntimeException ignored) { } }

    /** Main thread; after any change of state. */
    static void update() {
        if (Dash.app == null) return;
        Ui.init(Dash.app);
        boolean may = allowed();
        boolean here = may && Dash.running() && Dash.here, wantBack = here && Dash.reversing;
        if (!wantBack) shut = false;
        if (wantBack && back == null && !shut) {
            DashPane p = new DashPane(Dash.app, false);
            p.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { remove(back); back = null; shut = true; } });
            if (add(p, at(-1, -1, 0))) back = p;
        } else if (!wantBack && back != null) { remove(back); back = null; }

        boolean wantKey = here && !Dash.nyxVisible && !Dash.reversing && Dash.flag("dashKey", false);
        if (wantKey && key == null) addKey();
        else if (!wantKey && key != null) { remove(key); key = null; }

        boolean wantMini = here && !Dash.nyxVisible && !Dash.reversing && Dash.flag("dashMini", false);
        if (wantMini && mini == null) {
            int[] sizes = {260, 360, 480};
            int w = Ui.u(sizes[Dash.prefs.getInt("dashMiniSize", 1)]);
            final DashPane p = new DashPane(Dash.app, true);
            final WindowManager.LayoutParams lp = at(w, w * 9 / 16, 0);
            lp.gravity = Gravity.TOP | Gravity.LEFT;
            lp.x = Dash.prefs.getInt("dashMiniX", Ui.u(1280) - w - Ui.u(20));
            lp.y = Dash.prefs.getInt("dashMiniY", Ui.u(20));
            p.setOnTouchListener(new View.OnTouchListener() {
                float dx, dy; int x, y; boolean moved;
                @Override public boolean onTouch(View v, MotionEvent e) {
                    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { dx = e.getRawX(); dy = e.getRawY(); x = lp.x; y = lp.y; moved = false; }
                    else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                        if (Math.abs(e.getRawX() - dx) + Math.abs(e.getRawY() - dy) > Ui.u(14)) moved = true;
                        if (moved) { lp.x = x + Math.round(e.getRawX() - dx); lp.y = y + Math.round(e.getRawY() - dy); wm().updateViewLayout(p, lp); }
                    } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                        if (moved) Dash.prefs.edit().putInt("dashMiniX", lp.x).putInt("dashMiniY", lp.y).apply();
                        else Dash.app.startActivity(new Intent(Dash.app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("dash", true));
                    }
                    return true;
                }
            });
            if (add(p, lp)) mini = p;
        } else if (!wantMini && mini != null) { remove(mini); mini = null; }
    }

    static void resized() { remove(mini); mini = null; update(); }

    /** the round button that takes a photo or a video */
    private static void addKey() {
        final int w = Ui.u(84);
        final View v = new View(Dash.app) {
            final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                if (isShown()) postInvalidateDelayed(200);
                float r = getWidth() / 2f;
                boolean done = SystemClock.elapsedRealtime() - DashClip.noteAt < 1200;
                p.setColor(0xB0000000);
                c.drawCircle(r, r, r, p);
                p.setColor(DashClip.recording() ? 0xFFFF2D2D : done ? 0xFFF2F2F2 : 0xFF9A9A9A);
                c.drawCircle(r, r, r * (DashClip.recording() ? .5f : .36f), p);
            }
        };
        final WindowManager.LayoutParams lp = at(w, w, 0);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = Dash.prefs.getInt("dashKeyX", Ui.u(1280) - w - Ui.u(20));
        lp.y = Dash.prefs.getInt("dashKeyY", Ui.u(560));
        v.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy; int x, y; boolean moved;
            @Override public boolean onTouch(View q, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { dx = e.getRawX(); dy = e.getRawY(); x = lp.x; y = lp.y; moved = false; }
                else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    if (Math.abs(e.getRawX() - dx) + Math.abs(e.getRawY() - dy) > Ui.u(24)) moved = true;
                    if (moved) { lp.x = x + Math.round(e.getRawX() - dx); lp.y = y + Math.round(e.getRawY() - dy); wm().updateViewLayout(v, lp); }
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    if (moved) Dash.prefs.edit().putInt("dashKeyX", lp.x).putInt("dashKeyY", lp.y).apply(); else DashClip.button();
                }
                return true;
            }
        });
        if (add(v, lp)) key = v;
    }

    /** An alert over CarPlay; Nyx draws its own on the picture. */
    static void warned() {
        if (!Dash.flag("dashOver", true) || !allowed() || Dash.screen != null && Dash.nyxVisible && Dash.screen.dashScreen.showing()) return;
        remove(note);
        Ui.init(Dash.app);
        final DashPane.Over o = new DashPane.Over(Dash.app, true) {
            @Override protected void onDraw(Canvas c) { if (Dash.warning()) banner(c, Ui.scale); }
        };
        WindowManager.LayoutParams lp = at(-1, Ui.u(160), WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        lp.gravity = Gravity.TOP;
        if (!add(o, lp)) return;
        note = o;
        Dash.ui.removeCallbacks(clear);
        Dash.ui.postAtTime(clear, SystemClock.uptimeMillis() + 2400);
    }

    private static final Runnable clear = new Runnable() { @Override public void run() { remove(note); note = null; } };
}
