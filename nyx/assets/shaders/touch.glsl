// Rings running out from where the screen was touched: they bend what is under them, and catch a little light.
uniform vec4 uTouch[4];      // where (screen from 0 to 1), how long ago in seconds, how strong
vec3 rings(vec2 at) {
    vec3 all = vec3(0);
    for (int i = 0; i < 4; i++) {
        vec4 w = uTouch[i];
        if (w.w <= 0.0) continue;
        vec2 d = (at - w.xy) * vec2(uSize.x / uSize.y, 1.0);
        float l = length(d), front = l - 0.72 * w.z / (1.0 + 0.55 * w.z), a = w.w * exp(-front * front * 420.0) * exp(-w.z * 2.6) * smoothstep(0.0, 0.05, w.z);
        float s = sin(front * 62.0);
        all += vec3(d / max(l, 1e-4) * vec2(uSize.y / uSize.x, 1.0) * s * a, a * s);
    }
    return all;
}
