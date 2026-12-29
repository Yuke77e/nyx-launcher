// The user's car in a dark studio: arches of light stand one behind the other over it and glide along the paint.
// uMap: for each point of the picture, where along the studio its reflection lands and how much it reflects; uMap2: the car
// under a grey light, and how much of the floor it hides. The floor's own reflection of the car is in there too.
uniform highp sampler2D uMap; uniform sampler2D uMap2;
float arch(float z, float every, float wide, float soft) {
    float a = abs(fract(z / every) - 0.5) * every;
    return smoothstep(wide + soft, wide - soft * 0.3, a);
}
vec3 scene(vec2 p) {
    vec2 at = vec2(p.x * uSize.y / uSize.x, p.y);
    float t = uTime * 0.42; bool day = uLight > 0.5;
    vec4 m = texture(uMap, at); vec2 k = texture(uMap2, at).rg;
    float z = m.r, g = m.g, luma = k.r, over = clamp(k.g, 0.0, 1.0);
    float fine_ = min(fwidth(z), 4.0), keen = 1.0 / (1.0 + fine_ * 0.55);
    // one broad arch that travels, narrow ones that stand between; the neighbours are asked too, or the spokes would have teeth
    float broad = 0.0, thin = 0.0, halo = arch(z - t, 9.0, 0.4, 2.6); vec2 one = 1.0 / vec2(textureSize(uMap, 0)); g = 0.0;
    for (int i = 0; i < 4; i++) {
        vec2 n = texture(uMap, (floor(at / one) + 0.5 + vec2(float(i & 1), float(i >> 1)) - step(fract(at / one), vec2(0.5))) * one).rg;
        broad += 0.25 * n.g * arch(n.r - t, 9.0, 0.62, 0.16 + fine_); thin += 0.25 * n.g * arch(n.r - t + 2.1, 9.0, 0.10, 0.05 + fine_); g += 0.25 * n.g;
    }
    broad /= max(g, 1e-3); thin /= max(g, 1e-3);
    float lit = (broad + 0.7 * thin) * keen + 0.22 * halo;
    vec3 lamp = uHue[0], tint = uHue[1 % uHues], paint = uHue[2 % uHues];
    // the wall at the back, and the pool of light on the floor under the car
    float wall = 0.655 - 0.03 * at.x, low = smoothstep(wall - 0.10, wall + 0.05, p.y);
    vec2 q = (at - vec2(0.55, 0.60)) * vec2(1.0, 1.25); float pool = exp(-dot(q, q) * 6.0);
    float beam = 0.0;
    for (int i = 0; i < 3; i++) { float x = 0.30 + 0.62 * float(i) + 0.05 * sin(uTime * 0.07 + float(i) * 2.0); beam += exp(-pow((p.x - x - (p.y - 0.1) * 0.16) * 5.2, 2.0)); }
    vec3 c;
    if (day) {
        c = mix(uBg * 1.02, uBg * 0.90, low) + 0.07 * pool - 0.05 * (1.0 - pool) * low;
        c += vec3(0.05) * beam * (1.0 - low) * smoothstep(0.62, 0.0, p.y);
        vec3 body = pow(luma, 0.80) * 1.16 * mix(vec3(1.0), paint * 1.25, 0.55);
        c = mix(c, body, over) + g * lit * lamp * 0.42;
        c = mix(c, c * mix(vec3(1.0), tint * 1.3, 0.3), 0.25 * over * halo);
    } else {
        c = uBg * (1.0 + 1.1 * pool) + tint * (0.050 * pool + 0.030 * beam * (1.0 - low) * smoothstep(0.70, 0.0, p.y));
        c += tint * 0.05 * exp(-abs(p.y - wall) * 26.0) * (0.35 + pool);
        c *= 1.0 - over;
        c += luma * luma * mix(vec3(1.0), paint, 0.75) * 0.88 + luma * paint * 0.13;
        c += g * lit * mix(lamp, tint, 0.35 * (1.0 - broad)) * 0.86;
    }
    return c;
}
