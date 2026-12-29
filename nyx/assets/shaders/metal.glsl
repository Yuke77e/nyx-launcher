// Sheets of brushed steel, slowly bending: the light runs along the folds, broken by the grain.
vec3 scene(vec2 p) {
    float t = uTime, row = p.y * uSize.y / uUnit;
    float grain = noise(vec2(p.x * 7.0, row * 0.62)) * 0.55 + noise(vec2(p.x * 2.6 + 5.0, row * 0.27)) * 0.45;
    float q = p.x * 0.80 + p.y * 0.62 + 0.20 * sin(p.y * 3.3 + t * 0.10 + 1.4 * sin(p.x * 2.1 - t * 0.06)) + 0.09 * sin(p.x * 5.7 - p.y * 2.6 + t * 0.08) + grain * 0.010;
    float wide = 0.5 + 0.5 * sin(q * 7.2);
    // each fold has a dull side, a bright narrow one, and a thin bounce in its shade
    float thin = pow(0.5 + 0.5 * sin(q * 7.2 + 0.95), 22.0) * (0.55 + 0.45 * sin(p.x * 2.6 - p.y * 3.4 + t * 0.05)), low = pow(0.5 + 0.5 * sin(q * 7.2 - 2.35), 40.0);
    wide = wide * wide * (0.65 + 0.35 * sin(q * 2.9 + 0.6));
    vec3 steel = uHue[0];
    if (uLight > 0.5) return mix(uBg, steel, 0.42 * (1.0 - wide)) + (0.16 * wide + 0.20 * thin + 0.05 * low) * (1.0 + grain * 0.5) + grain * 0.020;
    return uBg + steel * (0.23 * wide * (1.0 + grain * 0.30) + 0.018 * grain + 0.09 * low) + mix(steel, vec3(1), 0.45) * thin * 0.34 * (1.0 + grain * 0.6);
}
