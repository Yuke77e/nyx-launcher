package dev.noir.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
import android.view.TextureView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Where the graphics chip draws the moving grounds (Passes), on a thread of its own. A picture is asked for with ask() and
 * is dropped when the one before isn't finished; when that happens too often the grounds are drawn less finely, then less
 * often. Whatever goes wrong, the drawings of Backdrop are back; two crashes in a row and the chip is left alone.
 */
final class Living extends TextureView implements TextureView.SurfaceTextureListener {
    static final String[] LEVELS = { "Sans", "Économe", "Normale", "Maximum" };
    static final int OFF = 0, SAVING = 1, NORMAL = 2, MOST = 3;
    private static final String PREF = "living", TRIED = "livingTried";
    private static final float[] SCALES = { 1, 0.75f, 0.55f, 0.4f };

    interface Seen {
        /** a picture with this number is on the screen; small: a small copy of it, now and then */
        void seen(int number, Bitmap small);
    }

    // ------------------------------------------------------------------ may it be used

    private static int level = NORMAL;
    static boolean broken;
    private static boolean proven;
    private static int step;
    private static int of = -1;
    /** how long the chip took for a picture lately, in ms */
    static volatile float cost;
    static int steps() { return step; }
    /** Another ground: what was too much for the one before may be right for it. */
    static void ground(int kind) { if (kind != of) { of = kind; step = 0; cost = 0; } }
    /** tests: everything as if the chip drew, and nothing is drawn */
    static boolean pretend;

    static int level(SharedPreferences p) { return Math.max(0, Math.min(3, p.getInt(PREF, NORMAL))); }
    static void load(SharedPreferences p) {
        level = level(p);
        if (!proven && p.getInt(TRIED, 0) >= 2) broken = true;
    }
    /** The user asks for it: it is tried again. */
    static void level(SharedPreferences p, int l) { broken = false; step = 0; level = l; p.edit().putInt(PREF, l).putInt(TRIED, 0).commit(); }

    static boolean on() { return pretend || level != OFF && !broken; }

    /** time between two pictures */
    static int every() { return level == SAVING ? 50 : level == MOST && step == 0 ? 16 : step > 3 ? 50 : 33; }
    private static float scale() { return (level == SAVING ? 0.6f : 1) * SCALES[Math.max(0, Math.min(level == MOST ? step - 1 : step, SCALES.length - 1))]; }

    // ------------------------------------------------------------------ the thread and its context, kept from one screen to the next

    private static Handler gl;
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static EGLDisplay dpy;
    private static EGLContext ctx;
    private static EGLConfig cfg;
    private static EGLSurface tiny;
    private static Passes passes;

    private static synchronized Handler gl() {
        if (gl == null) {
            HandlerThread t = new HandlerThread("living", android.os.Process.THREAD_PRIORITY_DISPLAY);
            t.start();
            gl = new Handler(t.getLooper());
        }
        return gl;
    }

    private static void fail(final Context c, final Throwable e) {
        Log.w("Nyx", "living ground", e);
        broken = true;
        ui.post(new Runnable() { @Override public void run() { Backdrop.fallBack(); } });
    }

    /** Pictures come and nothing fell down: a few seconds later the count of tries is cleared. */
    private static void proven(final Context c) {
        if (proven) return;
        proven = true;
        ui.postDelayed(new Runnable() { @Override public void run() { c.getSharedPreferences("noir", Context.MODE_PRIVATE).edit().putInt(TRIED, 0).apply(); } }, 3000);
    }

