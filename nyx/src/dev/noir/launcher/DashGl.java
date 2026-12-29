package dev.noir.launcher;

import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** The decoder writes here; each picture is drawn on every open view, and a small copy goes to the analysis. */
final class DashGl {
    interface Grab {
        /** false while the last copy is still being looked at */
        boolean wants();
        void copy(byte[] rgba, int w, int h);
        /** a picture reached the screen */
        void drawn();
    }

    private static final class Out { EGLSurface s; boolean cover; }

    private final HandlerThread thread = new HandlerThread("dash-gl", android.os.Process.THREAD_PRIORITY_DISPLAY);
    private final Handler h;
    private final Grab grab;
    private final Map<Object, Out> outs = new HashMap<Object, Out>();
    private EGLDisplay dpy;
    private EGLContext ctx;
    private EGLConfig cfg;
    private EGLSurface tiny;
    private int oesProg, rgbProg, oesTex, rgbTex, fbo, fboTex, fboH;
    private SurfaceTexture st;
    private Surface input;
    private boolean bitmap, any;
    private final float[] tm = new float[16];
    private int vw = 16, vh = 9;
    private byte[] copy = new byte[0];
    private ByteBuffer read;
    volatile boolean mirror, blank;

    DashGl(Grab grab) {
        this.grab = grab;
        thread.start();
        h = new Handler(thread.getLooper());
        wait(new Runnable() { @Override public void run() { init(); } });
    }

