// A dashboard of burr walnut under varnish, a strip of chrome across it.
float vein(vec2 q, float w) { return 0.5 + 0.5 * sin(q.x * w); }
vec3 scene(vec2 p) {
    // knots: the grain turns around them
    vec2 q = p * vec2(1.55, 2.7);
    float a = noise(q * 0.9 + 3.0), b = noise(q * 1.1 + 17.0);
    vec2 w = q + vec2(a, b) * 0.85;
    w += 0.32 * vec2(noise(w * 2.3 + 5.0), noise(w * 2.3 + 31.0));
    float eye = 0.0, ring = 0.0;
    for (int i = 0; i < 11; i++) {
        vec2 h = hash2(vec2(float(i), 7.0)), d = w - vec2(h.x * 3.4 - 0.3, h.y * 3.4 - 0.3);
        float l = length(d * vec2(1.0, 1.35)), k = exp(-l * l * 26.0);
        eye += k; ring += k * sin(l * 95.0 - float(i));
    }
    float grain = noise(w * 3.1) * 0.55 + noise(vec2(w.x * 2.4, w.y * 15.0)) * 0.34 + noise(vec2(w.x * 9.0, w.y * 60.0)) * 0.24 + ring * 0.16;
    float figure = smoothstep(-0.55, 0.62, grain + 0.20 * vein(w.yx + grain * 0.3, 21.0) - 0.10);
    vec3 dark = uHue[1 % uHues], lit = uHue[0];
    vec3 c = mix(dark, lit, figure);
    c = mix(c, dark * 0.72, min(1.0, eye) * 0.55);
    // pores
    vec2 fine_ = vec2(w.x * 46.0, w.y * 260.0);
    c *= 1.0 - 0.13 * smoothstep(0.30, 0.62, noise(fine_));
    // the light of the day goes over the varnish; the wood answers in depth
    float t = uTime * 0.09, wide = p.x * 0.8 + p.y * 0.5;
    float deep = 0.5 + 0.5 * sin((wide + 0.22 * a) * 3.0 - t * 2.0);
    c *= (uLight > 0.5 ? 0.93 : 0.72) + (uLight > 0.5 ? 0.12 : 0.40) * deep * (0.6 + 0.4 * figure);
    float band = exp(-pow((p.y + p.x * 0.10 - 0.16 - 0.03 * sin(t)) * 6.0, 2.0)) * 0.6 + exp(-pow((wide - 1.0 - 0.45 * sin(t * 0.7)) * 5.0, 2.0)) * 0.5;
    c += (uLight > 0.5 ? 0.10 : 0.060) * band * vec3(1.0, 0.95, 0.86);
    // chrome
    float s = (p.y - 0.765) * 720.0, on = smoothstep(7.5, 6.7, abs(s));
    float r = s / 7.0, tube = 0.5 - 0.5 * r;
    float sky = smoothstep(-0.12, 0.10, tube - 0.5 + 0.07 * sin(p.x * 3.0 + t * 1.5));
    vec3 metal = mix(vec3(0.20, 0.17, 0.15), vec3(0.93, 0.94, 0.95), sky) * (0.72 + 0.28 * tube);
    metal += 0.5 * exp(-pow((tube - 0.80) * 9.0, 2.0)) * (0.6 + 0.4 * sin(p.x * 2.0 - t * 2.0));
    c *= 1.0 - 0.45 * smoothstep(20.0, 7.0, s) * step(7.0, s);
    return mix(c, metal * (uLight > 0.5 ? 1.0 : 0.66), on);
}
