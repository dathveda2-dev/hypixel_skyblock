#version 120

// #define ENABLE_SHADOWS

uniform sampler2D gtexture;
uniform sampler2D lightmap;
uniform sampler2DShadow shadowtex1;
uniform float alphaTestRef = 0.1;

varying vec2 texcoord;
varying vec2 lmcoord;
varying vec4 glcolor;
varying vec3 shadowPos;
varying float shadowDiffuse;
varying float NdotL;

/* DRAWBUFFERS:0 */
void main() {
    vec4 color = texture2D(gtexture, texcoord) * glcolor;
    if (color.a < alphaTestRef) {
        discard;
    }

    vec3 light = texture2D(lightmap, lmcoord).rgb;
#ifdef ENABLE_SHADOWS
    float shadow = 1.0;
    if (shadowPos.x >= 0.0 && shadowPos.x <= 1.0 && shadowPos.y >= 0.0 && shadowPos.y <= 1.0 && shadowPos.z <= 1.0) {
        shadow = mix(shadow2D(shadowtex1, shadowPos).r, 1.0, shadowDiffuse);
    }
    shadow = min(shadow, smoothstep(0.0, 0.25, NdotL));
    float lightMult = mix(0.45, 1.0, max(shadow, lmcoord.x * 0.92));
#else
    float lightMult = mix(0.72, 1.0, max(NdotL, lmcoord.x));
#endif

    color.rgb *= max(light * lightMult, vec3(0.08, 0.11, 0.09));
    gl_FragData[0] = color;
}
