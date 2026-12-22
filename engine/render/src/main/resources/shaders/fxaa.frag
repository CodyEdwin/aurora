// FXAA 3.11-style edge-directed anti-aliasing on the LDR tonemapped image.
#include "common/math.glsl"
uniform sampler2D uTexture;
uniform vec2 uTexelSize;
in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    vec3 rgbM = texture(uTexture, vUv).rgb;
    vec3 rgbNW = texture(uTexture, vUv + vec2(-1.0, -1.0) * uTexelSize).rgb;
    vec3 rgbNE = texture(uTexture, vUv + vec2(1.0, -1.0) * uTexelSize).rgb;
    vec3 rgbSW = texture(uTexture, vUv + vec2(-1.0, 1.0) * uTexelSize).rgb;
    vec3 rgbSE = texture(uTexture, vUv + vec2(1.0, 1.0) * uTexelSize).rgb;
    float lumaM = luminance(rgbM);
    float lumaNW = luminance(rgbNW);
    float lumaNE = luminance(rgbNE);
    float lumaSW = luminance(rgbSW);
    float lumaSE = luminance(rgbSE);
    float lumaMin = min(lumaM, min(min(lumaNW, lumaNE), min(lumaSW, lumaSE)));
    float lumaMax = max(lumaM, max(max(lumaNW, lumaNE), max(lumaSW, lumaSE)));
    vec2 dir;
    dir.x = -((lumaNW + lumaNE) - (lumaSW + lumaSE));
    dir.y = ((lumaNW + lumaSW) - (lumaNE + lumaSE));
    float dirReduce = max((lumaNW + lumaNE + lumaSW + lumaSE) * (0.25 * 0.125), 1.0 / 128.0);
    float rcpDirMin = 1.0 / (min(abs(dir.x), abs(dir.y)) + dirReduce);
    dir = clamp(dir * rcpDirMin, vec2(-8.0), vec2(8.0)) * uTexelSize;
    vec3 rgbA = 0.5 * (texture(uTexture, vUv + dir * (1.0 / 3.0 - 0.5)).rgb + texture(uTexture, vUv + dir * (2.0 / 3.0 - 0.5)).rgb);
    vec3 rgbB = rgbA * 0.5 + 0.25 * (texture(uTexture, vUv + dir * -0.5).rgb + texture(uTexture, vUv + dir * 0.5).rgb);
    float lumaB = luminance(rgbB);
    if (lumaB < lumaMin || lumaB > lumaMax) {
        fragColor = vec4(rgbA, 1.0);
    } else {
        fragColor = vec4(rgbB, 1.0);
    }
}
