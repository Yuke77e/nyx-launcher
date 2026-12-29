// Quilted leather: padded diamonds, a double row of stitches, a lamp moving slowly over it.
float pad(vec2 q) { vec2 f = abs(fract(q) - 0.5) * 2.0; float a = 1.0 - pow(f.x, 3.2), b = 1.0 - pow(f.y, 3.2); return sqrt(max(a * b, 0.0)); }
vec3 scene(vec2 p) {
    float px = uSize.y / uUnit;
    vec2 u = p * px, k = vec2(1.0 / 104.0, 1.0 / 166.0);
    vec2 q = vec2(u.x * k.x + u.y * k.y, u.x * k.x - u.y * k.y) + vec2(0.18, 0.37);
    float e = 0.012, h = pad(q), hx = pad(q + e * vec2(1, 1)) - pad(q - e * vec2(1, 1)), hy = pad(q + e * vec2(1, -1)) - pad(q - e * vec2(1, -1));
    // the skin: small cells, folds near the seams
    vec2 g = u / 3.4;
    float gx = noise(g) - noise(g + vec2(0.35, 0)), gy = noise(g) - noise(g + vec2(0, 0.35)), fold = noise(vec2(q.x * 9.0, q.y * 9.0)) * (1.0 - h);
    vec3 n = normalize(vec3(-hx * 1.25 + gx * 0.34 + fold * 0.22, -hy * 1.05 + gy * 0.34 + fold * 0.16, 1.0));
    float t = uTime * 0.11;
    vec3 at = vec3(0.88 + 0.72 * sin(t), 0.18 + 0.30 * sin(t * 1.7 + 1.0), 0.62), l = normalize(at - vec3(p, 0.0)), v = vec3(0, 0, 1);
    float d = max(dot(n, l), 0.0), s = pow(max(dot(n, normalize(l + v)), 0.0), 26.0), near = 1.0 / (0.55 + 1.35 * dot(p - at.xy, p - at.xy));
    vec3 skin = uHue[0], c;
    if (uLight > 0.5) c = skin * (0.66 + 0.30 * d + 0.03 * near) + vec3(1.0, 0.98, 0.94) * s * 0.06 * near;
    else c = skin * (0.10 + 0.80 * d * near) + uHue[1 % uHues] * s * 0.20 * near;
    // the seam and its thread, one stitch after the other
    vec2 f = fract(q), m = min(f, 1.0 - f);
    float unit = 1.0 / length(k), sx = m.x * unit, sy = m.y * unit;
    float seam = min(sx, sy);
    c *= mix(uLight > 0.5 ? 0.66 : 0.30, 1.0, smoothstep(0.0, 4.5, seam));
    float along = (sx < sy ? q.y : q.x) * unit, stitch = smoothstep(0.66, 0.54, abs(fract(along / 12.0) - 0.5) * 2.0) , line = smoothstep(1.6, 0.7, abs(seam - 7.0)) * step(13.0, max(sx, sy));
    vec3 thread = uHue[1 % uHues] * (uLight > 0.5 ? 0.92 : 0.20 + 0.80 * near * d);
    return mix(c, thread, line * stitch * (uLight > 0.5 ? 0.85 : 0.80));
}
