// Threads of light that run towards one point and past the car: faster and brighter under the pedal, green when it slows and charges.
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit, go = clamp(uPush, 0.0, 1.0), back = clamp(-uPush, 0.0, 1.0);
    bool day = uLight > 0.5;
    vec3 on = mix(uHue[0], uHue[1 % uHues], back), far = uHue[2 % uHues];
    vec2 o = vec2(1.02, 0.44), q = p - o;
    vec3 c = day ? mix(uBg, vec3(1), 0.55 * exp(-dot(q, q) * 3.0)) : uBg + far * 0.060 * exp(-dot(q * vec2(0.7, 1.5), q * vec2(0.7, 1.5)) * 5.0);
    float sum = 0.0, core = 0.0;
    for (int i = 0; i < 18; i++) {
        float k = float(i), h = hash(vec2(k, 2.0)), side = i % 2 == 0 ? 1.0 : -1.0, row = (floor(k / 2.0) + 0.5) / 9.0;
        // each thread leaves the point flat, then opens like the wing of a car
        float x = q.x * side; if (x < 0.004) continue;
        float open_ = (row - 0.42) * 1.55, y = open_ * x * x / (0.30 + x) * 1.55 + 0.012 * sin(x * 5.0 + k + t * 0.21) * x, e = 0.01;
        float x2 = x + e, y2 = open_ * x2 * x2 / (0.30 + x2) * 1.55 + 0.012 * sin(x2 * 5.0 + k + t * 0.21) * x2, sl = (y2 - y) / e;
        float d = abs(q.y - y) * px / sqrt(1.0 + sl * sl), w = 0.35 + 1.15 * x;
        // a pulse runs along it
        float u = fract(log(x + 0.03) * 0.42 - t * 0.16 + h), pulse = pow(u, 4.0) * 1.35 * smoothstep(1.0, 0.90, u), base = 0.13 + 0.10 * h;
        float a = (base + (0.62 + 0.55 * go + 0.25 * back) * pulse) * smoothstep(0.0, 0.16, x);
        core += a * smoothstep(w + 0.9, w - 0.5, d); sum += a * exp(-d / (5.0 + 13.0 * x)) * 0.20 * (0.35 + pulse);
    }
    core = min(core, 1.0);
    if (day) { c = mix(c, on, clamp(core * 0.62 + sum * 0.40, 0.0, 0.85)); return c; }
    c += on * (sum * 0.75 + core * 0.34) + mix(on, vec3(1), 0.55) * core * core * 0.42;
    // the point itself
    c += mix(on, vec3(1), 0.4) * 0.16 * exp(-abs(q.y) * 90.0) * exp(-abs(q.x) * 4.5) * (0.8 + go);
    return c / (1.0 + 0.20 * c);
}
