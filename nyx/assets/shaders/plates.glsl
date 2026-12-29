// The shell of a console of the year 2000: bevelled plates of bluish metal, a carbon bar of printed dots, amber lamps, a disc under its lid.
float box(vec2 p, vec2 b, float r) { vec2 q = abs(p) - b + r; return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r; }
/** A plate laid on c: its shadow, its bevel lit from above, its brushed face. */
vec3 plate(vec3 c, vec2 p, vec2 at, vec2 half_, float r, vec3 col, float px, bool day, float up) {
    vec2 q = p - at; float d = box(q, half_, r), aa = 1.0 / px, e = 0.0085;
    c *= 1.0 - (day ? 0.30 : 0.55) * smoothstep(0.022, -0.004, box(q - vec2(0.003, 0.010), half_, r));
    float in_ = smoothstep(aa, -aa, d); if (in_ <= 0.0) return c;
    vec2 g = vec2(box(q + vec2(0.001, 0.0), half_, r) - box(q - vec2(0.001, 0.0), half_, r), box(q + vec2(0.0, 0.001), half_, r) - box(q - vec2(0.0, 0.001), half_, r)); g = normalize(g + 1e-5) * up;
    float lit = dot(g, normalize(vec2(-0.45, -1.0))), bev = smoothstep(-e - aa, -e + aa, d);
    vec3 f = col * (1.06 - 0.16 * (q.y / half_.y * 0.5 + 0.5)) * (1.0 + (day ? 0.022 : 0.050) * noise(vec2(p.x * 5.0, p.y * 330.0)));
    vec3 b = lit > 0.0 ? mix(col, vec3(1.0), lit * (day ? 0.85 : 0.42)) : mix(col, uHue[1] * (day ? 0.9 : 0.35), -lit * 0.85);
    return mix(c, mix(f, b, bev), in_);
}
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y, aa = 1.2 / px, play = clamp(uPush, 0.0, 1.0); bool day = uLight > 0.5;
    vec3 metal = uHue[0], deep = uHue[1 % uHues], amber = uHue[2 % uHues], ink = uHue[3 % uHues];
    vec3 c = metal * (day ? 0.80 : 0.62);
    // the bar across the top and the one along the foot: printed dots, larger towards one end
    for (int i = 0; i < 2; i++) {
        float y0 = i == 0 ? 0.0 : 0.915, y1 = i == 0 ? 0.060 : 1.0; if (p.y < y0 || p.y > y1) continue;
        vec2 s = turn(0.785) * p * 95.0, f = fract(s) - 0.5; float k = i == 0 ? p.x / 1.78 : 1.0 - p.x / 1.78;
        vec3 bar = day ? mix(ink, metal, 0.62) : ink; c = mix(bar, mix(bar, metal, day ? 0.75 : 0.42), smoothstep(0.03, -0.03, length(f) - 0.46 * k));
        float n = 15.0, x = p.x / 1.778 * n, q = floor(x); float on = step(0.12, abs(fract(x) - 0.5)) * 0.0 + smoothstep(0.012, 0.010, length((vec2(fract(x) - 0.5, 0.0)) * 1.778 / n + vec2(0.0, p.y - (i == 0 ? 0.030 : 0.957))));
        float run = play > 0.02 ? pow(0.5 + 0.5 * sin(t * 3.1 - q * 0.62), 4.0) * play : 0.0, lit = max(0.22, max(run, 0.55 * step(0.82, hash(vec2(q, floor(t * 0.4))))));
        c = mix(c, amber * lit + 0.25 * lit * lit, on); c += amber * 0.25 * lit * exp(-length(vec2((fract(x) - 0.5) * 1.778 / n, p.y - (i == 0 ? 0.030 : 0.957))) * 60.0);
    }
    vec3 a = metal, b = mix(metal, deep, day ? 0.22 : 0.30);
    c = plate(c, p, vec2(0.300, 0.272), vec2(0.292, 0.200), 0.020, a, px, day, 1.0);
    c = plate(c, p, vec2(0.300, 0.692), vec2(0.292, 0.208), 0.020, b, px, day, 1.0);
    c = plate(c, p, vec2(1.190, 0.487), vec2(0.580, 0.415), 0.034, a, px, day, 1.0);
    // slots for the air, cut in the first plate
    for (int i = 0; i < 6; i++) c = plate(c, p, vec2(0.108 + 0.0 , 0.150 + 0.034 * float(i)), vec2(0.070, 0.0085), 0.0085, deep * (day ? 0.62 : 0.30), px, day, -1.0);
    // tracks of copper on the second one, a spark now and then
    for (int i = 0; i < 7; i++) {
        float f = float(i), y = 0.545 + 0.048 * f, x0 = 0.16 + 0.05 * hash(vec2(f, 3.0)), k = 0.40 + 0.022 * f, yy = p.x < k ? y : y + clamp(p.x - k, 0.0, 0.045) * (f < 3.5 ? -1.0 : 1.0) * 0.55;
        float d = abs(p.y - yy), in_ = step(0.030, p.x) * step(p.x, 0.570), s = fract(t * (0.13 + 0.05 * hash(vec2(f, 8.0))) + hash(vec2(f, 1.0))) * 1.3;
        c = mix(c, mix(b, day ? vec3(1.0) : metal * 2.2, day ? 0.55 : 0.55), smoothstep(0.0022 + aa, 0.0022 - aa, d) * in_ * 0.8);
        c = mix(c, amber * 1.1, smoothstep(0.0034, 0.0010, d) * in_ * exp(-pow((p.x - s) * 34.0, 2.0)));
        c = mix(c, day ? deep : metal * 1.8, smoothstep(aa, -aa, abs(length(p - vec2(0.035, y)) - 0.0075) - 0.0022));
    }
    // the lid: a ring turned in the shell, smoked glass, the disc and its rainbow
    vec2 q = p - vec2(1.190, 0.487); float r = length(q), an = atan(q.y, q.x), R = 0.385;
    float ring = abs(r - R) - 0.016; vec2 g = q / max(r, 1e-4) * sign(r - R); float l = dot(g, normalize(vec2(-0.45, -1.0)));
    c = mix(c, mix(a, l > 0.0 ? vec3(1.0) : deep * (day ? 1.0 : 0.4), abs(l) * (day ? 0.75 : 0.55)), smoothstep(aa, -aa, ring));
    if (r < R - 0.014) {
        float turn_ = t * 2.2 * play, disc = smoothstep(aa, -aa, r - 0.345) * smoothstep(-aa, aa, r - 0.052);
        vec3 well = ink * (day ? 1.0 : 0.55);
        float fan = pow(abs(cos(an - 0.9 + 0.10 * sin(t * 0.3))), 22.0) + 0.6 * pow(abs(cos(an + 0.55 - 0.08 * sin(t * 0.23))), 34.0);
        vec3 rain = 0.5 + 0.5 * cos(6.2832 * (r * 5.2 + 0.05 * sin(an * 2.0)) + vec3(0.0, 2.1, 4.2));
        vec3 silver = mix(deep, metal, day ? 0.80 : 0.42) * (0.82 + 0.10 * cos(an * 2.0 - 1.8)) + rain * fan * (day ? 0.34 : 0.40) + 0.16 * fan;
        silver *= 1.0 + 0.030 * sin(r * 900.0);
        // the printed part near the middle turns with it
        float lab = smoothstep(aa, -aa, r - 0.150), an2 = fract((an + turn_) / 6.2832), sect = max(smoothstep(aa, -aa, abs(r - 0.128) - 0.010) * smoothstep(0.62, 0.61, an2), smoothstep(aa, -aa, abs(r - 0.104) - 0.004) * smoothstep(0.30, 0.31, an2));
        silver = mix(silver, mix(ink, amber, sect), lab * 0.88); silver = mix(silver, metal, smoothstep(aa, -aa, abs(r - 0.150) - 0.0016));
        silver = mix(silver, metal * 1.1, smoothstep(aa, -aa, r - 0.072));
        c = mix(well, silver, disc);
        c = mix(c, plate(well, p, vec2(1.190, 0.487), vec2(0.036), 0.036, metal, px, day, 1.0), smoothstep(aa, -aa, r - 0.050));
        // the glass over it
        c = mix(c, day ? vec3(1.0) : metal, (day ? 0.30 : 0.13) * smoothstep(0.012, -0.012, box(turn(0.5) * (q + vec2(0.13, 0.19)), vec2(0.23, 0.075), 0.075)));
        c *= mix(1.0, 0.72, smoothstep(R - 0.060, R - 0.014, r));
    }
    return c;
}
