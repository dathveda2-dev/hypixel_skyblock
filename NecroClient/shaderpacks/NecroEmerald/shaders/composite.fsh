#version 120

// #define ENABLE_BLOOM

uniform sampler2D colortex0;
uniform float viewWidth;
uniform float viewHeight;

varying vec2 texcoord;

/* DRAWBUFFERS:0 */
void main() {
    vec3 base = texture2D(colortex0, texcoord).rgb;

#ifdef ENABLE_BLOOM
    vec2 texel = vec2(1.0 / viewWidth, 1.0 / viewHeight);
    vec3 bloom = vec3(0.0);
    float radius = 2.2;
    vec2 offsets[4];
    offsets[0] = vec2( 1.0,  0.0);
    offsets[1] = vec2(-1.0,  0.0);
    offsets[2] = vec2( 0.0,  1.0);
    offsets[3] = vec2( 0.0, -1.0);
    for (int i = 0; i < 4; i++) {
        vec3 s = texture2D(colortex0, texcoord + offsets[i] * texel * radius).rgb;
        float lum = dot(s, vec3(0.2126, 0.7152, 0.0722));
        bloom += s * smoothstep(0.68, 1.15, lum);
    }
    base += (bloom * 0.25) * vec3(0.45, 0.95, 0.62) * 0.28;
#endif

    gl_FragData[0] = vec4(base, 1.0);
}
