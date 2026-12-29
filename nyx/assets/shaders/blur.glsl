#version 300 es
precision highp float;
in vec2 vAt;
out vec4 oColor;
uniform sampler2D uTex;
uniform vec2 uStep;
void main() {
    vec3 c = texture(uTex, vAt).rgb * 0.2270270270;
    c += (texture(uTex, vAt + uStep * 1.3846153846).rgb + texture(uTex, vAt - uStep * 1.3846153846).rgb) * 0.3162162162;
    c += (texture(uTex, vAt + uStep * 3.2307692308).rgb + texture(uTex, vAt - uStep * 3.2307692308).rgb) * 0.0702702703;
    oColor = vec4(c, 1.0);
}
