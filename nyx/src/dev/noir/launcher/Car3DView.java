package dev.noir.launcher;

import android.content.Context;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLDisplay;
import javax.microedition.khronos.opengles.GL10;

/**
 * The car as a real 3D model on a turntable: drag to turn it (with inertia),
 * drag up/down to change the height of view. Paint is metallic silver, lights glow when on.
 * Mesh: assets/car/car3d.bin (made by tools/car3d, see docs/modele-3d.md).
 */
final class Car3DView extends android.widget.FrameLayout {
    static String lastError = "";

    /** LED headlights: cold blue-white */
    static final float LED_R = 0.80f, LED_G = 0.90f, LED_B = 1.0f;

    // material ids, same order as the exporter
    static final int PAINT = 0, GLASS = 1, BLACK = 2, CHROME = 3, RIM = 4, TIRE = 5, CLEAR = 6, RED = 7,
            ORANGE = 8, MIRROR = 9, INTERIOR = 10, PLATE = 11, BAY = 12, LEATHER = 13, LINER = 14, TRIM = 15, SCREEN = 16, YELLOW = 17, REDP = 18, ALU = 19, ALLOY = 20;

    // ---- mesh shared by every view (CPU side, loaded once)
    static final class Group { int mat, part, nv, ni; ByteBuffer v, i; }
    static Group[] mesh;
    /** a third of the triangles, never more than 0.4 mm away from the full mesh: drawn only while something moves */
    static Group[] light;
    /** the car as seen in wet ground, dim and broken up by the puddles: 2.5 mm are enough */
    static Group[] reflected;
    /** 0.8 mm: while something moves and a pixel covers more than 4 mm of the car */
    static Group[] far;
    /** parts beyond the hinged ones: front wheels, rear wheels, engine bay (only drawn with the bonnet open) */
    static final int WHEEL_F = 7, WHEEL_R = 8, ENGINE = 9;
    /** wipers (passenger arm and blade apart; swept in the vertex shader), front calipers (steer but do not spin), steering wheel, rear wiper (on the tailgate) */
    static final int WIPER_L = 10, WIPER_R = 11, CALIPER_F = 12, HAND_WHEEL = 13, BLADE_R = 14, WIPER_REAR = 15;
    static final int DROPS = 900;
    static final float WHEEL_Y = 0.316f, WHEEL_ZF = -1.5058f, WHEEL_ZR = 1.1802f;
    /** ground pattern repeats after this many metres */
    static final float ROAD = 12.8f;
    /** hinge of each moving part 1..6: pivot xyz, axis xyz, max angle (deg). 1 FL 2 FR 3 RL 4 RR 5 bonnet 6 tailgate */
    static final float[][] hinge = new float[7][];

    static synchronized boolean loadMesh(Context c) {
        if (mesh != null) return true;
        mesh = readMesh(c, "car/car3d.bin");
        if (mesh != null) { light = readMesh(c, "car/car3d-motion.bin"); reflected = readMesh(c, "car/car3d-mirror.bin"); far = readMesh(c, "car/car3d-far.bin"); }
        return mesh != null;
    }

    static Group[] readMesh(Context c, String file) {
        try (InputStream in = c.getAssets().open(file)) {
            byte[] all = new byte[in.available()];   // an asset reports its full size
            new java.io.DataInputStream(in).readFully(all);
            ByteBuffer b = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
            b.position(4);
            int ver = b.getInt();
            int ng = b.getInt();
            if (ver >= 2) for (int k = 1; k <= 6; k++) {
                float[] h = new float[7];
                for (int q = 0; q < 7; q++) h[q] = b.getFloat();
                hinge[k] = h;
            }
            Group[] gs = new Group[ng];
            for (int g = 0; g < ng; g++) {
                Group gr = new Group();
                gr.mat = b.getInt(); gr.part = ver >= 2 ? b.getInt() : 0; gr.nv = b.getInt(); gr.ni = b.getInt();
                gr.v = ByteBuffer.allocateDirect(gr.nv * 20).order(ByteOrder.nativeOrder());
                byte[] tmp = new byte[gr.nv * 20];
                b.get(tmp); gr.v.put(tmp).position(0);
                gr.i = ByteBuffer.allocateDirect(gr.ni * 2).order(ByteOrder.nativeOrder());
                tmp = new byte[gr.ni * 2];
                b.get(tmp); gr.i.put(tmp).position(0);
                if (gr.ni % 2 == 1) b.getShort();
                gs[g] = gr;
            }
            return gs;
        } catch (Exception e) {
            lastError = "mesh: " + e;
            Log.e("Noir3D", "mesh", e);
            return null;
        }
    }

    // number plates: corners as (x, y, z, u, v), front then rear (the rear one rides with the tailgate)
    static final float[] PLATES = {
            0.264f, 0.3750f, -2.2475f, 0, 1,   -0.256f, 0.3750f, -2.2475f, 1, 1,   0.264f, 0.4850f, -2.2475f, 0, 0,   -0.256f, 0.4850f, -2.2475f, 1, 0,
            -0.256f, 0.7262f, 2.1552f, 0, 1,   0.264f, 0.7262f, 2.1552f, 1, 1,   -0.256f, 0.8362f, 2.1483f, 0, 0,   0.264f, 0.8362f, 2.1483f, 1, 0 };
    /** changes whenever the text does, so that each surface redraws its own texture */
    static volatile int plateRev = 1;
    /** measured while something moves (test bench) */
    static volatile float fps = 30f;
    static volatile long fpsAt;
    /** when a finger, or its impulse, last turned a car */
    static volatile long turned;

    // ---- view state
    volatile float yaw = 215f, pitch = 16f, vel;      // degrees, degrees, degrees per frame
    volatile boolean compact;
    volatile int lamps;
    final float[] openTgt = new float[7], openCur = new float[7];
    volatile float zoom = 1f;
    volatile float tx = 0f, ty = 0.55f, tz = 0f;      // what the camera looks at
    /** settings: wheels and road move, the camera goes to what is being opened */
    static volatile boolean optDrive = true, optCamera = true, optSky = true, optSmooth = true;
    /** size of the 3D surface of the big view, % of the screen's pixels in each direction: below 100 only when rain is too much for the GPU */
    static volatile int renderPct = 100;
    private static final int[] SIZES = { 100, 85, 74 };
    // camera moves: from -> to over camMs, camT = progress (1 = at rest)
    private final float[] camFrom = new float[6], camTo = new float[6], camHome = new float[3];
    private volatile float camT = 1f;
    private int focus;                 // part being shown, 0 = none
    private boolean touched, openKnown;
    // greeting at ignition: asked for at this uptime, 0 = none
    private volatile long helloAt;
    /** how much of it has really been drawn (ms), and when the last of its frames was; only the drawing thread moves them on */
    private volatile long helloShown, helloFrame;
    static final int HELLO_MS = 5200;
    private final android.view.ScaleGestureDetector scaler;
    private final android.view.GestureDetector taps;
    private boolean scaling;
    private float downX, downY, lastX, lastY;
    private long lastMoveT;
    private boolean dragging;
    private final int slop;
    private final R r = new R();
    /** what the car is drawn into: a surface of one colour, or a picture through which the card shows */
    private final GLSurfaceView solid;
    private final SeeThrough clear;
    private final int ground;
    Runnable onTap;
    /** seen from above: what the button asked for, null = as the settings say */
    volatile Boolean topPick;
    boolean fromAbove() { Boolean p = topPick; return p != null ? p : Radar.autoTop && Radar.shown(Scene.speed, SystemClock.elapsedRealtime()); }

