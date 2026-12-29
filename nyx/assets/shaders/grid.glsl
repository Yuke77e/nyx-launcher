// Squared paper lit by the signals that run along its lines.
vec3 scene(vec2 p) {
    float cell = 32.0 * uUnit / uSize.y, px = 1.0 / uSize.y, t = uTime;
    vec2 g = p / cell, f = abs(fract(g + 0.5) - 0.5) * cell;
    vec2 big = abs(fract(g / 4.0 + 0.5) - 0.5) * cell * 4.0;
    float thin = max(smoothstep(px, 0.0, f.x), smoothstep(px, 0.0, f.y)), wide = max(smoothstep(1.3 * px, 0.0, big.x), smoothstep(1.3 * px, 0.0, big.y));
    float knot = smoothstep(2.6 * px * uUnit, 1.2 * px * uUnit, max(big.x, big.y));
    vec3 ink = uLight > 0.5 ? vec3(0) : vec3(1), c = mix(uBg, ink, (uLight > 0.5 ? 0.055 : 0.050) * thin + (uLight > 0.5 ? 0.075 : 0.060) * wide + 0.20 * knot);
    vec3 glow = vec3(0);
    float lit = 0.0;
    for (int i = 0; i < 9; i++) {
        float k = float(i), v = 0.13 + 0.10 * hash(vec2(k, 3.0)), turnn = floor(t * v / 2.6 + hash(vec2(k, 1.0))), at = fract(t * v / 2.6 + hash(vec2(k, 1.0))) * 2.6 - 0.4;
        bool up = i % 3 == 0;
        float row = floor(hash(vec2(k, turnn)) * (up ? 1.78 : 1.0) / (cell * 4.0)) * cell * 4.0;
        vec2 q = up ? p.yx : p;
        float along = at - q.x, off = abs(q.y - row);
        float tail = along > 0.0 ? exp(-along * 4.2) : exp(along * 260.0);
        float a = tail * (smoothstep(1.6 * px * uUnit, 0.0, off) * 0.95 + 0.20 * exp(-off * 85.0) + 0.9 * exp(-length(vec2(along * 0.7, off)) * 190.0));
        glow += hue(k / 9.0) * a; lit += a;
    }
    return uLight > 0.5 ? mix(c, glow / max(lit, 0.001), min(1.0, lit) * 0.88) : c + glow * 0.85;
}
