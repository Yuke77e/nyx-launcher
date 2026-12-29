package dev.noir.launcher;

import java.util.ArrayList;
import java.util.List;

/**
 * What is under the W203's skin, as simple solids: engine, gearbox, exhaust, tank, control units... placed where they
 * usually are on a four-cylinder diesel with rear-wheel drive, not measured. Metres, same axes as the car mesh: x to the right, y up, front at -z.
 * Zones after Caruspex (MIT).
 */
final class XrayParts {
    static final int NONE = 0, INTAKE = 1, THROTTLE = 2, INJECTION = 3, IGNITION = 4, ENGINE = 5, COOLING = 6, TURBO = 7, EXHAUST = 8,
            TANK = 9, GEARBOX = 10, ECU = 11, ELECTRICS = 12, NETWORK = 13, WHEELS = 14, CABIN = 15,
            TYRE = 16, ZONES = 20;       // 16 to 19: front left, front right, rear left, rear right, coloured on the car itself
    static final String[] NAMES = { "", "Admission", "Papillon et pédale", "Injection", "Préchauffage et capteurs", "Moteur", "Refroidissement", "Turbo",
            "Échappement", "Carburant", "Boîte de vitesses", "Calculateur moteur", "Électricité", "Réseau", "Roues et freins", "Habitacle",
            "Pneu avant gauche", "Pneu avant droit", "Pneu arrière gauche", "Pneu arrière droit" };
    /** where the label of each zone points */
    static final float[][] AT = { { 0, .6f, 0 }, { .42f, .72f, -1.78f }, { -.22f, .74f, -1.62f }, { .02f, .83f, -1.44f }, { .10f, .80f, -1.24f }, { 0, .55f, -1.42f },
            { 0, .66f, -1.99f }, { .27f, .60f, -1.36f }, { .20f, .24f, -.30f }, { 0, .42f, .72f }, { 0, .40f, -.82f }, { .33f, .84f, -1.10f },
            { .56f, .80f, -1.18f }, { -.42f, .56f, -.66f }, { -.72f, .32f, -1.5058f }, { -.345f, .95f, -.52f },
            { -.76f, .50f, -1.5058f }, { .76f, .50f, -1.5058f }, { -.76f, .50f, 1.1802f }, { .76f, .50f, 1.1802f } };

    static final int DRIVE = 1, COOL = 2, FUEL = 3, POWER = 4, NET = 5;
    static final String[] LAYERS = { "Carrosserie", "Mécanique", "Refroidissement", "Carburant", "Électricité", "Réseau" };

    static final class Part {
        final int zone, layer;
        /** how light the part is when nothing is wrong with it */
        final float tone;
        float[] v;       // x y z nx ny nz, three per triangle
        Part(int zone, int layer, float tone) { this.zone = zone; this.layer = layer; this.tone = tone; }
    }

    private final List<Part> all = new ArrayList<>();
    private float[] buf = new float[1 << 16];
    private int n;

    static List<Part> build() { XrayParts x = new XrayParts(); x.car(); return x.all; }

    // ---- the car

