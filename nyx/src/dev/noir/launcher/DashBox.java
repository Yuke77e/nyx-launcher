package dev.noir.launcher;

/** Something seen in the picture; positions are fractions of its width and height. */
final class DashBox {
    static final int PERSON = 0, BIKE = 1, CAR = 2, MOTO = 3, BUS = 5, TRUCK = 7;
    float x0, y0, x1, y1, score;
    int kind;

    // filled by the tracker
    int id, age;
    /** metres to our bumper, or -1; seconds before contact at the present closing speed, or infinity */
    float dist = -1, ttc = Float.POSITIVE_INFINITY;
    boolean ahead, danger;

    boolean vehicle() { return kind == CAR || kind == MOTO || kind == BUS || kind == TRUCK; }

    float iou(DashBox o) {
        float w = Math.min(x1, o.x1) - Math.max(x0, o.x0), h = Math.min(y1, o.y1) - Math.max(y0, o.y0);
        if (w <= 0 || h <= 0) return 0;
        float i = w * h;
        return i / ((x1 - x0) * (y1 - y0) + (o.x1 - o.x0) * (o.y1 - o.y0) - i);
    }
}
