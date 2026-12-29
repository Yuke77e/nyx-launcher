#version 300 es
precision highp float;
in vec2 vAt;
out vec4 oColor;
uniform sampler2D uTex;
uniform vec2 uSize;
#touch
void main() {
    vec3 r = rings(vAt);
    vec3 c = texture(uTex, vAt - r.xy * 0.030).rgb;
    oColor = vec4(c + (max(r.z, 0.0) * 0.20 + min(r.z, 0.0) * 0.05) * (0.45 + c), 1.0);
}
