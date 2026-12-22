// Aurora Engine — G-buffer fragment stage shared by static/instanced and skinned geometry.
#include "common/math.glsl"

in vec3 vWorldPos;
in vec3 vNormal;
in vec4 vTangent;
in vec2 vUv;
in vec4 vTint;
in vec3 vExtra; // x: wind/height fade, y: emissive boost, z: unused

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
uniform float uAlphaCutoff;
uniform int uFlags; // 1 textured, 2 alpha mask, 4 emissive map, 8 detail macro variation, 16 unlit

layout(location = 0) out vec4 oAlbedoMetal;
layout(location = 1) out vec4 oNormalRough;
layout(location = 2) out vec4 oEmissive;

void main() {
    vec2 uv = vUv * uUvScale;
    vec3 albedo = uBaseColor.rgb;
    float metallic = uMetallic;
    float roughness = uRoughness;
    float ao = 1.0;
    vec3 emissive = uEmissiveColor * uEmissiveStrength;
    vec3 N = normalize(vNormal);
    if ((uFlags & 1) != 0) {
        vec4 tAlb = texture(uAlbedo, uv);
        if ((uFlags & 2) != 0 && tAlb.a < uAlphaCutoff) {
            discard;
        }
        albedo *= srgbToLinear(tAlb.rgb);
        vec4 mask = texture(uMaskMap, uv);
        roughness *= mask.r;
        metallic *= mask.g;
        ao = mask.b;
        vec3 nt = texture(uNormalMap, uv).xyz * 2.0 - 1.0;
        nt.xy *= uNormalScale;
        vec3 T = normalize(vTangent.xyz - N * dot(N, vTangent.xyz));
        vec3 B = cross(N, T) * vTangent.w;
        N = normalize(T * nt.x + B * nt.y + N * nt.z);
        if ((uFlags & 4) != 0) {
            emissive *= srgbToLinear(texture(uEmissiveMap, uv).rgb);
        }
        if ((uFlags & 8) != 0) {
            // Large-scale macro variation to break up visible tiling on big surfaces.
            float macro = valueNoise2(vWorldPos.xz * 0.13) * 0.6 + valueNoise2(vWorldPos.xz * 0.37 + 7.3) * 0.4;
            albedo *= 0.86 + 0.28 * macro;
        }
    }
    albedo *= vTint.rgb;
    roughness = clamp(roughness, 0.045, 1.0);
    oAlbedoMetal = vec4(max(albedo, vec3(0.0)), clamp(metallic, 0.0, 1.0));
    oNormalRough = vec4(octEncode(N), roughness, clamp(ao, 0.0, 1.0));
    oEmissive = vec4(max(emissive * vTint.a, vec3(0.0)), 1.0);
}
