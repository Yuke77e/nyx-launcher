// The sky outside: its hour, its clouds, its rain, its snow, its fog, its lightning.
uniform vec4 uSky[3];        // clouds, rain, snow, storm; fog, wind, night, moon; where the disc is (0 to 1), how bright, how white the sky behind is
float cloud(vec2 p) { float a = 0.0, k = 0.56; for (int i = 0; i < 4; i++) { a += k * noise(p); p = turn(0.5) * p * 2.07 + 3.1; k *= 0.5; } return a; }
vec3 scene(vec2 p) {
    float t = uTime, much = uSky[0].x, rain = uSky[0].y, snow = uSky[0].z, storm = uSky[0].w, fog = uSky[1].x, wind = uSky[1].y, night = uSky[1].z;
    vec3 top = uHue[0], mid = uHue[1 % uHues], low = uHue[2 % uHues], disc = uHue[3 % uHues], lit = uHue[4 % uHues], shade = uHue[5 % uHues];
    float y = p.y;
    vec3 c = mix(mix(top, mid, smoothstep(0.0, 0.58, y)), low, smoothstep(0.45, 1.08, y));
    vec2 at = vec2(uSky[2].x * uSize.x / uSize.y, uSky[2].y);
    float d = length(p - at), here = uSky[2].z;
    // stars
    if (night > 0.01) {
        for (int k = 0; k < 2; k++) {
            float f = k == 0 ? 34.0 : 70.0; vec2 g = p * f + float(k) * 9.0, i = floor(g), s = hash2(i);
            float r = length(g - i - 0.2 - 0.6 * s) / f * uSize.y, big = k == 0 ? 1.5 : 0.85;
            c += vec3(0.92, 0.95, 1.0) * smoothstep(big + 0.8, big * 0.2, r) * step(k == 0 ? 0.72 : 0.62, hash(i + 5.0)) * night * (0.45 + 0.45 * sin(t * (0.5 + s.y * 1.4) + s.x * 40.0)) * (k == 0 ? 0.95 : 0.55) * smoothstep(1.05, 0.35, y);
        }
    }
    // the sun, or the moon with its seas
    float r = uSky[1].w > 0.5 ? 0.050 : 0.060, halo = exp(-d * 5.2) * 0.42 + exp(-d * 1.9) * 0.20;
    c = mix(c, uSky[1].w > 0.5 && uLight < 0.5 ? mix(disc, vec3(0.42, 0.55, 0.95), 0.72) : disc, clamp(halo * here * (uLight > 0.5 ? 1.25 : 1.0), 0.0, 1.0));
    vec3 face = uSky[1].w > 0.5 ? disc * (0.94 + 0.06 * smoothstep(-0.4, 0.5, noise((p - at) * 26.0))) : mix(disc, vec3(1), 0.55);
    c = mix(c, face, smoothstep(0.0022, -0.0022, d - r) * min(1.0, here * 1.3));
    // clouds: a thick body lit from the disc, and a veil above it
    if (much > 0.01) {
        vec2 q = vec2(p.x * 0.95 - t * (0.010 + 0.030 * wind), p.y * 1.65);
        float bend = noise(q * 0.7 + vec2(0, t * 0.012)), n = cloud(q * 1.25 + bend * 0.35), low_ = cloud(q * 1.25 + bend * 0.35 + (at - p) / (0.30 + length(at - p)) * vec2(0.17, 0.24));
        float edge = mix(0.42, -0.62, much), a = smoothstep(edge, edge + 0.34, n + 0.10 * (0.5 - y)), sun = clamp((n - low_) * 1.7 + 0.45, 0.0, 1.0);
        vec3 body = mix(shade, lit, sun);
        body = mix(body, disc, 0.35 * here * exp(-d * 3.0));
        c = mix(c, body, a * mix(0.72, 0.94, much));
        float veil = cloud(vec2(q.x * 0.55 + t * 0.004, q.y * 1.7) + 9.0);
        c = mix(c, lit, 0.22 * smoothstep(-0.10, 0.55, veil) * min(1.0, much * 1.6));
    }
    // lightning: a few times a minute, two quick strokes, the clouds light up from inside
    if (storm > 0.01) {
        float slot = floor(t / 5.5), when = (0.1 + 0.8 * hash(vec2(slot, 3.0))) * 5.5, age = t - slot * 5.5 - when, x0 = 0.25 + 1.3 * hash(vec2(slot, 8.0));
        float flash = age < 0.0 ? 0.0 : exp(-age * 9.0) + 0.75 * step(0.16, age) * exp(-(age - 0.16) * 6.0);
        flash *= storm;
        c += vec3(0.62, 0.66, 0.92) * flash * (0.16 + 0.55 * exp(-length((p - vec2(x0, 0.12)) * vec2(1.1, 1.6)) * 2.2));
        float path = x0 + 0.10 * noise(vec2(y * 4.0, slot * 3.0)) + 0.035 * noise(vec2(y * 15.0, slot * 5.0)) + 0.012 * noise(vec2(y * 46.0, slot));
        float bolt = abs(p.x - path);
        c += vec3(0.90, 0.92, 1.0) * flash * (exp(-bolt * 340.0) + 0.30 * exp(-bolt * 34.0)) * smoothstep(0.95, 0.70, y) * step(0.02, y);
    }
    // rain in three depths
    if (rain > 0.01) for (int k = 0; k < 3; k++) {
        float z = float(k), f = 20.0 + 17.0 * z;
        vec2 q = p + vec2(p.y * (0.10 + 0.16 * wind), 0.0);
        q = vec2(q.x * f, q.y * (1.5 + 0.7 * z) - t * (2.3 - 0.35 * z) - 7.0 * hash(vec2(floor(q.x * f), z)));
        vec2 i = floor(q), g = q - i;
        float on = step(hash(i + z * 13.0), 0.25 + 0.55 * rain), l = 0.16 + 0.18 * hash(i + 2.0);
        float a = on * smoothstep(0.5, 0.0, abs(g.x - 0.5) * uSize.y / f / (1.9 - 0.4 * z)) * smoothstep(0.0, l, g.y) * smoothstep(l * 1.08, l, g.y);
        c = mix(c, mix(lit, uLight > 0.5 ? top * 0.40 : vec3(1), uLight > 0.5 ? 0.85 : 0.60), a * (0.60 - 0.13 * z) * min(1.0, rain * 1.7));
    }
    // snow in four depths, the nearest out of focus
    if (snow > 0.01) for (int k = 0; k < 4; k++) {
        float z = float(k), f = 5.0 + 4.5 * z;
        vec2 q = p * f + vec2(-t * (0.10 + 0.75 * wind) + 0.35 * sin(t * 0.4 + p.y * 3.0 + z), -t * (0.62 + 0.10 * z)) + z * 7.3;
        vec2 i = floor(q), s = hash2(i + z * 5.0);
        float rad = 0.034 + 0.080 * s.y * s.y, soft = k == 0 ? 0.075 : 0.030 + 0.01 * z;
        float a = smoothstep(rad + soft, rad - soft * 0.6, length(q - i - 0.2 - 0.6 * s)) * step(hash(i + 3.0), 0.22 + 0.50 * snow);
        c = mix(c, vec3(1), a * (k == 0 ? 0.34 : 0.85 - 0.13 * z) * min(1.0, snow * 2.0));
    }
    // fog lies in layers
    if (fog > 0.01) {
        float a = 0.55 + 0.5 * cloud(vec2(p.x * 0.7 - t * 0.012, p.y * 2.6 + t * 0.006)) + 0.25 * noise(vec2(p.x * 0.5 + t * 0.02, p.y * 5.0));
        c = mix(c, mix(lit, low, 0.4), clamp(a * smoothstep(-0.25, 0.75, y), 0.0, 1.0) * fog * 0.85);
    }
    return c;
}
