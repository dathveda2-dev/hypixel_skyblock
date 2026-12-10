#version 120

uniform sampler2D colortex0;

varying vec2 texcoord;

void main() {
    vec3 col = texture2D(colortex0, texcoord).rgb;

    // Clean, readable contrast + subtle emerald tone balance
    col = pow(max(col, vec3(0.0)), vec3(1.01));
    col.g *= 1.02;

    // Subtle radial vignette
    vec2 centered = texcoord - 0.5;
    float dist = dot(centered, centered);
    float vig = 1.0 - smoothstep(0.24, 0.78, dist) * 0.22;
    col *= vig;

    gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
