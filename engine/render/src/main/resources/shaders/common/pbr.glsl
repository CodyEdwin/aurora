#ifndef AURORA_PBR_GLSL
#define AURORA_PBR_GLSL
// Aurora Engine — Cook-Torrance PBR (GGX) direct lighting + image based lighting
#include "common/math.glsl"

float distributionGGX(float NdotH, float roughness) {
    float a = roughness * roughness;
    float a2 = a * a;
    float d = (NdotH * NdotH) * (a2 - 1.0) + 1.0;
    return a2 / max(PI * d * d, 1e-7);
}

float geometrySchlickGGX(float NdotV, float k) {
    return NdotV / (NdotV * (1.0 - k) + k);
}

float geometrySmith(float NdotV, float NdotL, float roughness) {
    float r = roughness + 1.0;
    float k = (r * r) / 8.0;
    return geometrySchlickGGX(NdotV, k) * geometrySchlickGGX(NdotL, k);
}

vec3 fresnelSchlick(float cosTheta, vec3 F0) {
    return F0 + (1.0 - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
}

vec3 fresnelSchlickRoughness(float cosTheta, vec3 F0, float roughness) {
    return F0 + (max(vec3(1.0 - roughness), F0) - F0) * pow(clamp(1.0 - cosTheta, 0.0, 1.0), 5.0);
}

// Direct light contribution (already multiplied by NdotL); lightColor carries radiant intensity.
vec3 directLight(vec3 N, vec3 V, vec3 L, vec3 lightColor, vec3 albedo, float metallic, float roughness, vec3 F0) {
    float NdotL = max(dot(N, L), 0.0);
    if (NdotL <= 0.0) {
        return vec3(0.0);
    }
    vec3 H = normalize(V + L);
    float NdotV = max(dot(N, V), 1e-4);
    float NdotH = max(dot(N, H), 0.0);
    float HdotV = max(dot(H, V), 0.0);
    float D = distributionGGX(NdotH, max(roughness, 0.045));
    float G = geometrySmith(NdotV, NdotL, roughness);
    vec3 F = fresnelSchlick(HdotV, F0);
    vec3 spec = (D * G) * F / max(4.0 * NdotV * NdotL, 1e-4);
    vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
    return (kD * albedo * INV_PI + spec) * lightColor * NdotL;
}

vec3 iblAmbient(vec3 N, vec3 V, vec3 albedo, float metallic, float roughness, vec3 F0, float ao,
                samplerCube envSpec, samplerCube envIrradiance, sampler2D brdfLut, float maxMip, float envIntensity) {
    float NdotV = max(dot(N, V), 1e-4);
    vec3 R = reflect(-V, N);
    vec3 irradiance = texture(envIrradiance, N).rgb;
    vec3 prefiltered = textureLod(envSpec, R, roughness * maxMip).rgb;
    vec2 brdf = texture(brdfLut, vec2(NdotV, roughness)).rg;
    vec3 F = fresnelSchlickRoughness(NdotV, F0, roughness);
    vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);
    vec3 diffuse = irradiance * albedo;
    vec3 specular = prefiltered * (F * brdf.x + brdf.y);
    float specAO = clamp(pow(NdotV + ao, exp2(-16.0 * roughness - 1.0)) - 1.0 + ao, 0.0, 1.0);
    return (kD * diffuse * ao + specular * specAO) * envIntensity;
}

// Simple analytic environment for forward-rendered transparent/overlay geometry that does not
// sample the IBL cubemaps (uses the sky gradient approximation from the lighting environment).
vec3 analyticAmbient(vec3 N, vec3 zenith, vec3 horizon, vec3 ground, vec3 sunDir, vec3 sunColor) {
    float up = N.y;
    vec3 sky = mix(horizon, zenith, pow(clamp(up, 0.0, 1.0), 0.5));
    vec3 col = mix(ground, sky, smoothstep(-0.15, 0.15, up));
    float sunWrap = clamp(dot(N, sunDir) * 0.5 + 0.5, 0.0, 1.0);
    return col + sunColor * pow(sunWrap, 4.0) * 0.08;
}
#endif // AURORA_PBR_GLSL
