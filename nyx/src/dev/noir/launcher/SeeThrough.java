package dev.noir.launcher;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLSurfaceView;
import android.os.Handler;
import android.os.Looper;
import android.view.TextureView;
import android.view.View;

/**
 * A 3D view drawn into a picture of the interface, not into a surface of its own: what is behind it shows wherever nothing is
 * drawn. Used as a GLSurfaceView is, by the same Renderer (its colours are premultiplied by their alpha).
 */
final class SeeThrough extends TextureView implements TextureView.SurfaceTextureListener {
    private final GLSurfaceView.Renderer drawing;
    private final Handler ui = new Handler(Looper.getMainLooper());
    /** guards what the painter reads */
    private final Object lock = new Object();
    private boolean asked, always, paused, shown, covered;
    private int percent = 100;
    private Painter painter;

    SeeThrough(Context c, GLSurfaceView.Renderer drawing) {
        super(c);
        this.drawing = drawing;
        setOpaque(false);
        setSurfaceTextureListener(this);
    }

    // ---- as a GLSurfaceView

    void requestRender() { synchronized (lock) { asked = true; lock.notifyAll(); } }
    void continuous(boolean on) { synchronized (lock) { always = on; if (on) lock.notifyAll(); } }
    void covered(boolean yes) { synchronized (lock) { if (covered == yes) return; covered = yes; if (!yes) { asked = true; lock.notifyAll(); } } }
    void onPause() { synchronized (lock) { paused = true; } }
    void onResume() {
        synchronized (lock) { paused = false; asked = true; lock.notifyAll(); }
        if (percent < 100) ui.postDelayed(new Runnable() { @Override public void run() { size(); } }, 500);      // the system gives the picture its full size back
    }

    /** The picture is that much smaller than the view in each direction, and stretched to it. */
    void scale(int percent) { this.percent = percent; size(); }

    private void size() {
        SurfaceTexture st = getSurfaceTexture();
        int w = Math.max(1, Math.round(getWidth() * percent / 100f)), h = Math.max(1, Math.round(getHeight() * percent / 100f));
        if (st == null || painter == null) return;
        st.setDefaultBufferSize(w, h);
        synchronized (lock) { painter.w = w; painter.h = h; painter.resized = true; asked = true; lock.notifyAll(); }
    }

    // ---- seen or not: nothing is drawn for nobody

