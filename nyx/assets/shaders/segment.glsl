// A rev counter of the eighties: an arc of bars that light up, behind a fine mesh.
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit, aa = 1.4 / px;
    vec3 c = uBg, on = uHue[0], hot = uHue[1 % uHues];
    // the sheet it is printed on
    c *= 1.0 + (uLight > 0.5 ? 0.05 : 0.6) * (0.5 - p.y) * (uLight > 0.5 ? 1.0 : 0.6);
    vec2 q = p - vec2(1.02, 1.16);
    float r = length(q), a = atan(q.x, -q.y);              // 0 straight up
    float from = -1.22, to = 1.22, n = 46.0, k = (a - from) / (to - from), i = floor(k * n), f = fract(k * n);
    float level = 0.30 + 0.45 * uSpeed + 0.16 * sin(t * 0.55) + 0.07 * sin(t * 1.7 + 1.0) + 0.02 * sin(t * 7.0);
    float rate = i / n, high = 0.13 + 0.17 * rate * rate, inner = 0.70;
    float half_ = 0.36, along = smoothstep(half_ + aa * n / (to - from) / r, half_ - aa * n / (to - from) / r, abs(f - 0.5));
    float up = smoothstep(inner - aa, inner + aa, r) * smoothstep(inner + high + aa, inner + high - aa, r);
    float in_ = step(0.0, k) * step(k, 1.0), bar = along * up * in_, lit = smoothstep(0.0, 0.02, level - rate);
    vec3 col = rate > 0.80 ? hot : on;
    float glow = in_ * exp(-max(0.0, max(inner - r, r - inner - high)) * 16.0) * smoothstep(0.10, -0.02, rate - level);
    if (uLight > 0.5) { c = mix(c, on, 0.055 * bar + bar * lit * 0.62); c = mix(c, c * 0.93, smoothstep(aa, -aa, 0.0) + 0.0); }
    else c += col * (bar * (0.045 + 0.52 * lit) + 0.10 * glow);
    // a second, thinner arc, and its marks
    float rim = smoothstep(2.2 / px + aa, 2.2 / px - aa, abs(r - inner + 0.035)) * in_;
    float mark = in_ * smoothstep(inner - 0.095, inner - 0.093, r) * smoothstep(inner - 0.045, inner - 0.047, r) * smoothstep(1.6 / px + aa, 1.6 / px - aa, abs(fract(k * 8.0 + 0.5) - 0.5) / 8.0 * (to - from) * r);
    c = mix(c, uLight > 0.5 ? on : col, max(rim, mark) * (uLight > 0.5 ? 0.42 : 0.38));
    // figures of the road under it: bars that run past
    for (int j = 0; j < 3; j++) {
        float z = float(j), y = p.y - 0.075 - 0.045 * z, x = p.x * 22.0 + t * (1.0 - 0.22 * z) + z * 7.0, s = floor(x), w = fract(x);
        float b = smoothstep(0.013 + aa, 0.013 - aa, abs(y)) * smoothstep(0.40 + aa * 22.0, 0.40 - aa * 22.0, abs(w - 0.5)), e = step(0.50, hash(vec2(s, z + 2.0)));
        c = uLight > 0.5 ? mix(c, on, b * (0.045 + 0.20 * e)) : c + on * b * (0.030 + 0.13 * e);
    }
    // the mesh before the display
    vec2 m = p * px / 3.0;
    float mesh = 0.5 + 0.5 * cos(m.x * PI * 2.0) * cos(m.y * PI * 2.0);
    return uLight > 0.5 ? c * (0.985 + 0.02 * mesh) : c * (0.80 + 0.34 * mesh);
}
