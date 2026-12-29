#version 300 es
precision highp float;
// One pane of glass with a rounded rim, lying over the ground: the rim turns the light, a little more for blue than for
// red; it shines where it faces the lamp, and on the far side where the light gathers.
in vec2 vAt;
out vec4 oColor;
uniform sampler2D uTex, uSoft;
uniform vec2 uSize;
uniform vec4 uPane;          // its middle and half its size, in pixels from the upper left corner
uniform float uRadius, uRim, uBend, uBlur, uUnit, uLight, uFilm, uLine;
uniform vec4 uTint, uFoot;
uniform vec4 uWet;           // rain, snow, seconds
#touch
float dice(vec2 p) { vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float wave(vec2 p) { vec2 i = floor(p), f = p - i; f = f * f * (3.0 - 2.0 * f); return mix(mix(dice(i), dice(i + vec2(1, 0)), f.x), mix(dice(i + vec2(0, 1)), dice(i + vec2(1, 1)), f.x), f.y); }
/** drops on the outside: small ones that come and dry, large ones that run down; xy: how they turn the light, z: how much of a drop there is */
vec3 drops(vec2 u, float t) {
    vec3 all = vec3(0);
    for (int k = 0; k < 2; k++) {
        float cell = k == 0 ? 19.0 : 41.0;
        vec2 g = u / cell + float(k) * 7.7, i = floor(g), f = g - i - 0.5;
        float a = dice(i + 1.0), life = fract(t * (0.05 + 0.06 * dice(i + 5.0)) + a), r = (0.13 + 0.17 * dice(i + 9.0)) * smoothstep(0.0, 0.10, life) * smoothstep(1.0, 0.70, life);
        if (dice(i + 13.0 + floor(t * (0.05 + 0.06 * dice(i + 5.0)) + a)) > 0.16 + 0.34 * uWet.x) continue;
        vec2 d = f - (vec2(dice(i + 3.0), dice(i + 4.0)) - 0.5) * 0.5;
        d.y *= 0.88;
        float l = length(d);
        if (l < r) all = vec3(d / r, smoothstep(r, r * 0.80, l));
    }
    float wide = 74.0, col = floor(u.x / wide), h = dice(vec2(col, 2.0));
    if (h < 0.25 + 0.60 * uWet.x) {
        // it holds, then lets go
        float run = t * (0.10 + 0.10 * h) + h * 9.0, s = fract(run), fall = s + 0.055 * sin(s * 25.0), long_ = 560.0;
        float y = mod(u.y + 900.0 * h, long_) / long_ - fall, x = u.x - (col + 0.5) * wide - (h - 0.5) * 30.0 - 5.0 * sin(u.y * 0.045 + h * 20.0);
        vec2 d = vec2(x, y * long_) / vec2(5.6, 7.4);
        float l = length(d), trail = smoothstep(2.6, 1.6, abs(x)) * smoothstep(-0.34, 0.0, y) * step(y, 0.0) * (0.55 + 0.45 * wave(vec2(u.y * 0.09, col * 3.0)));
        if (l < 1.0) all = vec3(d, smoothstep(1.0, 0.78, l));
        else if (trail > 0.0 && all.z < trail * 0.7) all = vec3(x / 2.6, 0.0, trail * 0.55);
    }
    return all;
}
float edge(vec2 p) { vec2 q = abs(p) - uPane.zw + uRadius; return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - uRadius; }
vec3 under(vec2 at, float soft) { return mix(texture(uTex, at).rgb, texture(uSoft, at).rgb, soft); }
void main() {
    vec2 p = vAt * uSize - uPane.xy;
    float d = edge(p);
    if (d > 1.0) discard;
    vec2 e = vec2(0.75, 0.0), n = vec2(edge(p + e.xy) - edge(p - e.xy), edge(p + e.yx) - edge(p - e.yx));
    n /= max(length(n), 1e-4);
    float in_ = clamp(-d / uRim, 0.0, 1.0), q = 1.0 - in_;
    // the rim is a quarter of a squircle; the ray enters straight down and is turned by the slope (n = 1.5)
    float up = 1.0 - q * q * q * q, high = sqrt(sqrt(max(up, 1e-3))), slope = q * q * q / (high * high * high);
    float a = atan(slope), turned = tan(a - asin(sin(a) / 1.5)) * (0.35 + 0.65 * high);
    vec3 r = rings(vAt);
    vec2 off = -n * min(turned, 1.6) * uBend * uRim / uSize - r.xy * 0.034;
    vec2 u = (p + uPane.zw) / uUnit;
    vec3 wet = uWet.x > 0.01 ? drops(u + uPane.xy / uUnit * 0.37, uWet.z) : vec3(0);
    off -= wet.xy * wet.z * 17.0 * uUnit / uSize;
    float soft = uBlur * (0.55 + 0.45 * in_) * (1.0 - 0.6 * wet.z), split = 0.10 * smoothstep(0.0, 0.25, q);
    vec3 c = vec3(under(vAt + off * (1.0 - split), soft).r, under(vAt + off, soft).g, under(vAt + off * (1.0 + split), soft).b);
    // the body of the glass
    vec4 body = mix(uTint, uFoot, smoothstep(-uPane.w, uPane.w, p.y));
    c = mix(c, body.rgb, body.a * (1.0 - 0.24 * wet.z));
    if (wet.z > 0.0) c += wet.z * (0.20 * pow(max(dot(wet.xy, vec2(-0.55, -0.83)), 0.0), 3.0) - (uLight > 0.5 ? 0.15 : 0.02) * pow(max(dot(wet.xy, vec2(0.45, 0.89)), 0.0), 2.0) + (uLight > 0.5 ? 0.0 : 0.07) * pow(max(dot(wet.xy, vec2(0.45, 0.89)), 0.0), 3.0));
    if (uWet.y > 0.01) {
        // frost growing in from the rim, and snow that settled on the upper edge
        float ice = wave(u * 0.16) * 0.6 + wave(u * 0.42) * 0.4, far = -d / uUnit;
        c = mix(c, vec3(0.93, 0.96, 1.0), uWet.y * 0.28 * smoothstep(26.0 + 34.0 * ice, 0.0, far) * (0.45 + 0.55 * wave(u * 0.9)));
        float pile = (3.0 + 7.0 * wave(vec2(u.x * 0.035, 1.0)) + 2.5 * wave(vec2(u.x * 0.15, 5.0))) * uWet.y * smoothstep(0.35, 0.95, -n.y);
        c = mix(c, vec3(0.97, 0.985, 1.0) * (0.90 + 0.10 * smoothstep(0.0, pile, pile - far)), smoothstep(0.9, -0.9, far - pile) * step(0.5, pile));
    }
    float lamp = dot(n, normalize(vec2(-0.55, -0.83)));
    float line = smoothstep(2.1 * uLine, 0.3 * uLine, abs(d + 1.1 * uLine)), glow = pow(q, 5.0);
    float shine = pow(max(lamp, 0.0), 2.4) * 0.90 + pow(max(-lamp, 0.0), 3.5) * 0.55 + 0.10;
    vec3 white = vec3(1);
    if (uFilm > 0.0) { float f = atan(n.y, n.x) * 0.5 + d / uRim * 0.35 + (vAt.x + vAt.y) * 1.3; white = mix(white, 0.74 + 0.26 * cos(6.2832 * (f + vec3(0.0, 0.33, 0.67))), uFilm); }
    c += white * shine * (line * (uLight > 0.5 ? 0.80 : 0.62) + glow * (uLight > 0.5 ? 0.22 : 0.16)) + max(r.z, 0.0) * 0.15 + min(r.z, 0.0) * 0.04;
    c *= 1.0 - (uLight > 0.5 ? 0.10 : 0.16) * glow * max(-lamp, 0.0) * (1.0 - line);
    oColor = vec4(c, 1.0) * smoothstep(0.75, -0.75, d);
}
