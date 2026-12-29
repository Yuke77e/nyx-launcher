void main() {
    vec2 p = vec2(vAt.x * uSize.x / uSize.y, vAt.y);
    vec3 c = scene(p);
    // slow gradients show steps on eight bits
    c += (hash(gl_FragCoord.xy + fract(uTime) * 61.0) - 0.5) / 160.0;
    oColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