    /** @param ground the plain colour behind the car; 0: none, the car stands on whatever is behind this view */
    Car3DView(Context c, int ground) {
        super(c);
        this.ground = ground;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        scaler = new android.view.ScaleGestureDetector(c, new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(android.view.ScaleGestureDetector d) {
                takeOver();
                scaling = true;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            @Override public boolean onScale(android.view.ScaleGestureDetector d) {
                zoom = Math.max(0.42f, Math.min(1.6f, zoom / d.getScaleFactor()));
                requestRender();
                return true;
            }
        });
        taps = new android.view.GestureDetector(c, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDoubleTap(MotionEvent e) { resetView(); return true; }
            @Override public void onLongPress(MotionEvent e) {
                if (dragging || scaling) return;
                longPressed = true;
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                resetView();
            }
        });
        clear = ground == 0 ? new SeeThrough(c, r) : null;
        solid = ground == 0 ? null : new GLSurfaceView(c);
        if (solid != null) {
            solid.setEGLContextClientVersion(2);
            solid.setEGLConfigChooser(new MsaaChooser());
            solid.setPreserveEGLContextOnPause(true);
            solid.setRenderer(r);
            solid.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
        }
        addView(clear != null ? clear : solid, new LayoutParams(-1, -1));
    }

    /** its surface can't be hidden and shown again on the head unit without coming back shifted */
    boolean fragile() { return solid != null; }

    void requestRender() { if (clear != null) clear.requestRender(); else solid.requestRender(); }
    private void continuous(boolean on) { if (clear != null) clear.continuous(on); else solid.setRenderMode(on ? GLSurfaceView.RENDERMODE_CONTINUOUSLY : GLSurfaceView.RENDERMODE_WHEN_DIRTY); }
    /** a page is over it: nothing to draw meanwhile */
    void covered(boolean yes) { if (clear != null) clear.covered(yes); }
    void onPause() { if (clear != null) clear.onPause(); else solid.onPause(); }
    void onResume() { if (clear != null) clear.onResume(); else solid.onResume(); }

    boolean longPressed;

    /** Back to the default angle and zoom. */
    void resetView() {
        removeCallbacks(camBack);
        focus = 0; camT = 1f; helloAt = 0;
        tx = 0f; ty = 0.55f; tz = 0f;
        zoom = 1f; pitch = 16f; yaw = 215f; vel = 0;
        requestRender();
    }

    /** The finger wins over any automatic move. */
    private void takeOver() { touched = true; camT = 1f; helloAt = 0; }

    // yaw, pitch, zoom, target of the automatic views; doors only turn the car to the right side
    private static final float[][] VIEWS = { null,
            { 238f, 16f, 0.92f, 0f, 0.55f, 0f }, { 122f, 16f, 0.92f, 0f, 0.55f, 0f },
            { 300f, 16f, 0.92f, 0f, 0.55f, 0f }, { 60f, 16f, 0.92f, 0f, 0.55f, 0f },
            { 202f, 33f, 0.56f, 0f, 0.80f, -1.25f }, { 336f, 17f, 0.62f, 0f, 0.95f, 1.35f },
            // parking sensors: front right, front left, rear right, rear left
            { 128f, 38f, 1.0f, 0f, 0.3f, -1.1f }, { 232f, 38f, 1.0f, 0f, 0.3f, -1.1f },
            { 52f, 38f, 1.0f, 0f, 0.3f, 1.1f }, { 308f, 38f, 1.0f, 0f, 0.3f, 1.1f } };

    private void moveCamera(float y, float p, float z, float x3, float y3, float z3) {
        camT = 1f;
        float y0 = yaw, d = (y - y0) % 360f;
        if (d > 180f) d -= 360f; else if (d < -180f) d += 360f;
        float[] a = { y0, pitch, zoom, tx, ty, tz }, b = { y0 + d, p, z, x3, y3, z3 };
        System.arraycopy(a, 0, camFrom, 0, 6);
        System.arraycopy(b, 0, camTo, 0, 6);
        vel = 0;
        camT = 0f;
        continuous(true);
    }

    private void showPart(int part) {
        if (!optCamera || dragging || focus == 0 && SystemClock.uptimeMillis() - lastMoveT < 1500) return;
        if (part < 5) {      // a door: nothing to do when its side is already in view
            float d = Math.abs((VIEWS[part][0] - yaw) % 360f);
            if (focus == 0 && Math.min(d, 360f - d) < 65f) return;
            if (focus >= 5) return;      // the boot or the bonnet matters more
        }
        if (focus == 0) { camHome[0] = yaw; camHome[1] = pitch; camHome[2] = zoom; }
        focus = part;
        touched = false;
        float[] v = VIEWS[part];
        moveCamera(v[0], v[1], v[2], v[3], v[4], v[5]);
        removeCallbacks(camBack);
        postDelayed(camBack, 25_000);      // left open: go back anyway
    }

    private int radarView;

    /** The camera goes to the end where the obstacle is, on its side, and comes back when the way is clear. */
    void watchRadar() {
        long now = SystemClock.elapsedRealtime();
        int want = 0;
        if (!fromAbove() && Radar.shown(Scene.speed, now)) {
            int f = Radar.closest(0, now), r = Radar.closest(1, now);
            int k = f < 0 || r >= 0 && Radar.cm(r, now) < Radar.cm(f, now) ? r : f;
            want = (k < 4 ? 7 : 9) + (k % 4 >= 2 ? 0 : 1);
        }
        if (want == radarView) return;
        // not from one side to the other of the same end: only an obstacle changing ends is worth a move
        if (want != 0 && radarView != 0 && (want - 7) / 2 == (radarView - 7) / 2) return;
        radarView = want;
        if (want != 0) { showPart(want); removeCallbacks(camBack); }      // stays as long as the obstacle does
        else if (focus >= 7) look(0);
    }

    /** Turns to a part without opening it, 0 to come back. */
    void look(int part) { if (part > 0) showPart(part); else if (focus != 0) { removeCallbacks(camBack); post(camBack); } }

    private final Runnable camBack = new Runnable() { @Override public void run() {
        if (focus == 0) return;
        focus = 0;
        if (touched) moveCamera(yaw, pitch, Math.max(zoom, camHome[2]), 0f, 0.55f, 0f);   // keep the angle they chose
        else moveCamera(camHome[0], camHome[1], camHome[2], 0f, 0.55f, 0f);
    } };

    /** Ignition on: the lights come on one after the other while the car makes a quarter turn. */
    void hello() {
        helloShown = 0;
        helloFrame = 0;
        helloAt = SystemClock.uptimeMillis();
        continuous(true);
    }

    /**
     * The greeting counts only what is drawn: while the car is still loading, or when the unit is busy just after it
     * started, it waits instead of running out unseen. ms
     */
    static long helloOn(long shown, long lastFrame, long now) { return lastFrame == 0 ? 0 : shown + Math.min(66, now - lastFrame); }

    /** Lamps shown at this point of the greeting (0..1). */
    static int helloLamps(float t) {
        if (t < 0.10f || t >= 0.93f) return 0;
        int l = Lamps.PARK;
        if (t > 0.22f) l |= Lamps.LOW;
        if (t > 0.34f) l |= Lamps.FOG_F;
        if (t > 0.46f && t < 0.60f) l |= Lamps.HIGH;
        if (t > 0.60f && t < 0.70f) l |= Lamps.BRAKE;
        if ((t > 0.70f && t < 0.77f) || (t > 0.83f && t < 0.90f)) l |= Lamps.LEFT | Lamps.RIGHT;
        return l;
    }

    /** New speed or surroundings: redraw, the renderer keeps itself going while the car rolls. */
    void sceneChanged() { requestRender(); }

    /** Doors FL FR RL RR, tailgate, bonnet (Car.open order). */
    void setOpen(boolean[] o) {
        int[] map = { 1, 2, 3, 4, 6, 5 };
        boolean ch = false;
        for (int i = 0; i < 6 && i < o.length; i++) {
            float t = o[i] ? 1f : 0f;
            if (openTgt[map[i]] != t) {
                openTgt[map[i]] = t; ch = true;
                if (!openKnown) continue;      // state found at start: no camera move
                if (o[i]) showPart(map[i]);
                else if (map[i] == focus) { removeCallbacks(camBack); postDelayed(camBack, 900); }
            }
        }
        openKnown = true;
        if (ch) continuous(true);
    }

    /** Called by the panel / tile when the car state changes (Lamps bits). */
    void setLamps(int l) {
        boolean ch = l != lamps;
        lamps = l;
        if (ch) requestRender();
        if (ch && Math.abs(vel) < 0.02f && !animating()) continuous(false);
    }

    private final Runnable again = new Runnable() { @Override public void run() { requestRender(); } };

    static float on(int l, int f) { return (l & f) != 0 ? 1f : 0f; }

    boolean animating() {
        if (camT < 1f || helloAt != 0) return true;
        for (int k = 1; k <= 6; k++) if (Math.abs(openTgt[k] - openCur[k]) > 0.001f) return true;
        return false;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        scaler.onTouchEvent(e);
        taps.onTouchEvent(e);
        if (e.getPointerCount() > 1 || scaling) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) { scaling = false; dragging = false; vel = 0; return true; }
            takeOver();
            dragging = true; vel = 0;
            lastX = e.getX(); lastY = e.getY();
            return true;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getX(); downY = lastY = e.getY();
                lastMoveT = SystemClock.uptimeMillis();
                dragging = false;
                longPressed = false;
                vel = 0;
                // our own long press (reset view) wins over the home tile's edit long press
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getX() - lastX, dy = e.getY() - lastY;
                if (!dragging && (Math.abs(e.getX() - downX) > slop || Math.abs(e.getY() - downY) > slop)) {
                    dragging = true;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (dragging) {
                    takeOver();
                    float k = 300f / Math.max(1, getWidth());
                    yaw += dx * k;
                    pitch = Math.max(4f, Math.min(70f, pitch + dy * k * 0.5f));
                    long now = SystemClock.uptimeMillis();
                    float dt = Math.max(1, now - lastMoveT);
                    vel = vel * 0.5f + 0.5f * (dx * k) * (16f / dt);
                    lastMoveT = turned = now;
                    requestRender();
                }
                lastX = e.getX(); lastY = e.getY();
                return true;
            }
            case MotionEvent.ACTION_UP:
                scaling = false;
                if (longPressed) {
                    longPressed = false; vel = 0;
                } else if (!dragging) {
                    vel = 0;
                    if (onTap != null) onTap.run();
                    performClick();
                } else if (SystemClock.uptimeMillis() - lastMoveT < 80 && Math.abs(vel) > 0.3f) {
                    continuous(true);
                } else vel = 0;
                dragging = false;      // lets the inertia run, then the drawing stop
                requestRender();       // at rest: once more with the full mesh
                return true;
            case MotionEvent.ACTION_CANCEL:
                vel = 0;
                dragging = false;
                return true;
        }
        return true;
    }

    @Override public boolean performClick() { return super.performClick(); }

    // ---- renderer
    private final class R implements GLSurfaceView.Renderer {
        int uModel, sprog, sC, sVP, sCenter, sRight, sUp, sSize, sColor;
        FloatBuffer quad;
        final float[] model = new float[16];
        long lastAnim, lastFrame;
        float omega, wheel, road, drive;      // rad/s, rad, m, 0..1
        final Glass.Ease frost = new Glass.Ease();
        int size;                             // index in SIZES
        float lowFor, hold;                   // seconds below 29 fps, seconds before judging again
        float slow;                           // seconds spent under 14 fps while rolling
        final float[] mvp = new float[16], mir = new float[16];
        float steer = Float.NaN, driven;      // steering wheel as drawn (deg), metres driven for the falling drops
        float shownSteer, wipe, wipeRear;     // this frame: front wheels (rad), wipers (rad)
        final float[] stroke = new float[3], strokeRear = new float[3];
        FloatBuffer drops;
        int[] full, quick, wet, away;                    // buffers of the two meshes
        boolean inMotion;                     // this frame: the light mesh
        int bprog, bC, bVP, bW, bB, bL;
        int qprog, qS, qVP, qF, qG, qC, qDot;
        int uGrain, uTime, uWipe, uWipeR, uMelt, uFall, uWiper, uReach, uSteer, dRain;
        int uPx;
        boolean distant;
        int viewW, viewH;
        // the reflection in wet ground is kept as a picture and drawn again only when it changes
        int rfTex, rfBuf, rfDepth, rfW, rfH, rfAge, dRefl, dSize;
        final float[] rfKey = new float[24], rfNow = new float[24];
        float pixel;                          // size of a pixel, per metre of distance
        int uAmb, uSun, uSunDir, uFrost, dAmb, dEye, dMove, dWet;
        int prog, aPos, aNor, uMVP, uNorm, uColor, uMetal, uGloss, uEye, uEmitMode, uBlink, uBack, uFront, uRear, uRough;
        int rprog, rPos, rMVP, rColor;
        final float[] ra = new float[(Radar.STEPS + 1) * 6];
        final FloatBuffer arcs = ByteBuffer.allocateDirect((Radar.STEPS + 1) * 6 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        final float[] side = new float[(Radar.SIDES + 1) * 6], top = new float[(Radar.SIDES + 2) * 3];
        final FloatBuffer post = ByteBuffer.allocateDirect((Radar.SIDES + 2) * 6 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        int dprog, dPos, dMVP, dBg, dDisc, dRing, dHead, dTail;
        int pprog, pPos, pUv, pMVP, pLight, plateTex, plateSeen;
        FloatBuffer plates;
        final float[] pm = new float[16];
        FloatBuffer disc;
        final float[] proj = new float[16], view = new float[16], vp = new float[16], norm = new float[9];
        float eyeX, eyeY, eyeZ;
        boolean ok;

        @Override public void onSurfaceCreated(GL10 gl, EGLConfig cfg) {
            ok = false;
            if (!loadMesh(getContext())) return;
            prog = program(VS, FS);
            dprog = program(DVS, DFS);
            if (prog == 0 || dprog == 0) return;
            aPos = GLES20.glGetAttribLocation(prog, "aPos");
            aNor = GLES20.glGetAttribLocation(prog, "aNor");
            uMVP = GLES20.glGetUniformLocation(prog, "uMVP");
            uNorm = GLES20.glGetUniformLocation(prog, "uNorm");
            uModel = GLES20.glGetUniformLocation(prog, "uModel");
            sprog = program(SVS, SFS);
            if (sprog == 0) return;
            pprog = program(PVS, PFS);
            if (pprog == 0) return;
            pPos = GLES20.glGetAttribLocation(pprog, "aPos");
            pUv = GLES20.glGetAttribLocation(pprog, "aUv");
            pMVP = GLES20.glGetUniformLocation(pprog, "uMVP");
            pLight = GLES20.glGetUniformLocation(pprog, "uLight");
            plates = ByteBuffer.allocateDirect(PLATES.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            plates.put(PLATES).position(0);
            plateSeen = 0;
            sC = GLES20.glGetAttribLocation(sprog, "aC");
            sVP = GLES20.glGetUniformLocation(sprog, "uVP");
            sCenter = GLES20.glGetUniformLocation(sprog, "uCenter");
            sRight = GLES20.glGetUniformLocation(sprog, "uRight");
            sUp = GLES20.glGetUniformLocation(sprog, "uUp");
            sSize = GLES20.glGetUniformLocation(sprog, "uSize");
            sColor = GLES20.glGetUniformLocation(sprog, "uColor");
            float[] qd = { -1, -1, 1, -1, -1, 1, 1, 1 };
            quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
            quad.put(qd).position(0);
            uColor = GLES20.glGetUniformLocation(prog, "uColor");
            uMetal = GLES20.glGetUniformLocation(prog, "uMetal");
            uGloss = GLES20.glGetUniformLocation(prog, "uGloss");
            uBack = GLES20.glGetUniformLocation(prog, "uBack");
            uRough = GLES20.glGetUniformLocation(prog, "uRough");
            uGrain = GLES20.glGetUniformLocation(prog, "uGrain");
            uFront = GLES20.glGetUniformLocation(prog, "uFront");
            uRear = GLES20.glGetUniformLocation(prog, "uRear");
            uEye = GLES20.glGetUniformLocation(prog, "uEye");
            uEmitMode = GLES20.glGetUniformLocation(prog, "uEmitMode");
            uBlink = GLES20.glGetUniformLocation(prog, "uBlink");
            uAmb = GLES20.glGetUniformLocation(prog, "uAmb");
            uSun = GLES20.glGetUniformLocation(prog, "uSun");
            uSunDir = GLES20.glGetUniformLocation(prog, "uSunDir");
            uFrost = GLES20.glGetUniformLocation(prog, "uFrost");
            uTime = GLES20.glGetUniformLocation(prog, "uTime");
            uWipe = GLES20.glGetUniformLocation(prog, "uWipe");
            uWipeR = GLES20.glGetUniformLocation(prog, "uWipeR");
            uMelt = GLES20.glGetUniformLocation(prog, "uMelt");
            uFall = GLES20.glGetUniformLocation(prog, "uFall");
            uPx = GLES20.glGetUniformLocation(prog, "uPx");
            uWiper = GLES20.glGetUniformLocation(prog, "uWiper");
            uReach = GLES20.glGetUniformLocation(prog, "uReach");
            uSteer = GLES20.glGetUniformLocation(prog, "uSteer");
            dRain = GLES20.glGetUniformLocation(dprog, "uRain");
            qprog = program(QVS, QFS);
            if (qprog == 0) return;
            qS = GLES20.glGetAttribLocation(qprog, "aS");
            qVP = GLES20.glGetUniformLocation(qprog, "uVP");
            qF = GLES20.glGetUniformLocation(qprog, "uF");
            qG = GLES20.glGetUniformLocation(qprog, "uG");
            qC = GLES20.glGetUniformLocation(qprog, "uC");
            qDot = GLES20.glGetUniformLocation(qprog, "uDot");
            drops = ByteBuffer.allocateDirect(DROPS * 32).order(ByteOrder.nativeOrder()).asFloatBuffer();
            java.util.Random rnd = new java.util.Random(7);
            for (int k = 0; k < DROPS; k++) {
                float a = rnd.nextFloat(), b = rnd.nextFloat(), c = rnd.nextFloat();
                for (int e = 0; e < 2; e++) drops.put(a).put(b).put(c).put(e);      // both ends of a streak
            }
            drops.position(0);
            dAmb = GLES20.glGetUniformLocation(dprog, "uAmb");
            dEye = GLES20.glGetUniformLocation(dprog, "uEye");
            dMove = GLES20.glGetUniformLocation(dprog, "uMove");
            dWet = GLES20.glGetUniformLocation(dprog, "uWet");
            dRefl = GLES20.glGetUniformLocation(dprog, "uRefl");
            dSize = GLES20.glGetUniformLocation(dprog, "uSize");
            dPos = GLES20.glGetAttribLocation(dprog, "aPos");
            dMVP = GLES20.glGetUniformLocation(dprog, "uMVP");
            dBg = GLES20.glGetUniformLocation(dprog, "uBg");
            dDisc = GLES20.glGetUniformLocation(dprog, "uDisc");
            dRing = GLES20.glGetUniformLocation(dprog, "uRing");
            dHead = GLES20.glGetUniformLocation(dprog, "uHead");
            dTail = GLES20.glGetUniformLocation(dprog, "uTail");
            full = upload(mesh);
            quick = light == null ? full : upload(light);
            wet = reflected == null ? quick : upload(reflected);
            away = far == null ? quick : upload(far);
            rfTex = 0; rfBuf = 0; rfKey[0] = Float.NaN;
            bprog = program(BVS, BFS);
            if (bprog == 0) return;
            bC = GLES20.glGetAttribLocation(bprog, "aC");
            rprog = program(RVS, RFS);
            if (rprog == 0) return;
            rPos = GLES20.glGetAttribLocation(rprog, "aPos");
            rMVP = GLES20.glGetUniformLocation(rprog, "uMVP");
            rColor = GLES20.glGetUniformLocation(rprog, "uColor");
            bVP = GLES20.glGetUniformLocation(bprog, "uVP");
            bW = GLES20.glGetUniformLocation(bprog, "uW");
            bB = GLES20.glGetUniformLocation(bprog, "uB");
            bL = GLES20.glGetUniformLocation(bprog, "uL");
            // turntable: a big quad on the ground, the shader draws the disc
            float s = 4.2f;
            float[] q = { -s, 0, -s, s, 0, -s, -s, 0, s, s, 0, s };
            disc = ByteBuffer.allocateDirect(q.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            disc.put(q).position(0);
            GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            ok = true;
        }

        /** Vertex buffers first, index buffers after them. */
        int[] upload(Group[] m) {
            int n = m.length;
            int[] bo = new int[n * 2];
            GLES20.glGenBuffers(n * 2, bo, 0);
            for (int g = 0; g < n; g++) {
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, bo[g]);
                GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m[g].nv * 20, m[g].v, GLES20.GL_STATIC_DRAW);
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, bo[n + g]);
                GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, m[g].ni * 2, m[g].i, GLES20.GL_STATIC_DRAW);
            }
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0);
            return bo;
        }

        @Override public void onSurfaceChanged(GL10 gl, int w, int h) {
            GLES20.glViewport(0, 0, w, h);
            viewW = w; viewH = h;
            float aspect = w / (float) Math.max(1, h);
            // the pixel of the screen, not of the surface: what is worked out does not change with its size
            pixel = 2f * (float) Math.tan(Math.toRadians(14)) / Math.max(1, Car3DView.this.getHeight());
            Matrix.perspectiveM(proj, 0, 28f, aspect, 0.5f, 60f);
        }

        @Override public void onDrawFrame(GL10 gl) {
            final int bg = ground;
            final boolean through = bg == 0;      // nothing behind the car: colours premultiplied by their alpha, 0 where the card is to be seen
            float br = ((bg >> 16) & 255) / 255f, bgc = ((bg >> 8) & 255) / 255f, bb = (bg & 255) / 255f;
            GLES20.glClearColor(br, bgc, bb, through ? 0f : 1f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
            if (!ok) return;

            // inertia
            if (Math.abs(vel) > 0.02f && !dragging) {
                yaw += vel;
                vel *= 0.95f;
                if (Math.abs(vel) <= 0.02f) vel = 0;
            }

            // opening animation of doors / bonnet / tailgate (~0.45 s)
            long nowA = SystemClock.uptimeMillis();
            float dtA = lastAnim == 0 ? 16 : Math.min(50, nowA - lastAnim);
            lastAnim = nowA;
            boolean moving = false;
            for (int k = 1; k <= 6; k++) {
                float d = openTgt[k] - openCur[k];
                if (Math.abs(d) > 0.001f) {
                    openCur[k] += Math.signum(d) * Math.min(Math.abs(d), dtA / 450f);
                    moving = true;
                } else openCur[k] = openTgt[k];
            }

            // automatic camera
            float ct = camT;
            if (ct < 1f) {
                ct = Math.min(1f, ct + dtA / 1100f);
                float e = ct * ct * (3 - 2 * ct);
                float[] c = new float[6];
                for (int k = 0; k < 6; k++) c[k] = camFrom[k] + (camTo[k] - camFrom[k]) * e;
                if (camT < 1f) {      // not taken over by a finger meanwhile
                    yaw = c[0]; pitch = c[1]; zoom = c[2]; tx = c[3]; ty = c[4]; tz = c[5];
                    camT = ct;
                }
                moving = true;
            }

            // greeting
            float hello = -1f;
            if (helloAt != 0) {
                helloShown = helloOn(helloShown, helloFrame, nowA);
                helloFrame = nowA;
                hello = helloShown / (float) HELLO_MS;
                if (hello >= 1f) { hello = -1f; helloAt = 0; } else moving = true;
            }

            if (Math.abs(vel) > 0.02f) turned = nowA;
            if (!moving && Math.abs(vel) <= 0.02f) {
                lastAnim = 0;
                post(new Runnable() { @Override public void run() { if (!animating() && Math.abs(vel) <= 0.02f) continuous(false); } });
            }

            // wheels and road follow the speed; the page runs as fast as the screen, the home tile at 30 frames a second at most
            float dt = lastFrame == 0 ? 0.033f : Math.min(0.12f, (nowA - lastFrame) / 1000f);
            if (lastFrame != 0 && nowA - lastFrame < 400) { fps += (1000f / Math.max(1, nowA - lastFrame) - fps) * 0.08f; fpsAt = nowA; }
            lastFrame = nowA;
            float want = optDrive ? Scene.wheel(Scene.speed) * ((lamps & Lamps.REVERSE) != 0 ? -1f : 1f) : 0f;
            // the parking test drives the car itself: road and obstacle must move as one, frame by frame
            final boolean parking = Bench.active && Bench.radar != 0;
            if (parking) { Bench.park(nowA); want = omega = Bench.motion / WHEEL_Y; drive = 1f; }
            omega += (want - omega) * Math.min(1f, dt * 2.2f);
            if (want == 0f && Math.abs(omega) < 0.05f) omega = 0f;
            // the road has the true speed; the spokes stay under half the 60 degrees between two of them, beyond that they melt into a blur
            float turn = Math.max(-0.44f, Math.min(0.44f, omega * dt));
            wheel = (wheel + turn) % (float) (2 * Math.PI);
            road = ((parking ? Bench.travel : road + omega * dt * WHEEL_Y) % ROAD + ROAD) % ROAD;
            float dw = want != 0f || parking ? 1f : 0f;
            drive += Math.signum(dw - drive) * Math.min(Math.abs(dw - drive), dt / 1.4f);
            boolean rolling = omega != 0f || drive != dw || parking;
            if (rolling) {
                slow = Math.max(0f, Math.min(6f, slow + (dt > 0.1f ? dt : -dt * 0.5f)));
                removeCallbacks(again);
                postDelayed(again, Math.max(1, (slow > 3f ? 60 : compact ? 33 : 1) - (SystemClock.uptimeMillis() - nowA)));
            } else if (!moving && Math.abs(vel) <= 0.02f) lastFrame = 0;

            // steering wheel, wipers, falling rain or snow
            final Scene sc = Scene.now;
            float aim = Scene.steer;
            if (Float.isNaN(steer)) steer = aim;
            steer += (aim - steer) * Math.min(1f, dt * 9f);
            if (Math.abs(aim - steer) < 0.5f) steer = aim;
            final boolean sky = optSky && (sc.rain > 0f || sc.flakes > 0f);
            boolean wiping = optSky && Glass.step(nowA, Scene.wipe) | Glass.stepRear(nowA);
            Glass.strokeRear(nowA, strokeRear);
            wipeRear = Glass.angleRear(nowA);
            Glass.stroke(nowA, stroke);
            wipe = Glass.angle(nowA);
            shownSteer = (float) Math.toRadians(Scene.road(steer));
            driven = (driven + Scene.speed / 3.6f * dt) % 8f;
            final float time = (nowA % 512_000) / 1000f;
            boolean melting = frost.step(nowA);
            if (!compact) keepUp(optSmooth && sky && sc.rain > 0f, dt);
            boolean alive = sky || wiping || steer != aim || melting;
            if (!rolling && !alive) slow = 0f;
            if (!rolling && alive) {
                slow = Math.max(0f, Math.min(6f, slow + (dt > 0.1f ? dt : -dt * 0.5f)));
                lastFrame = nowA;
                removeCallbacks(again);
                postDelayed(again, Math.max(1, (slow > 3f ? 80 : !compact ? 1 : wiping || steer != aim || melting ? 33 : 50) - (SystemClock.uptimeMillis() - nowA)));
            } else if (!rolling && (lamps & (Lamps.LEFT | Lamps.RIGHT)) != 0) {   // one frame per blink, not 60 a second
                removeCallbacks(again);
                postDelayed(again, 385 - SystemClock.uptimeMillis() % 380);
            }

            inMotion = moving || rolling || alive || dragging || Math.abs(vel) > 0.02f;      // the frame that ends a move is drawn with everything

            // camera orbiting the car; distance fits the car (4.5 m long) to the view
            float aspect = getWidth() / (float) Math.max(1, getHeight());
            float fit = Math.max(2.7f / Math.max(0.6f, Math.min(aspect, 2.2f)) * 1.25f, 2.55f);
            float dist = fit / (float) Math.tan(Math.toRadians(14)) * (compact ? 0.92f : 1f) * zoom;
            float quarter = hello < 0 ? 0f : 90f * (1f - Scene.smooth(0f, 0.92f, hello));
            double y = Math.toRadians(yaw - quarter), p = Math.toRadians(pitch);
            float atX = tx, atY = ty, atZ = tz;
            if (fromAbove()) {      // straight down, front at the top, far enough for the sensors' whole range
                y = 0; p = Math.toRadians(88);
                atX = 0f; atY = 0f; atZ = 0f;
                dist = Math.max(4.5f, 2.6f / Math.max(0.3f, aspect)) / (float) Math.tan(Math.toRadians(14));
            } else if (Radar.shown(Scene.speed, SystemClock.elapsedRealtime())) dist *= 1.18f;      // room for the arcs
            eyeX = atX + (float) (Math.sin(y) * Math.cos(p) * dist);
            eyeZ = atZ + (float) (Math.cos(y) * Math.cos(p) * dist);
            eyeY = atY + (float) (Math.sin(p) * dist);
            distant = dist * pixel > 0.0040f;
            Matrix.setLookAtM(view, 0, eyeX, eyeY, eyeZ, atX, atY, atZ, 0, 1, 0);
            Matrix.multiplyMM(vp, 0, proj, 0, view, 0);

            final int l = hello < 0 ? lamps : helloLamps(hello);
            final float park = on(l, Lamps.PARK), low = on(l, Lamps.LOW), high = on(l, Lamps.HIGH), brake = on(l, Lamps.BRAKE),
                    fogF = on(l, Lamps.FOG_F), fogR = on(l, Lamps.FOG_R), revL = on(l, Lamps.REVERSE);
            boolean blink = hello >= 0 || (SystemClock.uptimeMillis() / 380) % 2 == 0;
            final float bl = blink ? on(l, Lamps.LEFT) : 0f, br2 = blink ? on(l, Lamps.RIGHT) : 0f;
            final float tail = Math.max(brake, 0.30f * Math.max(park, low));
            final boolean mirror = sc.wet > 0.05f && slow <= 3f && (!through || reflection());      // drawn in place, it could not let the card through

            GLES20.glUseProgram(prog);
            GLES20.glUniform2f(uBlink, bl, br2);
            GLES20.glUniform4f(uFront, park, low, high, fogF);
            GLES20.glUniform4f(uRear, tail, brake, revL, fogR);
            GLES20.glUniform3f(uAmb, sc.amb[0], sc.amb[1], sc.amb[2]);
            GLES20.glUniform3f(uSun, sc.sun[0], sc.sun[1], sc.sun[2]);
            GLES20.glUniform3f(uSunDir, sc.dir[0], sc.dir[1], sc.dir[2]);
            GLES20.glUniform1f(uFrost, sc.frost);
            GLES20.glUniform1f(uTime, time);
            GLES20.glUniform3f(uWipe, stroke[0], stroke[1], stroke[2]);
            GLES20.glUniform3f(uWipeR, strokeRear[0], strokeRear[1], strokeRear[2]);
            GLES20.glUniform4f(uMelt, frost.shown[0], frost.shown[1], frost.shown[2], frost.shown[3]);
            GLES20.glUniform2f(uFall, optSky ? sc.rain : 0f, optSky ? sc.snow : 0f);
            GLES20.glUniform1f(uPx, pixel);
            // wet ground: the car upside down first, the ground is then laid over it, more or less see-through
            boolean picture = mirror && reflection();
            if (mirror) {
                float[] n = rfNow;
                n[0] = eyeX; n[1] = eyeY; n[2] = eyeZ; n[3] = atX; n[4] = atY; n[5] = atZ; n[6] = l; n[7] = bl; n[8] = br2; n[9] = tail; n[10] = shownSteer;
                for (int k = 1; k <= 6; k++) n[10 + k] = openCur[k];
                n[17] = sc.amb[0]; n[18] = sc.amb[1]; n[19] = sc.sun[0]; n[20] = sc.sun[1]; n[21] = sc.frost; n[22] = plateRev; n[23] = bg;
                boolean stale = !java.util.Arrays.equals(n, rfKey);
                // turning wheels alone: one picture in three is enough for them, they are a blur in the puddles
                if (!picture || stale || omega != 0f && ++rfAge >= 3) {
                    rfAge = 0;
                    System.arraycopy(n, 0, rfKey, 0, n.length);
                    if (picture) {
                        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, rfBuf);
                        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
                        GLES20.glUseProgram(prog);
                    }
                    Matrix.setIdentityM(mir, 0);
                    mir[5] = -1f;
                    Matrix.multiplyMM(mvp, 0, vp, 0, mir, 0);
                    eyeY = -eyeY;
                    GLES20.glUniform2f(uFall, 0f, 0f);      // no drops in the reflection: too small to be seen there
                    drawCar(true);
                    GLES20.glUseProgram(prog);
                    GLES20.glUniform2f(uFall, optSky ? sc.rain : 0f, optSky ? sc.snow : 0f);
                    drawPlates(Math.max(park, low));
                    eyeY = -eyeY;
                    if (picture) {
                        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
                        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);      // nothing to load back
                    }
                }
            }
            System.arraycopy(vp, 0, mvp, 0, 16);

            // ground / turntable (no depth write, under the car)
            GLES20.glDepthMask(false);
            GLES20.glEnable(GLES20.GL_BLEND);
            if (through) GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA); else over();
            GLES20.glUseProgram(dprog);
            GLES20.glUniformMatrix4fv(dMVP, 1, false, vp, 0);
            GLES20.glUniform4f(dBg, br, bgc, bb, through ? 0f : 1f);
            GLES20.glUniform3fv(dDisc, 1, Ui.DISC, 0);
            GLES20.glUniform3fv(dRing, 1, Ui.RING, 0);
            GLES20.glUniform3f(dAmb, sc.amb[0] + sc.sun[0] * 0.5f, sc.amb[1] + sc.sun[1] * 0.5f, sc.amb[2] + sc.sun[2] * 0.5f);
            GLES20.glUniform3f(dEye, eyeX, eyeY, eyeZ);
            GLES20.glUniform3f(dMove, road, drive, Math.min(1.6f, Math.abs(omega) * WHEEL_Y / 30f));
            GLES20.glUniform4f(dWet, sc.wet, sc.ground, sc.snow, mirror ? 1f : 0f);
            GLES20.glUniform2f(dRain, time, sky ? sc.rain : 0f);
            GLES20.glUniform3f(dSize, 1f / Math.max(1, rfW), 1f / Math.max(1, rfH), picture ? 1f : 0f);
            GLES20.glUniform1i(dRefl, 1);
            if (picture) {
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, rfTex);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            }
            GLES20.glUniform3f(dHead, low, high, fogF);
            GLES20.glUniform2f(dTail, Math.max(tail, fogR), revL);
            GLES20.glEnableVertexAttribArray(dPos);
            GLES20.glVertexAttribPointer(dPos, 3, GLES20.GL_FLOAT, false, 12, disc);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            GLES20.glDisableVertexAttribArray(dPos);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glDepthMask(true);

            drawCar(false);
            drawBlur(sc);
            drawPlates(Math.max(park, low));
            drawRadar();

            if (sky) drawSky(sc, time);

            // light halos (additive, hidden by the body when seen from the other end)
            if (l != 0) {
                GLES20.glUseProgram(sprog);
                GLES20.glDepthMask(false);
                GLES20.glEnable(GLES20.GL_BLEND);
                GLES20.glBlendFuncSeparate(GLES20.GL_ONE, GLES20.GL_ONE, GLES20.GL_ZERO, GLES20.GL_ONE);      // light hides nothing
                GLES20.glUniformMatrix4fv(sVP, 1, false, vp, 0);
                GLES20.glUniform3f(sRight, view[0], view[4], view[8]);
                GLES20.glUniform3f(sUp, view[1], view[5], view[9]);
                GLES20.glEnableVertexAttribArray(sC);
                GLES20.glVertexAttribPointer(sC, 2, GLES20.GL_FLOAT, false, 8, quad);
                for (int sg = -1; sg <= 1; sg += 2) {
                    // front unit: dipped beam outside, main beam + side light inside, indicator above
                    if (low > 0) halo(sg * 0.643f, 0.653f, -2.06f, 0.40f, LED_R, LED_G, LED_B, 0.8f);
                    if (high > 0) halo(sg * 0.493f, 0.633f, -2.14f, 0.50f, LED_R, LED_G, LED_B, 1f);
                    else if (park > 0) halo(sg * 0.486f, 0.605f, -2.14f, 0.13f, LED_R, LED_G, LED_B, 0.6f);
                    if (fogF > 0) halo(sg * 0.627f, 0.331f, -2.12f, 0.24f, 1f, 0.95f, 0.80f, 0.7f);
                    if (tail > 0) halo(sg * 0.62f, 0.75f, 2.12f, 0.36f, 1.0f, 0.12f, 0.08f, 0.7f * tail);
                    if (revL > 0) halo(sg * 0.63f, 0.79f, 2.12f, 0.24f, 1f, 0.97f, 0.92f, 0.7f);
                    if (fogR > 0 && sg < 0) halo(sg * 0.63f, 0.725f, 2.14f, 0.32f, 1f, 0.10f, 0.06f, 0.9f);
                    if ((sg < 0 ? bl : br2) > 0) {
                        halo(sg * 0.67f, 0.722f, -1.99f, 0.30f, 1.0f, 0.55f, 0.1f, 0.9f);
                        halo(sg * 0.63f, 0.856f, 2.10f, 0.28f, 1.0f, 0.55f, 0.1f, 0.9f);
                        if (openCur[sg < 0 ? 1 : 2] < 0.05f)   // the repeater swings away with the mirror
                            halo(sg * 0.930f, 0.95f, -0.69f, 0.16f, 1.0f, 0.55f, 0.1f, 0.7f);
                    }
                }
                GLES20.glDisableVertexAttribArray(sC);
                GLES20.glDisable(GLES20.GL_BLEND);
                GLES20.glDepthMask(true);
            }
        }

        /** The picture the reflection is drawn into, as large as the view. False when the GPU refuses: drawn in place then. */
        boolean reflection() {
            if (rfTex != 0 && rfW == viewW && rfH == viewH) return rfBuf != 0;
            int[] id = new int[1];
            if (rfBuf != 0) { id[0] = rfBuf; GLES20.glDeleteFramebuffers(1, id, 0); }
            if (rfTex != 0) {
                id[0] = rfTex; GLES20.glDeleteTextures(1, id, 0);
                id[0] = rfDepth; GLES20.glDeleteRenderbuffers(1, id, 0);
            }
            rfW = viewW; rfH = viewH; rfKey[0] = Float.NaN;
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
            GLES20.glGenTextures(1, id, 0); rfTex = id[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, rfTex);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, rfW, rfH, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glGenRenderbuffers(1, id, 0); rfDepth = id[0];
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, rfDepth);
            GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, rfW, rfH);
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, 0);
            GLES20.glGenFramebuffers(1, id, 0); rfBuf = id[0];
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, rfBuf);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, rfTex, 0);
            GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, rfDepth);
            boolean fine = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE;
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
            if (!fine) { id[0] = rfBuf; GLES20.glDeleteFramebuffers(1, id, 0); rfBuf = 0; }
            return fine;
        }

        /** Rain costs by the pixel: when 30 frames a second are not held, the surface gets smaller until the rain stops. */
        void keepUp(boolean rain, float dt) {
            int want = size;
            if (!rain) { want = 0; lowFor = hold = 0f; }
            else if (hold > 0f) hold -= dt;
            else {
                lowFor = fps < 29f ? lowFor + dt : Math.max(0f, lowFor - dt);
                if (lowFor > 1f && size < SIZES.length - 1) want = size + 1;      // never back up during the same rain: no see-saw
            }
            if (want == size) return;
            size = want;
            lowFor = 0f;
            hold = 1.5f;
            final int pct = SIZES[want];
            post(new Runnable() { @Override public void run() {
                renderPct = pct;
                if (clear != null) clear.scale(pct);
                else if (pct == 100) solid.getHolder().setSizeFromLayout();
                else solid.getHolder().setFixedSize(Math.round(getWidth() * pct / 100f), Math.round(getHeight() * pct / 100f));
            } });
        }

        /** Something laid over the picture, which gets that much less see-through. */
        void over() { GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA); }

        /** Body, wheels, cabin, then lenses and windows. The mirrored car skips what a reflection never shows. */
        void drawCar(boolean mirrored) {
            GLES20.glUseProgram(prog);
            GLES20.glUniformMatrix4fv(uMVP, 1, false, mvp, 0);
            GLES20.glUniform3f(uEye, eyeX, eyeY, eyeZ);
            GLES20.glEnableVertexAttribArray(aPos);
            GLES20.glEnableVertexAttribArray(aNor);
            int lastPart = -1;
            final Group[] m = mirrored && reflected != null ? reflected : inMotion && distant && far != null ? far : inMotion && light != null ? light : mesh;
            final int[] bo = m == mesh ? full : m == light ? quick : m == far ? away : wet;
            // solid parts first, then lenses and windows over them: depth only, then the nearest layer in colour
            for (int pass = 0; pass < 3; pass++) {
                if (pass == 1) GLES20.glColorMask(false, false, false, false);
                if (pass == 2) {
                    GLES20.glColorMask(true, true, true, true);
                    GLES20.glDepthFunc(GLES20.GL_LEQUAL);
                    GLES20.glEnable(GLES20.GL_BLEND);
                    GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
                    GLES20.glDepthMask(false);
                }
                for (int g = 0; g < m.length; g++) {
                    int mat = m[g].mat, part = m[g].part;
                    if ((mat == GLASS || mat == CLEAR) != (pass > 0)) continue;
                    if (part == ENGINE && (mirrored || openCur[5] <= 0.001f)) continue;
                    if (mirrored && (mat == INTERIOR || mat == LEATHER || mat == LINER || mat == TRIM || mat == BAY || mat == SCREEN)) continue;
                    if (part != lastPart) { partMatrix(part); lastPart = part; }
                    material(mat);
                    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, bo[g]);
                    GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 20, 0);
                    GLES20.glVertexAttribPointer(aNor, 4, GLES20.GL_SHORT, true, 20, 12);   // w = occlusion
                    GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, bo[m.length + g]);
                    GLES20.glDrawElements(GLES20.GL_TRIANGLES, m[g].ni, GLES20.GL_UNSIGNED_SHORT, 0);
                }
            }
            GLES20.glDepthFunc(GLES20.GL_LESS);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glDepthMask(true);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0);
            GLES20.glDisableVertexAttribArray(aPos);
            GLES20.glDisableVertexAttribArray(aNor);
        }

        /** Spokes too fast for the eye: a turning haze over the rims, thicker with the speed. */
        /** the parking sensors: an arc at the distance of the obstacle, two fainter ones behind it */
        void drawRadar() {
            long now = SystemClock.elapsedRealtime();
            if (!Radar.shown(Scene.speed, now)) return;
            GLES20.glUseProgram(rprog);
            GLES20.glUniformMatrix4fv(rMVP, 1, false, vp, 0);
            GLES20.glDepthMask(false);
            GLES20.glEnable(GLES20.GL_BLEND);
            over();
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
            GLES20.glEnableVertexAttribArray(rPos);
            for (int k = 0; k < 8; k++) {
                int d = Radar.cm(k, now);
                if (d < 0) continue;
                int level = Radar.level(d);
                float[] col = RADAR_COLOURS[level];
                for (int i = 0; i < 3; i++) {
                    Radar.arc(k, Math.max(0.08f, d / 100f) + i * Radar.GAP, ra, 0);
                    arcs.position(0); arcs.put(ra); arcs.position(0);
                    GLES20.glUniform4f(rColor, col[0], col[1], col[2], i == 0 ? 0.95f : i == 1 ? 0.40f : 0.18f);
                    GLES20.glVertexAttribPointer(rPos, 3, GLES20.GL_FLOAT, false, 12, arcs);
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, ra.length / 3);
                }
            }
            if (Radar.obstacle) {
                GLES20.glDepthMask(true);
                for (int end = 0; end < 2; end++) {
                    int k = Radar.closest(end, now);
                    if (k >= 0) drawPost(k, Math.max(8, Radar.cm(k, now)), Radar.lit(Radar.cm(k, now), now));
                }
            }
            GLES20.glDisableVertexAttribArray(rPos);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glDepthMask(true);
            removeCallbacks(again);      // goes on until the readings stop, fast enough for the blinking
            postDelayed(again, 40);
        }

        /** the stand-in obstacle and its light */
        void drawPost(int k, int d, boolean lit) {
            float[] at = Radar.place(k, d), col = RADAR_COLOURS[Radar.level(d)];
            float shade = Ui.isLight ? 0.45f : 0.30f;
            Radar.tube(at[0], at[1], Radar.POST, 0f, Radar.TALL, side);
            strip(side, GLES20.GL_TRIANGLE_STRIP, shade, shade, shade + 0.02f, 1f);
            Radar.tube(at[0], at[1], Radar.POST + 0.004f, Radar.TALL - 0.16f, Radar.TALL - 0.09f, side);
            strip(side, GLES20.GL_TRIANGLE_STRIP, col[0], col[1], col[2], 1f);
            Radar.cap(at[0], at[1], Radar.POST * 0.75f, Radar.TALL + 0.002f, top);
            float dim = lit ? 1f : 0.30f;
            strip(top, GLES20.GL_TRIANGLE_FAN, col[0] * dim, col[1] * dim, col[2] * dim, 1f);
            if (!lit) return;
            GLES20.glDepthMask(false);      // the glow around it
            for (int i = 1; i <= 3; i++) {
                Radar.cap(at[0], at[1], Radar.POST * (0.75f + i * 0.65f), Radar.TALL + 0.001f * (4 - i), top);
                strip(top, GLES20.GL_TRIANGLE_FAN, col[0], col[1], col[2], 0.16f);
            }
            GLES20.glDepthMask(true);
        }

        void strip(float[] v, int how, float r, float g, float b, float a) {
            post.position(0); post.put(v); post.position(0);
            GLES20.glUniform4f(rColor, r, g, b, a);
            GLES20.glVertexAttribPointer(rPos, 3, GLES20.GL_FLOAT, false, 12, post);
            GLES20.glDrawArrays(how, 0, v.length / 3);
        }

        void drawBlur(Scene sc) {
            float k = Scene.smooth(12f, 62f, Math.abs(omega));
            if (k <= 0f) return;
            GLES20.glUseProgram(bprog);
            GLES20.glDepthMask(false);
            GLES20.glEnable(GLES20.GL_BLEND);
            over();
            GLES20.glUniformMatrix4fv(bVP, 1, false, vp, 0);
            GLES20.glUniform2f(bB, k, wheel);
            GLES20.glUniform3f(bL, sc.amb[0] + 0.5f * sc.sun[0], sc.amb[1] + 0.5f * sc.sun[1], sc.amb[2] + 0.5f * sc.sun[2]);
            GLES20.glEnableVertexAttribArray(bC);
            GLES20.glVertexAttribPointer(bC, 2, GLES20.GL_FLOAT, false, 8, quad);
            for (int w = 0; w < 4; w++) {
                boolean front = w < 2;
                float side = w % 2 == 0 ? -1f : 1f;
                GLES20.glUniform4f(bW, side, front ? WHEEL_ZF : WHEEL_ZR, front ? (float) Math.cos(shownSteer) : 1f, front ? (float) Math.sin(shownSteer) : 0f);
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            }
            GLES20.glDisableVertexAttribArray(bC);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glDepthMask(true);
        }

        /** The rain or the snow in the air; hidden by the car, never inside it. */
        void drawSky(Scene sc, float time) {
            boolean snow = sc.flakes > 0f;
            float k = snow ? sc.flakes : sc.rain;
            GLES20.glUseProgram(qprog);
            GLES20.glDepthMask(false);
            GLES20.glEnable(GLES20.GL_BLEND);
            over();
            GLES20.glUniformMatrix4fv(qVP, 1, false, vp, 0);
            GLES20.glUniform4f(qF, time, snow ? 0.75f : 6.5f, snow ? 0f : 0.22f, driven);
            GLES20.glUniform2f(qG, snow ? viewH * 0.075f : 0f, Scene.speed);
            float g = Ui.isLight ? 0.45f : 0.85f;
            float lum = 0.35f + 0.65f * sc.amb[1];
            GLES20.glUniform4f(qC, g * lum, (g + 0.03f) * lum, (g + 0.08f) * lum, snow ? 0.85f : 0.38f);
            GLES20.glUniform1f(qDot, snow ? 1f : 0f);
            GLES20.glEnableVertexAttribArray(qS);
            drops.position(0);
            GLES20.glVertexAttribPointer(qS, 4, GLES20.GL_FLOAT, false, snow ? 32 : 16, drops);
            int n = Math.round(DROPS * (0.25f + 0.75f * k));
            if (snow) GLES20.glDrawArrays(GLES20.GL_POINTS, 0, n);
            else { GLES20.glLineWidth(getHeight() > 700 ? 2f : 1f); GLES20.glDrawArrays(GLES20.GL_LINES, 0, n * 2); }
            GLES20.glDisableVertexAttribArray(qS);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glDepthMask(true);
        }

        void halo(float x, float y, float z, float size, float r, float g, float b, float k) {
            GLES20.glUniform3f(sCenter, x, y, z);
            GLES20.glUniform1f(sSize, size);
            GLES20.glUniform3f(sColor, r * k, g * k, b * k);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        }

        void drawPlates(float lit) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            if (plateSeen != plateRev) {
                if (plateSeen == 0) {
                    int[] t = new int[1];
                    GLES20.glGenTextures(1, t, 0);
                    plateTex = t[0];
                }
                plateSeen = plateRev;
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, plateTex);
                android.graphics.Bitmap b = Plate.draw(getContext());
                android.opengl.GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
                b.recycle();
                GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            }
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, plateTex);
            GLES20.glEnableVertexAttribArray(pPos);
            GLES20.glEnableVertexAttribArray(pUv);
            for (int k = 0; k < 2; k++) {
                GLES20.glUseProgram(prog);       // partMatrix also sets this program's uniforms
                partMatrix(k == 0 ? 0 : 6);
                Matrix.multiplyMM(pm, 0, mvp, 0, model, 0);
                GLES20.glUseProgram(pprog);
                GLES20.glUniformMatrix4fv(pMVP, 1, false, pm, 0);
                GLES20.glUniform1f(pLight, (k == 0 ? 0.80f : 0.74f + 0.22f * lit) * Math.min(1f, Scene.now.amb[1] + (k == 0 ? 0f : 0.4f * lit)));   // the rear one has its own lamps
                plates.position(0);
                GLES20.glVertexAttribPointer(pPos, 3, GLES20.GL_FLOAT, false, 20, plates);
                plates.position(3);
                GLES20.glVertexAttribPointer(pUv, 2, GLES20.GL_FLOAT, false, 20, plates);
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, k * 4, 4);
            }
            GLES20.glDisableVertexAttribArray(pPos);
            GLES20.glDisableVertexAttribArray(pUv);
        }

        void partMatrix(int part) {
            Matrix.setIdentityM(model, 0);
            if (part == WHEEL_F || part == WHEEL_R) {      // forwards = the top of the wheel goes to the front (-z)
                float wz = part == WHEEL_F ? WHEEL_ZF : WHEEL_ZR;
                Matrix.translateM(model, 0, 0f, WHEEL_Y, wz);
                Matrix.rotateM(model, 0, -(float) Math.toDegrees(wheel), 1f, 0f, 0f);
                Matrix.translateM(model, 0, 0f, -WHEEL_Y, -wz);
            }
            if (part == HAND_WHEEL && steer != 0f) {      // about its column, seen from the seat
                Matrix.translateM(model, 0, -0.345f, 0.8745f, -0.402f);
                Matrix.rotateM(model, 0, steer, 0f, 0.36966f, 0.92915f);
                Matrix.translateM(model, 0, 0.345f, -0.8745f, 0.402f);
            }
            GLES20.glUniform1f(uSteer, part == WHEEL_F || part == CALIPER_F ? shownSteer : 0f);
            GLES20.glUniform4f(uReach, 0f, 0f, 0f, 0f);
            if (part == WIPER_L) GLES20.glUniform3f(uWiper, -0.620f, 0.030f, wipe * Glass.DRIVER);
            else if (part == WIPER_R || part == BLADE_R) {
                GLES20.glUniform3f(uWiper, -0.0853f, 0.0216f, wipe);
                // direction of the arm at rest, metres added, 1 / length over which they are spread
                GLES20.glUniform4f(uReach, 0.97228f, 0.23382f, wipe > 0.001f ? Glass.reach(wipe) : 0f, part == WIPER_R ? 2f : 100f);
            }
            else if (part == WIPER_REAR) {
                GLES20.glUniform3f(uWiper, 0.0035f, -0.0004f, -wipeRear);      // rests on the left, turns over the top
                GLES20.glUniform4f(uReach, 0f, 0f, 0f, -1f);                   // -1: on the rear window
            }
            else GLES20.glUniform3f(uWiper, 0f, 0f, 0f);
            int on = part == WIPER_REAR ? 6 : part;
            float[] h = on > 0 && on < 7 ? hinge[on] : null;
            if (h != null && openCur[on] > 0.001f) {
                float e = openCur[on];
                e = e * e * (3 - 2 * e);   // ease in-out
                Matrix.translateM(model, 0, h[0], h[1], h[2]);
                Matrix.rotateM(model, 0, h[6] * e, h[3], h[4], h[5]);
                Matrix.translateM(model, 0, -h[0], -h[1], -h[2]);
            }
            norm[0] = model[0]; norm[1] = model[1]; norm[2] = model[2];
            norm[3] = model[4]; norm[4] = model[5]; norm[5] = model[6];
            norm[6] = model[8]; norm[7] = model[9]; norm[8] = model[10];
            GLES20.glUniformMatrix4fv(uModel, 1, false, model, 0);
            GLES20.glUniformMatrix3fv(uNorm, 1, false, norm, 0);
        }

        /** colour, metal (env reflection), gloss (spec), emission, emission mode */
        void material(int m) {
            float r = 0.5f, g = 0.5f, b = 0.5f, metal = 0f, gloss = 0.2f, rough = 0.5f;
            int mode = 0;
            int grain = 0;      // 1 leather, 2 moulded plastic, 3 cloth, 4 tyre, 5 brushed aluminium
            switch (m) {
                case PAINT: r = 0.56f; g = 0.575f; b = 0.60f; metal = 0.80f; gloss = 1.0f; rough = 0.45f; break;
                case GLASS: r = 0.010f; g = 0.011f; b = 0.013f; metal = 0f; gloss = 1.3f; rough = 0.05f; mode = 5; break;
                case BLACK: r = 0.030f; g = 0.030f; b = 0.033f; metal = 0f; gloss = 0.35f; rough = 0.6f; grain = 2; break;
                case CHROME: r = 0.86f; g = 0.87f; b = 0.89f; metal = 1.0f; gloss = 0.2f; rough = 0.12f; mode = 4; break;
                case RIM: r = 0.60f; g = 0.61f; b = 0.64f; metal = 0.80f; gloss = 0.92f; rough = 0.42f; break;
                case TIRE: r = 0.046f; g = 0.046f; b = 0.048f; metal = 0f; gloss = 0.22f; rough = 1.0f; grain = 4; break;
                case CLEAR: r = 0.40f; g = 0.42f; b = 0.45f; metal = 0.5f; gloss = 1.2f; rough = 0.08f; mode = 1; break;
                case RED: r = 0.36f; g = 0.012f; b = 0.012f; metal = 0.25f; gloss = 1.1f; rough = 0.10f; mode = 3; break;
                case ORANGE: r = 0.75f; g = 0.30f; b = 0.03f; metal = 0.3f; gloss = 0.8f; rough = 0.15f; mode = 2; break;
                case MIRROR: r = 0.55f; g = 0.58f; b = 0.62f; metal = 1.0f; gloss = 0.4f; rough = 0.04f; break;
                case INTERIOR: r = 0.088f; g = 0.088f; b = 0.092f; metal = 0f; gloss = 0.35f; rough = 0.8f; grain = 2; break;
                case LEATHER: r = 0.100f; g = 0.100f; b = 0.105f; metal = 0f; gloss = 0.85f; rough = 0.55f; grain = 1; break;
                case LINER: r = 0.60f; g = 0.60f; b = 0.59f; metal = 0f; gloss = 0.05f; rough = 0.9f; grain = 3; break;
                case TRIM: r = 0.14f; g = 0.14f; b = 0.145f; metal = 0f; gloss = 0.3f; rough = 0.6f; grain = 2; break;
                case SCREEN: r = 0.62f; g = 0.78f; b = 0.95f; metal = 0f; gloss = 0f; rough = 0.5f; mode = 6; break;
                case YELLOW: r = 0.85f; g = 0.62f; b = 0.04f; metal = 0f; gloss = 0.5f; rough = 0.3f; break;
                case ALLOY: r = 0.74f; g = 0.75f; b = 0.77f; metal = 0.80f; gloss = 0.92f; rough = 0.42f; break;
                case ALU: r = 0.62f; g = 0.63f; b = 0.65f; metal = 0.55f; gloss = 0.5f; rough = 0.35f; grain = 5; break;
                case REDP: r = 0.65f; g = 0.05f; b = 0.04f; metal = 0f; gloss = 0.5f; rough = 0.3f; break;
                case BAY: r = 0.092f; g = 0.092f; b = 0.097f; metal = 0f; gloss = 0.85f; rough = 0.5f; grain = 2; break;
                case PLATE: r = 0.78f; g = 0.78f; b = 0.76f; metal = 0f; gloss = 0.3f; rough = 0.3f; break;
            }
            GLES20.glUniform1f(uRough, rough);
            GLES20.glUniform1f(uGrain, grain);
            GLES20.glUniform3f(uColor, r, g, b);
            GLES20.glUniform1f(uMetal, metal);
            GLES20.glUniform1f(uGloss, gloss);
            GLES20.glUniform1f(uEmitMode, mode);
            GLES20.glUniform1f(uBack, m == PAINT ? 0.92f : 0f);
        }
    }

    // mode 0: always; 1: front half only (headlights, not reversing lights); 2: indicators (blink per side)
    static final String VS =
            "attribute vec3 aPos; attribute vec4 aNor;\n" +
            "uniform mat4 uMVP; uniform mat4 uModel; uniform mat3 uNorm; uniform vec3 uWiper; uniform vec4 uReach; uniform float uSteer;\n" +
            "varying vec3 vN; varying vec3 vW; varying float vA; varying vec3 vO;\n" +
            "// the windscreen as a height above its own plane (x, y = up along the glass); fitted on the model, 2.5 mm at most\n" +
            "float screen(vec2 q) { float a = q.x * q.x; return 0.02388 + 0.01371 * q.y - 0.18076 * a + 0.08333 * q.y * q.y + 0.09468 * a * q.y - 0.04822 * a * a - 0.10691 * q.y * q.y * q.y; }\n" +
            "// same for the rear window, 2 mm at most within reach of its wiper\n" +
            "float screenR(vec2 q) { float a = q.x * q.x, v = q.y; return -0.00773 - 0.04263 * a - 0.08562 * a * a - 0.62747 * a * a * a + v * (0.41151 + 0.26424 * a + v * (-2.00747 - 0.70525 * a + v * (3.81429 - 2.88329 * v))); }\n" +
            "void main(){\n" +
            "  vA = aNor.w; vO = aPos; vec3 p = aPos, n = aNor.xyz;\n" +
            "  if (abs(uWiper.x) > 0.001) {      // a wiper: turns about its pivot and keeps its height above the curved glass\n" +
            "    bool rr = uReach.w < -0.5;      // the one of the rear window\n" +
            "    vec3 P0 = rr ? vec3(0.0, 1.010, 2.123) : vec3(0.0, 0.938, -1.086), S = rr ? vec3(0.0, 0.55500755, -0.83184531) : vec3(0.0, 0.43137801, 0.90217128), H = rr ? vec3(0.0, 0.83184531, 0.55500755) : vec3(0.0, 0.90217128, -0.43137801);\n" +
            "    vec3 d = p - P0; vec2 q = vec2(d.x, dot(d, S)); float h = dot(d, H) - (rr ? screenR(q) : screen(q)); q -= uWiper.xy;\n" +
            "    q += uReach.xy * uReach.z * clamp(dot(q, uReach.xy) * uReach.w, 0.0, 1.0);      // the passenger arm gets longer\n" +
            "    float c = cos(uWiper.z), s = sin(uWiper.z); q = vec2(c * q.x - s * q.y, s * q.x + c * q.y) + uWiper.xy;\n" +
            "    if (!rr) h -= min(3.0 * max(0.0, 0.013 + 0.28 * q.x * q.x - q.y), 0.10);      // the foot of the arm dives under the bonnet\n" +
            "    p = P0 + vec3(q.x, 0.0, 0.0) + S * q.y + H * (h + (rr ? screenR(q) : screen(q)));\n" +
            "    vec2 m = vec2(n.x, dot(n, S)); float k = dot(n, H); n = vec3(c * m.x - s * m.y, 0.0, 0.0) + S * (s * m.x + c * m.y) + H * k;\n" +
            "  }\n" +
            "  vec4 w = uModel * vec4(p, 1.0); vN = uNorm * n;\n" +
            "  if (abs(uSteer) > 0.001) {      // a front wheel: about its own vertical axis\n" +
            "    vec3 o = vec3(aPos.x < 0.0 ? -0.71 : 0.71, 0.0, -1.5058); vec3 d = w.xyz - o; float c = cos(uSteer), s = sin(uSteer);\n" +
            "    w.xyz = o + vec3(c * d.x + s * d.z, d.y, c * d.z - s * d.x); vN = vec3(c * vN.x + s * vN.z, vN.y, c * vN.z - s * vN.x);\n" +
            "  }\n" +
            "  vW = w.xyz; gl_Position = uMVP * w;\n" +
            "}\n";
    static final String PVS =
            "uniform mat4 uMVP; attribute vec3 aPos; attribute vec2 aUv; varying vec2 vUv;\n" +
            "void main(){ vUv = aUv; gl_Position = uMVP * vec4(aPos, 1.0); }\n";

    static final String PFS =
            "precision mediump float; uniform sampler2D uTex; uniform float uLight; varying vec2 vUv;\n" +
            "void main(){ vec4 c = texture2D(uTex, vUv); if (c.a < 0.5) discard; gl_FragColor = vec4(c.rgb * uLight, 1.0); }\n";

    static final String FS =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "uniform vec3 uColor; uniform float uMetal; uniform float uGloss; uniform float uRough; uniform vec3 uEye;\n" +
            "uniform float uEmitMode; uniform vec2 uBlink; uniform float uBack; uniform vec4 uFront; uniform vec4 uRear;\n" +
            "uniform vec3 uAmb; uniform vec3 uSun; uniform vec3 uSunDir; uniform float uFrost;\n" +
            "uniform float uTime; uniform vec3 uWipe; uniform vec3 uWipeR; uniform vec4 uMelt; uniform vec2 uFall; uniform float uGrain; uniform float uPx;\n" +
            "varying vec3 vN; varying vec3 vW; varying float vA; varying vec3 vO;\n" +
            "float hs(vec2 p) { p = fract(p * vec2(0.3183, 0.3679)) + 0.1; p += dot(p, p + 19.19); return fract(p.x * p.y * 7.31); }\n" +
            "float vn(vec2 p) { vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f); return mix(mix(hs(i), hs(i + vec2(1.0, 0.0)), f.x), mix(hs(i + vec2(0.0, 1.0)), hs(i + vec2(1.0, 1.0)), f.x), f.y); }\n" +
            "float ln(float d) { return 1.0 - smoothstep(0.0007, 0.0015, d); }\n" +
            "// relief of leather (fine creases), plastic (small bumps) or cloth, 0..1\n" +
            "float grain(vec2 q) { return uGrain < 1.5 ? 1.0 - 1.3 * abs(vn(q * 310.0) - 0.5) - 0.7 * abs(vn(q * 640.0 + 7.0) - 0.5) : uGrain < 2.5 ? vn(q * 620.0) : 0.5 * vn(q * vec2(900.0, 300.0)) + 0.5 * vn(q * vec2(300.0, 900.0) + 5.0); }\n" +
            "// seconds since a front blade last passed here; q on the glass, pv pivot, w: direction of the blade at rest, its distance to the pivot, reach from w.z to w.w; far = 1 for the arm that gets longer, sweep in rad\n" +
            "float wiped(vec2 q, vec2 pv, vec4 w, float far, float sweep, vec3 k) {\n" +
            "  q -= pv; float r = max(length(q), 0.07); float a = atan(q.y, q.x) - w.x - asin(w.y / r); float l = sqrt(r * r - w.y * w.y);\n" +
            "  float d = a - 0.829; l -= far * (d < 0.0 ? 0.218 * exp(-d * d / 0.1296) : 0.048 + 0.170 * exp(-d * d / 0.046));\n" +
            "  float x = a / sweep; if (l < w.z || l > w.w || x < 0.0 || x > 1.0) return 600.0;\n" +
            "  float s1 = k.z * acos(clamp(1.0 - 2.0 * x, -1.0, 1.0)) / 6.28318, s2 = k.z - s1;\n" +
            "  return k.x < s1 ? k.x + k.y - s2 : k.x < s2 ? k.x - s1 : k.x - s2;\n" +
            "}\n" +
            "// drops that land, grow and run off: xy = slope of the water, z = coverage. One per cell, but the layer is turned by k rad,\n" +
            "// its columns are shifted at random and small drops may sit anywhere in their cell, so that no grid shows\n" +
            "vec3 beads(vec2 p, float dens, float age, float k, mat2 M) {\n" +
            "  p = M * p; p.y += 9.0 * hs(vec2(floor(p.x), k * 5.0));\n" +
            "  vec2 i = floor(p), f = fract(p); float a = hs(i + k); if (a > dens) return vec3(0.0); float b = hs(i.yx * 1.7 + k + 3.0), c = hs(i * 2.3 + k + 7.0);\n" +
            "  float life = 5.0 + 9.0 * c; float t = min(age - b * 7.0, mod(uTime + life * b, life));\n" +
            "  float g = fract(b * 13.7 + c * 5.3), R = 0.10 + 0.33 * g * g; vec2 o = (0.5 - R) * (2.0 * vec2(fract(c * 17.3 + b), fract(b * 29.1 + c)) - 1.0);\n" +
            "  R = R * smoothstep(0.0, 0.30, t) + 0.001;\n" +
            "  vec2 d = (f - 0.5 - o) / R; float m = (1.0 - smoothstep(0.65, 1.0, dot(d, d))) * step(0.0, t);\n" +
            "  return vec3((d * M) * m, m);\n" +
            "}\n" +
            "// drops heavy enough to run down the glass, y = up; they leave a few beads behind\n" +
            "vec3 runs(vec2 p, float dens, float age) {\n" +
            "  p.x += 0.010 * sin(p.y * 23.0) + 0.006 * sin(p.y * 61.0); float n = floor(p.x * 19.0), a = hs(vec2(n, 4.0)), b = hs(vec2(n, 9.0));\n" +
            "  float u = uTime * (0.05 + 0.07 * b) + a * 7.0, w = fract(u) * 1.25 - 0.10; float h = hs(vec2(n, floor(u) + 2.0)); if (h > dens || age < 1.5) return vec3(0.0);\n" +
            "  float x = (fract(p.x * 19.0) - 0.3 - 0.4 * h) / 19.0, y = p.y - (1.05 - w);      // y > 0: behind the drop\n" +
            "  float on = smoothstep(1.5, 4.0, age);\n" +
            "  vec2 d = vec2(x, y) / vec2(0.0050, y > 0.0 ? 0.0100 : 0.0055); float m = 1.0 - smoothstep(0.65, 1.0, dot(d, d));\n" +
            "  float c = floor(p.y * 75.0), e = hs(vec2(n + 0.5, c)); vec2 q = vec2(x + 0.002 * (e - 0.5), (fract(p.y * 75.0) - 0.5) / 75.0) / (0.0012 + 0.0022 * e);\n" +
            "  float s = (1.0 - smoothstep(0.65, 1.0, dot(q, q))) * step(0.012, y) * (1.0 - smoothstep(0.10, 0.45, y)) * step(0.35, e);\n" +
            "  return (m > s ? vec3(d * m, m) : vec3(q * s, s)) * on;\n" +
            "}\n" +
            "// photo studio: a long softbox overhead, one strip light along each side, dark floor; b = blur\n" +
            "vec3 studio(vec3 R, float b) {\n" +
            "  float up = max(R.y, 0.02); vec2 q = abs(R.xz) / up;\n" +
            "  float box = (1.0 - smoothstep(0.75 - 0.5 * b, 0.85 + 1.6 * b, q.x)) * (1.0 - smoothstep(2.2 - b, 2.5 + 2.5 * b, q.y)) * smoothstep(0.0, 0.10 + 0.3 * b, R.y);\n" +
            "  float strip = smoothstep(0.10 - 0.25 * b, 0.16 + 0.10 * b, R.y) * (1.0 - smoothstep(0.30 - 0.1 * b, 0.38 + 0.35 * b, R.y)) * smoothstep(0.25, 0.75, abs(R.x));\n" +
            "  float ends = smoothstep(0.05 - 0.2 * b, 0.20 + 0.2 * b, R.y) * (1.0 - smoothstep(0.35, 0.60 + 0.3 * b, R.y)) * smoothstep(0.55, 0.95, abs(R.z));\n" +
            "  float sky = mix(0.075, 0.24, smoothstep(-0.25, 0.6, R.y));\n" +
            "  return uAmb * vec3(0.96, 0.98, 1.0) * (sky + box * 1.05 + strip * 0.62 + ends * 0.38);\n" +
            "}\n" +
            "void main(){\n" +
            "  vec3 N = normalize(vN); vec3 V = normalize(uEye - vW);\n" +
            "  float back = 0.0;\n" +
            "  if (dot(N, V) < 0.0) { N = -N; back = uBack; }\n" +
            "  // surface of the materials, only up close: finer than a pixel from far away\n" +
            "  float tex = 1.0; vec2 tq = abs(N.x) > 0.6 ? vO.zy : abs(N.y) > 0.6 ? vO.xz : vO.xy;\n" +
            "  float near = uGrain > 0.5 ? 1.0 - smoothstep(1.5, uGrain > 3.5 ? 6.5 : 3.6, length(uEye - vW)) : 0.0;\n" +
            "  if (near > 0.01) {\n" +
            "    if (uGrain < 3.5) {\n" +
            "      vec3 h = vec3(grain(tq), grain(tq + vec2(0.0008, 0.0)), grain(tq + vec2(0.0, 0.0008))); vec2 g = (h.yz - h.x) * near * (uGrain < 1.5 ? 0.45 : uGrain < 2.5 ? 0.42 : 0.55);\n" +
            "      N = normalize(N - (abs(N.x) > 0.6 ? vec3(0.0, g.y, g.x) : abs(N.y) > 0.6 ? vec3(g.x, 0.0, g.y) : vec3(g, 0.0)));\n" +
            "      tex = 1.0 + near * (h.x - 0.5) * (uGrain < 1.5 ? 0.42 : 0.40);\n" +
            "    } else if (uGrain < 4.5) {\n" +
            "      vec2 c = vec2(vO.z - (vO.z < 0.0 ? -1.5058 : 1.1802), vO.y - 0.316); float r = length(c);      // side of the tyre: mouldings and a serrated band\n" +
            "      float side = smoothstep(0.775, 0.815, abs(vO.x)) * (1.0 - smoothstep(0.296, 0.304, r)); vec2 o = vec2(vW.y - 0.316, vW.z - (vO.z < 0.0 ? -1.5058 : 1.1802)) / r;\n" +
            "      N = normalize(mix(N, vec3(vO.x < 0.0 ? -1.0 : 1.0, o * clamp((r - 0.262) / 0.04, -1.0, 1.0) * 0.7), side)); side *= near; float rib = ln(abs(abs(r - 0.268) - 0.0165)) + ln(abs(r - 0.240));      // the model has no usable normals there\n" +
            "      tex = 1.0 + side * (1.6 * rib + 0.8 * (1.0 - smoothstep(0.0125, 0.0140, abs(r - 0.268))) * step(0.5, fract(atan(c.y, c.x) * 57.3)));\n" +
            "    } else tex = 1.0 + near * 0.30 * (0.6 * vn(tq * vec2(9.0, 950.0)) + 0.4 * vn(tq * vec2(21.0, 2300.0)) - 0.5);\n" +
            "  }\n" +
            "  float nv = max(dot(N, V), 0.0); vec3 R = reflect(-V, N);\n" +
            "  float ao = clamp(vA, 0.0, 1.0); if (uEmitMode > 0.5 && uEmitMode < 1.5) ao = 1.0; float ao2 = clamp(ao * 1.35 + 0.05, 0.0, 1.0);\n" +
            "  vec3 L = normalize(vec3(-0.35, 0.9, 0.45));\n" +
            "  float diff = (max(dot(N, L), 0.0) * 0.55 + (0.5 + 0.5 * N.y) * 0.50 + 0.10) * ao2;\n" +
            "  float fr = 0.04 + 0.96 * pow(1.0 - nv, 5.0);\n" +
            "  float ax = abs(vW.x); float y = vW.y; float bl = vW.x < 0.0 ? uBlink.x : uBlink.y;\n" +
            "  vec3 base = uColor * tex;\n" +
            "  // inside the headlight: dipped beam outside, indicator bowl above it, main beam and side light inside\n" +
            "  float lamp = vW.z < -1.0 && y > 0.55 && ax > 0.40 && ax < 0.78 ? 1.0 : 0.0;\n" +
            "  float ind = lamp * smoothstep(0.594, 0.600, ax) * smoothstep(0.697, 0.700, y) * (1.0 - smoothstep(0.98, 1.02, length(vec2((ax - 0.661) / 0.068, (y - 0.697) / 0.047))));\n" +
            "  if (uEmitMode > 3.5 && uEmitMode < 4.5) base = mix(base, vec3(1.0, 0.36, 0.05), ind * 0.9);\n" +
            "  // what lies on the paint and the windows: frost, snow, rain drops\n" +
            "  bool pnt = uGloss > 0.95 && uMetal > 0.75, gls = uEmitMode > 4.5 && uEmitMode < 5.5;\n" +
            "  float ice = 0.0, sn = 0.0; vec3 bd = vec3(0.0), bT = vec3(1.0, 0.0, 0.0), bB = vec3(0.0, 0.0, 1.0);\n" +
            "  if (uFrost + uFall.x + uFall.y > 0.01 && y > 0.45 && back < 0.01 && (pnt || gls)) {\n" +
            "    bool side = abs(N.x) > 0.64, scr = gls && !side && vW.z < -0.24;\n" +
            "    vec2 sq = vec2(vW.x, (y - 0.938) * 0.43138 + (vW.z + 1.086) * 0.90217);      // on the windscreen: x, distance from its foot\n" +
            "    float melt = 0.0, n0 = 0.0;      // > 0 where the heat has already been\n" +
            "    if (uFrost + uFall.y > 0.01) n0 = vn(vec2(vW.x + 0.35 * y, vW.z - 0.45 * y) * 7.0);\n" +
            "    if (gls) {\n" +
            "      if (scr) melt = 1.35 * uMelt.x - 0.80 * sq.y - 0.22 * abs(abs(sq.x) - 0.32) / 0.32;      // from the two vents at its foot\n" +
            "      else if (side) melt = 1.35 * uMelt.y - 0.62 * clamp((vW.z + 0.6) / 2.6, 0.0, 1.0) - 0.45 * clamp((y - 0.92) / 0.40, 0.0, 1.0);      // from the front vents backwards\n" +
            "      else melt = 1.30 * uMelt.z - 0.95 * abs(fract(y * 26.0) - 0.5) * 2.0 - 0.10 * abs(vW.x);      // rear window: along the heating wires\n" +
            "      melt -= 0.20 * n0;\n" +
            "    } else if (vW.z < -0.95) melt = 1.45 * uMelt.w - 0.85 * length(vec2(vW.x / 0.75, (vW.z + 1.55) / 0.70)) - 0.25 * n0;      // bonnet: over the engine first\n" +
            "    float kept = 1.0 - smoothstep(-0.05, 0.06, melt);\n" +
            "    if (uFrost > 0.01) {\n" +
            "      vec2 q = vec2(vW.x + 0.35 * y, vW.z - 0.45 * y); float n = 0.55 * n0 + 0.30 * vn(q * 31.0) + 0.15 * vn(q * 120.0);\n" +
            "      ice = uFrost * (gls ? 1.0 - uFall.y : 1.0) * smoothstep(-0.15, 0.75, N.y + (gls ? 0.25 : 0.0)) * smoothstep(0.62 - 0.55 * uFrost, 0.95 - 0.35 * uFrost, n + 0.12) * kept;\n" +
            "    }\n" +
            "    float age = 600.0;\n" +
            "    vec2 wq = sq; if (scr && uFall.y > 0.01) wq += 0.020 * uFall.y * (vec2(vn(sq * 38.0), vn(sq * 38.0 + 9.0)) - 0.5);      // the snow leaves a ragged edge\n" +
            "    if (scr && uFall.x + uFall.y > 0.01) age = min(wiped(wq, vec2(-0.620, 0.030), vec4(0.0768, 0.0198, 0.110, 0.875), 0.0, 1.354, uWipe), wiped(wq, vec2(-0.0853, 0.0216), vec4(0.2360, -0.0636, 0.120, 0.760), 1.0, 1.70, uWipe));\n" +
            "    if (gls && !side && vO.z > 1.4 && uFall.x + uFall.y > 0.01) {      // rear window, mirrored so that the blade turns the same way; vO: the tailgate may be open\n" +
            "      vec2 rq = vec2(-vO.x, (vO.y - 1.010) * 0.55501 - (vO.z - 2.123) * 0.83185); if (uFall.y > 0.01) rq += 0.020 * uFall.y * (vec2(vn(rq * 38.0), vn(rq * 38.0 + 9.0)) - 0.5);\n" +
            "      age = wiped(rq, vec2(-0.0035, -0.0004), vec4(0.0776, -0.0100, 0.075, 0.455), 0.0, 3.00, uWipeR);\n" +
            "    }\n" +
            "    vec2 q = side ? vec2(vW.z, y) : scr ? sq : vec2(vW.x, vW.z - 0.45 * y);\n" +
            "    if (uFall.y > 0.01) {\n" +
            "      float n = 0.6 * vn(q * 11.0) + 0.4 * vn(q * 47.0);\n" +
            "      float up = gls ? (side ? 0.0 : 1.0) : smoothstep(0.30, 0.72, N.y + 0.30 * (n - 0.5));\n" +
            "      sn = uFall.y * up * smoothstep(0.30, 0.55, 1.25 * (1.0 - exp(-age / 16.0)) + 0.55 * (n - 0.5)) * kept;\n" +
            "      ice *= 1.0 - sn;\n" +
            "    }\n" +
            "    if (uFall.x > 0.01) {\n" +
            "      if (side) { bT = vec3(0.0, 0.0, 1.0); bB = vec3(0.0, 1.0, 0.0); }\n" +
            "      float dens = (0.12 + 0.50 * uFall.x) * (0.45 + 1.10 * vn(q * 5.0)) * (side ? 0.75 : 1.0);\n" +
            "      float px = length(uEye - vW) * uPx, tiny = 1.0 - smoothstep(0.0055, 0.0075, px);      // size of a pixel on the car, m: what is smaller is not worked out\n" +
            "      vec2 z = q; if (px < 0.0035) z += 0.0045 * (vec2(vn(q * 70.0), vn(q * 70.0 + 9.0)) - 0.5);      // not perfectly round\n" +
            "      if (tiny > 0.0) bd = tiny * beads(z * 83.0 + 5.3, dens, age * 1.6, 0.5, mat2(0.877583, 0.479426, -0.479426, 0.877583));\n" +
            "      vec3 b2 = beads(z * 47.0 + 2.1, dens * 0.8, age, 1.2, mat2(0.362358, 0.932039, -0.932039, 0.362358)); bd = mix(bd, b2, b2.z);\n" +
            "      b2 = beads(z * 27.0, dens * 0.55, age, 2.3, mat2(-0.666276, 0.745705, -0.745705, -0.666276)); bd = mix(bd, b2, b2.z);\n" +
            "      if (gls) { b2 = runs(side ? vec2(q.x, q.y - 0.45) : scr ? q : vec2(q.x, y - 0.5), uFall.x * 0.8, age); bd = mix(bd, b2, b2.z); }\n" +
            "      if (pnt) bd *= 0.75 * smoothstep(-0.35, 0.25, N.y);\n" +
            "    }\n" +
            "  }\n" +
            "  vec3 sun = uSun * max(dot(N, uSunDir), 0.0) * ao2;\n" +
            "  vec3 lit = uAmb * diff + sun;\n" +
            "  vec3 col = base * lit * (1.0 - 0.75 * uMetal);\n" +
            "  // metallic paint: the flakes scatter, so its body light is one soft gradient; only the clear coat mirrors the studio\n" +
            "  float paint = step(0.40, uRough) * step(0.9, uGloss);\n" +
            "  float h = 0.62 * N.y + 0.38 * R.y;\n" +
            "  float flake = 0.06 + 0.70 * smoothstep(-0.70, 1.05, h) + 0.16 * nv * nv;\n" +
            "  col += base * mix(studio(R, uRough), uAmb * vec3(0.96, 0.98, 1.0) * flake + sun * 0.75, paint) * uMetal * ao2;\n" +
            "  float coat = fr * uGloss;\n" +
            "  vec3 refl = studio(R, 0.04 + 0.25 * step(0.5, uRough) + 0.14 * paint) * (coat + 0.09 * paint) * mix(ao, 1.0, 0.3);\n" +
            "  vec3 frosty = vec3(0.80, 0.86, 0.93) * (uAmb * (0.25 + 0.65 * diff) + sun * 0.8);\n" +
            "  refl += uSun * uGloss * pow(max(dot(R, uSunDir), 0.0), mix(160.0, 24.0, step(0.3, uRough))) * mix(0.9, 0.25, step(0.3, uRough)) * ao2;\n" +
            "  refl *= 1.0 - 0.8 * ice;\n" +
            "  col += refl;\n" +
            "  col = mix(col, frosty, ice * 0.85);\n" +
            "  vec3 white = vec3(0.0); if (sn > 0.0) white = vec3(0.93, 0.95, 0.98) * (uAmb * (0.30 + 0.62 * diff) + sun * 0.8) * (0.90 + 0.20 * vn(vec2(vW.x + 0.3 * y, vW.z) * 60.0));\n" +
            "  col = mix(col, white, sn);\n" +
            "  vec3 dw = vec3(0.0); if (bd.z > 0.0) dw = studio(reflect(-V, normalize(N + (bT * bd.x + bB * bd.y) * 0.85)), 0.03);\n" +
            "  if (pnt && bd.z > 0.01) col = mix(col, col * 0.80 + dw * 0.30, bd.z);\n" +
            "  vec3 em = vec3(0.0); vec3 led = vec3(0.80, 0.90, 1.0); vec3 amber = vec3(1.0, 0.50, 0.06);\n" +
            "  bool lens = uEmitMode > 0.5 && uEmitMode < 1.5;\n" +
            "  if (lamp > 0.5 && (lens || (uEmitMode > 3.5 && uEmitMode < 4.5))) {\n" +
            "    float di = length(vec2(ax - 0.493, y - 0.638)); float dp = length(vec2(ax - 0.486, y - 0.605)); float dl = length(vec2(ax - 0.643, y - 0.653));\n" +
            "    float w = max(uFront.z * (1.0 - smoothstep(0.02, 0.085, di)), uFront.x * 0.9 * (1.0 - smoothstep(0.008, 0.030, dp)));\n" +
            "    w = max(w, uFront.y * (1.0 - smoothstep(0.025, 0.080, dl)));\n" +
            "    em = led * w * (1.0 - ind); em = mix(em, amber, bl * ind);\n" +
            "    if (lens) em *= 0.55;\n" +
            "  } else if (lens) {\n" +
            "    if (vW.z < -1.0) em = vec3(1.0, 0.95, 0.80) * uFront.w;\n" +
            "    else {\n" +
            "      em += amber * bl * step(0.824, y);\n" +
            "      em += vec3(1.0, 0.97, 0.92) * uRear.z * step(0.757, y) * step(y, 0.824);\n" +
            "      em += vec3(1.0, 0.10, 0.06) * uRear.w * step(y, 0.757) * step(vW.x, 0.0);\n" +
            "    }\n" +
            "  } else if (uEmitMode > 2.5 && uEmitMode < 3.5) em = vec3(0.95, 0.10, 0.07) * (y > 1.2 ? uRear.y : uRear.x);\n" +
            "  else if (uEmitMode > 1.5 && uEmitMode < 2.5) em = amber * bl;\n" +
            "  float ek = clamp(max(em.r, max(em.g, em.b)), 0.0, 1.0);\n" +
            "  col = col * (1.0 - 0.9 * ek) + em * 1.05;\n" +
            "  col = mix(col, vec3(0.075, 0.07, 0.07) * uAmb * (0.3 + 0.7 * diff), back);\n" +
            "  float a = 1.0;\n" +
            "  if (uEmitMode > 5.5) col = uColor;   // lit displays\n" +
            "  else if (uEmitMode > 4.5) { a = 0.80; refl = studio(R, 0.06) * (0.10 + 0.90 * fr); col = base * a + refl * (1.0 - 0.8 * ice); a = min(a + 0.9 * fr, 1.0); col = mix(col, frosty, ice * 0.9); a = mix(a, 1.0, ice * 0.9);\n" +
            "    col = mix(col, white, sn); a = mix(a, 1.0, sn); col += bd.z * (dw * 0.30 + uAmb * 0.022); a = max(a, bd.z * 0.88); }\n" +
            "  if (lens && vW.z > 0.0) col += vec3(0.10) + refl;\n" +
            "  if (lens && vW.z < 0.0) { a = clamp(max(0.10, ek), 0.0, 1.0); col = vec3(0.03) + refl + em * 1.05; }\n" +
            "  col = col / (1.0 + max(max(col.r, max(col.g, col.b)) - 0.75, 0.0));\n" +
            "  gl_FragColor = vec4(col, a);\n" +
            "}\n";
    // turntable: soft disc, a thin ring, the car's contact shadow and the lights on the ground
    static final String DVS =
            "attribute vec3 aPos; uniform mat4 uMVP; varying vec2 vP;\n" +
            "void main(){ vP = aPos.xz; gl_Position = uMVP * vec4(aPos, 1.0); }\n";
    static final String DFS =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "uniform vec4 uBg; uniform vec3 uDisc; uniform vec3 uRing; uniform vec3 uHead; uniform vec2 uTail;\n" +
            "uniform vec3 uAmb; uniform vec3 uEye; uniform vec3 uMove; uniform vec4 uWet; uniform vec2 uRain; uniform sampler2D uRefl; uniform vec3 uSize;\n" +
            "varying vec2 vP;\n" +
            "float hs(vec2 p) { p = fract(p * vec2(0.3183, 0.3679)) + 0.1; p += dot(p, p + 19.19); return fract(p.x * p.y * 7.31); }\n" +
            "float ring(vec2 p, float k) { vec2 i = floor(p), f = fract(p); float b = hs(i + k), t = fract(uRain.x * (0.8 + 0.5 * b) + b * 5.0);\n" +
            "  float d = abs(length(f - 0.5 - 0.35 * (vec2(b, hs(i.yx + k + 9.0)) - 0.5)) - 0.32 * t); return (1.0 - smoothstep(0.010, 0.045, d)) * (1.0 - t) * step(b, uRain.y); }\n" +
            "// noise that repeats every 'n' cells along the road, so that the ground can scroll for ever\n" +
            "float vn(vec2 p, float n) { vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f); float a = mod(i.y, n), b = mod(i.y + 1.0, n);\n" +
            "  return mix(mix(hs(vec2(i.x, a)), hs(vec2(i.x + 1.0, a)), f.x), mix(hs(vec2(i.x, b)), hs(vec2(i.x + 1.0, b)), f.x), f.y); }\n" +
            "void main(){\n" +
            "  float r = length(vP);\n" +
            "  if (r > 4.1) { gl_FragColor = uBg; return; }\n" +
            "  // parked: the turntable; rolling: its edge melts away and a road slides under the car\n" +
            "  float disc = mix(1.0 - smoothstep(3.0, 3.25, r), 1.0 - smoothstep(1.9, 4.1, r), uMove.y);\n" +
            "  vec2 g = vec2(vP.x, vP.y - uMove.x);\n" +
            "  // uMove.z: metres driven while the eye blinks; what is smaller than that along the road fades into streaks\n" +
            "  float B = uMove.z, f10 = 1.0 / (1.0 + 10.0 * B), f2 = 1.0 / (1.0 + 2.5 * B), f40 = 1.0 / (1.0 + 40.0 * B);\n" +
            "  vec3 floorC = uDisc * uAmb;\n" +
            "  if (uMove.y > 0.001) {\n" +
            "    floorC *= 1.0 + uMove.y * (0.40 * f10 * (vn(g * vec2(14.0, 10.0), 128.0) - 0.5) + 0.30 * f2 * (vn(g * vec2(2.5, 1.25), 16.0) - 0.5) + 0.45 * (1.0 - f10) * (vn(g * vec2(14.0, 0.625), 8.0) - 0.5));\n" +
            "    float q = mod(g.y + 1.9, 6.4) - 1.9, e = max(B, 0.04), dash = clamp(q / e + 0.5, 0.0, 1.0) - clamp((q - 2.6) / e + 0.5, 0.0, 1.0);\n" +
            "    float line = (1.0 - smoothstep(0.05, 0.07, abs(vP.x + 1.85))) * dash + (1.0 - smoothstep(0.05, 0.07, abs(vP.x - 1.95)));\n" +
            "    floorC = mix(floorC, vec3(0.50) * uAmb, line * uMove.y * (1.0 - 0.8 * uWet.y));\n" +
            "  }\n" +
            "  float n1 = 0.65 * (vn(g * vec2(2.5, 2.5), 32.0) - 0.5) * f2 + 0.35 * (vn(g * vec2(10.0, 10.0), 128.0) - 0.5) * f10 + 0.5, n2 = 0.5;\n" +
            "  float fine = f40 * (1.0 - smoothstep(3.0, 8.0, length(uEye - vec3(vP.x, 0.0, vP.y)))); if (fine > 0.02 || uWet.y > 0.01) n2 += (vn(g * vec2(40.0, 40.0), 512.0) - 0.5) * f40;\n" +
            "  floorC *= 1.0 + 0.55 * (n2 - 0.5) * (fine / f40) + 0.45 * (n1 - 0.5);      // mineral ground\n" +
            "  // frost in patches, snow all over\n" +
            "  float white = max(uWet.y * 0.55 * smoothstep(0.30, 0.75, n1 + 0.25 * n2), uWet.z * (0.80 + 0.20 * n1));\n" +
            "  if (uWet.y > 0.01) floorC = mix(floorC, vec3(0.50, 0.54, 0.60) * uAmb * (0.80 + 0.25 * n1 + 0.12 * n2), white);\n" +
            "  // wet: darker, puddles between the drier patches\n" +
            "  float pud = 0.0, wet = uWet.x * (1.0 - white); if (wet > 0.001) pud = smoothstep(0.38, 0.62, 0.7 * vn(g * vec2(1.25, 1.25), 16.0) + 0.3 * vn(g * vec2(3.75, 3.75), 48.0));\n" +
            "  floorC *= 1.0 - wet * mix(0.35, 0.60, pud);\n" +
            "  // col: what the ground adds; see: how much of what is behind it still shows\n" +
            "  float k = disc * (0.55 + 0.45 * (1.0 - min(r / 3.25, 1.0))), see = 1.0 - k; vec3 col = floorC * k;\n" +
            "  k = (1.0 - smoothstep(0.0, 0.035, abs(r - 3.12))) * 0.8 * (1.0 - uMove.y); col = mix(col, uRing * uAmb, k); see *= 1.0 - k;\n" +
            "  float sh = 1.0 - smoothstep(0.55, 1.15, length(vec2(vP.x / 1.05, vP.y / 2.35)));\n" +
            "  k = 1.0 - mix(0.75, 0.88, max(white, 0.0)) * sh; col *= k; see *= k;\n" +
            "  float light = 0.0;\n" +
            "  vec3 lc = vec3(0.0);\n" +
            "  if (uHead.x + uHead.y + uHead.z > 0.5) {\n" +
            "    for (int i = 0; i < 2; i++) {\n" +
            "      float sg = i == 0 ? -1.0 : 1.0; float f = max(-vP.y - 2.1, 0.0);\n" +
            "      float dy = min(vP.y + 2.1, 0.0); float ahead = 1.0 - smoothstep(-0.35, 0.0, dy);\n" +
            "      float dl = vP.x - sg * 0.64 * (1.0 + 0.12 * f); dl /= 0.18 + 0.30 * f;\n" +
            "      float dh = vP.x - sg * 0.49; dh /= 0.22 + 0.16 * f;\n" +
            "      float df = vP.x - sg * 0.63 * (1.0 + 0.45 * f); df /= 0.25 + 0.65 * f;\n" +
            "      lc += vec3(0.80, 0.90, 1.0) * uHead.x * exp(-min(dl * dl, 20.0)) * exp(dy / 0.9) * ahead * 0.42;\n" +
            "      lc += vec3(0.80, 0.90, 1.0) * uHead.y * exp(-min(dh * dh, 20.0)) * exp(dy / 3.0) * ahead * 0.55;\n" +
            "      lc += vec3(1.0, 0.95, 0.80) * uHead.z * exp(-min(df * df, 20.0)) * exp(dy / 0.45) * ahead * 0.35;\n" +
            "    }\n" +
            "  }\n" +
            "  if (uTail.x + uTail.y > 0.05) {\n" +
            "    for (int i = 0; i < 2; i++) {\n" +
            "      vec2 t = (vP - vec2(i == 0 ? -0.58 : 0.58, 2.25)) * vec2(2.2, 1.6);\n" +
            "      lc += (vec3(0.85, 0.07, 0.04) * uTail.x * 0.45 + vec3(1.0, 0.97, 0.92) * uTail.y * 0.35) * exp(-dot(t, t)) * smoothstep(2.0, 2.3, vP.y);\n" +
            "    }\n" +
            "  }\n" +
            "  col += lc * disc * (1.0 - 0.45 * wet) * (1.0 + 0.8 * white);\n" +
            "  float rg = uRain.y > 0.01 ? wet * disc * (ring(g * 5.0, 0.0) + ring(g * 7.5 + 3.7, 21.0)) : 0.0; col += rg * uAmb * 0.13;\n" +
            "  vec3 V = normalize(uEye - vec3(vP.x, 0.0, vP.y)); float fr = pow(1.0 - max(V.y, 0.0), 3.0);\n" +
            "  float mirror = uWet.w * wet * disc * mix(0.30, 0.78, pud) * (0.45 + 0.55 * fr);\n" +
            "  float m = mirror * (1.0 - 0.5 * min(rg, 1.0));\n" +
            "  if (uSize.z > 0.5 && m > 0.002) { vec4 q = texture2D(uRefl, (gl_FragCoord.xy + 0.5) * uSize.xy); col = mix(col, q.rgb, m); see = mix(see, 1.0 - q.a, m); m = 0.0; }      // half a pixel aside: the mean of four, smooth edges\n" +
            "  gl_FragColor = uBg.a > 0.5 ? vec4(col + uBg.rgb * see, 1.0 - m) : vec4(col, 1.0 - see);\n" +
            "}\n";

    // haze of a fast rim; uW: side, z of the wheel, cosine and sine of its steering; uB: strength, angle of the wheel; uL: light
    static final String BVS =
            "attribute vec2 aC; uniform mat4 uVP; uniform vec4 uW; varying vec2 vC; varying float vV;\n" +
            "void main(){ vC = aC; vec3 d = vec3(uW.x * 0.133, aC.y * 0.222, aC.x * 0.222); vec3 o = vec3(uW.x * 0.71, 0.316, uW.y);\n" +
            "  vec3 p = o + vec3(uW.z * d.x + uW.w * d.z, d.y, uW.z * d.z - uW.w * d.x); vec3 e = o + vec3(uW.z * uW.x, 0.0, -uW.w * uW.x);\n" +
            "  vec4 a = uVP * vec4(o, 1.0), b = uVP * vec4(e, 1.0); vV = a.w - b.w;      // > 0: this side of the wheel faces the eye\n" +
            "  gl_Position = uVP * vec4(p, 1.0); }\n";
    static final String BFS =
            "precision mediump float; uniform vec2 uB; uniform vec3 uL; varying vec2 vC; varying float vV;\n" +
            "void main(){ float r = length(vC); if (vV < 0.0 || r > 1.0) discard;\n" +
            "  float a = atan(vC.y, vC.x), full = mix(0.62, 0.30, smoothstep(0.25, 0.75, r)) + 0.35 * smoothstep(0.86, 0.96, r);      // share of metal at this radius\n" +
            "  float l = full * (0.80 + 0.22 * vC.y + 0.05 * sin(a * 6.0 + uB.y * 6.0) + 0.05 * cos(r * 34.0));\n" +
            "  gl_FragColor = vec4(vec3(0.66, 0.67, 0.70) * uL * l, uB.x * 0.90 * smoothstep(0.24, 0.34, r) * (1.0 - smoothstep(0.96, 1.0, r))); }\n";

    // rain (lines) and snow (points): each vertex is a seed, the shader makes it fall
    static final String QVS =
            "attribute vec4 aS; uniform mat4 uVP; uniform vec4 uF; uniform vec2 uG; varying float vA;\n" +
            "// uF: time, metres per second, length of a streak, metres driven; uG: size of a flake in pixels at 1 m (0 = rain), km/h\n" +
            "void main(){\n" +
            "  float v = uF.y * (0.85 + 0.30 * fract(aS.x * 7.0)); float y = 3.3 * fract(aS.y - uF.x * v / 3.3);\n" +
            "  vec3 p = vec3((aS.x * 2.0 - 1.0) * 4.0, y, (fract(aS.z + uF.w / 8.0) * 2.0 - 1.0) * 4.0);\n" +
            "  if (uG.x > 0.0) p.xz += 0.12 * vec2(sin(uF.x * 1.3 + aS.x * 40.0), cos(uF.x * 1.1 + aS.z * 40.0));\n" +
            "  float r = length(p.xz); vA = (1.0 - smoothstep(2.6, 4.0, r)) * smoothstep(0.0, 0.25, y) * (1.0 - smoothstep(2.5, 3.2, y));\n" +
            "  if (abs(p.x) < 0.86 && abs(p.z) < 2.2 && p.y < 1.45) vA = 0.0;      // not inside the car\n" +
            "  p.y += aS.w * uF.z; p.z -= aS.w * uF.z * uG.y / 3.6 / v; vA *= 1.0 - aS.w;\n" +
            "  gl_Position = uVP * vec4(p, 1.0); gl_PointSize = clamp(uG.x * (0.7 + 0.7 * fract(aS.z * 9.0)) / gl_Position.w, 1.0, 14.0);\n" +
            "}\n";
    static final String QFS =
            "precision mediump float; uniform vec4 uC; uniform float uDot; varying float vA;\n" +
            "void main(){ float a = vA * uC.a; if (uDot > 0.5) { vec2 d = gl_PointCoord - 0.5; a *= 1.0 - smoothstep(0.06, 0.25, dot(d, d)); } gl_FragColor = vec4(uC.rgb, a); }\n";

    static final String SVS =
            "attribute vec2 aC; uniform mat4 uVP; uniform vec3 uCenter; uniform vec3 uRight; uniform vec3 uUp; uniform float uSize;\n" +
            "varying vec2 vC;\n" +
            // depth is taken a little nearer to the eye, so the body does not slice through the glow
            "void main(){ vC = aC; vec4 p = uVP * vec4(uCenter + (uRight * aC.x + uUp * aC.y) * uSize, 1.0);\n" +
            "  vec4 q = uVP * vec4(uCenter + cross(uRight, uUp) * 0.30, 1.0); p.z = q.z / q.w * p.w; gl_Position = p; }\n";
    static final String SFS =
            "precision mediump float; uniform vec3 uColor; varying vec2 vC;\n" +
            "void main(){ float r = dot(vC, vC); float a = exp(-r * 6.0) * 0.55 + exp(-r * 60.0) * 0.9; gl_FragColor = vec4(uColor * a, 1.0); }\n";

    static int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] okv = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, okv, 0);
        if (okv[0] == 0) {
            lastError = "shader: " + GLES20.glGetShaderInfoLog(s);
            Log.e("Noir3D", lastError);
            GLES20.glDeleteShader(s);
            return 0;
        }
        return s;
    }

    static final float[][] RADAR_COLOURS = { { 0.93f, 0.13f, 0.12f }, { 1.0f, 0.62f, 0.08f }, { 0.20f, 0.78f, 0.40f } };
    static final String RVS = "attribute vec3 aPos; uniform mat4 uMVP; void main() { gl_Position = uMVP * vec4(aPos, 1.0); }";
    static final String RFS = "precision mediump float; uniform vec4 uColor; void main() { gl_FragColor = uColor; }";

    static int program(String vs, String fs) {
        int v = shader(GLES20.GL_VERTEX_SHADER, vs), f = shader(GLES20.GL_FRAGMENT_SHADER, fs);
        if (v == 0 || f == 0) return 0;
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glLinkProgram(p);
        int[] okv = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, okv, 0);
        if (okv[0] == 0) {
            lastError = "link: " + GLES20.glGetProgramInfoLog(p);
            Log.e("Noir3D", lastError);
            return 0;
        }
        return p;
    }

    /** 4x MSAA when available, otherwise a plain RGB888 + depth config. */
    static final class MsaaChooser implements GLSurfaceView.EGLConfigChooser {
        @Override public EGLConfig chooseConfig(EGL10 egl, EGLDisplay d) {
            int EGL_OPENGL_ES2_BIT = 4;
            int[][] tries = {
                    { EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 16,
                            EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, 4, EGL10.EGL_NONE },
                    { EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, 16,
                            EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL10.EGL_NONE },
                    { EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL10.EGL_NONE } };
            for (int[] a : tries) {
                EGLConfig[] cs = new EGLConfig[1];
                int[] n = new int[1];
                if (egl.eglChooseConfig(d, a, cs, 1, n) && n[0] > 0) return cs[0];
            }
            throw new IllegalArgumentException("no EGL config");
        }
    }
}
