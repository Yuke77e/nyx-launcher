// The front of an amplifier: brushed aluminium, a grille whose holes light up with the music, a turned knob, a strip of oak.
float bored(vec2 q, float r, float aa) { return smoothstep(r + aa, r - aa, length(q)); }
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit, aa = 1.2 / px, play = clamp(uPush, 0.0, 1.0);
    bool day = uLight > 0.5;
    vec3 steel = uHue[0], gold = uHue[1 % uHues], oak = uHue[2 % uHues];
    // the sheet: fine lines drawn from side to side, a light that slides over them
    float line = noise(vec2(p.x * 2.2, p.y * 330.0)) * 0.6 + noise(vec2(p.x * 5.0 + 7.0, p.y * 150.0)) * 0.4;
    float sheen = pow(0.5 + 0.5 * cos((p.x - 0.55 - 0.22 * sin(t * 0.10)) * 2.6 + p.y * 0.5), 3.0);
    vec3 c = day ? uBg * (0.965 + 0.055 * sheen + 0.030 * line) : uBg * (0.92 + 0.16 * line) + steel * (0.012 + 0.052 * sheen) * (1.0 + 0.45 * line);
    // the grille
    vec2 o = vec2(0.135, 0.085), g = vec2(0.0268), q = (p - o) / g, id = floor(q), at = (fract(q) - 0.5) * g;
    vec2 n = vec2(32.0, 25.0);
    if (id.x >= 0.0 && id.y >= 0.0 && id.x < n.x && id.y < n.y) {
        float r = 0.0070, h = bored(at, r, aa), lip = bored(at - vec2(0.0, 0.0013), r, aa) - h;
        // how far up each column dances
        float k = id.x, wave = 0.5 + 0.22 * sin(t * 2.1 + k * 0.62) + 0.16 * sin(t * 3.3 - k * 0.37) + 0.12 * sin(t * 1.3 + k * 1.70);
        float up = (n.y - id.y) / n.y, lit = play * smoothstep(wave + 0.03, wave - 0.03, up * 1.05);
        vec3 hole = day ? mix(uBg * 0.60, vec3(0.13, 0.12, 0.11), 0.72) : uBg * 0.24;
        c += lip * (day ? 0.060 : 0.055) * (day ? vec3(1.0) : steel);
        c = mix(c, hole, h);
        c = mix(c, gold * (day ? 0.95 : 0.88), h * lit * (day ? 0.55 + 0.45 * up : 0.80 + 0.20 * up));
        if (!day) c += gold * 0.10 * lit * exp(-length(at) * 130.0);
    }
    // the knob, turned on a lathe
    vec2 w = p - vec2(1.385, 0.405);
    float d = length(w), a = atan(w.x, -w.y), R = 0.250;
    float shade = smoothstep(R + 0.13, R - 0.02, length(w - vec2(0.018, 0.050)));
    c *= 1.0 - shade * (day ? 0.22 : 0.55);
    float scale_ = a / (2.0 * PI) * 48.0, mk = abs(fract(scale_ + 0.5) - 0.5) / 48.0 * 2.0 * PI * d, sweep = 2.5 * sin(t * 0.05);
    float on = step(abs(a), 2.62) * step(R + 0.030, d) * step(d, R + 0.052);
    c = mix(c, a < sweep ? (day ? vec3(0.12) : steel) : mix(c, day ? vec3(0.2) : steel, 0.30), smoothstep(1.1 / px + aa, 0.0, mk) * on * 0.85);
    float ring = 0.5 + 0.5 * sin(d * 1150.0), two = pow(abs(cos(a - 0.62 + 0.05 * sin(t * 0.13))), 7.0), wide = pow(abs(cos(a + 0.95)), 16.0);
    vec3 face = day ? mix(vec3(0.70, 0.70, 0.69), vec3(1.0), clamp(two + 0.5 * wide, 0.0, 1.0)) * (0.970 + 0.035 * ring) : steel * (0.105 + 0.46 * two + 0.17 * wide) * (0.90 + 0.13 * ring);
    float edge = smoothstep(R - 0.016, R - 0.012, d);
    face = mix(face, day ? mix(vec3(0.62), vec3(1.0), 0.5 - 0.5 * w.y / R) : steel * (0.16 + 0.55 * (0.5 - 0.5 * w.y / R)), edge * 0.8);
    c = mix(c, face, smoothstep(R + aa, R - aa, d));
    vec2 dot_ = w - vec2(sin(sweep), -cos(sweep)) * (R - 0.048);
    c = mix(c, gold * (day ? 0.80 : 1.0), bored(dot_, 0.0105, aa)); 
    // the oak at the foot
    if (p.y > 0.868) {
        float y = p.y - 0.868, bend = 0.020 * noise(vec2(p.x * 1.3, 3.0)), rings_ = noise(vec2(p.x * 1.1, (y + bend) * 26.0)), pore = noise(vec2(p.x * 16.0, p.y * 260.0));
        vec3 wood = oak * (day ? 0.98 : 0.80) * (1.0 + 0.24 * rings_ - 0.17 * smoothstep(0.22, 0.65, pore));
        wood *= 0.92 + 0.10 * sheen;
        c = mix(wood, wood * 0.35, smoothstep(0.0055, 0.0, y));
    }
    return c;
}
