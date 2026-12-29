// Colours running into each other like ink in slow water.
vec3 scene(vec2 p) {
    float t = uTime * 0.05;
    vec2 q = p * 0.85 + vec2(0.0, 3.0);
    vec2 w = vec2(noise(q + vec2(t, 1.7)), noise(q * 1.1 + vec2(4.3, -t * 0.9)));
    vec2 r = q + 1.15 * w;
    vec2 v = vec2(noise(r * 1.25 + vec2(8.1, t * 1.2)), noise(r * 1.2 + vec2(-t, 2.9)));
    float n = noise(r + 1.2 * v), m = noise(r * 0.7 - v + 11.0);
    vec3 c = hue(0.5 + n * 0.42 + p.x * 0.14 + t * 0.10);
    c = mix(c, hue(0.15 + m * 0.5 + p.y * 0.25), smoothstep(-0.25, 0.55, m) * 0.7);
    // light grazing the folds
    float fold = noise(r * 1.6 + v * 1.4 + vec2(0.05)) - noise(r * 1.6 + v * 1.4);
    c *= 1.0 + clamp(fold * (uLight > 0.5 ? 1.1 : 3.4), -0.35, 0.55);
    return mix(uBg, c, uLight > 0.5 ? 0.92 : 0.90);
}
