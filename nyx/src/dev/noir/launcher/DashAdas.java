package dev.noir.launcher;

import java.util.ArrayList;
import java.util.List;

/** Follows what the camera sees from picture to picture and decides when to warn. No Android in here. */
final class DashAdas {
    static final int NONE = 0, CRASH = 1, PERSON = 2, GAP = 3, LANE_LEFT = 4, LANE_RIGHT = 5, GO = 6;

    static final class Setup {
        /** where the road vanishes, fractions of the picture */
        float horizon = .5f, vanish = .5f;
        /** metres above the road; horizontal angle seen, degrees; metres from the lens to the front bumper */
        float height = 1.3f, angle = 110, nose = 1.8f, bonnet = .9f;
        /** our car's width, and how far the camera sits right of its middle, metres */
        float width = 1.73f, offset = 0;
        /** seconds */
        float crash = 2.4f, gap = .9f;
        /** km/h under which each alert keeps quiet */
        int crashFrom = 15, gapFrom = 50, laneFrom = 60;
        boolean crashOn = true, personOn = true, gapOn = true, laneOn = true, goOn = true;
        /** let the vehicles ahead correct the horizon line */
        boolean autoHorizon = true;
    }

    private static final class Track {
        int id, seen, missed;
        DashBox b;
        final float[] t = new float[24], w = new float[24];
        int n, hot;
        /** how long ago the growth was that of the middle of the window, seconds */
        float lag;
        float d = -1;
        /** the width of this vehicle in metres, measured while it was close; 0 until then */
        float real;
        /** how often it has had its say on the horizon: one vehicle followed for an hour must not decide alone */
        int votes;

        float dist(float now) { return d = d < 0 ? now : d + .35f * (now - d); }

        void add(float at, float width) {
            if (n == t.length) { System.arraycopy(t, 1, t, 0, n - 1); System.arraycopy(w, 1, w, 0, n - 1); n--; }
            t[n] = at; w[n++] = (float) Math.log(width);
        }

        /** growth of the log width per second over the last 1.2 s: 1 / time to contact */
        float growth() {
            lag = 0;
            float now = t[n - 1], st = 0, sw = 0;
            int k = 0;
            // a slow unit gives few pictures: look further back until there are enough of them
            for (int i = n - 1; i >= 0 && (now - t[i] <= 1.2f || k < 5 && now - t[i] <= 2.2f); i--) { st += t[i] - now; sw += w[i]; k++; }
            if (k < 5 || now - t[n - k] < .5f) return 0;
            st /= k; sw /= k;
            float a = 0, b = 0, e = 0;
            for (int i = n - k; i < n; i++) { float d = t[i] - now - st; a += d * (w[i] - sw); b += d * d; }
            float g = a / b;
            for (int i = n - k; i < n; i++) { float d = w[i] - sw - g * (t[i] - now - st); e += d * d; }
            // a wobbling box is not an approach: keep the low end of the estimate
            float err = (float) Math.sqrt(e / Math.max(1, k - 2) / b);
            lag = -st;
            return Math.max(0, g - err);
        }
    }

    private final List<Track> tracks = new ArrayList<Track>();
    final DashLane lane = new DashLane();
    private int next = 1;
    private float gapSince = -1, stopSince = -1, stopDist = -1, stopWidth;
    private int stopId, laneSide, laneHeld;
    private final float[] lastAlert = new float[7];

    /** what the vehicles taught about the horizon: added to the user's line, fraction of the height */
    float tilt;
    private static final float TILT = .05f;

    /** the horizon to read this picture with */
    float horizon(Setup s) { return s.horizon + (s.autoHorizon ? tilt : 0); }

    /** for the drawing */
    List<DashBox> boxes = new ArrayList<DashBox>();
    DashBox lead;
    /** seconds behind the car ahead, or -1 */
    float headway = -1;

    DashAdas() { reset(); }

    void reset() {
        tracks.clear();
        lane.reset();
        boxes = new ArrayList<DashBox>();
        lead = null;
        headway = -1;
        gapSince = stopSince = stopDist = -1;
        laneSide = 0;
        java.util.Arrays.fill(lastAlert, -1000);
    }

    /** Distance to the bottom edge of a box, flat road, in metres from the bumper. */
    static float distance(DashBox b, Setup s, float aspect) { return distance(b, s, s.horizon, aspect); }

    private static float distance(DashBox b, Setup s, float horizon, float aspect) {
        float down = (b.y1 - horizon) * aspect;        // in picture widths
        if (down < .004f) return -1;
        return Math.max(.3f, s.height * focal(s) / down - s.nose);
    }

    /** Something that lives wholly down by the bonnet is our own car, not one ahead: those reach up to near the horizon. */
    static boolean own(DashBox b, Setup s) {
        return b.y1 > s.bonnet - .03f && b.y0 > s.horizon + .5f * (s.bonnet - s.horizon);
    }

