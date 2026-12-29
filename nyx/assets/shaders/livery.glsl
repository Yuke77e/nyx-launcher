// The flank of a touring car of the nineties: silver paint, three bands that run up it, a screen of dots where they fade.
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit, aa = 1.4 / px;
    bool day = uLight > 0.5;
    // paint: a body line, a light that slides along it, fine flakes
    float body = 0.40 + 0.045 * sin(p.x * 1.6 + 0.6), y = p.y - body;
    float shine = 0.5 + 0.5 * cos((p.x * 0.75 + p.y * 1.5 - t * 0.055) * 3.4);
    shine = pow(shine, 5.0);
    float fold = smoothstep(-0.012, 0.0, y) * exp(-max(y, 0.0) * 7.0), high = exp(-abs(y) * 60.0);
    vec3 c = uBg * (day ? 0.985 + 0.05 * shine - 0.10 * fold + 0.06 * high : 0.92 + 0.65 * shine - 0.55 * fold + 0.75 * high);
    float fl = hash(floor(p * px / 1.6));
    c *= 1.0 + (day ? 0.022 : 0.10) * (fl - 0.5);
    // the bands, leaning forward
    vec2 q = vec2(p.x + (p.y - 0.5) * 0.62, p.y);
    float x = q.x - 0.98 - 0.012 * sin(t * 0.13), light_ = day ? 1.0 : 0.62 + 0.55 * shine + 0.30 * high - 0.25 * fold;
    float w[4]; w[0] = 0.0; w[1] = 0.20; w[2] = 0.30; w[3] = 0.355;
    float wide[4]; wide[0] = 0.185; wide[1] = 0.085; wide[2] = 0.040; wide[3] = 0.015;
    for (int i = 0; i < 4; i++) {
        float d = x - w[i], in_ = smoothstep(-aa, aa, d) * smoothstep(wide[i] + aa, wide[i] - aa, d);
        vec3 col = uHue[i % uHues];
        c = mix(c, col * (day ? 0.97 + 0.10 * shine : light_), in_ * (day ? 0.86 : 0.80));
    }
    // dots before the first band, smaller and smaller
    float cell = 0.0235; vec2 g = mat2(0.8, 0.6, -0.6, 0.8) * vec2(x, p.y) / cell, f = fract(g) - 0.5;
    float size = clamp((x + 0.34) / 0.34, 0.0, 1.0) * 0.60, dots = smoothstep(size + aa / cell, size - aa / cell, length(f)) * step(x, 0.0) * step(0.02, size);
    c = mix(c, uHue[0] * (day ? 1.0 : light_), dots * (day ? 0.80 : 0.74));
    // a second, thin pair at the back
    for (int i = 0; i < 2; i++) { float d = abs(q.x - 0.135 - 0.045 * float(i)); c = mix(c, uHue[(i + 1) % uHues] * (day ? 1.0 : light_), smoothstep(0.010 + aa, 0.010 - aa, d) * (day ? 0.80 : 0.70)); }
    return c;
}
