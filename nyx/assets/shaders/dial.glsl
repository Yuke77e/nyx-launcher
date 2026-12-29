// The dial of a watch: lacquer with rays, waves cut across it, a bezel, applied marks, a hand that glides round once a minute.
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit, aa = 1.2 / px;
    bool day = uLight > 0.5;
    vec3 deep = uHue[0], lume = uHue[1 % uHues], red = uHue[2 % uHues];
    vec2 q = p - vec2(1.075, 0.500);
    float r = length(q), a = atan(q.x, -q.y), tilt = 0.35 * sin(t * 0.07);
    // rays: the light turns with the wrist
    float rays = 0.5 * noise(vec2(a * 60.0, 1.0)) + 0.5 * noise(vec2(a * 170.0, 5.0)), beam = pow(abs(cos(a - 0.75 - tilt)), 5.0) + 0.55 * pow(abs(cos(a + 0.95 - tilt)), 9.0);
    vec3 c = day ? mix(uBg, vec3(1.0), 0.35 * beam) * (0.985 + 0.018 * rays) : mix(deep, uBg, smoothstep(0.0, 0.92, r)) * (0.78 + 0.60 * beam) * (1.0 + 0.10 * rays);
    // the waves inside the ring
    float y = p.y + 0.0040 * sin(p.x * 34.0 + floor(p.y / 0.0230) * 0.9), wv = abs(fract(y / 0.0230) - 0.5), inside = smoothstep(0.352, 0.346, r);
    c += (day ? -0.030 : 0.050) * smoothstep(0.10, 0.0, wv) * inside * (day ? vec3(1.0) : lume);
    // the bezel
    float B = 0.462, wide = 0.046, bz = smoothstep(B - wide - aa, B - wide + aa, r) * smoothstep(B + wide + aa, B + wide - aa, r);
    vec3 cer = day ? mix(deep, vec3(1.0), 0.03) * (0.90 + 0.35 * beam) : uBg * 0.42 + deep * 0.30 * beam;
    c = mix(c, cer, bz);
    float rim = max(smoothstep(1.6 / px + aa, 0.0, abs(r - B - wide)), smoothstep(1.0 / px + aa, 0.0, abs(r - B + wide)));
    c = mix(c, day ? vec3(0.62, 0.64, 0.67) * (0.8 + 0.5 * beam) : lume * (0.28 + 0.62 * beam), rim * 0.85);
    vec3 cut = day ? vec3(0.96) : lume;
    float turn60 = a / (2.0 * PI) * 60.0, one = abs(fract(turn60 + 0.5) - 0.5) / 60.0 * 2.0 * PI * r, five = abs(fract(turn60 / 5.0 + 0.5) - 0.5) / 12.0 * 2.0 * PI * r, nth = mod(floor(turn60 / 5.0 + 0.5) + 12.0, 12.0);
    float bm = smoothstep(2.6 / px + aa, 2.6 / px - aa, five) * step(B - 0.024, r) * step(r, B + 0.024) * step(0.5, nth);
    bm = max(bm, smoothstep(0.8 / px + aa, 0.0, one) * step(B + 0.010, r) * step(r, B + 0.024) * 0.75 * step(0.5, nth));
    // a triangle at the top, it glows
    vec2 tr = vec2(abs(q.x), -q.y - B); float tri = smoothstep(aa, -aa, max(-(0.026 - tr.y) * 0.0 + tr.x * 0.87 - (tr.y + 0.022) * 0.50, tr.y - 0.022));
    c = mix(c, cut, max(bm * 0.80, tri * 0.95) * bz);
    // the marks on the dial, cut and polished
    float mk = step(0.3, r) * smoothstep((mod(nth, 3.0) < 0.5 ? 5.6 : 3.8) / px + aa, (mod(nth, 3.0) < 0.5 ? 5.6 : 3.8) / px - aa, five) * smoothstep(0.302, 0.304, r) * smoothstep(0.372, 0.370, r);
    float facet = step(0.0, fract(turn60 / 5.0 + 0.5) - 0.5);
    vec3 steel = day ? mix(vec3(0.38, 0.40, 0.43), vec3(0.74, 0.76, 0.79), facet) : lume * mix(0.42, 0.92, facet) * (0.75 + 0.4 * beam);
    c = mix(c, steel, mk);
    c = mix(c, day ? deep : lume, 0.55 * smoothstep(0.7 / px + aa, 0.0, one) * smoothstep(0.386, 0.388, r) * smoothstep(0.402, 0.400, r));
    // the small dial with its fine rings
    vec2 s = q - vec2(0.0, 0.176); float sr = length(s), sa = atan(s.x, -s.y), sub = smoothstep(0.092 + aa, 0.092 - aa, sr);
    vec3 pit = day ? uBg * (0.93 + 0.03 * sin(sr * 700.0)) : mix(deep, uBg, 0.70) * (0.85 + 0.12 * sin(sr * 700.0)) * (0.8 + 0.5 * pow(abs(cos(sa - 0.75 - tilt)), 5.0));
    c = mix(c, pit, sub);
    c = mix(c, day ? deep : lume, 0.50 * smoothstep(0.8 / px + aa, 0.0, abs(fract(sa / (2.0 * PI) * 12.0 + 0.5) - 0.5) / 12.0 * 2.0 * PI * sr) * step(0.074, sr) * step(sr, 0.086));
    vec2 sh = turn(t * 2.0 * PI / 720.0 + 0.8) * s; c = mix(c, day ? deep : lume, smoothstep(1.3 / px + aa, 0.0, abs(sh.x)) * step(-0.068, sh.y) * step(sh.y, 0.016) * 0.9);
    // the hand and its shade
    float at = t * 2.0 * PI / 60.0;
    for (int i = 0; i < 2; i++) {
        vec2 h = turn(at) * (i == 0 ? q - vec2(0.004, 0.009) : q);
        float w = mix(1.9, 0.9, clamp(-h.y / 0.40, 0.0, 1.0)) / px, hand = smoothstep(w + aa, w - aa * 0.5, abs(h.x)) * step(-0.398, h.y) * step(h.y, 0.085), hub = smoothstep(0.0125 + aa, 0.0125 - aa, length(h));
        hand = max(hand, smoothstep(0.0095 + aa, 0.0095 - aa, length(h - vec2(0.0, 0.074))));
        vec3 hc = mix(day ? deep : lume * 0.95, red, step(h.y, -0.262));
        if (i == 0) c *= 1.0 - (day ? 0.16 : 0.45) * max(hand, hub); else { c = mix(c, hc, hand); c = mix(c, day ? vec3(0.55, 0.57, 0.60) : lume * 0.8, hub); }
    }
    return c;
}
