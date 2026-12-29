// The bottom of a pool: the surface gathers the sun in a moving net.
float net(vec2 p, float t) {
    // waves bend the net: no straight side anywhere
    for (float k = 1.0; k < 3.5; k += 1.0) p += (0.30 / k) * sin(p.yx * (1.35 * k) + vec2(t * 0.55, -t * 0.47) * k + vec2(1.7, 4.2) * k);
    vec2 i = floor(p), f = p - i;
    float a = 8.0, b = 8.0;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        vec2 g = vec2(x, y), h = hash2(i + g);
        vec2 d = g + 0.5 + 0.42 * sin(t * (0.5 + 0.35 * h.x) + 6.2832 * h) - f;
        float l = dot(d, d);
        if (l < a) { b = a; a = l; } else if (l < b) b = l;
    }
    return sqrt(b) - sqrt(a);
}
vec3 scene(vec2 p) {
    float t = uTime * 0.62;
    vec2 q = p * vec2(3.9, 4.8);
    float a = net(q, t), b = net(turn(0.7) * q * 0.62 + 9.0, t * 0.8 + 3.0);
    // thin and bright where two waves meet, a pale halo around
    float sun = pow(max(1.0 - a * 1.5, 0.0), 6.0) * (0.45 + 0.9 * noise(q * 1.3 + t * 0.2)) + 0.30 * pow(max(1.0 - a, 0.0), 3.0) + 0.42 * pow(max(1.0 - b * 1.3, 0.0), 5.0);
    float fall = smoothstep(1.80, 0.05, length(p - vec2(0.45, -0.15))), depth = noise(p * 1.1 + t * 0.03) * 0.5 + 0.5;
    vec3 deep = uHue[0], mid = uHue[1 % uHues], lit = uHue[2 % uHues];
    if (uLight > 0.5) { vec3 c = mix(mid, deep, clamp(depth * 0.55 + p.y * 0.35 - fall * 0.25, 0.0, 1.0)); return mix(c, lit, min(0.88, sun * (0.42 + 0.50 * fall))); }
    vec3 c = mix(uBg, deep, 0.25 + 0.75 * fall) + mid * 0.22 * fall * depth;
    return c + lit * sun * (0.05 + 0.46 * fall * fall);
}
