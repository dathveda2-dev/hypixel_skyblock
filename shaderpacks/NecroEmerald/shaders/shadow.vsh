#version 120

#define SHADOW_DIST 0.85

varying vec2 texcoord;
varying vec4 glcolor;

void main() {
    gl_Position = ftransform();
    float distb = length(gl_Position.xy);
    float distortion = distb * SHADOW_DIST + (1.0 - SHADOW_DIST);
    gl_Position.xy /= distortion;
    gl_Position.z *= 0.2;

    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    glcolor = gl_Color;
}
