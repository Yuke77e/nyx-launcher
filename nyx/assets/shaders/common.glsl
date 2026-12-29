#version 300 es
precision highp float;
precision highp int;
// Nyx: moving grounds. vAt runs over the screen from the upper left corner, 0 to 1.
in vec2 vAt;
out vec4 oColor;
uniform vec2 uSize;          // the screen, in pixels
uniform float uTime;         // seconds, faster with the car when the user wants it
uniform float uLight;        // 1 in light variants
uniform float uSpeed;        // 0 at rest, 1 on a motorway
uniform float uUnit;         // pixels in one unit of the interface
uniform float uPush;         // what this ground answers to: the turbo, the pedal, the music (0 to 1, less than 0 when slowing)
uniform vec3 uBg;
uniform vec3 uHue[8];
uniform int uHues;

const float PI = 3.14159265;

float hash(vec2 p) { vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
vec2 hash2(vec2 p) { vec3 q = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973)); q += dot(q, q.yzx + 33.33); return fract((q.xx + q.yz) * q.zy); }
/** smooth noise between -1 and 1 */
float noise(vec2 p) {
    vec2 i = floor(p), f = p - i, u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    vec2 a = hash2(i) * 2.0 - 1.0, b = hash2(i + vec2(1, 0)) * 2.0 - 1.0, c = hash2(i + vec2(0, 1)) * 2.0 - 1.0, d = hash2(i + vec2(1, 1)) * 2.0 - 1.0;
    return mix(mix(dot(a, f), dot(b, f - vec2(1, 0)), u.x), mix(dot(c, f - vec2(0, 1)), dot(d, f - vec2(1, 1)), u.x), u.y) * 1.4;
}
mat2 turn(float a) { float c = cos(a), s = sin(a); return mat2(c, s, -s, c); }
/** the colours one after the other, round and round */
vec3 hue(float q) {
    q = fract(q) * float(uHues);
    int i = int(q);
    float f = q - float(i);
    return mix(uHue[i % uHues], uHue[(i + 1) % uHues], f * f * (3.0 - 2.0 * f));
}
float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
