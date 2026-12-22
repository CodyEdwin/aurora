#ifndef AURORA_SKY_GLSL
#define AURORA_SKY_GLSL
// Aurora Engine — analytic sky: atmosphere gradient, HDR sun, stars, ringed gas giant, clouds
#include "common/math.glsl"

uniform vec3 uSunDir;
uniform vec3 uSunDiscColor;
uniform vec3 uZenithColor;
uniform vec3 uHorizonColor;
uniform vec3 uGroundColor;
uniform vec3 uSunsetColor;
uniform vec3 uCloudLitColor;
uniform vec3 uCloudShadowColor;
uniform float uCloudCoverage;
uniform float uCloudOpacity;
uniform float uCloudTime;
uniform float uStarIntensity;
// Low-tier flag: 1.0 selects cheaper cloud/star/gas-giant noise paths (fewer fbm evaluations).
uniform float uLowCostSky;
uniform vec3 uGalaxyNormal;
uniform vec3 uGasGiantDir;
uniform vec3 uGasGiantRight;
uniform vec3 uGasGiantUp;
uniform vec3 uGasGiantLight;
uniform float uGasGiantRadius;
uniform vec3 uGasGiantColorA;
uniform vec3 uGasGiantColorB;
uniform vec3 uRingNormal;
uniform vec2 uRingRadii;
uniform vec3 uRingColor;
uniform vec3 uMoonDir;
uniform float uMoonRadius;
uniform vec3 uMoonColor;

vec3 skyStars(vec3 dir) {
    vec3 col = vec3(0.0);
    int layers = uLowCostSky > 0.5 ? 1 : 2;
    for (int layer = 0; layer < layers; layer++) {
        float scale = layer == 0 ? 130.0 : 240.0;
        vec3 sd = dir * scale;
        vec3 cell = floor(sd);
        float h = hash13(cell + float(layer) * 37.0);
        if (h > 0.989) {
            vec3 f = fract(sd) - 0.5;
            float d = length(f);
            float b = smoothstep(0.34, 0.0, d) * (0.35 + 0.65 * hash13(cell + 11.0));
            vec3 tint = mix(vec3(0.72, 0.82, 1.0), vec3(1.0, 0.86, 0.72), hash13(cell + 23.0));
            col += tint * b * (layer == 0 ? 1.0 : 0.55) * 2.4;
        }
    }
    float band = exp(-pow(dot(dir, uGalaxyNormal) * 2.6, 2.0));
    if (uLowCostSky > 0.5) {
        // Cheap galaxy band: hash modulation instead of a 3-octave fbm3.
        col += vec3(0.32, 0.4, 0.68) * band * (0.45 + 0.55 * hash13(floor(dir * 14.0))) * 0.2;
    } else {
        col += vec3(0.32, 0.4, 0.68) * band * fbm3(dir * 4.2) * 0.2;
    }
    return col;
}