    private void car() {
        // engine: four in line, lengthways, leaning on its mounts behind the radiator
        box(0, .47f, -1.42f, .34f, .34f, .54f, .035f);
        box(0, .27f, -1.40f, .26f, .10f, .46f, .04f);                         // sump
        box(.01f, .69f, -1.42f, .30f, .12f, .55f, .03f);                      // head
        box(.01f, .785f, -1.42f, .24f, .07f, .53f, .03f);                     // valve cover
        for (int i = 0; i < 5; i++) box(.01f, .823f, -1.62f + i * .10f, .20f, .012f, .022f, .005f);
        lathe(0, .36f, -1.70f, 0, 0, 1, 0, 0, 0, .10f, .012f, .11f, .03f, .11f, .035f, .07f);      // crank pulley
        lathe(0, .62f, -1.70f, 0, 0, 1, 0, 0, 0, .07f, .025f, .075f, .03f, .04f);
        end(ENGINE, DRIVE, .62f);
        for (int i = 0; i < 4; i++) lathe(.03f, .735f, -1.62f + i * .135f, 0, 1, 0, 0, 0, 0, .018f, .05f, .018f, .052f, .012f, .10f, .012f, .105f, 0);
        tube(.018f, false, -.14f, .80f, -1.66f, -.14f, .805f, -1.40f, -.14f, .80f, -1.18f);          // common rail
        for (int i = 0; i < 4; i++) tube(.005f, false, -.14f, .81f, -1.62f + i * .135f, -.05f, .845f, -1.62f + i * .135f, .03f, .83f, -1.62f + i * .135f);
        box(-.20f, .55f, -1.66f, .13f, .14f, .12f, .03f);                     // high pressure pump
        end(INJECTION, FUEL, .85f);
        for (int i = 0; i < 4; i++) lathe(.11f, .74f, -1.60f + i * .135f, .5f, .86f, 0, 0, 0, 0, .009f, .07f, .009f, .072f, .005f, .10f, .005f);
        end(IGNITION, DRIVE, .8f);

        // air: filter box at the front, pipe to the turbo, intercooler low in the nose, manifold on the left
        box(.44f, .66f, -1.80f, .30f, .17f, .26f, .04f);
        tube(.034f, false, .40f, .70f, -1.67f, .40f, .72f, -1.52f, .33f, .67f, -1.42f, .28f, .60f, -1.40f);
        box(0, .30f, -2.02f, .56f, .12f, .055f, .02f);
        tube(.028f, false, .28f, .54f, -1.33f, .36f, .42f, -1.45f, .38f, .32f, -1.75f, .33f, .30f, -1.98f, .27f, .30f, -2.02f);
        tube(.028f, false, -.27f, .30f, -2.02f, -.38f, .32f, -1.95f, -.40f, .48f, -1.80f, -.30f, .68f, -1.72f, -.24f, .72f, -1.66f);
        tube(.04f, false, -.22f, .71f, -1.57f, -.225f, .71f, -1.40f, -.22f, .71f, -1.20f);
        for (int i = 0; i < 4; i++) tube(.02f, false, -.22f, .71f, -1.60f + i * .13f, -.17f, .73f, -1.60f + i * .13f, -.12f, .70f, -1.60f + i * .13f);
        end(INTAKE, DRIVE, .8f);
        lathe(-.24f, .72f, -1.67f, .06f, -.05f, .28f, 0, 0, 0, .052f, .06f, .052f, .062f, .03f, .07f, 0);
        box(-.29f, .73f, -1.64f, .05f, .07f, .06f, .012f);
        box(-.24f, .34f, -.80f, .05f, .16f, .03f, .012f);                     // pedal
        end(THROTTLE, DRIVE, .85f);

        // turbo: two snails on one shaft
        lathe(.27f, .56f, -1.44f, 0, 0, 1, 0, .02f, 0, .05f, .012f, .075f, .035f, .08f, .06f, .07f, .072f, .035f, .11f, .035f, .122f, .06f, .135f, .072f, .165f, .072f, .185f, .05f, .19f, .025f);
        ring(.27f, .56f, -1.405f, .062f, .026f);
        ring(.27f, .56f, -1.29f, .058f, .024f);
        lathe(.33f, .66f, -1.40f, 0, 1, 0, 0, 0, 0, .035f, .03f, .038f, .05f, .036f, .055f, 0);      // actuator
        end(TURBO, DRIVE, .9f);

        // exhaust: manifold, catalyst, pipe under the floor, rear silencer
        for (int i = 0; i < 4; i++) tube(.017f, false, .15f, .66f, -1.62f + i * .135f, .20f, .65f, -1.60f + i * .12f, .235f, .60f, -1.46f + i * .055f);
        tube(.03f, false, .27f, .54f, -1.26f, .25f, .45f, -1.16f, .22f, .34f, -1.10f, .20f, .27f, -1.02f);
        lathe(.20f, .25f, -1.02f, 0, -.05f, 1, 0, .03f, .05f, .075f, .30f, .075f, .36f, .03f);
        tube(.026f, false, .20f, .235f, -.67f, .19f, .215f, -.40f, .17f, .21f, .10f, .20f, .22f, .40f);
        lathe(.20f, .22f, .02f, 0, 0, 1, 0, .026f, .03f, .065f, .32f, .065f, .36f, .026f);
        tube(.026f, false, .20f, .22f, .38f, .28f, .24f, .70f, .38f, .33f, 1.00f, .40f, .37f, 1.20f, .40f, .30f, 1.48f, .40f, .29f, 1.58f);
        box(.40f, .29f, 1.76f, .34f, .16f, .40f, .07f);
        tube(.022f, false, .46f, .27f, 1.94f, .47f, .265f, 2.02f, .47f, .255f, 2.12f);
        end(EXHAUST, DRIVE, .72f);

        // gearbox 722.6, propeller shaft, differential, half shafts
        lathe(0, .42f, -1.14f, 0, -.06f, 1, 0, 0, 0, .18f, .03f, .18f, .16f, .165f, .20f, .125f, .55f, .115f, .58f, .085f, .74f, .07f, .78f, .06f, .80f, 0);
        box(0, .29f, -.80f, .24f, .07f, .38f, .02f);
        for (int i = 0; i < 4; i++) ring(0, .405f - i * .005f, -.90f + i * .09f, .121f, .006f);
        end(GEARBOX, DRIVE, .7f);
        lathe(0, .37f, -.35f, 0, -.01f, 1, 0, 0, 0, .045f, .04f, .045f, .05f, .03f, .66f, .03f, .665f, .055f, .69f, .055f, .695f, .03f, 1.32f, .03f, 1.33f, .05f, 1.36f, .05f);
        lathe(0, .345f, 1.01f, 0, 0, 1, 0, 0, 0, .06f, .06f, .10f, .16f, .125f, .24f, .11f, .29f, .05f, .30f, 0);
        for (int s = -1; s <= 1; s += 2) lathe(s * .10f, .34f, 1.18f, s, -.03f, 0, 0, 0, 0, .045f, .06f, .045f, .07f, .018f, .46f, .018f, .47f, .045f, .53f, .045f);
        end(NONE, DRIVE, .42f);

        // cooling
        box(0, .54f, -1.955f, .64f, .40f, .035f, .012f);
        for (int i = 0; i < 9; i++) box(0, .38f + i * .04f, -1.975f, .60f, .006f, .01f, .002f);
        ring(0, .54f, -1.90f, .185f, .012f);
        for (int i = 0; i < 7; i++) { double a = i * 2 * Math.PI / 7; tube(.012f, false, 0, .54f, -1.90f, (float) (Math.cos(a) * .09f), .54f + (float) (Math.sin(a) * .09f), -1.905f, (float) (Math.cos(a + .25) * .175f), .54f + (float) (Math.sin(a + .25) * .175f), -1.90f); }
        lathe(0, .54f, -1.92f, 0, 0, 1, 0, 0, 0, .045f, .05f, .045f, .055f, 0);
        tube(.02f, false, .26f, .70f, -1.93f, .24f, .76f, -1.86f, .12f, .76f, -1.76f, .06f, .72f, -1.70f);
        tube(.02f, false, -.26f, .38f, -1.93f, -.24f, .34f, -1.84f, -.12f, .42f, -1.74f, -.08f, .46f, -1.69f);
        box(-.52f, .72f, -1.45f, .16f, .15f, .22f, .05f);                     // expansion tank
        lathe(-.52f, .79f, -1.45f, 0, 1, 0, 0, 0, 0, .03f, .025f, .03f, .027f, 0);
        end(COOLING, COOL, .62f);

        // fuel: tank under the rear seat, filler on the right, filter, line to the front
        box(-.24f, .37f, .72f, .50f, .22f, .44f, .07f);
        box(.24f, .37f, .72f, .50f, .22f, .44f, .07f);
        box(0, .43f, .72f, .30f, .10f, .40f, .04f);
        lathe(-.24f, .47f, .72f, 0, 1, 0, 0, 0, 0, .06f, .02f, .06f, .022f, 0);
        tube(.026f, false, .44f, .44f, .84f, .60f, .50f, 1.00f, .70f, .66f, 1.24f, .775f, .80f, 1.36f);
        lathe(.765f, .795f, 1.355f, .8f, .5f, .2f, 0, 0, 0, .04f, .03f, .04f, .032f, 0);
        tube(.007f, false, -.30f, .28f, .52f, -.40f, .22f, .20f, -.40f, .22f, -.60f, -.34f, .36f, -1.05f, -.24f, .62f, -1.20f);
        lathe(-.25f, .60f, -1.22f, 0, 1, 0, 0, 0, 0, .038f, .13f, .038f, .135f, .012f, .15f, 0);
        tube(.007f, false, -.25f, .74f, -1.22f, -.26f, .72f, -1.40f, -.22f, .60f, -1.60f);
        end(TANK, FUEL, .66f);

        // electrics: battery, alternator, main fuse box
        box(.56f, .70f, -1.18f, .20f, .18f, .28f, .02f);
        lathe(.52f, .79f, -1.27f, 0, 1, 0, 0, 0, 0, .012f, .02f, .012f, .021f, 0);
        lathe(.60f, .79f, -1.09f, 0, 1, 0, 0, 0, 0, .012f, .02f, .012f, .021f, 0);
        lathe(.22f, .38f, -1.70f, 0, 0, 1, 0, 0, 0, .05f, .015f, .05f, .02f, .078f, .13f, .078f, .15f, .05f, .155f, 0);
        tube(.008f, false, .22f, .44f, -1.58f, .40f, .50f, -1.50f, .52f, .66f, -1.38f, .52f, .81f, -1.27f);
        end(ELECTRICS, POWER, .75f);

        box(.31f, .80f, -1.10f, .19f, .045f, .15f, .012f);
        for (int i = 0; i < 6; i++) box(.24f + i * .028f, .825f, -1.10f, .008f, .012f, .13f, .003f);
        end(ECU, POWER, .95f);

        // brakes at the wheels, ABS block
        for (int s = -1; s <= 1; s += 2) for (int e = 0; e < 2; e++) {
            float z = e == 0 ? Car3DView.WHEEL_ZF : Car3DView.WHEEL_ZR;
            lathe(s * .655f, .316f, z, s, 0, 0, 0, 0, 0, .148f, .006f, .15f, .02f, .15f, .024f, .148f, .026f, .085f, .05f, .08f, .052f, 0);
            box(s * .668f, .316f + .10f, z + (e == 0 ? .075f : -.075f), .07f, .11f, .08f, .02f);
        }
        box(-.50f, .60f, -1.22f, .13f, .12f, .14f, .02f);
        tube(.005f, false, -.50f, .56f, -1.24f, -.56f, .46f, -1.36f, -.62f, .40f, -1.45f);
        tube(.005f, false, -.50f, .56f, -1.20f, -.30f, .30f, -1.05f, .30f, .28f, -1.10f, .55f, .36f, -1.36f, .62f, .40f, -1.45f);
        tube(.005f, false, -.50f, .55f, -1.17f, -.46f, .24f, -.90f, -.46f, .22f, .40f, -.50f, .34f, .95f, -.62f, .40f, 1.12f);
        tube(.005f, false, -.46f, .24f, .60f, -.20f, .24f, .98f, .30f, .26f, .99f, .62f, .40f, 1.12f);
        end(WHEELS, DRIVE, .7f);

        // cabin: dash beam, cluster, steering wheel, airbags
        tube(.022f, false, -.62f, .78f, -.72f, 0, .80f, -.74f, .62f, .78f, -.72f);
        box(-.345f, .93f, -.58f, .30f, .11f, .05f, .03f);
        tube(.013f, true, wheelRing());
        lathe(-.345f, .875f, -.405f, 0, -.37f, -.93f, 0, 0, -.01f, .05f, .03f, .06f, .04f, .02f, .30f, .02f);
        box(.35f, .90f, -.62f, .26f, .07f, .10f, .03f);
        box(0, .52f, -.36f, .10f, .05f, .16f, .015f);
        end(CABIN, NET, .55f);

        // diagnostic socket and the lines behind it
        box(-.42f, .55f, -.62f, .055f, .03f, .035f, .006f);
        tube(.0065f, false, -.42f, .56f, -.64f, -.30f, .62f, -.84f, .05f, .78f, -.98f, .24f, .80f, -1.04f);
        tube(.0065f, false, .24f, .78f, -1.06f, .14f, .60f, -1.06f, .11f, .44f, -1.00f, .10f, .40f, -.86f);
        tube(.0065f, false, -.30f, .62f, -.84f, -.42f, .66f, -1.02f, -.50f, .64f, -1.14f);
        tube(.0065f, false, -.42f, .57f, -.62f, -.40f, .74f, -.62f, -.345f, .88f, -.60f);
        tube(.0065f, false, -.42f, .55f, -.60f, -.60f, .32f, -.40f, -.64f, .28f, .40f, -.60f, .50f, 1.10f, -.58f, .62f, 1.60f);
        box(-.60f, .64f, 1.66f, .10f, .16f, .20f, .02f);
        end(NETWORK, NET, .9f);

    }

