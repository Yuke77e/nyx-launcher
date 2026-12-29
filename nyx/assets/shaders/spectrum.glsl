// The display of a car stereo of the nineties: columns of small bars that dance while the music plays, blue-green on smoked glass.
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit, aa = 1.3 / px, live = clamp(uPush, 0.0, 1.0);
    bool day = uLight > 0.5;
    vec3 on = uHue[0], hot = uHue[1 % uHues], c = uBg * (day ? 1.02 - 0.05 * p.y : 1.0);
    float n = 44.0, wide = 1.7778 / n, i = floor(p.x / wide), f = fract(p.x / wide), foot = 0.76, step_ = 0.0205;
    // how high each column is: low notes slow and heavy, high ones quick
    float beat = pow(0.5 + 0.5 * sin(t * 4.1), 3.0), q = i / n;
    float v = 0.30 + 0.34 * noise(vec2(i * 0.37, t * 1.1)) + 0.22 * noise(vec2(i * 1.7, t * 2.6 + 9.0)) + 0.20 * beat * exp(-q * 5.0) - 0.10 * q;
    float rest = 0.055 + 0.035 * sin(i * 0.31 + t * 0.35) + 0.02 * sin(i * 0.83 - t * 0.22);
    v = mix(rest, clamp(v * 1.12 + 0.05, 0.05, 0.98), live);
    float top = floor(v * 33.0), cap = floor((mix(rest, clamp(0.42 + 0.34 * noise(vec2(i * 0.37, t * 0.55)) + 0.20 * exp(-q * 5.0), 0.1, 1.0), live)) * 33.0) + 2.0;
    float y = (foot - p.y) / step_, j = floor(y), g = fract(y);
    float col = smoothstep(0.41 + aa / wide, 0.41 - aa / wide, abs(f - 0.5)), bar = col * smoothstep(0.30 + aa / step_, 0.30 - aa / step_, abs(g - 0.5));
    float in_ = step(0.0, j) * step(j, 33.0), lit = step(j, top) * in_, peak = step(abs(j - max(cap, top + 1.0)), 0.1) * in_;
    vec3 tint = j > 25.0 ? hot : on;
    if (day) { c = mix(c, on, bar * in_ * 0.055); c = mix(c, tint, bar * lit * 0.58); c = mix(c, hot, bar * peak * 0.70); }
    else {
        c += on * bar * in_ * 0.028;
        c += tint * bar * lit * (0.30 + 0.30 * j / 33.0) + hot * bar * peak * 0.72;
        c += on * 0.055 * smoothstep(top + 5.0, top - 4.0, y) * step(0.0, y);          // the glow of the gas
    }
    // the same, faint, in the glass under it
    float yy = (p.y - foot) / step_, jj = floor(yy), gg = fract(yy), mir = col * smoothstep(0.30 + aa / step_, 0.30 - aa / step_, abs(gg - 0.5)) * step(0.0, yy) * step(jj, top * 0.6) * exp(-yy * 0.26);
    c = day ? mix(c, on, mir * 0.22) : c + on * mir * 0.17;
    c = mix(c, on, smoothstep(0.9 / px + aa, 0.0, abs(p.y - foot - 0.0015)) * (day ? 0.35 : 0.28));
    // the fine wires before the display, and its honeycomb
    float wire = smoothstep(0.6 / px + aa * 0.6, 0.0, abs(fract(p.y * 9.0) - 0.5) / 9.0);
    c = day ? mix(c, on, wire * 0.05) : c * (1.0 - 0.22 * wire);
    vec2 m = p * px / 3.0; float mesh = 0.5 + 0.5 * cos(m.x * PI * 2.0) * cos(m.y * PI * 2.0);
    return day ? c * (0.985 + 0.02 * mesh) : c * (0.86 + 0.24 * mesh);
}
