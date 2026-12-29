// The Earth from a station a thousand kilometres up, over the user's own country: the sun stands where it does now, the towns
// light up once it has set. uMap: the ground without its clouds (NASA, Blue Marble) and the lights of the towns, from
// 44 W to 60 E and from 80 N down to 22 N. uSky[0]: latitude and longitude of the user, of the sun; uSky[1].x: clouds.
uniform highp sampler2D uMap; uniform vec4 uSky[3];
vec3 on(float lat, float lon) { return vec3(cos(lat) * sin(lon), sin(lat), cos(lat) * cos(lon)); }
float cloud(vec2 q, float t) {
    vec2 w = vec2(noise(q * 5.0 + t * 0.10), noise(q * 5.0 + 9.0)) * 0.10; q += w;
    float v = 0.56 * noise(q * 6.0 + vec2(t * 0.05, 0.0)) + 0.30 * noise(q * 14.0 + w * 9.0) + 0.17 * noise(q * 33.0) + 0.09 * noise(q * 80.0);
    return v;
}
vec3 scene(vec2 p) {
    float t = uTime, D = 0.0174533, px = uSize.y; bool day = uLight > 0.5;
    vec3 line = uHue[0], air = uHue[1 % uHues], town = uHue[2 % uHues];
    float lat = uSky[0].x * D, lon = uSky[0].y * D;
    vec3 sun = on(uSky[0].z * D, uSky[0].w * D), me = on(lat, lon);
    // the station drifts slowly from side to side
    float la = lat - 13.5 * D, lo = lon + (-3.0 + 3.2 * sin(t * 0.018)) * D;
    vec3 up = on(la, lo), north = normalize(vec3(-sin(la) * sin(lo), cos(la), -sin(la) * cos(lo))), east = cross(north, up);
    north = normalize(north + east * 0.10); east = cross(north, up);
    vec3 eye = up * 1.170, ahead = normalize(north * 0.80 - up * 0.72), high = normalize(cross(cross(ahead, up), ahead)), right = cross(ahead, high);
    vec3 ray = normalize(ahead + (right * (p.x - 0.889) - high * (p.y - 0.5)) * 1.02);
    float b = dot(eye, ray), cc = dot(eye, eye) - 1.0, disc = b * b - cc;
    // the thin blue line: how far above the ground this ray passes at the nearest
    vec3 tip = normalize(eye - ray * b); float h = length(eye - ray * b) - 1.0, dawn = dot(tip, sun);
    vec3 space = day ? mix(uBg, vec3(1.0), 0.35 * smoothstep(0.30, 0.0, p.y)) : uBg * (0.55 + 0.45 * p.y);
    if (!day) {
        vec3 k = ray * 90.0; vec2 s = vec2(atan(ray.x, ray.z) * 60.0, ray.y * 60.0), i = floor(s); float r = hash(i);
        float st = step(0.90, r) * smoothstep(0.13, 0.02, length(fract(s) - 0.2 - 0.6 * hash2(i + 5.0))) * (0.35 + 0.65 * hash(i + 3.0)); space += vec3(0.85, 0.92, 1.0) * st * 0.8 * (0.8 + 0.2 * sin(t * (1.0 + r) + r * 60.0));
    }
    float glow = day ? 1.0 : smoothstep(-0.32, 0.12, dawn) + 0.10, red = exp(-pow((dawn + 0.03) / 0.11, 2.0));
    vec3 rim = mix(air, vec3(1.0, 0.52, 0.24), red * 0.75);
    float thin = exp(-max(h, 0.0) / 0.0085), veil = exp(-max(h, 0.0) / 0.030);
    vec3 c = day ? mix(space, mix(air, vec3(1.0), 0.45), clamp(0.55 * veil + 0.35 * thin, 0.0, 1.0)) : space + rim * glow * (0.95 * thin + 0.28 * veil) + vec3(0.12, 0.55, 0.32) * exp(-pow((h - 0.016) / 0.0035, 2.0)) * 0.10 * (1.0 - glow);
    if (disc <= 0.0) return c;
    float far = -b - sqrt(disc); if (far < 0.0) return c;
    vec3 w = eye + ray * far; float la2 = asin(clamp(w.y, -1.0, 1.0)) / D, lo2 = atan(w.x, w.z) / D;
    vec2 uv = vec2((lo2 + 44.0) / 104.0, (80.0 - la2) / 58.0);
    vec4 g = textureLod(uMap, clamp(uv, 0.001, 0.999), 0.0);
    float in_ = smoothstep(0.0, 0.03, uv.x) * smoothstep(1.0, 0.97, uv.x) * smoothstep(0.0, 0.03, uv.y) * smoothstep(1.0, 0.97, uv.y);
    g = mix(vec4(0.02, 0.05, 0.13, 0.0), g, in_);
    float s = dot(w, sun), lit = smoothstep(-0.10, 0.22, s), dusk = exp(-pow((s - 0.02) / 0.085, 2.0)), sea = smoothstep(0.02, 0.16, g.b - g.r);
    float cl = cloud(vec2(lo2, la2) * D * 1.6, t), th = mix(0.34, -0.30, uSky[1].x), cover = smoothstep(th, th + 0.42, cl);
    float edge = pow(1.0 - clamp(-dot(ray, w), 0.0, 1.0), 3.2);          // more air at a slant
    vec3 ground = pow(g.rgb, vec3(0.80)) * 1.18; vec3 r2 = reflect(ray, w); float glint = pow(max(dot(r2, sun), 0.0), 42.0) * sea;
    vec3 over_;
    if (day) {
        float k = 0.80 + 0.20 * lit; ground = mix(ground, uBg, 0.30) * k + 0.10;
        over_ = mix(ground, vec3(0.99), cover * 0.80) + glint * 0.25 + town * g.a * 0.16 * (1.0 - lit);
        over_ = mix(over_, mix(air, vec3(1.0), 0.45), clamp(edge * 1.15, 0.0, 0.92));
    } else {
        vec3 warm = mix(vec3(1.0), vec3(1.0, 0.60, 0.36), dusk);
        over_ = ground * warm * (lit * 0.92 + 0.012) + vec3(0.010, 0.018, 0.036) * (0.6 + 0.5 * sea) + ground * vec3(0.045, 0.060, 0.095) * (1.0 - sea);
        over_ = mix(over_, warm * (0.90 * lit + 0.022), cover * 0.86);
        over_ += vec3(1.0, 0.86, 0.62) * glint * 0.8 * (1.0 - cover);
        float tw = g.a * (1.0 - smoothstep(-0.12, 0.06, s)) * (1.0 - 0.72 * cover); over_ += town * (tw * tw * 0.75 + tw * 0.28) + vec3(1.0, 0.95, 0.85) * pow(tw, 5.0) * 0.6;
        over_ = mix(over_, rim * glow * 0.95, clamp(edge * 1.05, 0.0, 0.92) * (0.18 + 0.82 * clamp(glow, 0.0, 1.0)));
    }
    // two tracks on the ground, and what runs along them; a ring where the user is
    for (int i = 0; i < 2; i++) {
        float f = float(i); vec3 n = normalize(cross(on((47.0 + 9.0 * f) * D, (lon / D - 14.0) * D), on((51.0 - 17.0 * f) * D, (lon / D + 26.0) * D)));
        float d = abs(dot(w, n)) / far, wide = 1.0 / px; vec3 e1 = normalize(cross(n, me)), e2 = cross(n, e1);
        float a = atan(dot(w, e1), dot(w, e2)), here = fract(t * 0.010 + 0.45 * f) * 1.3 - 0.65 + 0.0, da = a - here;
        float gone = step(da, 0.0) * exp(da * 5.0), dash = step(0.5, fract(a * 70.0));
        over_ = mix(over_, line, smoothstep(wide * 1.5, wide * 0.4, d) * (0.34 * dash + 0.62 * gone) * (day ? 0.9 : 0.75));
        vec2 o = vec2(da, dot(w, n)) / far * px; over_ = mix(over_, day ? line : vec3(1.0), smoothstep(4.0, 2.4, length(o)));
    }
    float md = length(w - me) / far * px, beat = fract(t * 0.45);
    over_ = mix(over_, line, smoothstep(1.4, 0.4, abs(md - 9.0)) * 0.95 + smoothstep(3.4, 2.2, md) + smoothstep(1.4, 0.3, abs(md - 9.0 - 26.0 * beat)) * (1.0 - beat) * 0.6);
    return mix(c, over_, smoothstep(0.0, 0.0022, disc));
}
