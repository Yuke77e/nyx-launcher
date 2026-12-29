// Cells of forged metal, cut like the vents of a supercar: light runs in their joints, and they light up with the engine.
vec3 cell(vec2 p) {                                            // xy: from its middle, z: which one it is
    vec2 r = vec2(1.0, 1.7320508), h = r * 0.5, a = mod(p, r) - h, b = mod(p - h, r) - h;
    bool n = dot(a, a) < dot(b, b); vec2 g = n ? a : b; vec2 id = p - g;
    return vec3(g, hash(floor(id * 4.0 + 0.5) + 17.0));
}
float hex(vec2 p) { p = abs(p); return max(dot(p, vec2(0.5, 0.8660254)), p.x); }
vec3 scene(vec2 p) {
    float t = uTime, rev = clamp(uPush, 0.0, 1.0), px = uSize.y; bool day = uLight > 0.5;
    vec3 gold = uHue[0], pale = uHue[1 % uHues], steel = uHue[2 % uHues];
    // seen from low on the right: the far ones are smaller
    vec2 q = p - vec2(0.889, 0.5); q = turn(-0.21) * q; float far = 1.0 + 0.20 * q.x - 0.14 * q.y; q /= far;
    float n = 7.2; vec2 s = q * n + vec2(0.13, 0.29);
    vec3 k = cell(s); vec2 g = k.xy, mid = s - g; float id = k.z, d = hex(g), aa = 1.3 * n / far / px;
    // they breathe, each at its own depth
    float deep = 0.5 + 0.5 * sin(t * 0.35 + id * 6.28 + mid.x * 0.5), wide = 0.462 - 0.012 * deep, rim = 0.085;
    float face = smoothstep(wide + aa, wide - aa, d), top = smoothstep(wide - rim + aa, wide - rim - aa, d);
    // which of the six sides: the slope of the chamfer
    float a = floor(atan(g.y, g.x) / 1.0471976 + 0.5) * 1.0471976; vec2 side = vec2(cos(a), sin(a));
    vec2 sun = normalize(vec2(cos(t * 0.09 + 2.3), -1.1)); float slope = dot(side, sun);
    // the wave of light that crosses them, and those the engine lights: from the lower left corner outwards
    float reach = (mid.x * 0.62 - mid.y * 0.9 + 6.2) / 12.0, wave = pow(0.5 + 0.5 * sin(reach * 9.0 - t * 0.55 + id * 0.8), 6.0);
    float on = smoothstep(0.0, 0.10, rev * 1.12 - reach - 0.10 * (id - 0.5)) * step(0.01, rev), lit = clamp(max(on * (0.72 + 0.28 * id), wave * 0.30), 0.0, 1.0);
    vec3 c, body;
    float brush = noise(vec2(dot(g, vec2(0.86, 0.5)) * 6.0 + id * 40.0, dot(g, vec2(-0.5, 0.86)) * 90.0));
    if (day) {
        body = uBg * (0.965 + 0.05 * deep) + 0.012 * brush - 0.05 * dot(g, sun) * 0.6;
        body = mix(body, mix(uBg, pale, 0.75) * (1.03 - 0.10 * smoothstep(0.10, 0.45, d)), lit * 0.85); body = mix(body, gold, lit * 0.30 * smoothstep(0.24, 0.40, d));
        vec3 cut = uBg * (0.90 + 0.20 * slope);
        c = mix(mix(uBg * 0.62, gold * 0.95, 0.35 + 0.55 * max(on, wave)), cut, face);
        c = mix(c, body, top);
        c += vec3(0.10) * smoothstep(2.0 * aa, 0.0, abs(d - wide + rim)) * max(slope, 0.0);
    } else {
        body = uBg * (0.85 + 0.75 * deep) + steel * (0.018 + 0.020 * brush) - 0.030 * dot(g, sun);
        body += steel * 0.05 * smoothstep(0.35, -0.45, dot(g, -sun));
        // lit from the joint inwards: the light grazes the face and dies towards its middle
        body += gold * (on * (0.045 + 0.55 * pow(smoothstep(0.02, 0.42, d), 2.6)) + 0.10 * wave * smoothstep(0.10, 0.42, d));
        vec3 cut = steel * (0.075 + 0.150 * max(slope, 0.0)) + gold * lit * 0.22 * max(-slope + 0.4, 0.0);
        // the joint: a line of light at the bottom of a groove
        float groove = smoothstep(wide - 0.01, 0.5, d);
        c = mix(gold * (0.050 + 0.95 * lit) * (0.35 + 0.65 * groove) + pale * lit * lit * 0.35 * groove, cut, face);
        c = mix(c, body, top);
        c += steel * 0.24 * smoothstep(1.8 * aa, 0.0, abs(d - wide + rim)) * max(slope, 0.0);
        c *= 1.0 - 0.38 * smoothstep(0.35, 1.15, length((p - vec2(0.889, 0.5)) * vec2(0.8, 1.1)));
    }
    return c;
}