    private static float[] wheelRing() {
        float[] p = new float[24 * 3];
        // the wheel leans back: its axis is (0, .37, .93)
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12, c = Math.cos(a) * .182, s = Math.sin(a) * .182;
            p[i * 3] = -.345f + (float) c; p[i * 3 + 1] = .8745f + (float) (s * .93); p[i * 3 + 2] = -.402f - (float) (s * .37);
        }
        return p;
    }

    // ---- solids

    private void end(int zone, int layer, float tone) {
        Part p = new Part(zone, layer, tone);
        p.v = java.util.Arrays.copyOf(buf, n);
        all.add(p);
        n = 0;
    }

    private void put(float x, float y, float z, float a, float b, float c) {
        if (n + 6 > buf.length) buf = java.util.Arrays.copyOf(buf, buf.length * 2);
        buf[n++] = x; buf[n++] = y; buf[n++] = z; buf[n++] = a; buf[n++] = b; buf[n++] = c;
    }

    /** a grid of points and normals, turned into triangles */
    private void skin(float[][] p, int rows, int cols) {
        for (int i = 0; i + 1 < rows; i++) for (int j = 0; j + 1 < cols; j++) {
            float[] a = p[i * cols + j], b = p[i * cols + j + 1], c = p[(i + 1) * cols + j], d = p[(i + 1) * cols + j + 1];
            for (float[] q : new float[][] { a, c, b, b, c, d }) put(q[0], q[1], q[2], q[3], q[4], q[5]);
        }
    }

    /** a box with round edges: a small ball whose eight corners are pulled apart */
    private void box(float cx, float cy, float cz, float w, float h, float l, float r) {
        r = Math.min(r, Math.min(w, Math.min(h, l)) / 2 - 1e-4f);
        float hx = w / 2 - r, hy = h / 2 - r, hz = l / 2 - r;
        int k = 3, rows = 2 * (k + 1), cols = 4 * (k + 1) + 1;
        float[][] p = new float[rows * cols][];
        for (int i = 0; i < rows; i++) {
            boolean up = i > k;
            double la = (up ? (i - k - 1) * 90.0 / k : -90 + i * 90.0 / k) * Math.PI / 180;
            for (int j = 0; j < cols; j++) {
                int q = j / (k + 1) % 4, o = j == cols - 1 ? 0 : j % (k + 1);
                double lo = (q * 90 + o * 90.0 / k) * Math.PI / 180;
                float nx = (float) (Math.cos(la) * Math.cos(lo)), ny = (float) Math.sin(la), nz = (float) (Math.cos(la) * Math.sin(lo));
                p[i * cols + j] = new float[] { cx + (q == 0 || q == 3 ? hx : -hx) + nx * r, cy + (up ? hy : -hy) + ny * r, cz + (q < 2 ? hz : -hz) + nz * r, nx, ny, nz };
            }
        }
        skin(p, rows, cols);
        for (int s = -1; s <= 1; s += 2) {        // top and bottom
            float y = cy + s * h / 2;
            float[][] f = { { cx - hx, cz - hz }, { cx + hx, cz - hz }, { cx - hx, cz + hz }, { cx + hx, cz + hz } };
            for (int i : new int[] { 0, 1, 2, 2, 1, 3 }) put(f[i][0], y, f[i][1], 0, s, 0);
        }
    }

    /** a turned piece: from a point along an axis, then pairs "how far, radius"; every edge is sharp */
    private void lathe(float x, float y, float z, float ax, float ay, float az, float... prof) {
        float[] a = unit(ax, ay, az), u = across(a), w = cross(a, u);
        int cols = 25;
        // the first pair starts the outline; a lone 0 radius closes it at the start
        for (int s = 0; s + 3 < prof.length; s += 2) {
            float t0 = prof[s], r0 = prof[s + 1], t1 = prof[s + 2], r1 = prof[s + 3];
            float dt = t1 - t0, dr = r1 - r0, len = (float) Math.hypot(dt, dr);
            if (len < 1e-6f) continue;
            float nr = dt / len, na = -dr / len;
            float[][] p = new float[2 * cols][];
            for (int i = 0; i < 2; i++) for (int j = 0; j < cols; j++) {
                double g = j * 2 * Math.PI / (cols - 1);
                float c = (float) Math.cos(g), d = (float) Math.sin(g), t = i == 0 ? t0 : t1, r = i == 0 ? r0 : r1;
                float[] o = { u[0] * c + w[0] * d, u[1] * c + w[1] * d, u[2] * c + w[2] * d };
                p[i * cols + j] = new float[] { x + a[0] * t + o[0] * r, y + a[1] * t + o[1] * r, z + a[2] * t + o[2] * r,
                        a[0] * na + o[0] * nr, a[1] * na + o[1] * nr, a[2] * na + o[2] * nr };
            }
            skin(p, 2, cols);
        }
    }

    /** a ring across the car's length */
    private void ring(float x, float y, float z, float radius, float r) {
        float[] p = new float[20 * 3];
        for (int i = 0; i < 20; i++) { double g = i * Math.PI / 10; p[i * 3] = x + (float) Math.cos(g) * radius; p[i * 3 + 1] = y + (float) Math.sin(g) * radius; p[i * 3 + 2] = z; }
        tube(r, true, p);
    }

    /** a pipe through the points, on a smooth curve */
    private void tube(float r, boolean closed, float... pts) {
        int m = pts.length / 3, per = closed ? 2 : 7, segs = closed ? m : m - 1, rows = segs * per + 1, cols = 11;
        float[][] c = new float[rows][];
        for (int i = 0; i < rows; i++) {
            int s = Math.min(i / per, segs - 1);
            float t = (i - s * per) / (float) per;
            c[i] = new float[3];
            for (int k = 0; k < 3; k++) {
                float p1 = pts[at(s, m, closed) * 3 + k], p2 = pts[at(s + 1, m, closed) * 3 + k], p0 = pts[at(s - 1, m, closed) * 3 + k], p3 = pts[at(s + 2, m, closed) * 3 + k];
                c[i][k] = .5f * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (3 * p1 - p0 - 3 * p2 + p3) * t * t * t);
            }
        }
        float[][] p = new float[rows * cols][];
        float[] u = null;
        for (int i = 0; i < rows; i++) {
            float[] q0 = c[i > 0 ? i - 1 : closed ? rows - 2 : 0], q1 = c[i + 1 < rows ? i + 1 : closed ? 1 : i];
            float[] a = unit(q1[0] - q0[0], q1[1] - q0[1], q1[2] - q0[2]);
            if (u == null) u = across(a);
            float d = u[0] * a[0] + u[1] * a[1] + u[2] * a[2];
            u = unit(u[0] - a[0] * d, u[1] - a[1] * d, u[2] - a[2] * d);
            float[] w = cross(a, u);
            for (int j = 0; j < cols; j++) {
                double g = j * 2 * Math.PI / (cols - 1);
                float e = (float) Math.cos(g), f = (float) Math.sin(g);
                float nx = u[0] * e + w[0] * f, ny = u[1] * e + w[1] * f, nz = u[2] * e + w[2] * f;
                p[i * cols + j] = new float[] { c[i][0] + nx * r, c[i][1] + ny * r, c[i][2] + nz * r, nx, ny, nz };
            }
        }
        skin(p, rows, cols);
    }

    private static int at(int i, int m, boolean closed) { return closed ? (i + m) % m : Math.max(0, Math.min(m - 1, i)); }
    private static float[] unit(float x, float y, float z) { float l = (float) Math.sqrt(x * x + y * y + z * z); return l < 1e-9f ? new float[] { 0, 0, 1 } : new float[] { x / l, y / l, z / l }; }
    private static float[] cross(float[] a, float[] b) { return new float[] { a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0] }; }
    private static float[] across(float[] a) { return Math.abs(a[1]) < .9f ? unit(-a[2], 0, a[0]) : unit(0, a[2], -a[1]); }
}