    private void wait(final Runnable r) {
        final CountDownLatch l = new CountDownLatch(1);
        h.post(new Runnable() { @Override public void run() {
            try { r.run(); } catch (RuntimeException e) { DashLog.d("GL " + e); } finally { l.countDown(); } } });
        try { l.await(2, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
    }

    /** where the decoder draws */
    Surface input() { return input; }

    void size(final int w, final int hh) { h.post(new Runnable() { @Override public void run() { if (w > 0 && hh > 0) { vw = w; vh = hh; } } }); }

    /** surface = Surface or SurfaceTexture; cover fills the view and cuts what sticks out */
    void open(final Object key, final Object surface, final boolean cover) {
        h.post(new Runnable() { @Override public void run() {
            shut(key);
            Out o = new Out();
            o.cover = cover;
            try { o.s = EGL14.eglCreateWindowSurface(dpy, cfg, surface, new int[]{EGL14.EGL_NONE}, 0); }
            catch (IllegalArgumentException e) { return; }
            if (o.s == null || o.s == EGL14.EGL_NO_SURFACE) return;
            outs.put(key, o);
            draw(o);
        } });
    }

    /** returns once nothing draws there any more */
    void close(final Object key) { wait(new Runnable() { @Override public void run() { shut(key); } }); }

    private void shut(Object key) {
        Out o = outs.remove(key);
        if (o == null) return;
        EGL14.eglMakeCurrent(dpy, tiny, tiny, ctx);
        EGL14.eglDestroySurface(dpy, o.s);
    }

    void redraw() { h.post(new Runnable() { @Override public void run() { for (Out o : outs.values()) draw(o); } }); }

    void picture(final Bitmap b) {
        h.post(new Runnable() { @Override public void run() {
            EGL14.eglMakeCurrent(dpy, tiny, tiny, ctx);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, rgbTex);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
            vw = b.getWidth(); vh = b.getHeight();
            b.recycle();
            // bitmaps have their first row at the top
            Matrix.setIdentityM(tm, 0);
            tm[5] = -1; tm[13] = 1;
            bitmap = true;
            fresh();
        } });
    }

    private void init() {
        dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] v = new int[2];
        EGL14.eglInitialize(dpy, v, 0, v, 1);
        int[] want = {EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT | EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE};
        EGLConfig[] c = new EGLConfig[1];
        int[] n = new int[1];
        if (!EGL14.eglChooseConfig(dpy, want, 0, c, 0, 1, n, 0) || n[0] == 0) throw new RuntimeException("pas de config EGL");
        cfg = c[0];
        ctx = EGL14.eglCreateContext(dpy, cfg, EGL14.EGL_NO_CONTEXT, new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        tiny = EGL14.eglCreatePbufferSurface(dpy, cfg, new int[]{EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0);
        EGL14.eglMakeCurrent(dpy, tiny, tiny, ctx);
        oesProg = program(true);
        rgbProg = program(false);
        int[] t = new int[3];
        GLES20.glGenTextures(3, t, 0);
        oesTex = t[0]; rgbTex = t[1]; fboTex = t[2];
        soft(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex);
        soft(GLES20.GL_TEXTURE_2D, rgbTex);
        soft(GLES20.GL_TEXTURE_2D, fboTex);
        GLES20.glGenFramebuffers(1, t, 0);
        fbo = t[0];
        st = new SurfaceTexture(oesTex);
        st.setOnFrameAvailableListener(new SurfaceTexture.OnFrameAvailableListener() {
            @Override public void onFrameAvailable(SurfaceTexture s) {
                try {
                    EGL14.eglMakeCurrent(dpy, tiny, tiny, ctx);
                    s.updateTexImage();
                    s.getTransformMatrix(tm);
                    bitmap = false;
                    fresh();
                } catch (RuntimeException e) { DashLog.d("GL " + e); }
            }
        }, h);
        input = new Surface(st);
    }

    private static void soft(int kind, int tex) {
        GLES20.glBindTexture(kind, tex);
        GLES20.glTexParameteri(kind, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(kind, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(kind, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(kind, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    }

    private static int program(boolean oes) {
        int p = GLES20.glCreateProgram();
        String vs = "attribute vec2 a; uniform vec2 k; uniform float m; uniform mat4 t; varying vec2 v;"
                + "void main(){ gl_Position=vec4(a*k,0.,1.); v=(t*vec4(a.x*m*.5+.5,a.y*.5+.5,0.,1.)).xy; }";
        String fs = (oes ? "#extension GL_OES_EGL_image_external : require\n" : "") + "precision mediump float; varying vec2 v; uniform "
                + (oes ? "samplerExternalOES" : "sampler2D") + " s; void main(){ gl_FragColor=vec4(texture2D(s,v).rgb,1.); }";
        int[] kinds = {GLES20.GL_VERTEX_SHADER, GLES20.GL_FRAGMENT_SHADER};
        String[] src = {vs, fs};
        for (int i = 0; i < 2; i++) {
            int sh = GLES20.glCreateShader(kinds[i]);
            GLES20.glShaderSource(sh, src[i]);
            GLES20.glCompileShader(sh);
            GLES20.glAttachShader(p, sh);
        }
        GLES20.glBindAttribLocation(p, 0, "a");
        GLES20.glLinkProgram(p);
        return p;
    }

    private static final FloatBuffer QUAD = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
    static { QUAD.put(new float[]{-1, -1, 1, -1, -1, 1, 1, 1}).position(0); }

    private void quad(float kx, float ky, boolean flip) {
        int p = bitmap ? rgbProg : oesProg;
        GLES20.glUseProgram(p);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(bitmap ? GLES20.GL_TEXTURE_2D : GLES11Ext.GL_TEXTURE_EXTERNAL_OES, bitmap ? rgbTex : oesTex);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(p, "s"), 0);
        GLES20.glUniform2f(GLES20.glGetUniformLocation(p, "k"), kx, ky);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(p, "m"), flip ? -1 : 1);
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(p, "t"), 1, false, tm, 0);
        GLES20.glEnableVertexAttribArray(0);
        GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 8, QUAD);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }

    private void fresh() {
        any = true;
        for (Map.Entry<Object, Out> e : outs.entrySet()) if (!(e.getKey() instanceof DashPane) || ((DashPane) e.getKey()).seen) draw(e.getValue());
        if (!blank) grab.drawn();
        boolean look = !blank && grab.wants();
        if (look || peek) small(look);
        Photo p = photo;
        if (p != null && !blank) { photo = null; p.taken(whole()); }
    }

    private void draw(Out o) {
        if (!EGL14.eglMakeCurrent(dpy, o.s, o.s, ctx)) return;
        EGL14.eglSwapInterval(dpy, 0);
        int[] v = new int[2];
        EGL14.eglQuerySurface(dpy, o.s, EGL14.EGL_WIDTH, v, 0);
        EGL14.eglQuerySurface(dpy, o.s, EGL14.EGL_HEIGHT, v, 1);
        GLES20.glViewport(0, 0, v[0], v[1]);
        GLES20.glClearColor(0, 0, 0, 1);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        if (any && !blank) {
            float[] k = fit(v[0], v[1], vw, vh, o.cover);
            quad(k[0], k[1], mirror);
        }
        EGL14.eglSwapBuffers(dpy, o.s);
        EGL14.eglMakeCurrent(dpy, tiny, tiny, ctx);
    }

    /** part of the view the picture takes, 1 = all; over 1 when cut */
    static float[] fit(float w, float h, float vw, float vh, boolean cover) {
        float r = (vw / vh) / (w / h);
        return r > 1 == cover ? new float[]{r, 1} : new float[]{1, 1 / r};
    }

    interface Photo { void taken(Bitmap b); }
    private volatile Photo photo;

    /** the next picture, whole and never mirrored */
    void photo(Photo p) { photo = p; }

    private Bitmap whole() {
        int[] t = new int[1], f = new int[1];
        GLES20.glGenTextures(1, t, 0);
        GLES20.glGenFramebuffers(1, f, 0);
        soft(GLES20.GL_TEXTURE_2D, t[0]);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, vw, vh, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, f[0]);
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, t[0], 0);
        GLES20.glViewport(0, 0, vw, vh);
        quad(1, -1, false);
        ByteBuffer b = ByteBuffer.allocateDirect(vw * vh * 4);
        GLES20.glReadPixels(0, 0, vw, vh, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, b);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glDeleteFramebuffers(1, f, 0);
        GLES20.glDeleteTextures(1, t, 0);
        b.rewind();
        Bitmap m = Bitmap.createBitmap(vw, vh, Bitmap.Config.ARGB_8888);
        m.copyPixelsFromBuffer(b);
        return m;
    }

