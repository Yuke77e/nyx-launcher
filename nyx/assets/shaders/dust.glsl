// A stage at night: long-range lamps in the dust the car before has raised, the track under it.
float smoke(vec2 p) { float a = 0.0, k = 0.55; for (int i = 0; i < 4; i++) { a += k * noise(p); p = turn(0.6) * p * 2.03 + 5.3; k *= 0.5; } return a; }
vec3 scene(vec2 p) {
    float t = uTime, run = t * 0.09;
    vec3 dust = uHue[0], low = uHue[1 % uHues], lamp = uHue[2 % uHues];
    // the ground: two ruts leading away
    float line = 0.56, y = p.y - line, z = 0.10 / max(y, 0.004), way = 0.90 + 0.10 * sin(z * 0.7 + 1.0) * min(z, 3.0);
    vec3 c = uLight > 0.5 ? mix(uBg, dust, 0.20 * p.y) : uBg;
    if (y > 0.0) {
        float x = (p.x - way) * z * 10.0, far = exp(-z * 0.30);
        float rut = exp(-pow((abs(x) - 0.62) * 4.6, 2.0));
        float tread = smoothstep(0.1, 0.7, sin((z * 26.0 + run * 90.0) * 1.0 + abs(x) * 8.0));
        float stones = noise(vec2(x * 7.0, z * 22.0 + run * 24.0));
        vec3 earth = uLight > 0.5 ? mix(uBg, low, 0.34) : low * 0.42;
        earth *= 1.0 + 0.20 * stones * far;
        earth *= 1.0 - rut * (0.22 + 0.22 * tread * far);
        c = mix(c, earth, smoothstep(0.0, 0.10, y) * (uLight > 0.5 ? 0.85 : 0.9));
    }
    // four lamps far ahead, and what they light
    float beam = 0.0, disc = 0.0;
    for (int i = 0; i < 4; i++) {
        vec2 q = p - vec2(1.10 + (float(i) - 1.5) * 0.105 + 0.004 * sin(t * 6.0 + float(i)) * uSpeed, 0.405);
        float l = length(q);
        disc += smoothstep(0.030, 0.012, l) + 0.30 * exp(-l * 15.0);
        beam += 0.30 * exp(-l * 3.0) + 0.16 * exp(-abs(q.y) * 28.0) * exp(-abs(q.x) * 1.7);
    }
    vec2 d = p * vec2(1.5, 2.2) + vec2(run * 2.2, -run * 0.5);
    float cloud = smoke(d + 0.7 * smoke(d * 0.8 + run)), fine_ = smoke(p * 6.0 + vec2(run * 6.0, 0.0));
    float thick = smoothstep(-0.55, 0.75, cloud) * smoothstep(1.05, 0.25, abs(p.y - 0.50));
    if (uLight > 0.5) {
        c = mix(c, mix(dust, vec3(1), 0.35), 0.75 * thick);
        return mix(c, vec3(1), clamp(0.30 * beam * thick + 0.55 * min(disc, 1.0), 0.0, 1.0));
    }
    vec3 lit = mix(dust, lamp, clamp(beam * 0.55, 0.0, 1.0));
    c += lit * thick * (0.15 + 0.78 * beam) * (0.85 + 0.30 * fine_);
    c += lamp * min(disc, 1.4) * 0.72;
    // grains passing close to the lamps
    vec2 g = p * 34.0 + vec2(run * 60.0, 3.0 * sin(p.x * 3.0)), i = floor(g), f = fract(g) - 0.5, h = hash2(i);
    c += lamp * step(0.86, h.x) * smoothstep(0.10, 0.0, length(f - (h - 0.5) * 0.6)) * beam * 0.34;
    return c / (1.0 + 0.28 * c);
}
