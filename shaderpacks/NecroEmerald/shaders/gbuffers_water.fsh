#version 120

uniform sampler2D gtexture;
uniform sampler2D lightmap;

varying vec2 texcoord;
varying vec2 lmcoord;
varying vec4 glcolor;

/* DRAWBUFFERS:0 */
void main() {
    vec4 color = texture2D(gtexture, texcoord) * glcolor;
    vec3 light = texture2D(lightmap, lmcoord).rgb;
    color.rgb *= max(light, vec3(0.04, 0.08, 0.05));
    // Subtle emerald tint on water
    color.rgb = mix(color.rgb, vec3(0.05, 0.35, 0.22), 0.22);
    gl_FragData[0] = color;
}