vec3 skyBodies(vec3 dir, vec3 col) {
    // ---- Moon (single minor moon) ----
    if (uMoonRadius > 0.0) {
        float md = dot(dir, uMoonDir);
        float ang = acos(clamp(md, -1.0, 1.0));
        float mask = 1.0 - smoothstep(uMoonRadius * 0.97, uMoonRadius * 1.02, ang);
        if (mask > 0.001) {
            vec3 n = normalize(dir - uMoonDir * md);
            float ndl = dot(n, uSunDir);
            float lit = smoothstep(-0.08, 0.35, ndl);
            float craters = 0.82 + 0.18 * fbm2(n.xz * 6.0 + n.y * 2.0);
            vec3 moon = uMoonColor * craters * (0.015 + lit * 1.25);
            col = mix(col, moon, mask);
        }
    }
    // ---- Ringed gas giant ----
    if (uGasGiantRadius > 0.0) {
        float gd = dot(dir, uGasGiantDir);
        vec3 ringCol = vec3(0.0);
        float ringA = 0.0;
        float ringOrder = 1.0;
        float denom = dot(dir, uRingNormal);
        if (abs(denom) > 1e-4) {
            float t = dot(uGasGiantDir, uRingNormal) / denom;
            if (t > 0.0) {
                vec3 pRel = dir * t - uGasGiantDir;
                float rr = length(pRel) / (2.0 * sin(uGasGiantRadius * 0.5));
                if (rr > uRingRadii.x && rr < uRingRadii.y) {
                    float bands = 0.55 + 0.45 * sin(rr * 44.0) * sin(rr * 13.0 + 1.7);
                    float gapPos = uRingRadii.x + (uRingRadii.y - uRingRadii.x) * 0.62;
                    float gap = 0.25 + 0.75 * smoothstep(0.0, 0.05, abs(rr - gapPos));
                    ringA = smoothstep(uRingRadii.x, uRingRadii.x + 0.06, rr) * (1.0 - smoothstep(uRingRadii.y - 0.22, uRingRadii.y, rr)) * bands * gap * 0.9;
                    ringCol = uRingColor * (0.62 + 0.38 * bands) * (0.55 + 0.45 * clamp(dot(dir, uSunDir) * 0.5 + 0.5, 0.0, 1.0));
                    ringOrder = dot(pRel, uGasGiantDir);
                }
            }
        }
        float ang = acos(clamp(gd, -1.0, 1.0));
        float planetMask = 1.0 - smoothstep(uGasGiantRadius * 0.985, uGasGiantRadius * 1.008, ang);
        // Far half of the ring is drawn behind the planet.
        if (ringOrder > 0.0 && planetMask <= 0.001) {
            col = mix(col, ringCol, ringA);
        }
        if (planetMask > 0.001) {
            vec2 gp = vec2(dot(dir, uGasGiantRight), dot(dir, uGasGiantUp)) / sin(uGasGiantRadius);
            float r2 = dot(gp, gp);
            if (r2 < 1.0) {
                float z = sqrt(1.0 - r2);
                vec3 n = normalize(vec3(gp.x, gp.y, z));
                float turbulence = fbm2(vec2(gp.x * 2.2 + gp.y * 3.0, gp.y * 7.0));
                float bands = sin(gp.y * 9.5 + turbulence * 2.4 - gp.x * 1.3);
                vec3 surf = mix(uGasGiantColorB, uGasGiantColorA, bands * 0.5 + 0.5);
                if (uLowCostSky > 0.5) {
                    // Single fbm + band shading only; skips the fine band and second fbm.
                    surf *= 0.9 + 0.16 * turbulence;
                } else {
                    float fine = sin(gp.y * 27.0 + turbulence * 5.0 + gp.x * 2.0);
                    surf *= 0.88 + 0.1 * fine + 0.16 * fbm2(vec2(gp.x * 6.0, gp.y * 13.0 + turbulence));
                }
                vec2 spot = gp - vec2(-0.3, -0.3);
                float storm = exp(-dot(spot * vec2(1.0, 1.9), spot * vec2(1.0, 1.9)) * 16.0);
                surf = mix(surf, uGasGiantColorA * 1.3 + vec3(0.06, 0.025, 0.0), storm * 0.8);
                float ndl = clamp(dot(n, uGasGiantLight), 0.0, 1.0);
                float terminator = smoothstep(-0.16, 0.32, dot(n, uGasGiantLight));
                vec3 lit = surf * (0.035 + 1.3 * terminator * (0.3 + 0.7 * ndl));
                float limb = pow(1.0 - z, 3.0);
                lit += uHorizonColor * limb * 0.5 * terminator;
                col = mix(col, lit, planetMask);
            }
        }
        // Near half of the ring overlays the planet.
        if (ringOrder <= 0.0) {
            col = mix(col, ringCol, ringA * (0.35 + 0.65 * (1.0 - planetMask * 0.2)));
        }
    }
    return col;
}

