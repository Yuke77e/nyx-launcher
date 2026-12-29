// Liquid metal in the dark, a film of oil on it.
float pool(vec2 p, float t) {
    vec2 q = p;
    for (int i = 0; i < 4; i++) { float k = float(i) + 1.0; q += 0.46 / k * vec2(sin(k * 1.9 * q.y + t * 0.21 + k * 1.3), cos(k * 1.6 * q.x - t * 0.17 + k * 2.4)); }
    return 0.5 * sin(q.x * 2.1 + q.y * 0.8) + 0.35 * cos(q.y * 2.6 - q.x * 0.6);
}
vec3 scene(vec2 p) {
    float t = uTime * 0.55, e = 0.004;
    p = p * 1.12 + vec2(0.3, 0.1);
    float h = pool(p, t);
    vec2 g = vec2(pool(p + vec2(e, 0), t) - h, pool(p + vec2(0, e), t) - h) / e;
    vec3 n = normalize(vec3(-g * 0.62, 1.0));
    vec3 r = reflect(vec3(0, 0, -1), n);
    // a studio: dark room, one tall softbox, a strip, a low horizon
    float box = smoothstep(0.30, 0.62, r.y * 0.75 - r.x * 0.45), strip = exp(-pow((r.x * 0.8 + r.y * 0.35 - 0.42) * 7.5, 2.0)), low = exp(-pow((r.y + 0.52) * 4.2, 2.0));
    float rim = pow(1.0 - n.z, 2.2);
    // the film: colour from its thickness and the slant
    float film = h * 0.55 + n.z * 1.35 + 0.02 * t;
    vec3 oil = hue(film);
    vec3 c;
    if (uLight > 0.5) {
        c = mix(uBg * 0.76, vec3(0.97), 0.26 + 0.70 * box) - 0.13 * low - 0.12 * rim;
        c = mix(c, c * (0.55 + 0.75 * oil), 0.62 * (0.25 + rim));
        return mix(uBg, c, 0.90) * 0.965;
    }
    c = uBg * 0.6 + vec3(0.86, 0.90, 0.96) * (0.50 * box * box + 0.62 * strip + 0.17 * low);
    c *= mix(vec3(1), oil * 1.55, 0.58);
    c += oil * rim * 0.34;
    return c * 0.86;
}