    /** usual width of a vehicle seen from behind, metres; 0 for those whose width says nothing */
    private static float usual(int kind) { return kind == DashBox.CAR ? 1.8f : kind == DashBox.BUS || kind == DashBox.TRUCK ? 2.5f : 0; }

    /** a whole vehicle seen from behind, roughly in front: only then does the width of its box mean its width */
    private static boolean square(DashBox b, Setup s, float vx, float aspect) {
        float w = b.x1 - b.x0;
        return usual(b.kind) > 0 && b.x0 > .01f && b.x1 < .99f && b.y1 < s.bonnet - .02f && w > .02f
                && Math.abs((b.x0 + b.x1) / 2 - vx) < .12f + w / 4 && (b.y1 - b.y0) * aspect > .55f * w;
    }

    /** Each vehicle of known width says where the horizon is: the running middle of what they say. */
    private void level(Setup s, float vx, float aspect) {
        for (Track k : tracks) {
            DashBox b = k.b;
            float w = b.x1 - b.x0;
            if (k.missed > 0 || k.seen < 5 || k.votes >= 40 || !square(b, s, vx, aspect) || w > .2f) continue;
            float says = b.y1 - s.height / usual(b.kind) * w / aspect - s.horizon;
            if (Math.abs(says) > 3 * TILT) continue;
            k.votes++;
            tilt = Math.max(-TILT, Math.min(TILT, tilt + Math.signum(says - tilt) * .0005f));
        }
    }

    /** Ground and width together, each by how far it can be trusted: far off, a hair of horizon moves the ground figure a lot. */
    private float range(Track k, Setup s, float vx, float aspect) {
        DashBox b = k.b;
        float hz = horizon(s), g = distance(b, s, hz, aspect);
        if (!b.vehicle() || !square(b, s, vx, aspect)) return g;
        float w = b.x1 - b.x0, f = focal(s), down = (b.y1 - hz) * aspect;
        float rg = g < 0 ? 100 : .004f / Math.max(.001f, down);       // relative error of the ground figure
        if (rg < .07f && k.seen >= 4) {
            float real = Math.max(1.4f, Math.min(2.7f, w * s.height / down));
            k.real = k.real == 0 ? real : k.real + .15f * (real - k.real);
        }
        float byWidth = f * (k.real > 0 ? k.real : usual(b.kind)) / w, rw = k.real > 0 ? .1f : .2f;
        if (g < 0) return Math.max(.3f, byWidth - s.nose);
        float a = 1 / (rg * rg), c = 1 / (rw * rw);
        return Math.max(.3f, (a + c) / (a / (g + s.nose) + c / byWidth) - s.nose);
    }

    /** focal length in picture widths */
    static float focal(Setup s) { return .5f / (float) Math.tan(Math.toRadians(s.angle / 2)); }

