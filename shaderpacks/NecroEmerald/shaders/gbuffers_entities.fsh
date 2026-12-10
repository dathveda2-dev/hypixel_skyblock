#version 120

uniform sampler2D gtexture;
uniform sampler2D lightmap;
uniform vec4 entityColor;
uniform float alphaTestRef = 0.1;

varying vec2 texcoord;
varying vec2 lmcoord;
varying vec4 glcolor;

/* DRAWBUFFERS:0 */
void main() {
    vec4 color = texture2D(gtexture, texcoord) * glcolor;
    if (color.a < alphaTestRef) {
        discard;
    }
    color.rgb = mix(color.rgb, entityColor.rgb, entityColor.a);
    vec3 light = texture2D(lightmap, lmcoord).rgb;
    color.rgb *= max(light * 0.72, vec3(0.015, 0.032, 0.022));
    gl_FragData[0] = color;
}
