// The drawing of the car on its sheet, squared paper under it; a light goes over it as if it were being copied.
uniform sampler2D uMap;
vec3 scene(vec2 p) {
    float px = uSize.y / uUnit;
    vec2 u = p * px;
    vec3 ink = uHue[0], c = uBg;
    // the paper: its tone is not quite even
    c = mix(c, uHue[1 % uHues], (uLight > 0.5 ? 0.35 : 0.55) * smoothstep(1.25, 0.1, length(p - vec2(0.95, 0.42))));
    c *= 1.0 + 0.030 * noise(p * 5.0) + 0.018 * noise(p * 190.0);
    vec2 g = abs(fract(u / 20.0 - 0.5) - 0.5) * 20.0, k = abs(fract(u / 100.0 - 0.5) - 0.5) * 100.0;
    float thin = max(smoothstep(1.0, 0.2, g.x), smoothstep(1.0, 0.2, g.y)), wide = max(smoothstep(1.2, 0.3, k.x), smoothstep(1.2, 0.3, k.y));
    c = mix(c, ink, max(thin * (uLight > 0.5 ? 0.10 : 0.065), wide * (uLight > 0.5 ? 0.20 : 0.14)));
    float line = texture(uMap, vAt).r;
    float at = fract(uTime * 0.045) * 2.6 - 0.4, far = p.x - at, scan = exp(-far * far * 240.0) + 0.55 * smoothstep(-0.55, 0.0, far) * step(far, 0.0);
    c = mix(c, ink, line * min(1.0, (uLight > 0.5 ? 0.66 : 0.58) + 0.42 * scan));
    c += (uLight > 0.5 ? -0.035 : 0.055) * exp(-far * far * 900.0) * (uLight > 0.5 ? vec3(1.0, 0.6, 0.2) : vec3(0.6, 0.85, 1.0));
    return c;
}
