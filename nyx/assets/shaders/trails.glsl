// A road at night, seen with the shutter open: red going away, white coming.
vec3 scene(vec2 p) {
    float t = uTime;
    vec2 v = vec2(1.02 + 0.05 * sin(uTime * 0.05), 0.40);
    float y = p.y - v.y, px = 1.0 / uSize.y;
    vec3 sky = uLight > 0.5 ? mix(uBg, mix(uHue[0], vec3(1), 0.70), 0.55 * exp(-abs(y) * 5.0)) : uBg + uHue[2] * 0.115 * exp(-abs(y) * 6.5) * exp(-abs(p.x - v.x) * 0.9);
    vec3 glow = vec3(0);
    float sum = 0.0;
    for (int i = 0; i < 26; i++) {
        float k = float(i), away = k < 13.0 ? 1.0 : -1.0, s = hash(vec2(k, 5.0));
        float lane = floor(mod(k, 13.0) / 4.4), high = (0.055 + 0.075 * hash(vec2(k, 2.0))) * (k == 6.0 || k == 19.0 ? 3.4 : 1.0);
        high = i % 7 == 5 ? -0.16 - 0.10 * s : high;                   // lamps above the road
        float z = high / y;                                            // how far this light is on this row
        if (z < 0.02 || z > 9.0) continue;
        float bendx = 0.050 * z * z / (1.0 + 0.35 * z) * sin(uTime * 0.045) , x = away * (0.13 + 0.17 * lane + 0.05 * (s - 0.5)) * (i % 7 == 5 ? 1.7 : 1.0);
        float d = abs(p.x - v.x - bendx - x / z);
        float w = (0.0011 + 0.0016 * s) / z + 0.8 * px;
        float run = fract(z * 0.32 + away * t * (0.10 + 0.05 * s) + s * 7.0), burn = 0.35 + 0.65 * smoothstep(0.0, 0.25, run) * smoothstep(1.0, 0.55, run);
        float far = exp(-z * 0.34) * smoothstep(0.02, 0.16, z) * smoothstep(0.0, 0.035, abs(y));
        vec3 c = i % 7 == 5 ? uHue[2 % uHues] : away > 0.0 ? uHue[0] : uHue[1 % uHues];
        float a = burn * far * (exp(-d * d / (w * w)) + 0.20 * exp(-d / (w * 5.0)) + 0.045 * exp(-d / (w * 22.0)));
        glow += c * a; sum += a;
    }
    // wet asphalt gives a little of it back
    if (uLight > 0.5) return mix(sky, glow / max(sum, 0.001), min(sum * 0.85, 0.90));
    glow = 1.0 - exp(-glow * 1.35);
    return sky + glow * (1.0 - sky);
}
