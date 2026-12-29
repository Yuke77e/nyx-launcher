package dev.noir.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.opengl.Matrix;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/** The user's car as glass, with what is inside: the parts behind a fault light up. Drag to turn, pinch to come closer, touch a label to pick it. */
final class XrayView extends FrameLayout implements TextureView.SurfaceTextureListener {
    interface Pick { void zone(int zone); }

    /** one label: a zone, what it says, and how bad (−1 = just a value) */
    static final class Tag {
        final int zone, severity;
        final String name, value;
        Tag(int zone, String name, String value, int severity) { this.zone = zone; this.name = name; this.value = value; this.severity = severity; }
    }

    static final String GVS = "attribute vec3 aPos; attribute vec4 aNor; uniform mat4 uMVP; varying vec3 vP; varying vec3 vN;"
            + " void main() { vP = aPos; vN = aNor.xyz; gl_Position = uMVP * vec4(aPos, 1.0); }";
    /** the glass skin: seen at a slant it shines, face on it is nearly invisible */
    static final String GFS = "precision highp float; varying vec3 vP; varying vec3 vN; uniform vec3 uEye; uniform vec3 uColor; uniform vec2 uGlow; uniform float uScan; uniform vec4 uFl; uniform vec4 uFr; uniform vec4 uRl; uniform vec4 uRr; uniform float uTyre;"
            + " void main() { vec3 n = normalize(vN); vec3 v = normalize(uEye - vP); float e = 1.0 - abs(dot(n, v));"
            + " float k = uGlow.x + uGlow.y * e * e * e; float s = (vP.z - uScan) * 9.0; k += 0.55 * exp(-s * s) * (0.25 + e);"
            + " vec4 t = (vP.z < -0.16 ? (vP.x < 0.0 ? uFl : uFr) : (vP.x < 0.0 ? uRl : uRr)) * uTyre; gl_FragColor = vec4(mix(uColor * k, t.rgb * (0.17 + 0.45 * e * e), t.a), 1.0); }";
    static final String PVS = "attribute vec3 aPos; attribute vec3 aNor; uniform mat4 uMVP; varying vec3 vP; varying vec3 vN;"
            + " void main() { vP = aPos; vN = aNor; gl_Position = uMVP * vec4(aPos, 1.0); }";
    /** the parts: one light from above the shoulder, a soft one from the ground, a bright rim */
    static final String PFS = "precision highp float; varying vec3 vP; varying vec3 vN; uniform vec3 uEye; uniform vec3 uColor; uniform float uHot; uniform float uAlpha;"
            + " void main() { vec3 n = normalize(vN); vec3 v = normalize(uEye - vP); if (dot(n, v) < 0.0) n = -n;"
            + " vec3 l = normalize(vec3(-0.35, 0.8, -0.45)); float d = max(dot(n, l), 0.0); float s = pow(max(dot(n, normalize(l + v)), 0.0), 38.0);"
            + " float e = 1.0 - max(dot(n, v), 0.0); vec3 c = uColor * (0.20 + 0.10 * n.y + 0.72 * d) + vec3(0.30 * s);"
            + " c += uColor * (0.35 + uHot) * e * e; c += uColor * 0.22 * uHot; gl_FragColor = vec4(c, uAlpha); }";

    private static List<XrayParts.Part> parts;
    private static Car3DView.Group[] shell;

    private static final float LENS = 7f;
    private final TextureView surface;
    private final Labels labels;
    private final HandlerThread thread = new HandlerThread("xray", android.os.Process.THREAD_PRIORITY_DISPLAY);
    private Handler gl;
    private final int slop;

    // the camera, as in Car3DView; UI thread only, copied for each picture
    float yaw = 222f, pitch = 20f, zoom = 1f, tx = 0, ty = .55f, tz = 0;
    private float[] from, to;
    private long moveAt;
    boolean turns = true, showLabels = true;
    /** what is drawn: the skin, then XrayParts.LAYERS */
    final boolean[] layers = { true, true, true, true, true, true };
    /** severity per zone, -1 when nothing is wrong */
    final int[] bad = new int[XrayParts.ZONES];
    int focus;
    boolean reading;
    /** the car as it is, painted, instead of seen through */
    boolean solid;
    /** a tap next to a part picks it, label or not */
    boolean aim;
    List<Tag> tags = new ArrayList<>();
    Pick pick;
    private int w, h;
    private boolean shown;

    XrayView(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        java.util.Arrays.fill(bad, -1);
        surface = new TextureView(c);
        surface.setSurfaceTextureListener(this);
        labels = new Labels(c);
        addView(surface, new LayoutParams(-1, -1));
        addView(labels, new LayoutParams(-1, -1));
    }

    // ---- what to show

    void faults(int[] severity) { System.arraycopy(severity, 0, bad, 0, bad.length); redraw(); }

    void look(float y, float p, float z, float x3, float y3, float z3, boolean smooth) {
        float d = ((y - yaw) % 360f + 540f) % 360f - 180f;
        from = new float[] { yaw, pitch, zoom, tx, ty, tz };
        to = new float[] { yaw + d, p, z, x3, y3, z3 };
        moveAt = SystemClock.uptimeMillis();
        if (!smooth) { set(to); to = null; }
        redraw();
    }

