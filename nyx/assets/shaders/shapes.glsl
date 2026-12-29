// Soft pebbles of flat colour, turning, melting into each other when they meet.
float cookie(vec2 p, float r, float n, float deep, float a) { float l = length(p), th = atan(p.y, p.x) + a; return l - r * (1.0 + deep * cos(th * n)); }
vec3 scene(vec2 p) {
    float t = uTime, d[5];
    vec2 at[5];
    d[0] = cookie(p - vec2(0.24 + 0.05 * sin(t * 0.07), 0.22 + 0.06 * cos(t * 0.09)), 0.30, 8.0, 0.055, t * 0.045);
    d[1] = cookie(p - vec2(1.52 + 0.06 * cos(t * 0.06), 0.18 + 0.05 * sin(t * 0.08)), 0.27, 4.0, 0.110, -t * 0.055);
    d[2] = cookie(p - vec2(0.92 + 0.10 * sin(t * 0.05 + 1.0), 0.70 + 0.06 * sin(t * 0.07)), 0.25, 12.0, 0.040, t * 0.06);
    d[3] = cookie(p - vec2(0.32 + 0.08 * cos(t * 0.055 + 2.0), 0.96 + 0.04 * sin(t * 0.09)), 0.22, 3.0, 0.085, -t * 0.04);
    d[4] = cookie(p - vec2(1.58 + 0.05 * sin(t * 0.065), 0.92 + 0.05 * cos(t * 0.06)), 0.31, 6.0, 0.060, t * 0.035);
    float all = 1e3, sum = 0.0;
    vec3 c = vec3(0);
    for (int i = 0; i < 5; i++) {
        float w = exp(-max(d[i], -0.12) * 26.0);
        c += uHue[i % uHues] * w; sum += w;
        float h = max(0.10 - abs(all - d[i]), 0.0) / 0.10;
        all = min(all, d[i]) - h * h * 0.025;
    }
    c /= sum;
    float aa = 1.2 / uSize.y, in_ = smoothstep(aa, -aa, all);
    float lit = clamp(0.5 + (p.y - 0.5) * 0.7 - (p.x - 0.89) * 0.25, 0.0, 1.0);
    vec3 body = uLight > 0.5 ? mix(c, vec3(1), 0.28 - 0.26 * lit) : c * mix(0.66, 0.40, lit);
    float glow = exp(-max(all, 0.0) * 9.0) * (1.0 - in_);
    return mix(uBg + (uLight > 0.5 ? (c - 1.0) * 0.05 : c * 0.07) * glow, body, in_ * (uLight > 0.5 ? 0.78 : 0.74));
}
