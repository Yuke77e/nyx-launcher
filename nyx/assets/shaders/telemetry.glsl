// The screens of the pit wall: four traces of a lap that go by, the three sectors above them.
float trace(float x, int k) {
    float a = noise(vec2(x * 1.1, float(k) * 7.3 + 1.0)), b = noise(vec2(x * 3.1, float(k) * 3.9 + 20.0));
    if (k == 0) return clamp(0.52 + 0.62 * a + 0.20 * b, 0.04, 0.98);                         // the speed
    if (k == 1) return smoothstep(-0.16, 0.10, a + 0.35 * b) * 0.92 + 0.04;                   // the throttle: open or shut
    if (k == 2) return smoothstep(0.10, 0.34, -a - 0.20 * b) * (0.72 + 0.25 * b) + 0.03;      // the brake
    return (floor(clamp(0.5 + 0.7 * a, 0.0, 0.99) * 6.0) + 0.7) / 6.6;                        // the gear, in steps
}
vec3 scene(vec2 p) {
    float t = uTime * 0.16, px = uSize.y / uUnit, aa = 1.3 / px;
    bool day = uLight > 0.5;
    vec3 ink = uHue[3 % uHues], c = uBg;
    float x = p.x * 2.4 + t;
    // the grid runs with them
    float gx = abs(fract(x * 2.0 + 0.5) - 0.5) / 2.0 / 2.4, gy = abs(fract(p.y * 16.0 + 0.5) - 0.5) / 16.0;
    float grid = max(smoothstep(0.7 / px + aa, 0.0, gx), smoothstep(0.7 / px + aa, 0.0, gy));
    c = mix(c, ink, grid * (day ? 0.10 : 0.085));
    for (int k = 0; k < 4; k++) {
        float top = 0.085 + 0.235 * float(k), high = 0.185, v = trace(x, k), e = 0.004, s = k == 3 ? 0.0 : (trace(x + e, k) - trace(x - e, k)) / (2.0 * e) * 2.4 * high;
        float y = top + high * (1.0 - v), d = abs(p.y - y) / sqrt(1.0 + min(s * s, 400.0));
        vec3 col = k == 3 ? ink : uHue[k % uHues];
        float in_ = smoothstep(top - 0.02, top, p.y) * smoothstep(top + high + 0.004, top + high, p.y);
        float under = smoothstep(y - aa, y + aa, p.y) * in_;
        float stroke = smoothstep(1.5 / px + aa, 1.5 / px - aa * 0.4, d);
        // a change of gear is a line straight up
        if (k == 3) { float before = trace(x - 0.0034, k); stroke = max(stroke, step(0.01, abs(before - v)) * step(min(y, top + high * (1.0 - before)), p.y) * step(p.y, max(y, top + high * (1.0 - before)))); }
        if (day) { c = mix(c, col, under * 0.085); c = mix(c, col, stroke * 0.72); }
        else { c += col * under * (0.085 * (1.0 - (p.y - y) / high)); c += col * (stroke * 0.60 + 0.12 * exp(-d * 90.0)); }
        // where it stands
        c = mix(c, ink, smoothstep(0.7 / px + aa, 0.0, abs(p.y - top - high - 0.006)) * 0.26);
    }
    // sectors: best of all, best of one's own, slower
    float lap = x * 0.21, sec = floor(lap * 3.0), h = hash(vec2(sec, 4.0)), f = fract(lap * 3.0);
    vec3 col = h < 0.34 ? uHue[0] : h < 0.70 ? uHue[1 % uHues] : uHue[2 % uHues];
    float strip = smoothstep(0.030, 0.030 - aa, p.y) * smoothstep(0.014, 0.014 + aa, p.y) * smoothstep(0.0, 0.006, f) * smoothstep(1.0, 0.994, f);
    c = mix(c, col, strip * (day ? 0.85 : 0.80));
    // the line where it is being written, on the right
    float now = abs(p.x - 1.655);
    c = day ? mix(c, ink, smoothstep(1.0 / px + aa, 0.0, now) * 0.45) : c + ink * (smoothstep(1.0 / px + aa, 0.0, now) * 0.34 + 0.035 * exp(-now * 26.0));
    float dim = p.x > 1.655 ? 0.45 : 1.0;
    return mix(uBg, c, dim);
}
