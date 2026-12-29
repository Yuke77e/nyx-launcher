// A motorway from above: grains of asphalt, the dashes of the lanes running past as fast as the car.
vec3 scene(vec2 p) {
    float t = uTime, px = uSize.y / uUnit;
    float run = t * 0.65;
    vec2 u = vec2(p.x + run, p.y), g = u * px;
    vec3 c = uBg;
    // stones in the bitumen: they smear with speed
    float smear = 1.0 / (1.0 + 7.0 * uSpeed);
    float grit = noise(g * vec2(0.42 * smear, 0.42)) * 0.6 + noise(g * vec2(0.95 * smear, 0.95) + 9.0) * 0.5;
    c += (uLight > 0.5 ? 0.030 : 0.020) * grit;
    c *= 1.0 + 0.10 * noise(vec2(u.x * 0.5, u.y * 2.0));
    // darker where the wheels pass
    float lane = 0.36, y = p.y - 0.14, l = fract(y / lane);
    c *= 1.0 - (uLight > 0.5 ? 0.055 : 0.16) * (exp(-pow((l - 0.27) * 9.0, 2.0)) + exp(-pow((l - 0.73) * 9.0, 2.0)));
    // seams of tar
    float seam = abs(p.y - 0.40 - 0.006 * noise(vec2(u.x * 6.0, 2.0)));
    c *= 1.0 - (uLight > 0.5 ? 0.16 : 0.35) * smoothstep(0.004, 0.002, seam);
    // paint: dashes between the lanes, whole lines at the edges; worn
    float aa = 1.2 / px, wide = 0.0085, wear = 0.80 + 0.20 * smoothstep(-0.5, 0.2, noise(g * vec2(0.11 * smear, 0.16)) + 0.4 * grit);
    float dash = 0.0;
    for (int i = 1; i < 3; i++) {
        float yy = 0.14 + lane * float(i) - 0.18, x = fract(u.x / 0.92 + 0.37 * float(i));
        dash += smoothstep(wide + aa, wide - aa, abs(p.y - yy)) * smoothstep(0.0, 0.004 + 0.03 * uSpeed, x) * smoothstep(0.34 + 0.03 * uSpeed, 0.336, x);
    }
    float edge_ = smoothstep(0.012 + aa, 0.012 - aa, abs(p.y - 0.006)) + smoothstep(0.012 + aa, 0.012 - aa, abs(p.y - 0.985));
    vec3 paint = uHue[0];
    float beam = uLight > 0.5 ? 1.0 : 0.34 + 0.66 * exp(-pow((p.x - 1.25 - 0.10 * sin(t * 0.2)) * 1.25, 2.0));
    c += (uLight > 0.5 ? 0.0 : 0.075) * beam * uHue[1 % uHues] * exp(-pow((p.y - 0.55) * 1.7, 2.0));
    c = mix(c, paint * (uLight > 0.5 ? 1.0 : 0.92), clamp(dash + edge_, 0.0, 1.0) * wear * (uLight > 0.5 ? 0.94 : 0.16 + 0.70 * beam));
    // a pair of headlights goes over it from time to time
    float pass = fract(t * 0.05) * 5.0 - 1.4;
    c += (uLight > 0.5 ? 0.0 : 0.10) * uHue[1 % uHues] * exp(-pow((p.x - pass) * 1.6, 2.0)) * exp(-pow((p.y - 0.80) * 4.0, 2.0));
    return c;
}
