// A street of signs in the rain: they glow out of focus above, and run down the wet asphalt below.
vec3 signs(vec2 p, float soft, float tall) {
    vec3 c = vec3(0);
    for (int i = 0; i < 17; i++) {
        float k = float(i), h = hash(vec2(k, 3.0)), g = hash(vec2(k, 9.0)), far = hash(vec2(k, 21.0));
        float x = (k + 0.5 + 0.7 * (h - 0.5)) / 17.0 * 2.1 - 0.16 + 0.010 * sin(uTime * 0.05 + k), y = 0.06 + 0.30 * g, w = 0.012 + 0.034 * h * (0.5 + far), t = 0.05 + 0.13 * far;
        if (i % 4 == 2) { t = 0.013; w = 0.05 + 0.07 * h; }
        vec2 d = abs(p - vec2(x, y)) - vec2(w, t);
        d.y *= tall;
        float o = length(max(d, 0.0)) + min(max(d.x, d.y), 0.0), blink = i % 7 == 3 ? 0.75 + 0.25 * step(0.12, fract(uTime * 0.31 + g)) * step(0.06, fract(uTime * 0.83)) : 1.0;
        vec3 col = i % 3 == 0 ? uHue[0] : i % 3 == 1 ? uHue[1 % uHues] : uHue[2 % uHues];
        if (i % 5 == 4) col = mix(col, vec3(1.0, 0.78, 0.52), 0.8);
        float tube = smoothstep(soft + 0.010, 0.0, abs(o + 0.004)) * 0.72 + smoothstep(soft, -soft, o) * 0.26, halo = 0.17 * exp(-max(o, 0.0) * 13.0) + 0.06 * exp(-max(o, 0.0) * 4.0);
        c += col * (tube + halo) * blink * (0.45 + 0.55 * far);
    }
    return c;
}
vec3 scene(vec2 p) {
    float t = uTime, line = 0.47;
    vec3 c = uBg, light;
    if (p.y < line) {
        light = signs(p, 0.013, 1.0);
        // the walls between them
        float block = floor(p.x * 7.0), top = 0.02 + 0.22 * hash(vec2(block, 5.0));
        c *= uLight > 0.5 ? 1.0 - 0.035 * step(top, p.y) : 0.75 + 0.55 * step(top, p.y);
    } else {
        // water on the road: the picture upside down, drawn out and broken by ripples
        float deep = p.y - line;
        vec2 q = vec2(p.x + 0.020 * noise(vec2(p.x * 5.0, p.y * 46.0 - t * 0.55)) * (0.35 + deep * 1.6) + 0.007 * noise(vec2(p.x * 20.0, p.y * 150.0 + t * 1.1)), line - deep * 0.62);
        // rings of the drops
        for (int i = 0; i < 9; i++) {
            float k = float(i), turn_ = floor(t * 0.55 + k * 0.37), age = fract(t * 0.55 + k * 0.37);
            vec2 at = hash2(vec2(k, turn_)) * vec2(1.85, 0.50) + vec2(0, line + 0.03), d = (p - at) * vec2(1.0, 2.6);
            float l = length(d), ring = exp(-pow((l - age * 0.15) * 95.0, 2.0)) * (1.0 - age);
            q += d / max(l, 0.001) * ring * 0.012; 
            c += (uLight > 0.5 ? -0.02 : 0.030) * ring;
        }
        light = signs(q, 0.026 + deep * 0.06, 0.34) * (0.92 - 0.75 * deep);
        
        c = mix(c, uBg * (uLight > 0.5 ? 0.97 : 1.25), 0.6);
        c *= 1.0 + (uLight > 0.5 ? 0.025 : 0.10) * noise(p * vec2(60.0, 130.0));
    }
    if (uLight > 0.5) { float m = min(1.0, luma(light) * 1.5 + max(light.r, max(light.g, light.b)) * 0.4); return mix(c, light / max(0.001, max(light.r, max(light.g, light.b))), clamp(m * 0.62, 0.0, 0.85)); }
    return c + (1.0 - exp(-light * 1.05)) * (1.0 - c);
}