    /** One analysed picture. t in seconds, kmh -1 when unknown. Returns the alert to give, or NONE. */
    int step(List<DashBox> found, Setup s, float aspect, float t, float kmh) {
        List<DashBox> ahead = new ArrayList<DashBox>();
        for (DashBox b : found) if (!own(b, s)) ahead.add(b);
        match(ahead, t);
        float vx = lane.vanish == 0 ? s.vanish : lane.vanish;
        if (s.autoHorizon) level(s, vx, aspect);
        List<DashBox> show = new ArrayList<DashBox>();
        DashBox near = null;
        Track lt = null;
        int alert = NONE;
        for (Track k : tracks) {
            DashBox b = k.b;
            b.id = k.id;
            b.age = k.seen;
            if (k.seen < 3 || k.missed > 2) continue;
            show.add(b);
            float d = range(k, s, vx, aspect);
            // the box bottom jumps a little: ease the figure shown
            b.dist = d < 0 ? -1 : k.dist(d);
            if (d < 0) continue;
            float mpw = (b.dist + s.nose) / focal(s);       // metres per picture width, that far
            float half = (b.x1 - b.x0) / 2, side = ((b.x0 + b.x1) / 2 - vx) * mpw + s.offset;   // from the middle of the car
            float wide = half * mpw;
            float l = -1.7f, r = 1.7f;
            if (!Float.isNaN(lane.left)) l = Math.max(-2.2f, lane.left + s.offset);
            if (!Float.isNaN(lane.right)) r = Math.min(2.2f, lane.right + s.offset);
            // in a bend our lane moves over with the distance; not guessed further than the camera can tell
            float z = Math.min(25, b.dist + s.nose), bend = lane.curve * z * z / 2;
            l += bend; r += bend;
            // far away a small error at the horizon moves things sideways a lot: vehicles need their middle in our lane
            b.ahead = b.vehicle() ? side > l && side < r : side + wide > bend - 1.1f && side - wide < bend + 1.1f;
            float g = k.growth();
            b.ttc = g > .02f ? Math.max(.1f, 1 / g - k.lag) : Float.POSITIVE_INFINITY;
            if (b.ahead && b.vehicle() && (near == null || b.y1 > near.y1)) { near = b; lt = k; }
            boolean moving = kmh >= s.crashFrom;
            boolean hit = b.ahead && moving && b.x0 > .004f && b.x1 < .996f && b.ttc < s.crash
                    && b.dist > 0 && b.dist < Math.max(8, kmh / 3.6f * s.crash * 1.5f);
            // someone on the road, reached within that time at our speed
            if (!b.vehicle() && b.ahead && moving && b.dist > 0 && b.dist < kmh / 3.6f * s.crash) hit = true;
            k.hot = hit ? k.hot + 1 : 0;
            b.danger = k.hot >= 2;
            if (b.danger && b.vehicle() && s.crashOn && due(CRASH, t, 3)) alert = CRASH;
            if (b.danger && !b.vehicle() && s.personOn && alert == NONE && due(PERSON, t, 4)) alert = PERSON;
        }
        boxes = show;
        lead = near;
        headway = near != null && near.dist > 0 && kmh >= 15 ? near.dist / (kmh / 3.6f) : -1;

        if (headway >= 0 && headway < s.gap && kmh >= s.gapFrom) {
            if (gapSince < 0) gapSince = t;
            if (s.gapOn && alert == NONE && t - gapSince > 1.5f && due(GAP, t, 12)) alert = GAP;
        } else gapSince = -1;

        int side = 0;
        float half = s.width / 2 + .015f;
        if (kmh >= s.laneFrom) {
            if (lane.leftFresh && lane.left + s.offset > -half) side = -1;
            else if (lane.rightFresh && lane.right + s.offset < half) side = 1;
        }
        // three pictures in a row: a single misread line is not a drift
        laneHeld = side != 0 && side == laneSide ? laneHeld + 1 : side != 0 ? 1 : 0;
        laneSide = side;
        if (laneHeld == 3 && s.laneOn && alert == NONE && due(side < 0 ? LANE_LEFT : LANE_RIGHT, t, 4))
            alert = side < 0 ? LANE_LEFT : LANE_RIGHT;

        go(s, t, kmh, near, lt);
        if (left && s.goOn && alert == NONE && due(GO, t, 10)) alert = GO;
        if (alert != NONE) lastAlert[alert] = t;
        return alert;
    }

    private boolean left;

    /** We stand still behind a car, and it drives off. */
    private void go(Setup s, float t, float kmh, DashBox near, Track k) {
        left = false;
        if (kmh < 0 || kmh > 3) { stopSince = -1; return; }
        if (near != null && near.dist >= 0 && near.dist < 12 && (stopSince < 0 || k.id != stopId && t - stopSince < 3)) {
            stopSince = t; stopId = k.id; stopDist = near.dist; stopWidth = near.x1 - near.x0;
            return;
        }
        if (stopSince < 0 || t - stopSince < 3) return;
        for (Track o : tracks) if (o.id == stopId) {
            float w = o.b.x1 - o.b.x0;
            if (o.missed == 0 && w < stopWidth * .7f && o.b.dist > stopDist + 2) { left = true; stopSince = -1; }
            return;
        }
    }

    private boolean due(int kind, float t, float every) { return t - lastAlert[kind] > every; }

    private void match(List<DashBox> found, float t) {
        List<DashBox> rest = new ArrayList<DashBox>(found);
        for (Track k : tracks) k.missed++;
        while (true) {
            float best = .25f;
            Track bk = null;
            DashBox bb = null;
            for (Track k : tracks) {
                if (k.missed == 0) continue;
                for (DashBox b : rest) {
                    if (b.vehicle() != k.b.vehicle()) continue;
                    float v = b.iou(k.b);
                    if (v > best) { best = v; bk = k; bb = b; }
                }
            }
            if (bk == null) break;
            rest.remove(bb);
            // ease the box, a new kind only when it is surer
            float a = .6f;
            bb.x0 = bk.b.x0 + a * (bb.x0 - bk.b.x0); bb.x1 = bk.b.x1 + a * (bb.x1 - bk.b.x1);
            bb.y0 = bk.b.y0 + a * (bb.y0 - bk.b.y0); bb.y1 = bk.b.y1 + a * (bb.y1 - bk.b.y1);
            if (bb.score < bk.b.score) bb.kind = bk.b.kind;
            bk.b = bb;
            bk.missed = 0;
            bk.seen++;
            bk.add(t, bb.x1 - bb.x0);
        }
        for (int i = tracks.size() - 1; i >= 0; i--) if (tracks.get(i).missed > 5 || tracks.get(i).missed > 0 && tracks.get(i).seen < 3) tracks.remove(i);
        for (DashBox b : rest) {
            Track k = new Track();
            k.id = next++;
            k.b = b;
            k.seen = 1;
            k.add(t, b.x1 - b.x0);
            tracks.add(k);
        }
    }
}
