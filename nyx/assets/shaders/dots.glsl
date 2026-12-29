// A screen of dots, as on a printed page: a slow swell makes them grow and shrink.
vec3 scene(vec2 p) {
    float cell = 13.0 * uUnit / uSize.y, t = uTime;
    vec2 g = p / cell, i = floor(g), f = g - i - 0.5, at = (i + 0.5) * cell;
    vec2 w = at * 1.5 + 0.7 * vec2(noise(at * 1.2 + t * 0.03), noise(at * 1.2 - t * 0.035 + 7.0));
    float n = 0.5 + 0.62 * noise(w + vec2(t * 0.045, -t * 0.02)) + 0.24 * noise(w * 2.3 - t * 0.05);
    n = smoothstep(0.18, 1.02, n);
    float r = 0.075 + 0.345 * n * n, aa = 1.0 / (13.0 * uUnit);
    float on = smoothstep(r + aa, r - aa, length(f));
    return mix(uBg, hue(0.98 * at.y / 1.02), on * (uLight > 0.5 ? 0.16 + 0.34 * n : 0.16 + 0.46 * n));
}
