// Veils of light, each a sheet seen almost edge on: bright where it folds, fibres running along it.
vec4 veil(vec2 p, float k, float t) {
    float x = p.x * 0.62 + k * 1.7;
    float mid = 0.50 + 0.19 * sin(x * 3.1 + t * 0.15 + k * 2.1) + 0.09 * sin(x * 5.9 - t * 0.11 + k * 4.0);
    float twist = sin(x * 2.4 - t * 0.12 + k * 1.3), wide = 0.05 + 0.27 * abs(twist), side = smoothstep(-0.30, 0.30, twist);
    float d = (p.y - mid) / wide;
    // sharp on its fold, fading to one side, then to the other as it turns over
    float below = smoothstep(-0.10, 0.04, d) * exp(-max(d, 0.0) * 2.5), above = smoothstep(-0.10, 0.04, -d) * exp(-max(-d, 0.0) * 2.5);
    float sheet = mix(above, below, side), fold = exp(-abs(p.y - mid) * 62.0) + 0.35 * exp(-abs(p.y - mid) * 15.0);
    float fibre = 0.66 + 0.40 * noise(vec2(x * 1.3 + t * 0.03, d * 7.0 + k * 7.0)) + 0.22 * noise(vec2(x * 2.0 - t * 0.02, d * 21.0 + k));
    float ends = smoothstep(-0.25, 0.40, p.x) * smoothstep(2.05, 1.35, p.x);
    return vec4(hue(x * 0.20 + abs(d) * 0.07 + t * 0.006 + k * 0.21), ends * (sheet * fibre * 0.78 + fold * 0.62));
}
vec3 scene(vec2 p) {
    vec3 c = uBg;
    for (int i = 0; i < 3; i++) {
        vec4 v = veil(p, float(i), uTime);
        float a = v.a * (i == 0 ? 1.0 : i == 1 ? 0.60 : 0.42);
        c = uLight > 0.5 ? mix(c, mix(v.rgb, vec3(1), 0.22), min(a * 0.80, 0.85)) : c + v.rgb * a * (1.0 - c * 0.7) * 0.85;
    }
    return c;
}