    private void look() {
        if (lock == null) return;      // called by the constructor of View
        boolean now = getWindowVisibility() == VISIBLE && isShown();
        synchronized (lock) {
            if (now == shown) return;
            shown = now;
            if (now) { asked = true; lock.notifyAll(); }
        }
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); look(); }
    @Override protected void onWindowVisibilityChanged(int v) { super.onWindowVisibilityChanged(v); look(); }
    @Override protected void onVisibilityChanged(View of, int v) { super.onVisibilityChanged(of, v); look(); }

    // ---- the picture comes and goes with the view

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        painter = new Painter(st, painter);
        size();
        look();
        painter.start();
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { size(); }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }

    /** The painter lets go of the picture itself; should it be waiting for a free one, which nobody gives back any more, it is taken away. */
    @Override public boolean onSurfaceTextureDestroyed(final SurfaceTexture st) {
        final Painter p = painter;
        if (p == null) return true;
        synchronized (lock) { p.over = true; lock.notifyAll(); }
        ui.postDelayed(new Runnable() { @Override public void run() { if (p.isAlive()) st.release(); } }, 400);
        return false;
    }

    /** Draws on its own thread, with its own GL context, as long as the picture lives. */
    private final class Painter extends Thread {
        private final SurfaceTexture st;
        private Thread before;
        // under the lock
        int w, h;
        boolean resized, over;
        private EGLDisplay dpy;
        private EGLConfig cfg;
        private EGLContext ctx;
        private EGLSurface out;

        Painter(SurfaceTexture st, Thread before) { super("3d-texture"); this.st = st; this.before = before; }

        @Override public void run() {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY);
            try {
                if (before != null) before.join(2000);      // they share what the renderer knows
                before = null;
                paint();
            } catch (InterruptedException ignored) {
            } catch (RuntimeException e) {
                Car3DView.lastError = "texture: " + e;
                android.util.Log.e("Noir3D", "texture", e);
            } finally {
                close();
                st.release();
            }
        }

        private void paint() throws InterruptedException {
            open();
            boolean fresh = true;
            int atW = 0, atH = 0, failed = 0;
            int[] v = new int[1];
            while (true) {
                int wantW, wantH;
                boolean anew;
                synchronized (lock) {
                    while (!over && (paused || covered || !shown || !asked && !always)) lock.wait();
                    if (over) return;
                    asked = false;
                    wantW = w; wantH = h;
                    anew = resized || out == null;
                    resized = false;
                }
                if (anew && !surface()) {
                    if (++failed > 20) throw new IllegalStateException("no surface " + EGL14.eglGetError());
                    Thread.sleep(50);
                    requestRender();
                    continue;
                }
                if (fresh) { drawing.onSurfaceCreated(null, null); fresh = false; atW = 0; }
                // the size there really is: the system may have changed it in between
                if (EGL14.eglQuerySurface(dpy, out, EGL14.EGL_WIDTH, v, 0) && v[0] > 0) wantW = v[0];
                if (EGL14.eglQuerySurface(dpy, out, EGL14.EGL_HEIGHT, v, 0) && v[0] > 0) wantH = v[0];
                if (wantW != atW || wantH != atH) { atW = wantW; atH = wantH; drawing.onSurfaceChanged(null, atW, atH); }
                drawing.onDrawFrame(null);
                if (EGL14.eglSwapBuffers(dpy, out)) { failed = 0; continue; }
                synchronized (lock) { if (over) return; }
                int e = EGL14.eglGetError();
                if (++failed > 20) throw new IllegalStateException("swap " + e);
                if (e == EGL14.EGL_CONTEXT_LOST) { close(); open(); fresh = true; }
                else drop();
                Thread.sleep(50);
                requestRender();
            }
        }

        private void open() {
            dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            int[] v = new int[2], n = new int[1];
            EGL14.eglInitialize(dpy, v, 0, v, 1);
            EGLConfig[] c = new EGLConfig[1];
            for (int smooth = 4; smooth >= 0 && c[0] == null; smooth -= 4) {
                int[] want = { EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16,
                        EGL14.EGL_SAMPLE_BUFFERS, smooth / 4, EGL14.EGL_SAMPLES, smooth, EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_NONE };
                if (!EGL14.eglChooseConfig(dpy, want, 0, c, 0, 1, n, 0) || n[0] == 0) c[0] = null;
            }
            cfg = c[0];
            if (cfg == null) throw new IllegalStateException("no EGL config");
            ctx = EGL14.eglCreateContext(dpy, cfg, EGL14.EGL_NO_CONTEXT, new int[] { EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE }, 0);
            if (ctx == null || ctx == EGL14.EGL_NO_CONTEXT) throw new IllegalStateException("no EGL context");
        }

        private boolean surface() {
            drop();
            try { out = EGL14.eglCreateWindowSurface(dpy, cfg, st, new int[] { EGL14.EGL_NONE }, 0); } catch (IllegalArgumentException e) { out = null; }
            if (out == EGL14.EGL_NO_SURFACE) out = null;
            return out != null && EGL14.eglMakeCurrent(dpy, out, out, ctx);
        }

        private void drop() {
            if (out == null) return;
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            EGL14.eglDestroySurface(dpy, out);
            out = null;
        }

        private void close() {
            if (dpy == null) return;
            drop();
            if (ctx != null) EGL14.eglDestroyContext(dpy, ctx);
            ctx = null;
            EGL14.eglReleaseThread();
            dpy = null;
        }
    }
}
