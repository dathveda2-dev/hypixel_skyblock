#version 120

uniform float viewWidth;
uniform float viewHeight;
uniform float frameTimeCounter;
uniform mat4 gbufferProjectionInverse;
uniform mat4 gbufferModelViewInverse;

varying vec4 starData;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p *= 2.03;
        a *= 0.5;
    }
    return v;
}

/* DRAWBUFFERS:0 */
void main() {
    vec3 color;
    if (starData.a > 0.5) {
        color = vec3(0.35, 1.0, 0.58) * starData.rgb;
    } else {
        vec4 pos = vec4(gl_FragCoord.xy / vec2(viewWidth, viewHeight) * 2.0 - 1.0, 1.0, 1.0);
        pos = gbufferProjectionInverse * pos;
        vec3 viewDir = normalize(pos.xyz / pos.w);
        vec3 worldDir = normalize((gbufferModelViewInverse * vec4(viewDir, 0.0)).xyz);

        float up = clamp(worldDir.y, -0.2, 1.0);
        float horizonGlow = exp(-abs(worldDir.y) * 5.5);

        // Deep obsidian void sky + emerald horizon
        vec3 zenithCol = vec3(0.008, 0.018, 0.012);
        vec3 horizonCol = vec3(0.02, 0.16, 0.08);
        color = mix(horizonCol, zenithCol, smoothstep(0.0, 0.65, max(0.0, up)));
        color += vec3(0.04, 0.42, 0.19) * horizonGlow * 0.55;

        // Slow drifting green solar-heatspot clouds overhead
        if (worldDir.y > 0.02) {
            vec2 skyUV = worldDir.xz / (worldDir.y + 0.32) * 1.4;
            float t = frameTimeCounter * 0.025;
            float n1 = fbm(skyUV + vec2(t, -t * 0.6));
            float n2 = fbm(skyUV * 1.7 - vec2(t * 0.8, t * 0.4));
            float cloud = smoothstep(0.48, 0.86, n1 * 0.65 + n2 * 0.45);
            float skyFade = smoothstep(0.02, 0.30, worldDir.y);
            color += vec3(0.03, 0.34, 0.16) * cloud * skyFade * 0.75;
        }
    }
    gl_FragData[0] = vec4(color, 1.0);
}