vec3 skyClouds(vec3 dir, vec3 col, float sunCos) {
    if (dir.y <= 0.004 || uCloudOpacity <= 0.001) {
        return col;
    }
    vec2 p = dir.xz / (dir.y + 0.14);
    vec2 uv = p * 1.25 + uCloudTime * vec2(0.011, 0.0045);
    float threshold = 1.0 - uCloudCoverage;
    float shape;
    float cloud;
    float cover;
    float shading;
    if (uLowCostSky > 0.5) {
        // Cheap clouds: one fbm lookup for cover and a directional second lookup for lighting
        // (3 fbm evaluations saved per sky pixel vs. the full shape/high/toward detail path).
        shape = fbm2(uv * 1.05);
        cloud = smoothstep(threshold, threshold + 0.2, shape);
        cover = cloud;
        vec2 sunOff = normalize(uSunDir.xz + vec2(1e-4)) * 0.1;
        float toward = fbm2((uv + sunOff) * 1.05);
        shading = clamp(0.52 + (shape - toward) * 3.4, 0.0, 1.0);
    } else {
        float d0 = fbm2(uv * 1.05);
        float d1 = fbm2(uv * 2.6 + 5.3);
        shape = d0 * 0.72 + d1 * 0.28;
        cloud = smoothstep(threshold, threshold + 0.2, shape);
        float high = smoothstep(threshold - 0.1, threshold + 0.16, fbm2(uv * 0.55 + 3.1)) * 0.32;
        cover = clamp(cloud + high * (1.0 - cloud), 0.0, 1.0);
        vec2 sunOff = normalize(uSunDir.xz + vec2(1e-4)) * 0.1;
        float toward = fbm2((uv + sunOff) * 1.05) * 0.72 + fbm2((uv + sunOff) * 2.6 + 5.3) * 0.28;
        shading = clamp(0.52 + (shape - toward) * 3.4, 0.0, 1.0);
    }
    float horizonFade = smoothstep(0.012, 0.2, dir.y);
    float rim = pow(sunCos, 9.0) * (1.0 - cloud * 0.6) + pow(sunCos, 42.0) * 0.55;
    vec3 cloudCol = mix(uCloudShadowColor, uCloudLitColor, shading);
    cloudCol += uSunDiscColor * rim * 0.32;
    cloudCol = mix(cloudCol, uHorizonColor * 1.04, exp(-dir.y * 5.0) * 0.5);
    return mix(col, cloudCol, cover * horizonFade * uCloudOpacity);
}

// Full sky radiance along a world-space direction. For ENV_PRECOMPILE clouds/bodies are skipped
// (the IBL sees the clean atmosphere + sun so specular reflections are noise-free).
vec3 skyRadiance(vec3 dir, bool withBodies, bool withClouds) {
    float up = max(dir.y, 0.0);
    float sunCos = max(dot(dir, uSunDir), 0.0);
    vec3 col = mix(uHorizonColor, uZenithColor, pow(up, 0.45));
    col += uSunsetColor * exp(-up * 5.5) * pow(sunCos, 2.2) * 0.9;
    col += uSunDiscColor * (pow(sunCos, 6.0) * 0.022 + pow(sunCos, 40.0) * 0.12 + pow(sunCos, 600.0) * 0.8);
    // Solar disc (only above the horizon).
    float disc = smoothstep(0.99962, 0.99988, sunCos);
    col += uSunDiscColor * disc * 26.0 * smoothstep(-0.035, 0.01, dir.y);
    // Horizon haze band.
    col = mix(col, uHorizonColor * 1.04 + uSunsetColor * pow(sunCos, 3.0) * 0.35, exp(-up * 26.0) * 0.34);
    if (dir.y < 0.0) {
        col = mix(col, uGroundColor, smoothstep(0.0, -0.06, dir.y));
    }
    if (uStarIntensity > 0.001) {
        col += skyStars(dir) * smoothstep(-0.03, 0.12, dir.y) * uStarIntensity;
    }
    if (withBodies) {
        col = skyBodies(dir, col);
    }
    if (withClouds) {
        col = skyClouds(dir, col, sunCos);
    }
    return col;
}
#endif // AURORA_SKY_GLSL
