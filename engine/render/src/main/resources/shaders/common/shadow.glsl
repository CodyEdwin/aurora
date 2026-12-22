#ifndef AURORA_SHADOW_GLSL
#define AURORA_SHADOW_GLSL
// Aurora Engine — cascaded shadow map sampling (4 cascades in a depth texture array, hardware PCF)
uniform sampler2DArrayShadow uShadowMap;
uniform mat4 uShadowMatrices[4];
uniform vec4 uCascadeSplits;    // view-space far distance of each cascade
uniform float uShadowCascadeCount; // active cascades (1..4); 1 on MOBILE, 2-3 on low/medium
uniform vec4 uShadowParams;     // x: enabled (0/1), y: PCF radius in texels, z: bias, w: normal bias
uniform float uShadowTexelSize; // 1 / resolution
uniform float uShadowStrength;  // 0..1 maximum darkening
uniform float uShadowFade;      // distance over which the last cascade fades out

float shadowTap(vec3 worldPos, int cascade, float refBias, float radius) {
    vec4 sp = uShadowMatrices[cascade] * vec4(worldPos, 1.0);
    vec3 proj = sp.xyz / sp.w * 0.5 + 0.5;
    if (proj.x < 0.0 || proj.x > 1.0 || proj.y < 0.0 || proj.y > 1.0 || proj.z > 1.0) {
        return 1.0;
    }
    float ref = proj.z - refBias;
    float texel = uShadowTexelSize * radius;
    float sum = 0.0;
    // 3x3 rotated-offset PCF kernel (9 hardware-compared taps).
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 off = vec2(float(x), float(y)) * texel;
            sum += texture(uShadowMap, vec4(proj.xy + off, float(cascade), ref));
        }
    }
    return sum / 9.0;
}

float sampleCSM(vec3 worldPos, float viewDepth, float NdotL, vec3 N) {
    if (uShadowParams.x < 0.5) {
        return 1.0;
    }
    float splits[4] = float[4](uCascadeSplits.x, uCascadeSplits.y, uCascadeSplits.z, uCascadeSplits.w);
    int last = clamp(int(uShadowCascadeCount + 0.5) - 1, 0, 3);
    int cascade = last;
    for (int i = 0; i < 3; i++) {
        if (i >= last) {
            break;
        }
        if (viewDepth < splits[i]) {
            cascade = i;
            break;
        }
    }
    float bias = max(uShadowParams.z * (1.0 - NdotL), uShadowParams.z * 0.25);
    float slope = 1.0 + float(cascade) * 0.8;
    vec3 pos = worldPos + N * (uShadowParams.w * slope);
    float radius = uShadowParams.y;
    float lit = shadowTap(pos, cascade, bias, radius);
    // Blend into the next cascade near the split boundary to hide the transition. Never sample
    // past the active cascade count (single-cascade MOBILE has only layer 0).
    if (cascade < last) {
        float split = splits[cascade];
        float blendStart = split * 0.88;
        if (viewDepth > blendStart) {
            float t = smoothstep(blendStart, split, viewDepth);
            float next = shadowTap(pos, cascade + 1, bias, radius);
            lit = mix(lit, next, t);
        }
    }
    // Fade out in the last cascade's tail and beyond the maximum shadow distance.
    float maxDist = splits[last];
    if (viewDepth > maxDist) {
        return 1.0;
    }
    float fade = 1.0 - smoothstep(maxDist - uShadowFade, maxDist, viewDepth);
    float shadow = mix(1.0, lit, fade);
    // Strength controls how dark shadows can get (ambient still contributes in lighting pass).
    return mix(1.0, shadow, uShadowStrength);
}
#endif // AURORA_SHADOW_GLSL
