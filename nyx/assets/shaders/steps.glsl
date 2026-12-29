// A drum machine: wood at both ends, printed lines, knobs, columns of small lamps, sixteen keys in four colours; it runs while music plays.
float block(vec2 q, vec2 h, float r) { vec2 d = abs(q) - h + r; return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - r; }
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit, aa = 1.2 / px, play = clamp(uPush, 0.0, 1.0), W = uSize.x / uSize.y;
    bool day = uLight > 0.5;
    vec3 led = uHue[4 % uHues], silk = uHue[3 % uHues], print = day ? vec3(0.17, 0.15, 0.13) : silk;
    vec3 c = uBg * (1.0 + (day ? 0.020 : 0.10) * noise(p * 260.0)) * (day ? 1.0 : 1.10 - 0.25 * p.y);
    float L = 0.110, R = W - 0.055, cell = (R - L) / 16.0, k = (p.x - L) / cell, i = floor(k), beat = t * 5.2, now = floor(mod(beat, 16.0));
    float in_ = step(0.0, k) * step(k, 16.0);
    float grp = floor(i / 4.0), slot = (fract(k) - 0.5) * cell;
    vec3 key = uHue[int(clamp(grp, 0.0, 3.0)) % uHues];
    // the bed the keys lie in
    float bed = smoothstep(0.445, 0.448, p.y) * smoothstep(0.952, 0.949, p.y);
    c = mix(c, day ? uBg * 0.86 : uBg * 0.52, bed);
    c += (day ? -0.10 : 0.09) * print * smoothstep(1.2 / px, 0.0, abs(p.y - 0.4465));
    // knobs, one over each pair of keys
    float j = floor(k / 2.0); vec2 q = vec2((fract(k / 2.0) - 0.5) * cell * 2.0, p.y - 0.235);
    float d = length(q), a = atan(q.x, -q.y), turn_ = -2.2 + 4.4 * hash(vec2(j, 3.0)) + 0.22 * sin(t * 0.17 + j * 1.9);
    if (in_ > 0.5) {
        float mk = abs(fract(a / 4.7124 * 10.0 + 0.5) - 0.5) / 10.0 * 4.7124 * d;
        c = mix(c, print, 0.62 * smoothstep(0.9 / px + aa, 0.0, mk) * step(abs(a), 2.40) * smoothstep(0.070, 0.072, d) * smoothstep(0.084, 0.082, d));
        c *= 1.0 - (day ? 0.25 : 0.50) * smoothstep(0.080, 0.045, length(q - vec2(0.004, 0.012)));
        float knurl = 0.5 + 0.5 * cos(a * 42.0), body = smoothstep(0.060 + aa, 0.060 - aa, d), cap = smoothstep(0.044 + aa, 0.044 - aa, d);
        vec3 skirt = (day ? vec3(0.20, 0.19, 0.18) : vec3(0.075, 0.070, 0.066)) * (0.75 + 0.45 * knurl) * (1.15 - q.y * 7.0), top = (day ? vec3(0.27, 0.26, 0.25) : vec3(0.115, 0.108, 0.102)) * (1.10 - q.y * 8.0);
        c = mix(c, skirt, body); c = mix(c, top, cap);
        vec2 e = turn(turn_) * q;
        c = mix(c, silk, smoothstep(0.0030 + aa, 0.0030 - aa, abs(e.x)) * step(e.y, -0.010) * step(-0.056, e.y));
    }
    // printed brackets round each group of four
    float gx = (fract(k / 4.0) - 0.5) * cell * 4.0, half_ = cell * 2.0 - 0.010, br = smoothstep(0.7 / px + aa, 0.0, abs(p.y - 0.368)) * step(abs(gx), half_);
    br = max(br, smoothstep(0.7 / px + aa, 0.0, abs(abs(gx) - half_)) * step(0.352, p.y) * step(p.y, 0.368));
    c = mix(c, print, br * in_ * 0.55);
    // small lamps over each key: how loud that step is
    float lamps = (p.y - 0.482) / 0.0305, row = floor(lamps);
    if (in_ > 0.5 && row >= 0.0 && row < 8.0) {
        vec2 z = vec2(slot, (fract(lamps) - 0.5) * 0.0305);
        float high = 1.0 + floor(7.0 * hash(vec2(i, floor(beat / 32.0) + 5.0))), age = mod(now - i + 16.0, 16.0), fresh = play * exp(-age * 0.42);
        float on = step(8.0 - row, high), glow_ = on * mix(0.22, 1.0, fresh), r = length(z);
        c = mix(c, day ? uBg * 0.66 : led * 0.10, smoothstep(0.0062 + aa, 0.0062 - aa, r));
        c = mix(c, led * (day ? 0.95 : 1.0), smoothstep(0.0062 + aa, 0.0062 - aa, r) * glow_);
        if (!day) c += led * 0.24 * glow_ * exp(-r * 105.0);
    }
    // the keys
    vec2 u = vec2(slot, p.y - 0.848); vec2 h = vec2(cell * 0.5 - 0.0085, 0.078);
    float b = block(u, h, 0.008), face = block(u + vec2(0.0, 0.007), h - vec2(0.0035, 0.0105), 0.006), hit = play * smoothstep(1.0, 0.0, abs(i - now)) * (1.0 - 0.6 * fract(beat));
    if (in_ > 0.5) {
        float dim = day ? 0.94 : 0.60 + 0.40 * hit;
        c = mix(c, c * 0.45, smoothstep(0.012, 0.0, b));
        c = mix(c, key * dim * 0.58, smoothstep(aa, -aa, b));
        c = mix(c, key * dim * (1.04 - 0.16 * (u.y + 0.08) / 0.16) + hit * 0.10, smoothstep(aa, -aa, face));
        c += key * hit * (day ? 0.0 : 0.20) * exp(-max(b, 0.0) * 60.0) * step(0.0, b);
        float dot_ = length(u + vec2(0.0, 0.052));
        c = mix(c, mix(vec3(0.16, 0.05, 0.04), led * 1.05, max(hit, play * step(abs(i - now), 0.5))), smoothstep(0.0062 + aa, 0.0062 - aa, dot_));
    }
    // walnut at both ends
    float side = max(0.034 - p.x, p.x - (W - 0.034));
    if (side > -0.003) {
        float g = noise(vec2(p.x * 120.0 + 2.0 * noise(vec2(p.y * 2.0, 1.0)), p.y * 2.3)) + 0.5 * noise(vec2(p.x * 420.0, p.y * 9.0));
        vec3 wood = mix(vec3(0.355, 0.205, 0.120), vec3(0.500, 0.310, 0.180), 0.5 + 0.5 * g) * (day ? 1.35 : 0.86);
        c = mix(c * 0.35, wood * (0.85 + 0.30 * smoothstep(0.0, 0.03, side)), smoothstep(0.0, aa, side));
    }
    return c;
}
