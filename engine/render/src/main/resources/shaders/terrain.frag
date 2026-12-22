// Aurora Engine — splat-mapped PBR terrain with triplanar rock, anti-tiling and detail normals
#include "common/math.glsl"
in vec3 vWorldPos;
in vec3 vNormal;
in vec4 vSplat;
in vec2 vUv;
uniform sampler2D uAlbedo0;
uniform sampler2D uNormal0;
uniform sampler2D uMask0;
uniform sampler2D uAlbedo1;
uniform sampler2D uNormal1;
uniform sampler2D uMask1;
uniform sampler2D uAlbedo2;
uniform sampler2D uNormal2;
uniform sampler2D uMask2;
uniform sampler2D uAlbedo3;
uniform sampler2D uNormal3;
uniform sampler2D uMask3;
uniform sampler2D uEmissive3;
uniform vec4 uTile;        // tile size in metres per layer
uniform vec4 uNormalScale; // normal strength per layer
uniform float uEmissiveStrength;
layout(location = 0) out vec4 oAlbedoMetal;
layout(location = 1) out vec4 oNormalRough;
layout(location = 2) out vec4 oEmissive;

vec3 triplanarAlbedo(sampler2D tex, vec3 p, vec3 bw, float tile) {
    vec3 x = texture(tex, p.zy / tile).rgb;
    vec3 y = texture(tex, p.xz / tile).rgb;
    vec3 z = texture(tex, p.xy / tile).rgb;
    return x * bw.x + y * bw.y + z * bw.z;
}
vec4 triplanarMask(sampler2D tex, vec3 p, vec3 bw, float tile) {
    vec4 x = texture(tex, p.zy / tile);
    vec4 y = texture(tex, p.xz / tile);
    vec4 z = texture(tex, p.xy / tile);
    return x * bw.x + y * bw.y + z * bw.z;
}

void main() {
    vec3 Ng = normalize(vNormal);
    vec4 w = max(vSplat, vec4(0.0));
    w /= max(w.x + w.y + w.z + w.w, 1e-4);
    vec3 p = vWorldPos;
    vec2 pxz = p.xz;
    float anti = valueNoise2(pxz * 0.043) * 0.6 + valueNoise2(pxz * 0.17 + 11.0) * 0.4;

    // Layer 0 — regolith
    vec2 u0 = pxz / uTile.x;
    vec2 u0b = u0 * 0.31 + vec2(0.37, 0.71);
    vec3 a0 = mix(texture(uAlbedo0, u0).rgb, texture(uAlbedo0, u0b).rgb, anti);
    vec4 m0 = mix(texture(uMask0, u0), texture(uMask0, u0b), anti);
    vec2 n0 = (texture(uNormal0, u0).xy * 2.0 - 1.0) * uNormalScale.x;

    // Layer 1 — alien grass
    vec2 u1 = pxz / uTile.y;
    vec2 u1b = u1 * 0.29 + vec2(0.53, 0.19);
    vec3 a1 = mix(texture(uAlbedo1, u1).rgb, texture(uAlbedo1, u1b).rgb, anti);
    vec4 m1 = mix(texture(uMask1, u1), texture(uMask1, u1b), anti);
    vec2 n1 = (texture(uNormal1, u1).xy * 2.0 - 1.0) * uNormalScale.y;

    // Layer 2 — basalt rock (triplanar for cliffs and slopes)
    vec3 bw = pow(abs(Ng), vec3(4.0));
    bw /= max(bw.x + bw.y + bw.z, 1e-4);
    vec3 a2 = triplanarAlbedo(uAlbedo2, p, bw, uTile.z);
    vec4 m2 = triplanarMask(uMask2, p, bw, uTile.z);
    vec2 n2 = (texture(uNormal2, pxz / uTile.z).xy * 2.0 - 1.0) * uNormalScale.z;

    // Layer 3 — cobalt ore
    vec2 u3 = pxz / uTile.w;
    vec3 a3 = texture(uAlbedo3, u3).rgb;
    vec4 m3 = texture(uMask3, u3);
    vec2 n3 = (texture(uNormal3, u3).xy * 2.0 - 1.0) * uNormalScale.w;

    vec3 albedo = w.x * a0 + w.y * a1 + w.z * a2 + w.w * a3;
    vec4 mask = w.x * m0 + w.y * m1 + w.z * m2 + w.w * m3;
    vec2 nxy = w.x * n0 + w.y * n1 + w.z * n2 + w.w * n3;

    // World-space cotangent frame for the planar XZ projection.
    vec3 dp1 = dFdx(p);
    vec3 dp2 = dFdy(p);
    vec2 duv1 = dFdx(pxz);
    vec2 duv2 = dFdy(pxz);
    vec3 dp2perp = cross(dp2, Ng);
    vec3 dp1perp = cross(Ng, dp1);
    vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;
    vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;
    float invmax = inversesqrt(max(dot(T, T), dot(B, B)) + 1e-12);
    mat3 TBN = mat3(T * invmax, B * invmax, Ng);
    vec3 N = normalize(TBN * vec3(nxy, 1.0));

    float macro = 0.84 + 0.3 * (anti * 0.6 + valueNoise2(pxz * 0.011 + 3.0) * 0.4);
    vec3 emissive = w.w * srgbToLinear(texture(uEmissive3, u3).rgb) * uEmissiveStrength;
    oAlbedoMetal = vec4(max(srgbToLinear(albedo) * macro, vec3(0.0)), clamp(mask.g, 0.0, 1.0));
    oNormalRough = vec4(octEncode(N), clamp(mask.r, 0.045, 1.0), clamp(mask.b, 0.0, 1.0));
    oEmissive = vec4(emissive, 1.0);
}
