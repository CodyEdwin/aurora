// Aurora Engine — deferred lighting: sun + CSM, local point/spot lights, IBL, SSAO, fog, sky background
#include "common/math.glsl"
#include "common/pbr.glsl"
#include "common/fog.glsl"
#include "common/shadow.glsl"
#include "common/sky.glsl"

uniform sampler2D uAlbedoMetal;
uniform sampler2D uNormalRough;
uniform sampler2D uEmissive;
uniform sampler2D uDepthTex;
uniform sampler2D uSsaoTex;
uniform samplerCube uEnvSpec;
uniform samplerCube uEnvIrradiance;
uniform sampler2D uBrdfLut;
uniform mat4 uInvViewProj;
uniform mat4 uView;
uniform vec3 uCameraPos;
uniform vec3 uSunLightColor;
uniform int uPointLightCount;
uniform int uSpotLightCount;
uniform vec4 uPointPosRange[24];
uniform vec4 uPointColor[24];
uniform vec4 uSpotPosRange[12];
uniform vec4 uSpotDirCos[12];  // xyz direction, w cosInner
uniform vec4 uSpotColorCos[12]; // rgb color, a cosOuter
uniform float uEnvIntensity;
uniform float uEnvMaxMip;
uniform float uSsaoStrength;
uniform float uDebugShadow;

in vec2 vUv;
layout(location = 0) out vec4 fragColor;

void main() {
    float depth = texture(uDepthTex, vUv).r;
    vec4 ndc = vec4(vUv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 wp4 = uInvViewProj * ndc;
    vec3 worldPos = wp4.xyz / wp4.w;
    if (depth >= 0.999999) {
        vec3 dir = normalize(worldPos - uCameraPos);
        vec3 sky = skyRadiance(dir, true, true);
        fragColor = vec4(sky, 1.0);
        return;
    }
    vec3 V = normalize(uCameraPos - worldPos);
    vec4 am = texture(uAlbedoMetal, vUv);
    vec4 nr = texture(uNormalRough, vUv);
    vec3 albedo = am.rgb;
    float metallic = am.a;
    vec3 N = octDecode(nr.rg);
    float roughness = clamp(nr.b, 0.045, 1.0);
    float matAo = nr.a;
    vec3 F0 = mix(vec3(0.04), albedo, metallic);
    float ssao = texture(uSsaoTex, vUv).r;
    float ao = matAo * mix(1.0, ssao, uSsaoStrength);

    // Sun with cascaded shadows.
    float viewDepth = -(uView * vec4(worldPos, 1.0)).z;
    float NdotL = max(dot(N, uSunDir), 0.0);
    float shadow = sampleCSM(worldPos, viewDepth, NdotL, N);
    if (uDebugShadow > 0.5) {
        fragColor = vec4(vec3(shadow), 1.0);
        return;
    }
    vec3 color = directLight(N, V, uSunDir, uSunLightColor, albedo, metallic, roughness, F0) * shadow;

    // Point lights.
    for (int i = 0; i < uPointLightCount; i++) {
        vec3 toLight = uPointPosRange[i].xyz - worldPos;
        float dist = length(toLight);
        float range = uPointPosRange[i].w;
        if (dist < range && dist > 1e-4) {
            float window = clamp(1.0 - pow(dist / range, 4.0), 0.0, 1.0);
            float att = window * window / (dist * dist + 0.35);
            color += directLight(N, V, toLight / dist, uPointColor[i].rgb * att, albedo, metallic, roughness, F0);
        }
    }
    // Spot lights.
    for (int i = 0; i < uSpotLightCount; i++) {
        vec3 toLight = uSpotPosRange[i].xyz - worldPos;
        float dist = length(toLight);
        float range = uSpotPosRange[i].w;
        if (dist < range && dist > 1e-4) {
            vec3 L = toLight / dist;
            float cosA = dot(-L, uSpotDirCos[i].xyz);
            float cone = smoothstep(uSpotColorCos[i].a, uSpotDirCos[i].w, cosA);
            if (cone > 0.0) {
                float window = clamp(1.0 - pow(dist / range, 4.0), 0.0, 1.0);
                float att = window * window / (dist * dist + 0.35);
                color += directLight(N, V, L, uSpotColorCos[i].rgb * att * cone, albedo, metallic, roughness, F0);
            }
        }
    }

    // Image based lighting (ambient + reflections).
    color += iblAmbient(N, V, albedo, metallic, roughness, F0, ao, uEnvSpec, uEnvIrradiance, uBrdfLut, uEnvMaxMip, uEnvIntensity);

    // Emissive.
    color += texture(uEmissive, vUv).rgb;

    // Atmospheric fog.
    color = applyFog(color, worldPos, uCameraPos, uSunDir);
    fragColor = vec4(color, 1.0);
}
