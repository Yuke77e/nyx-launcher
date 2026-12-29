// A circuit in the small hours: the lamps of the car on the asphalt, a big wheel and the camps beyond the trees.
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit, aa = 1.5 / px, line = 0.47;
    vec3 blue = uHue[0], hot = uHue[1 % uHues], lamp = uHue[2 % uHues];
    bool day = uLight > 0.5;
    // the sky, paler over the line
    vec3 c = day ? mix(uBg, blue, 0.42 * smoothstep(line, 0.0, p.y)) + 0.10 * hot * exp(-abs(p.y - line) * 9.0) : uBg * (0.7 + 0.5 * p.y) + blue * 0.075 * exp(-abs(p.y - line) * 5.5);
    float glowing = day ? 0.35 : 1.0;
    // the big wheel turns slowly
    vec2 q = p - vec2(1.30, 0.245);
    float r = length(q), a = atan(q.y, q.x) + t * 0.05, far = 0.185, n = 16.0, w = fract(a / (2.0 * PI) * n + 0.5) - 0.5, off = abs(w) / n * 2.0 * PI * r;
    float rim = smoothstep(1.1 / px + aa, 1.1 / px - aa * 0.3, abs(r - far)) + 0.7 * smoothstep(0.8 / px + aa, 0.0, abs(r - far * 0.80));
    float spoke = smoothstep(0.7 / px + aa, 0.0, off) * step(r, far) * 0.55;
    float id = floor(a / (2.0 * PI) * n + 0.5), cab = length(vec2(off, r - far));
    vec3 tint = mod(id, 2.0) < 0.5 ? blue : hot;
    float bulb = smoothstep(0.0085 + aa, 0.0085 - aa, cab) + 0.35 * exp(-cab * 70.0);
    vec3 wheel = (day ? mix(uBg, blue, 0.8) * 0.75 : blue) * (rim + spoke) * 0.42;
    float legs = smoothstep(1.4 / px + aa, 0.0, abs(abs(q.x) - q.y * 0.42)) * step(0.0, q.y);
    if (day) { c = mix(c, blue * 0.62, clamp((rim + spoke + legs) * 0.42, 0.0, 1.0)); c = mix(c, tint * 0.9, clamp(bulb, 0.0, 1.0) * 0.55); }
    else c += wheel + blue * legs * 0.16 + tint * bulb * (0.50 + 0.16 * sin(t * 1.3 + id * 1.7));
    // trees, and lamps of the camps between them
    float trees = line - 0.030 - 0.030 * noise(vec2(p.x * 7.0, 3.0)) - 0.012 * noise(vec2(p.x * 31.0, 8.0));
    float wood = smoothstep(trees - aa, trees + aa, p.y) * step(p.y, line + 0.001);
    c = mix(c, day ? mix(uBg, blue * 0.55, 0.60) : uBg * 0.45, wood);
    vec2 g = vec2(p.x * 26.0, (p.y - line + 0.030) * 60.0), i = floor(g), f = fract(g) - 0.5, h = hash2(i + 3.0);
    float camp = step(0.62, h.x) * exp(-dot(f, f) * 26.0) * step(-0.034, p.y - line) * step(p.y, line);
    c += mix(lamp, hot, h.y) * camp * 0.75 * glowing;
    if (p.y < line) return c;
    // the asphalt
    float y = p.y - line, z = 0.115 / max(y, 0.0025), way = 0.92 + 0.05 * sin(z * 0.34 + 0.8) * min(z * 0.4, 3.2);
    float x = (p.x - way) * z * 6.6, dist = exp(-z * 0.12), run = z * 5.0 + t * 7.0;
    float grit = noise(vec2(x * 40.0, z * 34.0 + t * 47.6)) * dist * smoothstep(0.04, 0.4, y);
    vec3 road = day ? mix(uBg, vec3(0.42, 0.46, 0.50), 0.50) : uBg * 1.25 + 0.010;
    float beam = exp(-pow((x - 0.35) * 0.62, 2.0)) * smoothstep(8.0, 0.5, z) * smoothstep(0.0, 0.55, z) + 0.80 * exp(-pow((x + 1.5) * 0.9, 2.0)) * smoothstep(6.0, 0.4, z) * smoothstep(0.0, 0.55, z);
    vec3 col = road * (1.0 + 0.13 * grit);
    if (!day) col += lamp * beam * (0.200 + 0.035 * grit);
    float e = abs(x), soft = fwidth(x) * 1.2;
    // white lines, kerbs in two colours, grass
    float edge = smoothstep(0.045 + soft, 0.045 - soft, abs(e - 3.0));
    float kerb = smoothstep(3.10 - soft, 3.10 + soft, e) * smoothstep(3.56 + soft, 3.56 - soft, e), block = smoothstep(-0.12, 0.12, sin(run * 1.6));
    float lit = day ? 1.0 : 0.16 + 0.60 * beam + 0.30 * dist;
    vec3 grass = day ? mix(uBg, vec3(0.44, 0.60, 0.46), 0.42) : uBg * 0.75 + vec3(0.0, 0.010, 0.006);
    col = mix(col, grass * (1.0 + 0.25 * grit), smoothstep(3.52 - soft, 3.52 + soft, e));
    col = mix(col, day ? mix(vec3(1), hot, block) : mix(vec3(0.82, 0.86, 0.90), hot, block) * lit * 0.62, kerb * (day ? 0.80 : 0.9));
    col = mix(col, day ? vec3(1) : vec3(0.85, 0.90, 0.95) * lit * 0.75, edge * 0.9);
    // rear lamps of the car ahead
    float ahead = 0.052 + 0.012 * sin(t * 0.21); vec2 v = p - vec2(way + 0.004 * sin(t * 0.5) - 0.02, line + ahead);
    for (int s = 0; s < 2; s++) { float d = length((v - vec2(float(s) * 0.036 - 0.018, 0)) * vec2(0.8, 1.5)); vec3 red = vec3(1.0, 0.16, 0.10); if (day) col = mix(col, red, smoothstep(0.009, 0.004, d) * 0.9); else col += red * (smoothstep(0.009, 0.004, d) + 0.30 * exp(-d * 42.0)); }
    float haze = exp(-y * 34.0);
    return mix(col, c, day ? haze * 0.7 : haze * 0.35);
}
