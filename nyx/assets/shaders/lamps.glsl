// An evening indoors: strings of small lamps far out of focus, breathing one by one.
vec3 scene(vec2 p) {
    float t = uTime;
    vec3 warm = uHue[0], low = uHue[1 % uHues];
    float fire = 0.90 + 0.06 * sin(t * 0.9) + 0.04 * sin(t * 2.3 + 1.0);
    vec3 c = uLight > 0.5 ? mix(uBg, warm, 0.30 * exp(-length((p - vec2(0.2, 1.05)) * vec2(0.8, 1.1)) * 1.5)) : uBg + low * 0.30 * fire * exp(-length((p - vec2(0.25, 1.10)) * vec2(0.75, 1.05)) * 1.9);
    c = mix(c, uHue[2 % uHues], (uLight > 0.5 ? 0.20 : 0.11) * smoothstep(0.9, 0.0, length(p - vec2(1.65, 0.0))));
    for (int k = 0; k < 3; k++) {
        float z = float(k), size = 0.40 - 0.10 * z, r = size * (0.31 - 0.035 * z);
        vec2 q = p + vec2(t * (0.0035 + 0.002 * z), 0.03 * sin(t * 0.05 + z) - t * 0.0016 * z) + z * vec2(3.7, 1.9);
        q.y += 0.07 * sin(q.x * 2.1 + z);              // they hang on a line
        vec2 i = floor(q / size), f = q - (i + 0.5) * size;
        for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
            vec2 g = vec2(x, y), h = hash2(i + g + z * 17.0);
            float here = hash(i + g + z * 31.0 + 4.0);
            if (here > 0.62) continue;
            float d = length(f - g * size - (h - 0.5) * size * 0.75), rad = r * (0.62 + 0.55 * h.x), soft = rad * (0.10 + 0.10 * z);
            float disc = smoothstep(rad + soft, rad - soft, d) * (0.62 + 0.38 * smoothstep(0.35 * rad, rad, d));
            float breath = 0.62 + 0.38 * sin(t * (0.25 + 0.35 * h.y) + h.x * 30.0);
            vec3 col = here < 0.30 ? warm : here < 0.50 ? mix(warm, low, 0.65) : uHue[2 % uHues];
            float a = disc * breath * (uLight > 0.5 ? 0.62 : 0.30 - 0.05 * z) * smoothstep(1.25, 0.05, abs(p.y - 0.42) + 0.10 * z);
            c = uLight > 0.5 ? mix(c, mix(col, vec3(1), 0.12), a) : c + col * a * (1.0 - c);
        }
    }
    return c;
}
