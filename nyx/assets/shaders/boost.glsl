// A turbo from the front, inside its own gauge: the wheel turns faster and the housing glows as the pressure rises.
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit, aa = 1.4 / px, push = clamp(uPush, 0.0, 1.0);
    bool day = uLight > 0.5;
    vec3 hot = uHue[0], heat = uHue[1 % uHues], ink = uHue[2 % uHues];
    vec2 q = p - vec2(1.02, 0.54);
    float r = length(q), a = atan(q.x, -q.y);
    vec3 c = uBg * (day ? 1.02 - 0.06 * r : 1.25 - 0.55 * r);
    // the wheel: main blades and shorter ones between, bent backwards
    float R = 0.265, sweep = a + 1.05 * smoothstep(0.05, R, r) - t * 1.4, n = 7.0;
    float k = fract(sweep / (2.0 * PI) * n), k2 = fract(sweep / (2.0 * PI) * n + 0.5), wheel = smoothstep(R + aa, R - aa, r);
    float blade = smoothstep(0.0, 0.10, k) * (1.0 - k), split = r > 0.145 ? smoothstep(0.0, 0.10, k2) * (1.0 - k2) : 0.0;
    float metal = 0.20 + 0.65 * blade + 0.35 * split, hub = smoothstep(0.060 + aa, 0.060 - aa, r), nut = smoothstep(0.026 + aa, 0.026 - aa, max(abs(q.x * 0.866 + q.y * 0.5), max(abs(q.y), abs(q.x * 0.866 - q.y * 0.5))));
    vec3 steel = day ? vec3(0.80, 0.80, 0.80) * (0.70 + 0.34 * metal) : ink * (0.030 + 0.150 * metal);
    steel += (day ? 0.06 : 0.10) * ink * pow(0.5 + 0.5 * cos(a * 2.0 + 0.8), 6.0) * blade;
    steel = mix(steel, day ? vec3(0.86) : ink * 0.20 * (1.0 - r * 7.0), hub); steel = mix(steel, day ? vec3(0.60) : ink * 0.34, nut);
    c = mix(c, steel, wheel * (day ? 0.55 : 0.95));
    // the mouth of the housing, red with heat
    float lip = exp(-pow((r - R - 0.022) * 62.0, 2.0)), glow = exp(-abs(r - R - 0.03) * (15.0 - 7.0 * push));
    float warm = 0.10 + 0.90 * push + 0.03 * sin(t * 0.8);
    if (day) { c = mix(c, vec3(0.58), lip * 0.55); c = mix(c, heat, glow * 0.42 * warm); }
    else { c += ink * lip * 0.16 * (0.55 + 0.45 * cos(a + 0.6)); c += mix(hot, heat, 0.35 + 0.5 * glow * push) * glow * 0.62 * warm; }
    // the gauge around it: marks, the red part, the needle
    float from = -2.25, to = 2.25, v = (a - from) / (to - from), on = step(0.0, v) * step(v, 1.0), G = 0.430;
    float big = abs(fract(v * 8.0 + 0.5) - 0.5) / 8.0 * (to - from) * r, small = abs(fract(v * 40.0 + 0.5) - 0.5) / 40.0 * (to - from) * r;
    float edge = 0.5 * (to - from) / 80.0;
    on = smoothstep(-edge, 0.0, v * (to - from)) * smoothstep(to - from + edge, to - from, v * (to - from));
    float marks = smoothstep(2.0 / px + aa, 2.0 / px - aa * 0.5, big) * smoothstep(G - 0.052, G - 0.050, r) * smoothstep(G, G - 0.002, r);
    marks = max(marks, 0.7 * smoothstep(0.9 / px + aa, 0.0, small) * smoothstep(G - 0.028, G - 0.026, r) * smoothstep(G, G - 0.002, r)) * on;
    float red = step(0.78, v), arc = smoothstep(2.0 / px + aa, 2.0 / px - aa, abs(r - G - 0.012)) * on;
    vec3 mc = mix(ink, hot, red);
    if (day) c = mix(c, mix(vec3(0.16), hot, red), max(marks * 0.62, arc * (0.25 + 0.55 * red))); else c += mc * max(marks * 0.62, arc * (0.20 + 0.60 * red));
    // how far the pressure has come
    float lit = smoothstep(push + 0.004, push - 0.004, v) * on * smoothstep(0.011 + aa, 0.011 - aa, abs(r - G - 0.045));
    float rest = on * smoothstep(0.011 + aa, 0.011 - aa, abs(r - G - 0.045));
    c = day ? mix(c, mix(heat, hot, v), lit * 0.8) : c + mix(heat, hot, v) * lit * 0.72;
    c = mix(c, day ? vec3(0.5) : ink, rest * (1.0 - lit) * (day ? 0.14 : 0.05));
    float na = from + (to - from) * push, d = abs(sin(a - na)) * r, ahead = step(0.0, cos(a - na));
    float needle = ahead * smoothstep(0.0042 + aa, 0.0042 - aa, d) * smoothstep(0.315, 0.318, r) * smoothstep(G + 0.030, G + 0.027, r);
    c = mix(c, hot * (day ? 0.95 : 1.05), needle);
    if (!day) c += hot * ahead * exp(-d * 60.0) * smoothstep(0.29, 0.33, r) * smoothstep(G + 0.06, G, r) * 0.16;
    return c;
}
