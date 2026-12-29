#version 300 es
precision highp float;
// The scene as the user wants it behind the tiles: more or less blurred, more or less sunk in the ground colour.
in vec2 vAt;
out vec4 oColor;
uniform sampler2D uTex, uSoft;
uniform vec3 uBg;
uniform vec2 uVeil;          // how blurred, how much of it is left
void main() {
    vec3 c = mix(texture(uTex, vAt).rgb, texture(uSoft, vAt).rgb, smoothstep(0.0, 0.22, uVeil.x));
    c = mix(uBg, c, uVeil.y);
    float n = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
    oColor = vec4(c + (n - 0.5) / 200.0, 1.0);
}