    void home(boolean smooth) { focus = 0; look(222f, 20f, 1f, 0, .55f, 0, smooth); }

    /** to a zone, from the side it can be seen */
    void go(int zone, float close, boolean smooth) {
        focus = zone;
        if (zone == 0) { home(smooth); return; }
        float[] a = XrayParts.AT[zone];
        float y = zone >= XrayParts.TYRE ? (a[0] < 0 ? a[2] < 0 ? 240f : 298f : a[2] < 0 ? 120f : 62f) : zone == XrayParts.WHEELS || zone == XrayParts.CABIN || zone == XrayParts.NETWORK ? 248f : a[0] < -.1f ? 236f : a[2] > .3f ? 300f : a[0] > .15f ? 132f : 214f;
        look(y, zone == XrayParts.EXHAUST || zone == XrayParts.GEARBOX ? 12f : 26f, 1f, 0, .7f, 0, smooth);      // turned to it, never cut off
    }

    private void set(float[] v) { yaw = v[0]; pitch = v[1]; zoom = v[2]; tx = v[3]; ty = v[4]; tz = v[5]; }

    private boolean step(long now) {
        if (to != null) {
            float t = Math.min(1f, (now - moveAt) / 800f), k = t * t * (3 - 2 * t);
            float[] v = new float[6];
            for (int i = 0; i < 6; i++) v[i] = from[i] + (to[i] - from[i]) * k;
            set(v);
            if (t >= 1f) to = null;
        }
        return to != null || reading || focus > 0 && bad[focus] >= 0;
    }

    // ---- pictures

    private boolean asked;
    private final Runnable frame = new Runnable() { @Override public void run() { asked = false; paint(); } };

    void redraw() { if (!asked && shown) { asked = true; postOnAnimation(frame); } }

    /** everything one picture needs, so that the drawing thread shares nothing with the screen */
    static final class Shot {
        final float[] mvp = new float[16], eye = new float[3], bg = new float[3], skin = new float[3];
        boolean light; boolean[] layers;
        /** per part: r g b, glow */
        float[][] part;
        float scan = 99f;
        /** the four tyres: r g b, and 1 when to be coloured */
        final float[][] tyre = new float[4][4];
        boolean solid;
    }

    private void paint() {
        if (w == 0 || gl == null || drawing) { if (drawing) redraw(); return; }
        long now = SystemClock.uptimeMillis();
        boolean more = step(now);
        final Shot s = shot(now);
        labels.place(s.mvp);
        drawing = true;
        gl.post(new Runnable() { @Override public void run() {
            try { draw(s); } catch (RuntimeException e) { Car3DView.lastError = "xray: " + e; } finally { drawing = false; } } });
        // a glow that breathes needs no more than 20 pictures a second
        if (more) { if (to != null) redraw(); else postDelayed(later, 50); }
    }
    private volatile boolean drawing;
    private final Runnable later = new Runnable() { @Override public void run() { redraw(); } };

