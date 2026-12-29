// Northern lights over a sky full of stars.
vec3 scene(vec2 p) {
    float t = uTime;
    vec3 c = mix(uBg, uHue[uHues - 1] * (uLight > 0.5 ? 1.0 : 0.16), uLight > 0.5 ? 0.45 * p.y : p.y * 0.8), light = vec3(0);
    float cover = 0.0;
    for (int i = 0; i < 3; i++) {
        float k = float(i), x = p.x * (1.0 + 0.22 * k) + k * 2.7;
        float foot = 0.66 - 0.13 * k + 0.11 * sin(x * 1.9 + t * 0.06 + k) + 0.07 * noise(vec2(x * 1.7 - t * 0.035, k * 4.0));
        float up = foot - p.y;
        float ray = 0.55 + 0.45 * noise(vec2(x * 9.0 + 1.4 * noise(vec2(x * 2.0, t * 0.05)), t * 0.10 + k * 3.0)) + 0.25 * noise(vec2(x * 23.0, t * 0.16));
        float a = smoothstep(-0.018, 0.012, up) * exp(-max(up, 0.0) * (3.6 + 1.6 * k)) * ray * smoothstep(-0.55, 0.35, noise(vec2(x * 0.8 + t * 0.02, k * 7.0)));
        a += 0.35 * exp(-abs(up) * 42.0) * ray * smoothstep(-0.55, 0.35, noise(vec2(x * 0.8 + t * 0.02, k * 7.0)));
        a *= 0.95 - 0.24 * k;
        light += mix(uHue[0], uHue[1 % uHues], smoothstep(0.02, 0.42, up)) * a; cover += a;
    }
    if (uLight > 0.5) return mix(c, mix(light / max(cover, 0.001), vec3(1), 0.08), min(cover * 1.15, 0.92));
    vec2 g = p * 62.0, i = floor(g), s = hash2(i);
    float star = smoothstep(0.085 * s.x + 0.02, 0.0, length(g - i - 0.2 - 0.6 * s)) * step(0.80, hash(i + 9.0)) * (0.55 + 0.45 * sin(t * (0.6 + s.y) + s.x * 40.0));
    return c + light * 0.95 + star * 0.75 * (1.0 - min(cover, 1.0)) * smoothstep(1.0, 0.45, p.y);
}
