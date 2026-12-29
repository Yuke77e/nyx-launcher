package dev.noir.launcher;

import android.opengl.GLES30;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Draws one picture of a moving ground: the scene, a blurred copy for the glass, the scene on the screen with the rings of
 * the finger, then each pane of glass. The programs are in assets/shaders/. Nothing here but OpenGL ES 3.
 */
final class Passes {
    /** Where the text of a shader comes from. */
    interface Source { String read(String name); byte[] bytes(String name); }

    static final String[] SCENES = { "silk", "mesh", "dots", "shapes", "grid", "metal", "leaves", "chrome", "trails", "water", "relief", "aurora", "fibre", "quilt", "lamps", "sky", "wood", "plan", "segment", "lanes", "neon", "dust", "headup",
            "night", "telemetry", "livery", "pixels", "boost", "spectrum", "dyno", "flow", "alu", "steps", "dial", "tacho",
            "body", "cells", "orbit", "plates" };
    /** numbers for one pane: x, y, half width, half height, radius, rim, bend, blur, film, line, tint (4), foot (4) */
    static final int PANE = 18;
    static final int TOUCHES = 4;

    /** All that a picture depends on. */
    static final class State {
        int kind, w, h, panes, hues;
        float time, speed, unit;
        /** what the ground answers to: the pressure of the turbo, the pedal, the music; 0 to 1, less than 0 when the car slows */
        float push;
        /** how blurred the scene is, and how much of it is left over the ground colour */
        float blur, keep = 1;
        boolean light;
        final float[] bg = new float[3], hue = new float[24], pane = new float[PANE * 40], touch = new float[TOUCHES * 4];
        /** the weather (Heaven): clouds, rain, snow, storm; fog, wind, stars, moon; where the disc is, how well it is seen; drops on the glass */
        final float[] sky = new float[12];

        void hues(int[] c) {
            hues = Math.min(8, c.length);
            for (int i = 0; i < hues; i++) colour(c[i], hue, i * 3);
        }
        static void colour(int c, float[] to, int at) { to[at] = (c >> 16 & 255) / 255f; to[at + 1] = (c >> 8 & 255) / 255f; to[at + 2] = (c & 255) / 255f; }
    }

    private static final class Prog {
        int id;
        final java.util.HashMap<String, Integer> at = new java.util.HashMap<>();
        int u(String n) {
            Integer i = at.get(n);
            if (i == null) at.put(n, i = GLES30.glGetUniformLocation(id, n));
            return i;
        }
    }
    private static final class Sheet { int tex, fbo, w, h; }

    /** rows of a picture kept for later go from the top down; on the screen they go up */
    private static final String KEPT = "vAt = c * 0.5 + 0.5;", SHOWN = "vAt = vec2(c.x * 0.5 + 0.5, 0.5 - c.y * 0.5);";
    private static final String WHOLE = "#version 300 es\nout vec2 vAt;\nvoid main() { vec2 c = vec2(gl_VertexID == 1 ? 3.0 : -1.0, gl_VertexID == 2 ? 3.0 : -1.0); %s gl_Position = vec4(c, 0.0, 1.0); }";
    private static final String QUAD = "#version 300 es\nout vec2 vAt;\nuniform vec2 uSize; uniform vec4 uPane;\n"
            + "void main() { vec2 q = vec2(gl_VertexID % 2 == 0 ? -1.0 : 1.0, gl_VertexID < 2 ? -1.0 : 1.0); vAt = (uPane.xy + q * (uPane.zw + 2.0)) / uSize; gl_Position = vec4(vAt.x * 2.0 - 1.0, 1.0 - vAt.y * 2.0, 0.0, 1.0); }";

    private final Source source;
    private final Prog[] scenes = new Prog[SCENES.length];
    private Prog blur, show, glass, copy, veil;
    /** the drawing of the car, one byte for each point */
    private int plan;
    private final Sheet scene = new Sheet(), soft = new Sheet(), half = new Sheet(), small = new Sheet(), mist = new Sheet(), haze = new Sheet(), veiled = new Sheet();
    /** what is behind the panes: the scene, or the scene veiled */
    private Sheet seen = scene;
    private int[] one = new int[1];
    private static final float[] SOFT = { 1, 1.6f, 2.6f };

