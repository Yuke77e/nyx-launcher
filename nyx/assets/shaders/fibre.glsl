// Woven carbon under lacquer, two stripes of paint across it, a lamp passing over.
vec3 scene(vec2 p) {
    float px = uSize.y / uUnit;                        // the height of the screen, in units
    vec2 u = p * px;
    // twill: each thread goes over two and under two, one step further on each row
    vec2 q = u / 9.0, i = floor(q), f = q - i - 0.5;
    float over = step(mod(i.x + i.y, 4.0), 1.5), across = over > 0.5 ? f.x : f.y, along = over > 0.5 ? f.y : f.x;
    float part = mod(i.x + i.y, 2.0) - 0.5 + along, round_ = sqrt(max(0.0, 1.0 - across * across * 3.4));
    float hair = 0.93 + 0.07 * sin(across * 42.0);
    // threads shine when the lamp stands across them
    float t = uTime * 0.16, wide = p.x * 0.9 + p.y * 0.55;
    float lamp = sin(wide * 2.1 - t * 1.7 + 0.6) * 0.5 + 0.5, lamp2 = sin(wide * 2.1 - t * 1.7 + 2.3) * 0.5 + 0.5;
    float shine = (over > 0.5 ? lamp : lamp2) * round_ * (0.70 + 0.30 * cos(part * PI * 0.9)) * hair;
    vec3 c;
    if (uLight > 0.5) c = uBg * (0.925 + 0.085 * shine);
    else c = uBg + (vec3(0.105, 0.110, 0.122) * shine + 0.012) * (0.55 + 0.65 * smoothstep(1.35, 0.0, length(p - vec2(1.05, 0.25))));
    // the paint: a broad stripe and a thin one, leaning forward
    float s = u.x + u.y * 0.52 - 1012.0, aa = 0.9;
    float broad = smoothstep(-74.0 - aa, -74.0 + aa, s) * smoothstep(74.0 + aa, 74.0 - aa, s), thin = smoothstep(90.0 - aa, 90.0 + aa, s) * smoothstep(104.0 + aa, 104.0 - aa, s);
    vec3 paint = mix(uHue[0], uHue[1 % uHues], thin);
    // chevrons run along the broad stripe, faster with the car
    float run = fract((u.y + abs(s) * 0.55) / 118.0 + uTime * (0.045 + 0.40 * uSpeed));
    paint *= 1.0 - broad * (uLight > 0.5 ? 0.10 : 0.20) * smoothstep(0.50, 0.515, run) * smoothstep(0.985, 0.97, run);
    c = mix(c, paint * (uLight > 0.5 ? 1.0 : 0.80 + 0.16 * lamp), max(broad, thin));
    // the lacquer: a long soft reflection, and a narrow one that passes from time to time
    float band = exp(-pow((wide - 0.55 - 0.10 * sin(t * 0.8)) * 3.1, 2.0)), pass = fract(uTime * (0.035 + 0.05 * uSpeed)) * 4.2 - 0.9;
    c += (uLight > 0.5 ? 0.030 : 0.050) * band + (uLight > 0.5 ? 0.10 : 0.13) * exp(-pow((p.x * 0.95 + p.y * 0.5 - pass) * 9.0, 2.0));
    return c;
}