    /** On the thread: the context is there. */
    private static void ready(final Context c) {
        if (passes != null) return;
        final SharedPreferences p = c.getSharedPreferences("noir", Context.MODE_PRIVATE);
        // written before, cleared once pictures came: a driver that brings Nyx down is not tried for ever
        p.edit().putInt(TRIED, p.getInt(TRIED, 0) + 1).commit();
        dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] v = new int[2], n = new int[1];
        if (!EGL14.eglInitialize(dpy, v, 0, v, 1)) throw new RuntimeException("eglInitialize");
        int[] want = { EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, 0x40,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT | EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE };
        EGLConfig[] k = new EGLConfig[1];
        if (!EGL14.eglChooseConfig(dpy, want, 0, k, 0, 1, n, 0) || n[0] == 0) throw new RuntimeException("no EGL config");
        cfg = k[0];
        ctx = EGL14.eglCreateContext(dpy, cfg, EGL14.EGL_NO_CONTEXT, new int[] { EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE }, 0);
        if (ctx == null || ctx == EGL14.EGL_NO_CONTEXT) throw new RuntimeException("no OpenGL ES 3");
        tiny = EGL14.eglCreatePbufferSurface(dpy, cfg, new int[] { EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE }, 0);
        if (!EGL14.eglMakeCurrent(dpy, tiny, tiny, ctx)) throw new RuntimeException("eglMakeCurrent");
        final android.content.res.AssetManager a = c.getApplicationContext().getAssets();
        passes = new Passes(new Passes.Source() {
            @Override public String read(String name) { return new String(bytes(name + ".glsl"), java.nio.charset.StandardCharsets.UTF_8) + "\n"; }
            @Override public byte[] bytes(String name) { return file(a, name); }
        });
    }

    private static byte[] file(android.content.res.AssetManager a, String name) {
        try {
            InputStream in = a.open("shaders/" + name);
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] b = new byte[4096];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                return out.toByteArray();
            } finally { in.close(); }
        } catch (java.io.IOException e) { throw new RuntimeException(name, e); }
    }

    // ------------------------------------------------------------------ the screen

    private final Seen seen;
    private EGLSurface out;
    private volatile boolean busy, shut;
    private int number, tries, late;

    Living(Context c, Seen s) {
        super(c);
        seen = s;
        setOpaque(true);
        setAlpha(0.01f);      // not 0: it would never be given its surface
        setSurfaceTextureListener(this);
    }

    /** the picture may be asked for */
    boolean open() { return isAvailable() && !shut; }

    /** Draws this. @return its number, or 0 when the one before isn't finished: ask again later */
    int ask(final Passes.State s, final boolean wantSmall) {
        // while the car is turned by a finger the two share the chip: nothing to learn from it
        if (android.os.SystemClock.uptimeMillis() - Car3DView.turned > 600) { tries++; if (busy) late++; }
        if (tries >= 45) {
            // more than one in five came too late: less fine, then less often
            if ((late > 9 || cost > (every() > 16 ? 22 : 13) && step < 3) && step < 5) { step++; Log.i("Nyx", "living ground: step " + step); }
            tries = late = 0;
        }
        if (busy || !open()) return 0;
        busy = true;
        final int now = ++number;
        final SurfaceTexture st = getSurfaceTexture();
        gl().postAtFrontOfQueue(new Runnable() { @Override public void run() { draw(s, st, now, wantSmall); } });
        return now;
    }

    private void draw(Passes.State s, SurfaceTexture st, final int now, boolean wantSmall) {
        if (broken || shut) { busy = false; return; }
        try {
            ready(getContext());
            if (out == null) {
                out = EGL14.eglCreateWindowSurface(dpy, cfg, st, new int[] { EGL14.EGL_NONE }, 0);
                if (out == null || out == EGL14.EGL_NO_SURFACE) { out = null; busy = false; return; }
            }
            if (!EGL14.eglMakeCurrent(dpy, out, out, ctx)) { drop(); busy = false; return; }
            long t = android.os.SystemClock.uptimeMillis();
            passes.draw(s, scale(), 0);
            Bitmap b = null;
            if (wantSmall) {
                b = Bitmap.createBitmap(passes.pixels(s, 128, 72, false), 128, 72, Bitmap.Config.ARGB_8888);
            }
            // done when the chip is, not when it was told: pictures no longer pile up in front of the 3D car and the screens
            long fence = android.opengl.GLES30.glFenceSync(android.opengl.GLES30.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
            boolean ok = EGL14.eglSwapBuffers(dpy, out);
            if (ok && fence != 0) android.opengl.GLES30.glClientWaitSync(fence, android.opengl.GLES30.GL_SYNC_FLUSH_COMMANDS_BIT, 120_000_000L);
            if (fence != 0) android.opengl.GLES30.glDeleteSync(fence);
            float took = android.os.SystemClock.uptimeMillis() - t;
            if (now > 3) cost += (took - cost) * (cost == 0 ? 1 : 0.1f);
            if (!ok) {
                int e = EGL14.eglGetError();
                drop();
                if (e == EGL14.EGL_CONTEXT_LOST) { EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); passes = null; }
                busy = false;
                return;
            }
            proven(getContext());
            final Bitmap small = b;
            ui.post(new Runnable() { @Override public void run() { if (!shut) seen.seen(now, small); } });
        } catch (RuntimeException e) { fail(getContext(), e); }
        busy = false;
    }

    private void drop() {
        if (out == null) return;
        EGL14.eglMakeCurrent(dpy, tiny, tiny, ctx);
        EGL14.eglDestroySurface(dpy, out);
        out = null;
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) { shut = false; seen.seen(0, null); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { seen.seen(0, null); }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) {}
    @Override public boolean onSurfaceTextureDestroyed(final SurfaceTexture st) {
        shut = true;
        // it goes once nothing draws on it any more
        gl().post(new Runnable() { @Override public void run() { drop(); st.release(); } });
        return false;
    }
}