    Passes(Source s) { source = s; }

    // ------------------------------------------------------------------ programs and pictures

    private static int shader(int type, String text) {
        int s = GLES30.glCreateShader(type);
        GLES30.glShaderSource(s, text);
        GLES30.glCompileShader(s);
        int[] ok = new int[1];
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) throw new RuntimeException("shader: " + GLES30.glGetShaderInfoLog(s));
        return s;
    }

    private static Prog program(String vertex, String fragment) {
        Prog p = new Prog();
        p.id = GLES30.glCreateProgram();
        int v = shader(GLES30.GL_VERTEX_SHADER, vertex), f = shader(GLES30.GL_FRAGMENT_SHADER, fragment);
        GLES30.glAttachShader(p.id, v);
        GLES30.glAttachShader(p.id, f);
        GLES30.glLinkProgram(p.id);
        GLES30.glDeleteShader(v);
        GLES30.glDeleteShader(f);
        int[] ok = new int[1];
        GLES30.glGetProgramiv(p.id, GLES30.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) throw new RuntimeException("program: " + GLES30.glGetProgramInfoLog(p.id));
        return p;
    }

    private void size(Sheet s, int w, int h) {
        if (s.tex != 0 && s.w == w && s.h == h) return;
        if (s.tex == 0) {
            GLES30.glGenTextures(1, one, 0); s.tex = one[0];
            GLES30.glGenFramebuffers(1, one, 0); s.fbo = one[0];
        }
        s.w = w; s.h = h;
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, s.tex);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, s.fbo);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, s.tex, 0);
        if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) throw new RuntimeException("framebuffer");
    }

    /** The drawing on this unit; its file: width and height on two bytes each, then the points. */
    private void drawing(int unit) {
        if (plan == 0) {
            byte[] b = source.bytes("plan.map");
            int w = (b[0] & 255) << 8 | b[1] & 255, h = (b[2] & 255) << 8 | b[3] & 255;
            ByteBuffer d = ByteBuffer.allocateDirect(w * h);
            d.put(b, 4, w * h).position(0);
            GLES30.glGenTextures(1, one, 0);
            plan = one[0];
            use(unit, plan);
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R8, w, h, 0, GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, d);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        } else use(unit, plan);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
    }

    private final java.util.HashMap<String, int[]> kept = new java.util.HashMap<>();

    /** The pictures of this file on this unit and the next: width and height on two bytes each, then four bytes for each point
     *  (body.map: two half floats, then a second picture of two bytes for each point). */
    private void sheets(String name, int unit) {
        int[] t = kept.get(name);
        if (t == null) {
            byte[] b = source.bytes(name);
            int w = (b[0] & 255) << 8 | b[1] & 255, h = (b[2] & 255) << 8 | b[3] & 255;
            boolean two = b.length > 4 + w * h * 4;
            kept.put(name, t = new int[two ? 2 : 1]);
            GLES30.glGenTextures(t.length, t, 0);
            for (int i = 0; i < t.length; i++) {
                int n = w * h * (i == 0 ? 4 : 2);
                ByteBuffer d = ByteBuffer.allocateDirect(n);
                d.put(b, i == 0 ? 4 : 4 + w * h * 4, n).position(0);
                use(unit + i, t[i]);
                if (i == 1) GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RG8, w, h, 0, GLES30.GL_RG, GLES30.GL_UNSIGNED_BYTE, d);
                else if (two) GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RG16F, w, h, 0, GLES30.GL_RG, GLES30.GL_HALF_FLOAT, d);
                else GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, d);
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
            }
        } else for (int i = 0; i < t.length; i++) use(unit + i, t[i]);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
    }

    private static void into(int fbo, int w, int h) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo);
        GLES30.glViewport(0, 0, w, h);
    }

    private static void use(int unit, int tex) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex);
    }

    private static void whole() { GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3); }

    /** a soft picture is worked out smaller than a crisp one */
    static float fine(int kind) { return kind == Backdrop.RIBBON || kind == Backdrop.MESH || kind == Backdrop.CHROME || kind == Backdrop.AURORA || kind == Backdrop.LAMPS || kind == Backdrop.NEON ? 0.6f : kind == Backdrop.WATER || kind == Backdrop.LEAVES || kind == Backdrop.HEAVEN || kind == Backdrop.DUST || kind == Backdrop.NIGHT || kind == Backdrop.LIVERY ? 0.75f : 1; }

    // ------------------------------------------------------------------ the picture

    private void scene(State s, int w, int h) {
        if (scenes[s.kind] == null) scenes[s.kind] = program(String.format(WHOLE, KEPT), source.read("common") + source.read(SCENES[s.kind]) + source.read("finish"));
        Prog p = scenes[s.kind];
        size(scene, w, h);
        into(scene.fbo, w, h);
        GLES30.glDisable(GLES30.GL_BLEND);
        GLES30.glUseProgram(p.id);
        GLES30.glUniform2f(p.u("uSize"), w, h);
        GLES30.glUniform1f(p.u("uTime"), s.time);
        GLES30.glUniform1f(p.u("uLight"), s.light ? 1 : 0);
        GLES30.glUniform1f(p.u("uSpeed"), s.speed);
        GLES30.glUniform1f(p.u("uPush"), s.push);
        GLES30.glUniform1f(p.u("uUnit"), s.unit * h / s.h);
        GLES30.glUniform3f(p.u("uBg"), s.bg[0], s.bg[1], s.bg[2]);
        GLES30.glUniform1i(p.u("uHues"), Math.max(1, s.hues));
        GLES30.glUniform3fv(p.u("uHue"), Math.max(1, s.hues), s.hue, 0);
        if (s.kind == Backdrop.PLAN) { drawing(3); GLES30.glUniform1i(p.u("uMap"), 3); }
        if (s.kind == Backdrop.SHOW) { sheets("body.map", 3); GLES30.glUniform1i(p.u("uMap"), 3); GLES30.glUniform1i(p.u("uMap2"), 4); }
        if (s.kind == Backdrop.ORBIT) { sheets("earth.map", 3); GLES30.glUniform1i(p.u("uMap"), 3); }
        if (s.kind == Backdrop.HEAVEN || s.kind == Backdrop.ORBIT) GLES30.glUniform4fv(p.u("uSky"), 3, s.sky, 0);
        whole();
    }

    private Prog blur() {
        if (blur == null) blur = program(String.format(WHOLE, KEPT), source.read("blur"));
        return blur;
    }

    /** Blurs a picture into the second sheet, by way of the first; the steps are in points of the sheets. */
    private void soften(int from, Sheet by, Sheet to, float[] steps) {
        GLES30.glUseProgram(blur().id);
        GLES30.glUniform1i(blur.u("uTex"), 0);
        for (float far : steps) {
            into(by.fbo, by.w, by.h);
            use(0, from);
            GLES30.glUniform2f(blur.u("uStep"), far / to.w, 0);
            whole();
            into(to.fbo, to.w, to.h);
            use(0, by.tex);
            GLES30.glUniform2f(blur.u("uStep"), 0, far / to.h);
            whole();
            from = to.tex;
        }
    }

    /** The scene as the user wants it: nothing to do when it is wanted as it is. */
    private void veil(State s) {
        seen = scene;
        if (s.blur <= 0 && s.keep >= 1) return;
        if (s.blur > 0) {
            size(mist, 480, 270);
            size(haze, 480, 270);
            float k = 0.35f + 1.25f * s.blur;
            soften(scene.tex, haze, mist, s.blur < 0.4f ? new float[] { k, 1.7f * k } : new float[] { k, 1.7f * k, 2.6f * k, 3.4f * k });
        }
        if (veil == null) veil = program(String.format(WHOLE, KEPT), source.read("veil"));
        size(veiled, scene.w, scene.h);
        into(veiled.fbo, veiled.w, veiled.h);
        GLES30.glUseProgram(veil.id);
        use(1, s.blur > 0 ? mist.tex : scene.tex);
        use(0, scene.tex);
        GLES30.glUniform1i(veil.u("uTex"), 0);
        GLES30.glUniform1i(veil.u("uSoft"), 1);
        GLES30.glUniform3f(veil.u("uBg"), s.bg[0], s.bg[1], s.bg[2]);
        GLES30.glUniform2f(veil.u("uVeil"), s.blur, s.keep);
        whole();
        seen = veiled;
    }

    private void touches(Prog p, State s) { GLES30.glUniform4fv(p.u("uTouch"), TOUCHES, s.touch, 0); }

    /** @param target the framebuffer of the screen
     *  @param scale how fine the scene is, 1: as the screen */
    void draw(State s, float scale, int target) {
        float k = scale * fine(s.kind);
        scene(s, Math.max(16, Math.round(s.w * k)), Math.max(9, Math.round(s.h * k)));
        veil(s);
        if (show == null) {
            String rings = source.read("touch");
            show = program(String.format(WHOLE, SHOWN), source.read("show").replace("#touch", rings));
            glass = program(QUAD, source.read("glass").replace("#touch", rings));
        }
        if (s.panes > 0) {
            size(soft, 320, 180);
            size(half, 320, 180);
            soften(seen.tex, half, soft, SOFT);
        }
        into(target, s.w, s.h);
        GLES30.glUseProgram(show.id);
        use(0, seen.tex);
        GLES30.glUniform1i(show.u("uTex"), 0);
        GLES30.glUniform2f(show.u("uSize"), s.w, s.h);
        touches(show, s);
        whole();
        if (s.panes == 0) return;
        GLES30.glUseProgram(glass.id);
        use(1, soft.tex);
        use(0, seen.tex);
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glUniform1i(glass.u("uTex"), 0);
        GLES30.glUniform1i(glass.u("uSoft"), 1);
        GLES30.glUniform2f(glass.u("uSize"), s.w, s.h);
        GLES30.glUniform1f(glass.u("uUnit"), s.unit);
        GLES30.glUniform1f(glass.u("uLight"), s.light ? 1 : 0);
        boolean wet = s.kind == Backdrop.HEAVEN && s.sky[11] > 0;
        GLES30.glUniform4f(glass.u("uWet"), wet ? s.sky[1] : 0, wet ? s.sky[2] : 0, s.time, 0);
        touches(glass, s);
        for (int i = 0; i < s.panes; i++) {
            int a = i * PANE;
            float[] v = s.pane;
            GLES30.glUniform4f(glass.u("uPane"), v[a], v[a + 1], v[a + 2], v[a + 3]);
            GLES30.glUniform1f(glass.u("uRadius"), v[a + 4]);
            GLES30.glUniform1f(glass.u("uRim"), v[a + 5]);
            GLES30.glUniform1f(glass.u("uBend"), v[a + 6]);
            GLES30.glUniform1f(glass.u("uBlur"), v[a + 7]);
            GLES30.glUniform1f(glass.u("uFilm"), v[a + 8]);
            GLES30.glUniform1f(glass.u("uLine"), v[a + 9]);
            GLES30.glUniform4f(glass.u("uTint"), v[a + 10], v[a + 11], v[a + 12], v[a + 13]);
            GLES30.glUniform4f(glass.u("uFoot"), v[a + 14], v[a + 15], v[a + 16], v[a + 17]);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);
        }
        GLES30.glDisable(GLES30.GL_BLEND);
    }

    /** The scene alone in w x h colours, first row at the top; fresh: worked out for this, false: a small copy of the last one. */
    int[] pixels(State s, int w, int h, boolean fresh) {
        int from;
        if (fresh) { scene(s, w, h); from = scene.fbo; }
        else {
            if (copy == null) copy = program(String.format(WHOLE, KEPT), source.read("blur"));
            size(small, w, h);
            into(small.fbo, w, h);
            GLES30.glDisable(GLES30.GL_BLEND);
            GLES30.glUseProgram(copy.id);
            use(0, seen.tex);
            GLES30.glUniform1i(copy.u("uTex"), 0);
            GLES30.glUniform2f(copy.u("uStep"), 0.6f / w, 0.6f / h);
            whole();
            from = small.fbo;
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, from);
        ByteBuffer b = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
        GLES30.glReadPixels(0, 0, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, b);
        int[] px = new int[w * h];
        for (int i = 0; i < px.length; i++) px[i] = 0xFF000000 | (b.get(i * 4) & 255) << 16 | (b.get(i * 4 + 1) & 255) << 8 | b.get(i * 4 + 2) & 255;
        return px;
    }
}