    private volatile boolean peek;
    private float[] tiny32;
    private final Object peeked = new Object();

    /** small grey copy of the next picture to arrive, hidden or not; null when none does */
    float[] glance(int ms) {
        synchronized (peeked) {
            tiny32 = null;
            peek = true;
            long end = android.os.SystemClock.elapsedRealtime() + ms, left;
            while (tiny32 == null && (left = end - android.os.SystemClock.elapsedRealtime()) > 0)
                try { peeked.wait(left); } catch (InterruptedException e) { break; }
            peek = false;
            return tiny32;
        }
    }

    private void small(boolean look) {
        int w = DashVision.W, hh = Math.max(64, Math.min(832, Math.round(w * (float) vh / vw) & ~1));
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo);
        if (fboH != hh) {
            fboH = hh;
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTex);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, hh, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, fboTex, 0);
            copy = new byte[w * hh * 4];
            read = ByteBuffer.allocateDirect(copy.length);
        }
        GLES20.glViewport(0, 0, w, hh);
        // upside down, since glReadPixels starts with the bottom row
        quad(1, -1, false);
        read.rewind();
        GLES20.glReadPixels(0, 0, w, hh, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, read);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        if (peek) synchronized (peeked) { tiny32 = DashLook.of(read, w, hh); peek = false; peeked.notifyAll(); }
        if (!look) return;
        read.rewind();
        read.get(copy);
        grab.copy(copy, w, hh);
    }

    void release() {
        wait(new Runnable() { @Override public void run() {
            for (Object k : outs.keySet().toArray()) shut(k);
            input.release();
            st.release();
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            EGL14.eglDestroySurface(dpy, tiny);
            EGL14.eglDestroyContext(dpy, ctx);
        } });
        thread.quitSafely();
    }
}
