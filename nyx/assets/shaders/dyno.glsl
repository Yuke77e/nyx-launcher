// A run on the rollers: power and torque against the engine speed, earlier runs behind them, a point that follows.
float power(float x) { float a = smoothstep(-0.12, 0.72, x); return a * (0.93 - 1.35 * pow(max(0.0, x - 0.76), 1.6)) * (0.86 + 0.14 * x); }
float torque(float x) { return 0.90 * smoothstep(-0.05, 0.24, x) * (1.0 - 0.62 * pow(max(0.0, x - 0.40), 1.45)) - 0.02 * sin(x * 21.0) * smoothstep(0.2, 0.4, x); }
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit, aa = 1.3 / px;
    bool day = uLight > 0.5;
    vec3 red = uHue[0], blue = uHue[1 % uHues], ink = uHue[2 % uHues], c = uBg;
    float L = 0.135, R = 1.74, B = 0.835, T = 0.07;
    vec2 q = vec2((p.x - L) / (R - L), (B - p.y) / (B - T));
    float in_ = step(0.0, q.x) * step(q.x, 1.0) * step(0.0, q.y) * step(q.y, 1.0);
    // paper
    float fx = abs(fract(q.x * 45.0 + 0.5) - 0.5) / 45.0 * (R - L), fy = abs(fract(q.y * 25.0 + 0.5) - 0.5) / 25.0 * (B - T), bx = abs(fract(q.x * 9.0 + 0.5) - 0.5) / 9.0 * (R - L), by = abs(fract(q.y * 5.0 + 0.5) - 0.5) / 5.0 * (B - T);
    float fine_ = max(smoothstep(0.5 / px + aa, 0.0, fx), smoothstep(0.5 / px + aa, 0.0, fy)), bold = max(smoothstep(0.7 / px + aa, 0.0, bx), smoothstep(0.7 / px + aa, 0.0, by));
    c = mix(c, ink, in_ * max(fine_ * (day ? 0.070 : 0.045), bold * (day ? 0.17 : 0.125)));
    // the runs before, then this one
    float sweep = 0.5 - 0.5 * cos(t * 0.19), e = 0.003;
    for (int i = 3; i >= 0; i--) for (int k = 0; k < 2; k++) {
        float s = 1.0 - 0.075 * float(i) - 0.02 * hash(vec2(float(i), float(k))), v = (k == 0 ? power(q.x) : torque(q.x)) * s, dv = k == 0 ? power(q.x + e) - power(q.x - e) : torque(q.x + e) - torque(q.x - e);
        float slope = dv * s / (2.0 * e) * (B - T) / (R - L), d = abs(q.y - v) * (B - T) / sqrt(1.0 + slope * slope);
        vec3 col = k == 0 ? red : blue;
        float w = i == 0 ? 1.7 : 0.8, a = i == 0 ? (day ? 0.80 : 0.72) : 0.20 - 0.035 * float(i), line = smoothstep(w / px + aa, w / px - aa * 0.4, d) * in_;
        if (i == 0) {
            float done = smoothstep(sweep + 0.001, sweep - 0.001, q.x);
            float under = step(q.y, v) * in_ * done;
            c = day ? mix(c, col, under * 0.055) : c + col * under * 0.040 * (0.4 + q.y);
            c = day ? mix(c, col, line * mix(0.26, a, done)) : c + col * (line * mix(0.16, a, done) + 0.10 * done * in_ * exp(-d * 80.0));
            vec2 o = vec2((q.x - sweep) * (R - L), (q.y - (k == 0 ? power(sweep) : torque(sweep)) * s) * (B - T)); float dot_ = length(o);
            c = mix(c, col, smoothstep(0.0095 + aa, 0.0095 - aa, dot_)); c = mix(c, day ? vec3(1) : uBg, smoothstep(0.0045 + aa, 0.0045 - aa, dot_));
            if (!day) c += col * 0.22 * exp(-dot_ * 42.0);
        } else c = mix(c, col, line * a);
    }
    float at = abs(q.x - sweep) * (R - L);
    c = mix(c, ink, smoothstep(0.6 / px + aa, 0.0, at) * in_ * 0.28 * step(0.42, fract(p.y * 42.0)));
    // the axes and their marks
    float ax = smoothstep(1.4 / px + aa, 0.0, abs(p.x - L)) * step(T, p.y) * step(p.y, B), ay = smoothstep(1.4 / px + aa, 0.0, abs(p.y - B)) * step(L, p.x) * step(p.x, R);
    float mk = smoothstep(1.0 / px + aa, 0.0, bx) * step(B, p.y) * step(p.y, B + 0.014) * step(-0.002, q.x) * step(q.x, 1.002);
    c = mix(c, ink, max(max(ax, ay), mk) * (day ? 0.62 : 0.50));
    // the rollers turn under it
    if (p.y > 0.888) {
        float y = (p.y - 0.888) / 0.112, bend = asin(clamp(y * 2.0 - 1.0, -1.0, 1.0)) / PI, sh = sqrt(max(0.0, 1.0 - pow(y * 2.0 - 1.0, 2.0)));
        float seg = p.x * 1.5, gap = smoothstep(0.010, 0.016, abs(fract(seg + 0.13) - 0.5) < 0.485 ? 1.0 : 0.0);
        float knurl = 0.5 + 0.5 * sin((bend * 9.0 + t * (0.5 + 2.4 * sweep)) * PI * 2.0 + sin(p.x * 330.0) * 0.5);
        vec3 steel = day ? mix(uBg, ink, 0.16 + 0.12 * knurl) * (0.80 + 0.24 * sh) : ink * (0.030 + 0.060 * knurl + 0.05 * pow(sh, 4.0)) * (0.35 + 0.65 * sh);
        c = mix(uBg * (day ? 0.92 : 0.6), steel, gap);
    }
    return c;
}