    static float[] rgb(int c) { return new float[] { (c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f }; }

    /** points on the outside of the car */
    private static final float[] OUTLINE = { 0.74f,0.49f,-2.11f,0.78f,0.52f,-2.05f,-0.73f,0.49f,-2.11f,-0.78f,0.53f,-2.05f,-0.67f,0.38f,-2.13f,0.72f,0.19f,-2.04f,0.58f,0.19f,-2.09f,-0.71f,0.19f,-2.04f,-0.75f,0.79f,-1.78f,-0.85f,0.56f,-1.81f,0.62f,0.37f,2.15f,0.64f,0.52f,2.18f,0.69f,0.52f,2.14f,-0.69f,0.89f,1.99f,0.62f,1.07f,1.98f,-0.61f,1.06f,2.00f,-0.61f,0.53f,2.19f,-0.57f,0.36f,2.17f,0.28f,0.37f,2.22f,-0.96f,0.99f,-0.58f,0.96f,0.99f,-0.58f,0.71f,0.77f,-1.88f,0.44f,1.34f,1.66f,-0.48f,1.33f,1.65f,0.49f,1.42f,1.30f,-0.49f,1.45f,0.16f,0.26f,0.37f,-2.25f,0.26f,0.49f,-2.25f,-0.28f,1.03f,2.14f,-0.01f,0.85f,-2.08f,0.84f,0.19f,-1.76f,0.83f,0.01f,-1.55f,-0.78f,0.01f,-1.57f,-0.83f,0.07f,-1.68f,-0.84f,0.07f,1.32f,-0.83f,0.02f,1.27f,0.83f,0.01f,1.21f,0.84f,0.08f,1.36f,0.97f,0.97f,-0.58f };

    /** whatever the angle and the view's shape, the whole car fills it; only a pinch makes it bigger than that */
    private static void frame(float[] m, float zoom) {
        float x0 = 9, x1 = -9, y0 = 9, y1 = -9;
        for (int i = 0; i < OUTLINE.length; i += 3) {
            float x = OUTLINE[i], y = OUTLINE[i + 1], z = OUTLINE[i + 2], q = m[3] * x + m[7] * y + m[11] * z + m[15];
            float px = (m[0] * x + m[4] * y + m[8] * z + m[12]) / q, py = (m[1] * x + m[5] * y + m[9] * z + m[13]) / q;
            x0 = Math.min(x0, px); x1 = Math.max(x1, px); y0 = Math.min(y0, py); y1 = Math.max(y1, py);
        }
        float k = .94f / Math.max((x1 - x0) / 2, (y1 - y0) / 2) / zoom;
        float cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
        for (int c = 0; c < 16; c += 4) { m[c] = k * (m[c] - cx * m[c + 3]); m[c + 1] = k * (m[c + 1] - cy * m[c + 3]); }
    }

    Shot shot(long now) {
        Shot s = new Shot();
        float a = w / (float) h;
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        // from far away with a long lens: seen from close up the two sides of a glass car don't line up, and the parts look out of place
        float fit = Math.max(2.45f / Math.max(.6f, Math.min(a, 2.2f)), 1f), dist = fit / (float) Math.tan(Math.toRadians(LENS / 2));
        s.eye[0] = tx + dist * (float) (Math.sin(y) * Math.cos(p));
        s.eye[1] = ty + dist * (float) Math.sin(p);
        s.eye[2] = tz + dist * (float) (Math.cos(y) * Math.cos(p));
        float[] v = new float[16], pr = new float[16];
        Matrix.setLookAtM(v, 0, s.eye[0], s.eye[1], s.eye[2], tx, ty, tz, 0, 1, 0);
        Matrix.perspectiveM(pr, 0, LENS, a, Math.max(.5f, dist - 4.5f), dist + 4.5f);
        Matrix.multiplyMM(s.mvp, 0, pr, 0, v, 0);
        frame(s.mvp, zoom);
        s.light = Ui.isLight;
        s.solid = solid;
        System.arraycopy(rgb(Ui.BG), 0, s.bg, 0, 3);
        System.arraycopy(s.light ? new float[] { .62f, .56f, .49f } : new float[] { .62f, .69f, .78f }, 0, s.skin, 0, 3);
        s.layers = layers.clone();
        for (int i = 0; i < 4; i++) {
            int b = bad[XrayParts.TYRE + i];
            if (b < 0) continue;
            float[] c = rgb(Diag.colour(b));
            for (int j = 0; j < 3; j++) s.tyre[i][j] = s.light ? 1 - c[j] : c[j];      // on a light page the glass takes light away
            if (s.light && solid) System.arraycopy(c, 0, s.tyre[i], 0, 3);
            s.tyre[i][3] = 1;
        }
        if (reading) s.scan = -2.6f + (now % 1800) / 1800f * 5.2f;
        List<XrayParts.Part> all = parts();
        s.part = new float[all.size()][];
        float beat = .55f + .45f * (float) Math.sin(now / 260.0);
        boolean any = false;
        for (int b : bad) any |= b >= 0;
        for (int i = 0; i < s.part.length; i++) {
            XrayParts.Part q = all.get(i);
            int b = bad[q.zone];
            float[] c;
            if (b >= 0) c = rgb(Diag.colour(b));
            else {      // the rest steps back when something is wrong
                float t = q.tone * (any ? .42f : .60f) * (s.light ? 1.15f : 1f) + (q.zone == focus && focus > 0 ? .25f : 0);
                c = new float[] { t * .96f, t, t * 1.06f };
            }
            s.part[i] = new float[] { c[0], c[1], c[2], b >= 0 ? q.zone == focus ? .35f + .65f * beat : .35f : q.zone >= XrayParts.TYRE ? -1f : 0f };      // -1: not drawn
        }
        return s;
    }

    static synchronized List<XrayParts.Part> parts() { if (parts == null) parts = XrayParts.build(); return parts; }

    /** only what the eye meets from outside: paint, windows, trim, lamps, wheels */
    static boolean skin(int mat, int part) {
        return part != Car3DView.ENGINE && part != Car3DView.HAND_WHEEL && mat != Car3DView.INTERIOR && mat != Car3DView.LEATHER && mat != Car3DView.LINER
                && mat != Car3DView.TRIM && mat != Car3DView.SCREEN && mat != Car3DView.BAY && mat != Car3DView.ALU && mat != Car3DView.PLATE;
    }

    /** how much each material shows: at rest, at a slant */
    static float[] glow(int mat) {
        switch (mat) {
            case Car3DView.TIRE: return new float[] { .020f, .16f };
            case Car3DView.ALLOY: case Car3DView.RIM: return new float[] { .035f, .30f };
            case Car3DView.GLASS: return new float[] { .012f, .30f };
            case Car3DView.BLACK: return new float[] { .004f, .10f };
            case Car3DView.CHROME: return new float[] { .015f, .28f };
            case Car3DView.PAINT: return new float[] { .014f, .52f };
            default: return new float[] { .020f, .30f };
        }
    }

    // ---- drawing thread

    private EGLDisplay dpy;
    private EGLContext ctx;
    private EGLSurface out;
    private int gp, pp;
    private int sp;
    private int[] shellV, shellI, partV;

    private void open(SurfaceTexture st) {
        dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] v = new int[2];
        EGL14.eglInitialize(dpy, v, 0, v, 1);
        EGLConfig[] c = new EGLConfig[1];
        int[] n = new int[1];
        for (int aa = 4; aa >= 0; aa -= 4) {
            int[] want = { EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16,
                    EGL14.EGL_SAMPLES, aa, EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_NONE };
            if (EGL14.eglChooseConfig(dpy, want, 0, c, 0, 1, n, 0) && n[0] > 0) break;
        }
        ctx = EGL14.eglCreateContext(dpy, c[0], EGL14.EGL_NO_CONTEXT, new int[] { EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE }, 0);
        out = EGL14.eglCreateWindowSurface(dpy, c[0], st, new int[] { EGL14.EGL_NONE }, 0);
        EGL14.eglMakeCurrent(dpy, out, out, ctx);
        gp = Car3DView.program(GVS, GFS);
        pp = Car3DView.program(PVS, PFS);
        sp = Car3DView.program(SVS, SFS);
        // the light copy of the car is enough for glass; the home's 3D view may have it already
        synchronized (XrayView.class) { if (shell == null) shell = Car3DView.far != null ? Car3DView.far : Car3DView.readMesh(getContext(), "car/car3d-far.bin"); }
        int k = shell == null ? 0 : shell.length;
        shellV = new int[k]; shellI = new int[k];
        GLES20.glGenBuffers(k, shellV, 0);
        GLES20.glGenBuffers(k, shellI, 0);
        for (int i = 0; i < k; i++) {
            Car3DView.Group g = shell[i];
            if (!skin(g.mat, g.part)) continue;
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, shellV[i]);
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, g.nv * 20, g.v.duplicate().position(0), GLES20.GL_STATIC_DRAW);
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, shellI[i]);
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, g.ni * 2, g.i.duplicate().position(0), GLES20.GL_STATIC_DRAW);
        }
        List<XrayParts.Part> all = parts();
        partV = new int[all.size()];
        GLES20.glGenBuffers(partV.length, partV, 0);
        for (int i = 0; i < partV.length; i++) {
            float[] d = all.get(i).v;
            FloatBuffer f = ByteBuffer.allocateDirect(d.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            f.put(d).position(0);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, partV[i]);
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, d.length * 4, f, GLES20.GL_STATIC_DRAW);
        }
    }

    private static int u(int p, String n) { return GLES20.glGetUniformLocation(p, n); }

    private static void tyres(int program, Shot s) {
        String[] n = { "uFl", "uFr", "uRl", "uRr" };
        for (int i = 0; i < 4; i++) GLES20.glUniform4f(u(program, n[i]), s.tyre[i][0], s.tyre[i][1], s.tyre[i][2], s.tyre[i][3]);
    }

    private void painted(Shot s) {
        GLES20.glUseProgram(sp);
        GLES20.glUniformMatrix4fv(u(sp, "uMVP"), 1, false, s.mvp, 0);
        GLES20.glUniform3f(u(sp, "uEye"), s.eye[0], s.eye[1], s.eye[2]);
        int a = GLES20.glGetAttribLocation(sp, "aPos"), b = GLES20.glGetAttribLocation(sp, "aNor"), uc = u(sp, "uColor"), uk = u(sp, "uKind");
        GLES20.glEnableVertexAttribArray(a);
        GLES20.glEnableVertexAttribArray(b);
        int ut = u(sp, "uTyre");
        tyres(sp, s);
        for (int i = 0; i < shellV.length; i++) {
            Car3DView.Group g = shell[i];
            if (g.part == Car3DView.ENGINE) continue;
            GLES20.glUniform1f(ut, g.mat == Car3DView.TIRE ? 1f : 0f);
            float[] k = look(g.mat);
            GLES20.glUniform3f(uc, k[0], k[1], k[2]);
            GLES20.glUniform3f(uk, k[3], k[4], k[5]);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, shellV[i]);
            GLES20.glVertexAttribPointer(a, 3, GLES20.GL_FLOAT, false, 20, 0);
            GLES20.glVertexAttribPointer(b, 4, GLES20.GL_SHORT, true, 20, 12);
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, shellI[i]);
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, g.ni, GLES20.GL_UNSIGNED_SHORT, 0);
        }
        GLES20.glDisableVertexAttribArray(a);
        GLES20.glDisableVertexAttribArray(b);
        // what is at fault shows through the paint
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        // a tyre on the far side shows through as well
        GLES20.glUniform1f(u(sp, "uGhost"), 1f);
        GLES20.glUniform1f(ut, 1f);
        GLES20.glEnableVertexAttribArray(a);
        GLES20.glEnableVertexAttribArray(b);
        for (int i = 0; i < shellV.length; i++) {
            if (shell[i].mat != Car3DView.TIRE) continue;
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, shellV[i]);
            GLES20.glVertexAttribPointer(a, 3, GLES20.GL_FLOAT, false, 20, 0);
            GLES20.glVertexAttribPointer(b, 4, GLES20.GL_SHORT, true, 20, 12);
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, shellI[i]);
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, shell[i].ni, GLES20.GL_UNSIGNED_SHORT, 0);
        }
        GLES20.glUniform1f(u(sp, "uGhost"), 0f);
        GLES20.glDisableVertexAttribArray(a);
        GLES20.glDisableVertexAttribArray(b);
        GLES20.glUseProgram(pp);
        GLES20.glUniformMatrix4fv(u(pp, "uMVP"), 1, false, s.mvp, 0);
        GLES20.glUniform3f(u(pp, "uEye"), s.eye[0], s.eye[1], s.eye[2]);
        a = GLES20.glGetAttribLocation(pp, "aPos"); b = GLES20.glGetAttribLocation(pp, "aNor");
        GLES20.glEnableVertexAttribArray(a);
        GLES20.glEnableVertexAttribArray(b);
        for (int i = 0; i < partV.length; i++) {
            if (s.part[i][3] <= 0) continue;
            GLES20.glUniform1f(u(pp, "uAlpha"), .62f);
            GLES20.glUniform3f(u(pp, "uColor"), s.part[i][0], s.part[i][1], s.part[i][2]);
            GLES20.glUniform1f(u(pp, "uHot"), s.part[i][3]);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, partV[i]);
            GLES20.glVertexAttribPointer(a, 3, GLES20.GL_FLOAT, false, 24, 0);
            GLES20.glVertexAttribPointer(b, 3, GLES20.GL_FLOAT, false, 24, 12);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, parts().get(i).v.length / 6);
        }
        GLES20.glDisableVertexAttribArray(a);
        GLES20.glDisableVertexAttribArray(b);
        EGL14.eglSwapBuffers(dpy, out);
    }

    private void draw(Shot s) {
        if (out == null) return;
        GLES20.glViewport(0, 0, w, h);
        GLES20.glDepthMask(true);
        GLES20.glClearColor(s.bg[0], s.bg[1], s.bg[2], 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_BLEND);
        if (s.solid) { painted(s); return; }
        // the parts, solid
        GLES20.glUseProgram(pp);
        GLES20.glUniformMatrix4fv(u(pp, "uMVP"), 1, false, s.mvp, 0);
        GLES20.glUniform3f(u(pp, "uEye"), s.eye[0], s.eye[1], s.eye[2]);
        int a = GLES20.glGetAttribLocation(pp, "aPos"), b = GLES20.glGetAttribLocation(pp, "aNor");
        GLES20.glEnableVertexAttribArray(a);
        GLES20.glEnableVertexAttribArray(b);
        int uc = u(pp, "uColor"), uh = u(pp, "uHot"), ua = u(pp, "uAlpha");
        // twice for a part at fault: what stands before it lets it through
        for (int k = 0; k < partV.length * 2; k++) {
            int i = k % partV.length;
            XrayParts.Part q = parts.get(i);
            boolean through = k >= partV.length;
            if (!s.layers[q.layer] || s.part[i][3] < 0 || through && s.part[i][3] == 0) continue;
            if (through && !GLES20.glIsEnabled(GLES20.GL_BLEND)) { GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA); GLES20.glDepthFunc(GLES20.GL_GREATER); GLES20.glDepthMask(false); }
            GLES20.glUniform1f(ua, through ? .38f : 1f);
            GLES20.glUniform3f(uc, s.part[i][0], s.part[i][1], s.part[i][2]);
            GLES20.glUniform1f(uh, s.part[i][3]);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, partV[i]);
            GLES20.glVertexAttribPointer(a, 3, GLES20.GL_FLOAT, false, 24, 0);
            GLES20.glVertexAttribPointer(b, 3, GLES20.GL_FLOAT, false, 24, 12);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, q.v.length / 6);
        }
        GLES20.glDisableVertexAttribArray(a);
        GLES20.glDisableVertexAttribArray(b);
        GLES20.glDepthFunc(GLES20.GL_LESS);
        // the skin adds light (takes some away on a light background), so its order does not matter
        GLES20.glDepthMask(false);
        GLES20.glEnable(GLES20.GL_BLEND);
        if (s.light) GLES20.glBlendFunc(GLES20.GL_ZERO, GLES20.GL_ONE_MINUS_SRC_COLOR); else GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE);
        GLES20.glUseProgram(gp);
        GLES20.glUniformMatrix4fv(u(gp, "uMVP"), 1, false, s.mvp, 0);
        GLES20.glUniform3f(u(gp, "uEye"), s.eye[0], s.eye[1], s.eye[2]);
        GLES20.glUniform3f(u(gp, "uColor"), s.skin[0], s.skin[1], s.skin[2]);
        GLES20.glUniform1f(u(gp, "uScan"), s.scan);
        a = GLES20.glGetAttribLocation(gp, "aPos"); b = GLES20.glGetAttribLocation(gp, "aNor");
        int ug = u(gp, "uGlow"), ut = u(gp, "uTyre");
        tyres(gp, s);
        GLES20.glEnableVertexAttribArray(a);
        GLES20.glEnableVertexAttribArray(b);
        for (int i = 0; i < shellV.length; i++) {
            Car3DView.Group g = shell[i];
            boolean wheel = g.part == Car3DView.WHEEL_F || g.part == Car3DView.WHEEL_R;
            if (!skin(g.mat, g.part) || !wheel && !s.layers[0]) continue;
            float[] k = glow(g.mat);
            GLES20.glUniform2f(ug, k[0], k[1]);
            GLES20.glUniform1f(ut, g.mat == Car3DView.TIRE ? 1f : 0f);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, shellV[i]);
            GLES20.glVertexAttribPointer(a, 3, GLES20.GL_FLOAT, false, 20, 0);
            GLES20.glVertexAttribPointer(b, 4, GLES20.GL_SHORT, true, 20, 12);
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, shellI[i]);
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, g.ni, GLES20.GL_UNSIGNED_SHORT, 0);
        }
        GLES20.glDisableVertexAttribArray(a);
        GLES20.glDisableVertexAttribArray(b);
        EGL14.eglSwapBuffers(dpy, out);
    }

    private void shut() {
        if (dpy == null) return;
        EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
        if (out != null) EGL14.eglDestroySurface(dpy, out);
        if (ctx != null) EGL14.eglDestroyContext(dpy, ctx);
        out = null; ctx = null; dpy = null;
    }

    // ---- the surface comes and goes with the page

    @Override public void onSurfaceTextureAvailable(final SurfaceTexture st, int width, int height) {
        w = width; h = height; shown = true;
        if (gl == null) { thread.start(); gl = new Handler(thread.getLooper()); }
        gl.post(new Runnable() { @Override public void run() {
            try { open(st); } catch (RuntimeException e) { Car3DView.lastError = "xray: " + e; } } });
        redraw();
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int width, int height) { w = width; h = height; redraw(); }
    @Override public boolean onSurfaceTextureDestroyed(final SurfaceTexture st) {
        shown = false;
        removeCallbacks(later);
        gl.post(new Runnable() { @Override public void run() { shut(); st.release(); } });
        return false;
    }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) {}

    void release() { if (gl != null) thread.quitSafely(); }

    @Override protected void onSizeChanged(int a, int b, int c, int d) { super.onSizeChanged(a, b, c, d); if (a > 0) { w = a; h = b; labels.place(shot(0).mvp); redraw(); } }

    // ---- fingers

    private float downX, downY, lastX, lastY, gap;
    private boolean moved;

    @Override public boolean onInterceptTouchEvent(MotionEvent e) { return true; }
    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: downX = lastX = x; downY = lastY = y; moved = false; return true;
            case MotionEvent.ACTION_POINTER_DOWN: gap = spread(e); moved = true; return true;
            case MotionEvent.ACTION_POINTER_UP: lastX = Float.NaN; return true;
            case MotionEvent.ACTION_MOVE:
                if (!turns) return true;
                if (!moved && Math.hypot(x - downX, y - downY) < slop) return true;
                if (!moved && getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                moved = true;
                to = null;
                if (e.getPointerCount() > 1) { float g = spread(e); if (gap > 0) zoom = Math.max(.3f, Math.min(1.5f, zoom * gap / g)); gap = g; lastX = Float.NaN; }
                else if (!Float.isNaN(lastX)) { yaw -= (x - lastX) * .35f; pitch = Math.max(-8f, Math.min(80f, pitch + (y - lastY) * .25f)); }
                if (e.getPointerCount() == 1) { lastX = x; lastY = y; }
                redraw();
                return true;
            case MotionEvent.ACTION_UP:
                if (!moved && pick != null) { int z = labels.at(x, y); pick.zone(z < 0 && aim ? near(x, y) : z); }
                return true;
        }
        return true;
    }
    private static float spread(MotionEvent e) { return e.getPointerCount() < 2 ? 0 : (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)); }

    /** the zones a finger can pick on the car */
    static final int[] PARTS = { XrayParts.ENGINE, XrayParts.INTAKE, XrayParts.TURBO, XrayParts.INJECTION, XrayParts.IGNITION, XrayParts.COOLING,
            XrayParts.TANK, XrayParts.EXHAUST, XrayParts.GEARBOX, XrayParts.ELECTRICS, XrayParts.WHEELS, XrayParts.CABIN };

    /** the zone drawn nearest to a point of the view, -1 when the point is away from the car */
    int near(float x, float y) {
        float[] m = shot(0).mvp, r = new float[4];
        float best = h * .3f;
        int found = -1;
        for (int z = 1; z < XrayParts.ZONES; z++) {
            boolean pickable = z >= XrayParts.TYRE;
            for (int p : PARTS) pickable |= p == z;
            if (!pickable) continue;
            float[] a = XrayParts.AT[z];
            Matrix.multiplyMV(r, 0, m, 0, new float[] { a[0], z >= XrayParts.TYRE ? .32f : a[1], a[2], 1 }, 0);
            float d = (float) Math.hypot((r[0] / r[3] + 1) / 2 * w - x, (1 - r[1] / r[3]) / 2 * h - y);
            if (d < best) { best = d; found = z >= XrayParts.TYRE ? XrayParts.WHEELS : z; }
        }
        return found;
    }

    /** colour, metal, gloss, roughness of the painted car, as in Car3DView */
    static float[] look(int mat) {
        switch (mat) {
            case Car3DView.PAINT: return new float[] { .56f, .575f, .60f, .8f, 1f, .45f };
            case Car3DView.GLASS: return new float[] { .010f, .011f, .013f, 0, 1.3f, .05f };
            case Car3DView.BLACK: return new float[] { .030f, .030f, .033f, 0, .35f, .6f };
            case Car3DView.CHROME: return new float[] { .86f, .87f, .89f, 1, .2f, .12f };
            case Car3DView.RIM: return new float[] { .60f, .61f, .64f, .8f, .92f, .42f };
            case Car3DView.TIRE: return new float[] { .046f, .046f, .048f, 0, .22f, 1 };
            case Car3DView.CLEAR: return new float[] { .40f, .42f, .45f, .5f, 1.2f, .08f };
            case Car3DView.RED: return new float[] { .36f, .012f, .012f, .25f, 1.1f, .1f };
            case Car3DView.ORANGE: return new float[] { .75f, .30f, .03f, .3f, .8f, .15f };
            case Car3DView.MIRROR: return new float[] { .55f, .58f, .62f, 1, .4f, .04f };
            case Car3DView.ALLOY: return new float[] { .74f, .75f, .77f, .8f, .92f, .42f };
            case Car3DView.PLATE: return new float[] { .78f, .78f, .76f, 0, .3f, .3f };
            default: return new float[] { .09f, .09f, .095f, 0, .3f, .7f };
        }
    }

    static final String SVS = "attribute vec3 aPos; attribute vec4 aNor; uniform mat4 uMVP; varying vec3 vP; varying vec3 vN;"
            + " void main() { vP = aPos; vN = aNor.xyz; gl_Position = uMVP * vec4(aPos, 1.0); }";
    /** paint, glass and rubber in a studio: a light ceiling, a dark floor, two long lamps */
    static final String SFS = "precision highp float; varying vec3 vP; varying vec3 vN; uniform vec3 uEye; uniform vec3 uColor; uniform vec3 uKind; uniform float uGhost; uniform vec4 uFl; uniform vec4 uFr; uniform vec4 uRl; uniform vec4 uRr; uniform float uTyre;"
            + " vec3 room(vec3 r, float rough) { float soft = 0.08 + rough * 0.5; vec3 c = mix(vec3(0.03), vec3(0.42, 0.45, 0.50), smoothstep(-0.05 - soft, 0.25 + soft, r.y));"
            + " c += vec3(0.9) * smoothstep(0.55 - soft, 0.62 + soft, r.y) * (1.0 - smoothstep(0.80 - soft, 0.90 + soft, r.y));"
            + " c += vec3(0.35) * smoothstep(0.12 - soft, 0.15, r.y) * (1.0 - smoothstep(0.19, 0.23 + soft, r.y)); return c; }"
            + " void main() { vec3 n = normalize(vN); vec3 v = normalize(uEye - vP); if (dot(n, v) < 0.0) n = -n; vec3 r = reflect(-v, n);"
            + " float nv = max(dot(n, v), 0.0); vec3 l = normalize(vec3(-0.35, 0.8, -0.45)); float d = max(dot(n, l), 0.0);"
            + " float metal = uKind.x; float gloss = uKind.y; float rough = uKind.z;"
            + " vec3 c = uColor * (0.28 + 0.22 * n.y + 0.55 * d) * (1.0 - 0.6 * metal);"
            + " c += uColor * room(r, rough) * metal * 0.85; c += room(r, rough * 0.4) * (0.035 + 0.55 * pow(1.0 - nv, 4.0)) * gloss;"
            + " c += vec3(pow(max(dot(n, normalize(l + v)), 0.0), mix(180.0, 20.0, rough)) * gloss * 0.45);"
            + " c *= mix(0.45, 1.0, smoothstep(0.05, 0.75, vP.y)); vec4 t = (vP.z < -0.16 ? (vP.x < 0.0 ? uFl : uFr) : (vP.x < 0.0 ? uRl : uRr)) * uTyre; c = mix(c, t.rgb * (0.34 + 0.26 * n.y + 0.50 * d + 0.45 * pow(1.0 - nv, 3.0)), t.a * 0.92); if (uGhost > 0.5 && t.a < 0.5) discard; gl_FragColor = vec4(c, uGhost > 0.5 ? 0.5 : 1.0); }";

    void tags(List<Tag> t) { tags = t; if (w > 0) labels.place(shot(0).mvp); redraw(); }

    /** pills over the car, each with a thin line to its part */
    private final class Labels extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final List<RectF> boxes = new ArrayList<>();
        private final List<float[]> ends = new ArrayList<>();
        private List<Tag> placed = new ArrayList<>();

        Labels(Context c) { super(c); line.setStyle(Paint.Style.STROKE); }

        private float width(Tag t) {
            text.setTextSize(Ui.u(17));
            text.setTypeface(Ui.medium);
            float a = text.measureText(t.name);
            text.setTypeface(Ui.semibold);
            return a + (t.value.isEmpty() ? 0 : Ui.u(8) + text.measureText(t.value)) + Ui.u(28);
        }

        void place(float[] m) {
            boxes.clear(); ends.clear();
            placed = new ArrayList<>();
            float hh = Ui.u(34), pad = Ui.u(6), W = XrayView.this.w, H = XrayView.this.h;
            // the lowest first keeps its place, the others climb over it
            List<Object[]> l = new ArrayList<>();
            for (Tag t : tags) {
                float[] p = XrayParts.AT[t.zone], r = new float[4];
                Matrix.multiplyMV(r, 0, m, 0, new float[] { p[0], p[1], p[2], 1 }, 0);
                if (r[3] <= 0) continue;
                float x = (r[0] / r[3] + 1) / 2 * W, y = (1 - r[1] / r[3]) / 2 * H;
                if (x < 0 || x > W || y < 0 || y > H) continue;
                l.add(new Object[] { t, x, y });
            }
            java.util.Collections.sort(l, new java.util.Comparator<Object[]>() { @Override public int compare(Object[] a, Object[] b) { return Float.compare((Float) b[2], (Float) a[2]); } });
            for (Object[] o : l) {
                Tag t = (Tag) o[0];
                float x = (Float) o[1], y = (Float) o[2], ww = width(t), cx = Math.max(pad + ww / 2, Math.min(W - pad - ww / 2, x));
                RectF b = new RectF(cx - ww / 2, y - Ui.u(46) - hh, cx + ww / 2, y - Ui.u(46));
                for (boolean again = true; again; ) {
                    again = false;
                    for (RectF q : boxes) if (RectF.intersects(q, new RectF(b.left - pad, b.top - pad, b.right + pad, b.bottom + pad))) { b.offsetTo(b.left, q.top - pad - hh - 1); again = true; }
                }
                if (b.top < 0) {        // no room above: under the part instead
                    b.offsetTo(b.left, y + Ui.u(30));
                    for (boolean again = true; again; ) {
                        again = false;
                        for (RectF q : boxes) if (RectF.intersects(q, new RectF(b.left - pad, b.top - pad, b.right + pad, b.bottom + pad))) { b.offsetTo(b.left, q.bottom + pad + 1); again = true; }
                    }
                    if (b.bottom > H) continue;
                }
                boxes.add(b); ends.add(new float[] { x, y }); placed.add(t);
            }
            invalidate();
        }

        int at(float x, float y) {
            float g = Ui.u(12);
            for (int i = 0; i < boxes.size(); i++) { RectF b = boxes.get(i); if (x > b.left - g && x < b.right + g && y > b.top - g && y < b.bottom + g) return placed.get(i).zone; }
            return -1;
        }

        @Override protected void onDraw(Canvas c) {
            if (!showLabels) return;
            for (int i = 0; i < boxes.size(); i++) {
                RectF b = boxes.get(i);
                float[] e = ends.get(i);
                int col = placed.get(i).severity >= 0 ? Diag.colour(placed.get(i).severity) : Ui.TEXT_3;
                line.setColor(col);
                line.setStrokeWidth(Math.max(1, Ui.u(1.5f)));
                float x = Math.max(b.left + Ui.u(14), Math.min(b.right - Ui.u(14), e[0]));
                c.drawLine(x, b.centerY() < e[1] ? b.bottom : b.top, e[0], e[1], line);
                fill.setColor(col);
                c.drawCircle(e[0], e[1], Ui.u(4), fill);
            }
            for (int i = 0; i < boxes.size(); i++) {
                RectF b = boxes.get(i);
                Tag t = placed.get(i);
                boolean on = t.zone == focus && focus > 0;
                fill.setColor(Ui.MENU_BG);
                c.drawRoundRect(b, b.height() / 2, b.height() / 2, fill);
                line.setColor(t.severity >= 0 ? Diag.colour(t.severity) : Ui.MENU_EDGE);
                line.setStrokeWidth(Math.max(1, Ui.u(on ? 2.5f : 1.5f)));
                c.drawRoundRect(b, b.height() / 2, b.height() / 2, line);
                float y = b.centerY() + Ui.u(6), x = b.left + Ui.u(14);
                text.setTextSize(Ui.u(17));
                text.setTypeface(Ui.medium);
                text.setColor(Ui.TEXT_2);
                c.drawText(t.name, x, y, text);
                x += text.measureText(t.name) + Ui.u(8);
                text.setTypeface(Ui.semibold);
                text.setColor(Ui.TEXT);
                c.drawText(t.value, x, y, text);
            }
        }
    }
}
