// Five round instruments one behind the other: the big one in the middle follows the engine, the one on its left the speed.
float A0 = -2.30, A1 = 2.30;
/** One of them, over c. v: where its needle points, 0 to 1; hot: where its red part starts; n: how many figures it would have. */
vec3 gauge(vec3 c, vec2 q, float R, float v, float hot, float n, vec3 red, vec3 ink, vec3 steel, float aa, float px, bool day, bool main_) {
    float r = length(q);
    if (r > R + 0.07) return c;
    float a = atan(q.x, -q.y), k = (a - A0) / (A1 - A0);
    c *= 1.0 - (day ? 0.20 : 0.70) * smoothstep(R + 0.06, R - 0.01, length(q - vec2(0.0, 0.016)));
    float face = smoothstep(R + aa, R - aa, r);
    vec3 f = day ? mix(vec3(0.985), uBg * 0.955, smoothstep(0.0, R, r)) : mix(uBg * 1.9 + 0.012, uBg * 0.75, smoothstep(0.1 * R, R, r));
    // the glass takes a little of the sky
    f += (day ? 0.02 : 0.020) * steel * smoothstep(0.06, 0.0, abs(length(q - vec2(-0.25 * R, 1.05 * R)) - 1.30 * R)) * step(r, R * 0.93);
    c = mix(c, f, face);
    float lit = pow(0.5 + 0.5 * cos(a + 0.7), 3.0) + 0.45 * pow(0.5 + 0.5 * cos(a - 2.5), 6.0);
    c = mix(c, steel * (day ? 0.55 + 0.50 * lit : 0.16 + 0.80 * lit), smoothstep(2.4 / px + aa, 2.4 / px - aa, abs(r - R)));
    float on = smoothstep(-0.004, 0.0, k) * smoothstep(1.004, 1.0, k), G = R * 0.90, m = n * 5.0, arc = (A1 - A0) * r;
    float big = abs(fract(k * n + 0.5) - 0.5) / n * arc, fine_ = abs(fract(k * m + 0.5) - 0.5) / m * arc, tail = R * 0.115;
    float marks = max(smoothstep(1.9 / px + aa, 1.9 / px - aa, big) * step(G - tail, r), 0.62 * smoothstep(0.8 / px + aa, 0.0, fine_) * step(G - tail * 0.55, r)) * step(r, G) * on;
    float late = step(hot, k);
    c = mix(c, mix(ink, red, late), marks * (day ? 0.85 : 0.88));
    c = mix(c, red, late * on * smoothstep(G + 0.002, G + 0.004, r) * smoothstep(G + 0.016, G + 0.014, r) * 0.95);
    float na = A0 + (A1 - A0) * v, along = q.x * sin(na) - q.y * cos(na), off = abs(q.x * cos(na) + q.y * sin(na)), w = mix(3.4, 1.2, clamp(along / G, 0.0, 1.0)) / px;
    vec2 sd = q - vec2(0.004, 0.010); float al2 = sd.x * sin(na) - sd.y * cos(na), of2 = abs(sd.x * cos(na) + sd.y * sin(na));
    c *= 1.0 - (day ? 0.15 : 0.40) * smoothstep(w * 2.0 + aa, 0.0, of2) * step(0.0, al2) * step(al2, G * 0.96) * face;
    float needle = smoothstep(w + aa, w - aa * 0.5, off) * step(-R * 0.16, along) * step(along, G * 0.965);
    c = mix(c, main_ ? red : mix(ink, red, 0.92), needle);
    if (!day && main_) c += red * 0.10 * exp(-off * 70.0) * step(0.0, along) * smoothstep(G, G * 0.5, along) * face;
    float hub = R * (main_ ? 0.125 : 0.14);
    c = mix(c, day ? vec3(0.20) * (1.2 - 2.0 * q.y) : steel * (0.10 + 0.10 * lit), smoothstep(hub + aa, hub - aa, r));
    c = mix(c, steel * (0.25 + 0.55 * lit), smoothstep(1.0 / px + aa, 0.0, abs(r - hub)) * 0.7);
    return c;
}
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit, aa = 1.2 / px, rev = clamp(uPush, 0.0, 1.0);
    bool day = uLight > 0.5;
    vec3 red = uHue[0], ink = uHue[1 % uHues], steel = uHue[2 % uHues];
    vec2 m = vec2(0.945, 0.505);
    // the hood: stitched, nearly black
    vec3 c = uBg * (day ? 1.0 - 0.05 * p.y : 1.15 - 0.45 * p.y) * (1.0 + (day ? 0.015 : 0.10) * noise(p * 210.0));
    float idle = 0.012 * sin(t * 0.9) + 0.006 * sin(t * 2.3);
    c = gauge(c, p - m - vec2(-0.735, 0.060), 0.215, 0.52 + idle * 0.5, 0.86, 4.0, red, ink, steel, aa, px, day, false);
    c = gauge(c, p - m - vec2(0.735, 0.060), 0.215, 0.66 + 0.02 * sin(t * 0.05), 2.0, 4.0, red, ink, steel, aa, px, day, false);
    c = gauge(c, p - m - vec2(-0.455, 0.022), 0.300, 0.02 + 0.96 * clamp(uSpeed * 0.52, 0.0, 1.0), 2.0, 10.0, red, ink, steel, aa, px, day, false);
    c = gauge(c, p - m - vec2(0.455, 0.022), 0.300, 0.48 + 0.03 * sin(t * 0.07), 0.88, 6.0, red, ink, steel, aa, px, day, false);
    c = gauge(c, p - m, 0.405, 0.02 + 0.94 * rev + idle * step(0.02, rev), 0.80, 5.0, red, ink, steel, aa, px, day, true);
    return c;
}
