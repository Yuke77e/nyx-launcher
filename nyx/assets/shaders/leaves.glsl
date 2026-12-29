// Late sun through a window on a sheet of paper, the shadow of a branch moving over it.
float leaf(vec2 p, float len, float soft) {      // a leaf lying along x, its foot at the origin
    p.x -= len * 0.5;
    float r = len * 0.72, d = length(vec2(p.x, abs(p.y) + r - len * 0.21)) - r;
    return smoothstep(soft, -soft, d);
}
float branch(vec2 p, vec2 root, float a, float len, float t, float k, float soft) {
    p -= root;
    float sway = 0.030 * sin(t * 0.42 + k * 2.0) + 0.018 * sin(t * 0.93 + k);
    p = turn(-(a + sway)) * p;
    p.y += 0.26 * p.x * p.x;
    float s = smoothstep(soft, -soft, abs(p.y) - 0.004) * smoothstep(-soft, soft, p.x) * smoothstep(len + soft, len - soft, p.x);
    for (int i = 0; i < 9; i++) {
        float f = float(i), side = mod(f, 2.0) * 2.0 - 1.0, x = len * (0.12 + 0.103 * f);
        vec2 q = turn(-side * (0.85 - 0.045 * f + 0.10 * sin(t * 0.7 + f * 1.7 + k))) * (p - vec2(x, 0.0));
        s = max(s, leaf(q, 0.19 * (1.0 - 0.05 * f) * (0.85 + 0.3 * hash(vec2(f, k))), soft));
    }
    return s;
}
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit;
    float shade = branch(p, vec2(1.95, -0.12), 2.62, 1.15, t, 1.0, 0.016);
    shade = max(shade, 0.80 * branch(p, vec2(1.42, -0.20), 2.10, 0.95, t, 2.4, 0.030));
    shade = max(shade, 0.62 * branch(p, vec2(-0.12, 1.16), -0.62, 1.05, t, 4.1, 0.045));
    shade = max(shade, 0.72 * branch(p, vec2(0.36, -0.16), 0.95, 0.92, t, 5.3, 0.022));
    // the window: panes of light, slanting
    vec2 q = turn(-0.30) * (p - vec2(0.86, 0.5));
    q.x += q.y * 0.18;
    vec2 pane = abs(vec2(mod(q.x + 0.36, 0.72) - 0.36, mod(q.y + 0.31, 0.62) - 0.31));
    float bars = 0.72 * max(smoothstep(0.322, 0.356, pane.x), smoothstep(0.272, 0.306, pane.y));
    float sun = (1.0 - min(bars, 1.0)) * smoothstep(1.25, 0.70, length(q * vec2(0.80, 1.25)) + 0.28);
    float light = sun * (1.0 - shade * 0.86);
    float fibre = noise(p * px * 0.33) * 0.5 + noise(p * px * vec2(0.09, 0.55)) * 0.35 + noise(p * px * vec2(0.5, 0.08) + 9.0) * 0.35;
    vec3 warm = uHue[0], dark = uHue[1];
    if (uLight > 0.5) return mix(uBg * (1.0 - 0.13 * (1.0 - light)) , warm, 0.62 * light) - dark * 0.10 * shade * (1.0 - light) + fibre * 0.013;
    return uBg * (1.0 + fibre * 0.22) + warm * (0.185 + 0.03 * fibre) * light * light + warm * 0.022;
}
