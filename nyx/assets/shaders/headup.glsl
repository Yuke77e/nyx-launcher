// A head-up display with nothing behind: a horizon, the way ahead, thin lines of light.
float stroke(float d, float w) { return smoothstep(w + 1.0, w - 0.2, d); }
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit;
    vec3 on = uHue[0], c = uBg;
    float bank = 0.035 * sin(t * 0.11), pitch = 0.012 * sin(t * 0.17);
    vec2 o = vec2(1.02, 0.46), q = turn(bank) * (p - o) - vec2(0, pitch);
    vec2 u = q * px;
    float a = 0.0, soft = 0.0;
    // the horizon, open in its middle
    float open_ = smoothstep(58.0, 62.0, abs(u.x));
    a += 0.75 * stroke(abs(u.y), 0.7) * open_ * smoothstep(900.0, 300.0, abs(u.x));
    // steps above and under it
    for (int i = 1; i < 5; i++) {
        float d = float(i) * 62.0, long_ = i % 2 == 0 ? 92.0 : 58.0, e = abs(u.x);
        float on1 = smoothstep(long_, long_ - 1.5, e) * smoothstep(30.0, 31.5, e), dashed = on1 * step(0.36, fract(e / 16.0));
        a += 0.38 * stroke(abs(u.y + d), 0.6) * on1 + 0.30 * stroke(abs(u.y - d), 0.6) * dashed;
        a += 0.38 * stroke(abs(e - long_), 0.6) * step(-d, u.y) * step(u.y, -d + 9.0);
    }
    // the way ahead: chevrons coming nearer
    if (q.y > 0.015) {
        float z = 0.085 / q.y, x = (q.x - 0.035 * z * z * sin(t * 0.06)) * z * 9.0, far = smoothstep(4.6, 0.8, z);
        float w = 60.0 * q.y / 0.085 * 0.1;
        a += 0.55 * far * stroke(abs(abs(x) - 1.0) / (z * 9.0) * px, 0.8);
        float v = fract(z * 1.6 + abs(x) * 0.32 + t * 0.30);
        a += 0.42 * far * step(abs(x), 0.86) * smoothstep(0.80, 0.84, v) * smoothstep(1.0, 0.96, v);
    }
    // arcs around, a mark running on one of them
    float r = length(u), ang = atan(u.y, u.x);
    a += 0.40 * stroke(abs(r - 318.0), 0.6) * smoothstep(0.62, 0.60, abs(ang)) + 0.40 * stroke(abs(r - 318.0), 0.6) * smoothstep(0.62, 0.60, PI - abs(ang));
    float tick = abs(fract(ang * 22.0 + 0.5) - 0.5) / 22.0 * r;
    a += 0.42 * stroke(tick, 0.6) * step(318.0, r) * step(r, 330.0) * (step(abs(ang), 0.61) + step(PI - abs(ang), 0.61));
    float at = 0.45 * sin(t * 0.33);
    a += 0.9 * stroke(abs(ang - at) * r, 1.4) * step(300.0, r) * step(r, 318.0);
    // what the glass gives back a little lower, and the glow
    soft = 0.05 * exp(-abs(u.y) / 26.0) * smoothstep(900.0, 0.0, abs(u.x)) + 0.05 * exp(-abs(r - 318.0) / 20.0) * (step(abs(ang), 0.75) + step(PI - abs(ang), 0.75));
    a = min(a, 1.0);
    float dim = 0.92 + 0.08 * sin(t * 0.7);
    if (uLight > 0.5) return mix(c, on, (a * 0.60 + soft * 0.7) * dim);
    return c + on * (a * 0.52 + soft) * dim;
}
