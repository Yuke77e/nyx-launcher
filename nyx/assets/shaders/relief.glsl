// A map without names: the heights of a land that moves imperceptibly.
float land(vec2 p, float t) {
    vec2 w = vec2(noise(p * 0.8 + t * 0.012), noise(p * 0.8 + vec2(5.2, -t * 0.010)));
    p += w * 0.55;
    return 0.62 * noise(p * 1.05 + vec2(t * 0.008, 0)) + 0.24 * noise(p * 2.2 + 3.0) + 0.08 * noise(p * 4.6 - 7.0);
}
vec3 scene(vec2 p) {
    float t = uTime, h = land(p * 1.25 + 2.0, t) * 13.0;
    float slope = max(length(vec2(dFdx(h), dFdy(h))), 1e-4), near = abs(fract(h + 0.5) - 0.5) / slope;
    float n = floor(h + 0.5);
    bool main_ = mod(n, 5.0) == 0.0;
    float w = main_ ? 1.15 : 0.62, line = smoothstep(w + 0.7, w - 0.35, near) * min(1.0, 0.42 / slope);
    vec3 ink = uHue[0];
    vec3 c = uBg + (uLight > 0.5 ? -0.030 : 0.020) * smoothstep(-6.0, 7.0, h);
    // one height is followed by a point of light
    float follow = smoothstep(1.5, 0.3, near) * step(abs(n - 5.0), 0.1) * pow(0.5 + 0.5 * sin(atan(p.y - 0.5, p.x - 0.9) - t * 0.35), 9.0);
    c = mix(c, ink, line * (main_ ? 0.30 : 0.13) * (uLight > 0.5 ? 0.85 : 1.0));
    return mix(c, uHue[1 % uHues], follow * 0.9);
}
