// Aurora Engine — forward PBR shading (sun + IBL + optional local light), no fog
#include "common/math.glsl"
#include "common/pbr.glsl"
in vec3 vWorldPos;
in vec3 vNormal;
in vec4 vTangent;
in vec2 vUv;
in vec4 vTint;
in vec3 vExtra;
uniform sampler2D uAlbedo;
uniform sampler2D uNormalMap;
uniform sampler2D uMaskMap;
uniform sampler2D uEmissiveMap;
uniform vec4 uBaseColor;
uniform float uMetallic;
uniform float uRoughness;
uniform vec3 uEmissiveColor;
uniform float uEmissiveStrength;
uniform float uNormalScale;
uniform float uUvScale;
uniform int uFlags;
uniform samplerCube uEnvSpec;
uniform samplerCube uEnvIrradiance;
uniform sampler2D uBrdfLut;
uniform vec3 uSunDir;
uniform vec3 uSunLightColor;
uniform vec3 uCameraPos;
uniform float uEnvIntensity;
uniform float uEnvMaxMip;
uniform vec3 uLocalLightPos;
uniform vec3 uLocalLightColor;
layout(location = 0) out vec4 fragColor;
void main() {
    vec2 uv = vUv * uUvScale;
    vec3 albedo = uBaseColor.rgb;
    float metallic = uMetallic;
    float roughness = uRoughness;
    float ao = 1.0;
    vec3 emissive = uEmissiveColor * uEmissiveStrength;
    vec3 N = normalize(vNormal);
    if ((uFlags & 1) != 0) {
        albedo *= srgbToLinear(texture(uAlbedo, uv).rgb);
        vec4 m = texture(uMaskMap, uv);
        roughness *= m.r;
        metallic *= m.g;
        ao = m.b;
        vec3 nt = texture(uNormalMap, uv).xyz * 2.0 - 1.0;
        nt.xy *= uNormalScale;
        vec3 T = normalize(vTangent.xyz - N * dot(N, vTangent.xyz));
        vec3 B = cross(N, T) * vTangent.w;
        N = normalize(T * nt.x + B * nt.y + N * nt.z);
        if ((uFlags & 4) != 0) {
            emissive *= srgbToLinear(texture(uEmissiveMap, uv).rgb);
        }
    }
    albedo *= vTint.rgb;
    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 F0 = mix(vec3(0.04), albedo, metallic);
    float sh = dot(N, uSunDir) * 0.85 + 0.15; // soft self-shadowing for the viewmodel
    vec3 color = directLight(N, V, uSunDir, uSunLightColor * sh, albedo, metallic, roughness, F0);
    color += iblAmbient(N, V, albedo, metallic, roughness, F0, ao, uEnvSpec, uEnvIrradiance, uBrdfLut, uEnvMaxMip, uEnvIntensity);
    vec3 toLocal = uLocalLightPos - vWorldPos;
    float dLocal = max(length(toLocal), 1e-3);
    color += directLight(N, V, toLocal / dLocal, uLocalLightColor / (dLocal * dLocal + 0.15), albedo, metallic, roughness, F0);
    color += emissive;
    fragColor = vec4(max(color, vec3(0.0)), 1.0);
}
