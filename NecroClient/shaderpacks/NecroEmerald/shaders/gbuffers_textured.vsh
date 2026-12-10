#version 120

#define SHADOW_DIST 0.85
#define diagonal3(m) vec3((m)[0].x, (m)[1].y, m[2].z)

uniform mat4 gbufferModelViewInverse;
uniform mat4 shadowModelView;
uniform mat4 shadowProjection;
uniform vec3 shadowLightPosition;

varying vec2 texcoord;
varying vec2 lmcoord;
varying vec4 glcolor;
varying vec3 shadowPos;
varying float shadowDiffuse;
varying float NdotL;

void main() {
    gl_Position = ftransform();
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    glcolor = gl_Color;

    vec3 normal = normalize(gl_NormalMatrix * gl_Normal);
    vec3 lightDir = normalize(shadowLightPosition);
    NdotL = clamp(dot(normal, lightDir), 0.0, 1.0);

    vec4 viewPos = gl_ModelViewMatrix * gl_Vertex;
    vec4 worldPos = gbufferModelViewInverse * viewPos;
    vec3 worldNormal = normalize(mat3(gbufferModelViewInverse) * normal);

    vec3 bias = worldNormal * min(0.05 + length(viewPos.xyz) * 0.005, 0.5) * (2.0 - NdotL);
    vec3 sp = worldPos.xyz + bias;

    sp = mat3(shadowModelView) * sp + shadowModelView[3].xyz;
    sp = diagonal3(shadowProjection) * sp + shadowProjection[3].xyz;
    float distb = length(sp.xy);
    float distortion = distb * SHADOW_DIST + (1.0 - SHADOW_DIST);
    sp.xy /= distortion;
    sp.z *= 0.2;
    shadowPos = sp * 0.5 + 0.5;

    float d = length(shadowPos.xy * 2.0 - 1.0);
    float d2 = d * d;
    float d4 = d2 * d2;
    shadowDiffuse = clamp(d4 * d4 * d2, 0.0, 1.0);
}
