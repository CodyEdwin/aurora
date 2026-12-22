// Aurora Engine — HDR composite: bloom + sun shafts, exposure, ACES tonemap, color grade, FXAA prep
#include "common/math.glsl"
uniform sampler2D uHdr;
uniform sampler2D uBloomTex;
uniform sampler2D uExposureTex;
uniform sampler2D uShaftsTex;
uniform vec2 uTexelSize;
uniform float uTime;
uniform vec4 uBloomParams; // x: bloom intensity, y: shafts intensity
uniform vec4 uGradeA;      // x: saturation, y: contrast, z: temperature, w: tint
uniform vec4 uGradeB;      // x: vignette, y: grain, z: chromatic aberration (uv), w: sharpen
uniform int uFlags;        // 1 bloom, 2 shafts, 4 CA, 8 grain, 16 vignette, 32 sharpen
uniform vec4 uExposureOverride; // x > 0: use this fixed exposure instead of the auto-exposure texture
in vec2 vUv;
layout(location = 0) out vec4 fragColor;

vec3 RRTAndODTFit(vec3 v) {
    vec3 a = v * (v + 0.0245786) - 0.000090537;
    vec3 b = v * (0.983729 * v + 0.4329510) + 0.238081;
    return a / b;
}
vec3 ACESFitted(vec3 color) {
    const mat3 ACESInputMat = mat3(
        vec3(0.59719, 0.07600, 0.02840),
        vec3(0.35458, 0.90834, 0.13383),
        vec3(0.04823, 0.01566, 0.83777));
    const mat3 ACESOutputMat = mat3(
        vec3(1.60475, -0.10208, -0.00327),
        vec3(-0.53108, 1.10813, -0.07276),
        vec3(-0.07367, -0.00605, 1.07602));
    color = ACESInputMat * color;
    color = RRTAndODTFit(color);
    color = ACESOutputMat * color;
    return clamp(color, 0.0, 1.0);
}

vec3 sampleScene(vec2 uv) {
    if ((uFlags & 4) != 0) {
        vec2 d = uv - 0.5;
        vec2 off = d * dot(d, d) * uGradeB.z;
        return vec3(texture(uHdr, uv + off).r, texture(uHdr, uv).g, texture(uHdr, uv - off).b);
    }
    return texture(uHdr, uv).rgb;
}

void main() {
    vec2 uv = vUv;
    vec3 color = sampleScene(uv);
    if ((uFlags & 32) != 0) {
        vec3 n = texture(uHdr, uv + vec2(0.0, uTexelSize.y)).rgb + texture(uHdr, uv - vec2(0.0, uTexelSize.y)).rgb
               + texture(uHdr, uv + vec2(uTexelSize.x, 0.0)).rgb + texture(uHdr, uv - vec2(uTexelSize.x, 0.0)).rgb;
        color += (color - n * 0.25) * uGradeB.w;
    }
    if ((uFlags & 1) != 0) {
        color += texture(uBloomTex, uv).rgb * uBloomParams.x;
    }
    if ((uFlags & 2) != 0) {
        color += texture(uShaftsTex, uv).rgb * uBloomParams.y;
    }
    float exposure = uExposureOverride.x > 0.0 ? uExposureOverride.x : texelFetch(uExposureTex, ivec2(0, 0), 0).r;
    color *= exposure;
    color = ACESFitted(color);
    color = linearToSrgb(color);
    // ---- grading in display-referred space ----
    float temp = uGradeA.z;
    color.r *= 1.0 + 0.07 * temp;
    color.b *= 1.0 - 0.09 * temp;
    color.g *= 1.0 + 0.035 * uGradeA.w;
    color = (color - 0.5) * uGradeA.y + 0.5;
    float l = luminance(color);
    color = mix(vec3(l), color, uGradeA.x);
    color = clamp(color, 0.0, 1.0);
    if ((uFlags & 16) != 0) {
        vec2 q = (uv - 0.5) * vec2(1.0, 0.82);
        float vig = smoothstep(0.32, 0.86, length(q) * 1.25);
        color *= 1.0 - vig * uGradeB.x;
    }
    if ((uFlags & 8) != 0) {
        float g = hash12(uv * vec2(1917.0, 1077.0) + fract(uTime) * 71.0) - 0.5;
        color += g * uGradeB.y * (1.0 - l * 0.45);
    }
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
