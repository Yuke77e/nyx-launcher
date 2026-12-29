// A racing game of long ago: big points, few colours, a road that comes, palms, a sun going down.
vec3 scene(vec2 p0) {
    float rows = 120.0, t = uTime;
    vec2 g = floor(p0 * rows), p = (g + 0.5) / rows;
    bool day = uLight > 0.5;
    vec3 sun = uHue[0], pink = uHue[1 % uHues], deep = uHue[2 % uHues], road = uHue[3 % uHues];
    float line = 0.50, chk = mod(g.x + g.y, 2.0);
    vec3 c;
    if (p.y < line) {
        // the sky in steps, one running into the next by a pattern of points
        float k = p.y / line * 6.0, s = floor(k), f = k - s; s += f > 0.70 && chk > 0.5 ? 1.0 : 0.0; k = clamp(s / 6.0, 0.0, 1.0);
        c = day ? mix(mix(uBg, deep, 0.55), mix(uBg, pink, 0.45), k) : mix(uBg, mix(deep, pink, k * 0.75), 0.14 + 0.62 * k);
        if (!day) { float st = hash(g + 7.0); c += step(0.9965, st) * (0.45 + 0.35 * sin(t * 2.0 + st * 900.0)) * (1.0 - k); }
        // the sun, cut into stripes
        vec2 q = p - vec2(1.06, line - 0.150); float r = length(q);
        float cut = q.y > 0.0 ? step(0.42 + q.y * 1.7, fract(q.y * 24.0)) : 1.0;
        if (r < 0.170 && cut > 0.0) c = mix(sun, pink, clamp(floor((q.y + 0.17) * 18.0) / 7.0, 0.0, 1.0)) * (day ? 1.0 : 0.94);
        // two rows of hills
        for (int i = 0; i < 2; i++) {
            float z = float(i), x = p.x + t * (0.003 + 0.006 * z) , hi = line - (0.115 - 0.045 * z) * (0.55 + 0.45 * noise(vec2(x * (3.0 + 2.4 * z), 5.0 + z * 9.0))) - 0.012 * step(0.0, noise(vec2(x * 19.0, z)));
            if (p.y > floor(hi * rows) / rows) c = day ? mix(uBg, i == 0 ? deep : pink * 0.7, i == 0 ? 0.55 : 0.62) : mix(uBg, i == 0 ? deep : road, i == 0 ? 0.62 : 0.50) * (i == 0 ? 0.75 : 0.55);
        }
        // palms go by on both sides
        for (int i = 0; i < 4; i++) {
            float a = fract(t * 0.045 + float(i) * 0.25), z = a * a, side = i % 2 == 0 ? -1.0 : 1.0, x = 1.0 + side * (0.10 + 1.25 * z), h = 0.035 + 0.42 * z, foot = line + 0.32 * z;
            vec2 o = (p - vec2(x, foot - h)) / h;
            float lean = 0.10 * o.y * o.y * side, trunk = step(abs(o.x + lean - 0.10 * side), 0.035) * step(0.0, o.y) * step(o.y, 1.0);
            float ang = atan(o.y, o.x), leaf = step(length(o * vec2(1.0, 1.25)), 0.42 * (0.45 + 0.55 * abs(cos(ang * 3.5 + 0.4)))) * step(o.y, 0.20 + 0.3 * abs(o.x));
            if (trunk + leaf > 0.0 && z > 0.02) c = day ? mix(uBg, road, 0.72) : uBg * 0.55 + deep * 0.05;
        }
        return c;
    }
    float y = p.y - line, z = 0.10 / max(y, 0.004), bend = 0.10 * sin(t * 0.09) * z * 0.35, way = 1.0 + bend, x = (p.x - way) * z * 6.0, run = z * 3.4 + t * 3.0;
    float band = step(0.5, fract(run)), e = abs(x);
    vec3 grass = day ? mix(uBg, deep, 0.32 + 0.10 * band) : mix(uBg, deep, 0.24 + 0.14 * band), tar = day ? mix(uBg, road, 0.30 + 0.05 * band) : mix(uBg, road, 0.24 + 0.07 * band);
    c = grass;
    if (e < 2.55) c = mix(day ? vec3(1) : vec3(0.90, 0.88, 0.96), pink, band) * (day ? 0.98 : 0.80);
    if (e < 2.25) c = tar;
    if (e < 0.055 + 0.01 * z && fract(run * 0.5) < 0.5 || abs(e - 2.05) < 0.045) c = day ? vec3(1) : mix(tar, sun, 0.72);
    // the sun lies on it
    if (!day) c += sun * 0.10 * exp(-abs(p.x - 1.06) * 5.0) * exp(-y * 5.0);
    return c;
}
