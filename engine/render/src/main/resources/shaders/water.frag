// Aurora Engine — forward water: wave normals, fresnel, depth refraction/absorption, foam, sun glint
#include "common/math.glsl"
in vec3 vWorldPos;
in vec2 vUv;
uniform sampler2D uOpaqueColor;
uniform sampler2D uDepthTex;
uniform samplerCube uEnvSpec;
uniform vec3 uCameraPos;
uniform vec3 uSunDir;
uniform vec3 uSunLightColor;
uniform vec3 uDeepColor;
uniform vec3 uShallowColor;
uniform vec4 uWaterParams; // x: wave strength, y: time, z: absorption, w: env mip
uniform vec2 uInvViewport;
layout(location = 0) out vec4 fragColor;

float waveHeight(vec2 p, float t) {
    float h = sin(p.x * 0.32 + t * 0.9) * 0.5 + sin(p.y * 0.4 - t * 0.75 + p.x * 0.11) * 0.4;
    h += (valueNoise2(p * 0.7 + vec2(t * 0.28, t * 0.17)) - 0.5) * 1.1;
    h += (valueNoise2(p * 1.9 - vec2(t * 0.4, t * 0.22)) - 0.5) * 0.5;
    h += (valueNoise2(p * 4.3 + vec2(t * 0.5, -t * 0.3)) - 0.5) * 0.18;
    return h;
}
vec3 waterNormal(vec2 p, float t) {
    float e = 0.18;
    float h0 = waveHeight(p, t);
    float hx = waveHeight(p + vec2(e, 0.0), t);
    float hz = waveHeight(p + vec2(0.0, e), t);
    return normalize(vec3(-(hx - h0) / e * uWaterParams.x, 1.0, -(hz - h0) / e * uWaterParams.x));
}
void main() {
    vec3 N = waterNormal(vWorldPos.xz, uWaterParams.y);
    vec3 V = normalize(uCameraPos - vWorldPos);
    vec2 screenUv = gl_FragCoord.xy * uInvViewport;
    // Scene depth behind this water fragment.
    float sceneDepthRaw = texture(uDepthTex, screenUv).r;
    float sceneLinear = linearizeDepth(sceneDepthRaw, 0.1, 900.0);
    float fragLinear = linearizeDepth(gl_FragCoord.z, 0.1, 900.0);
    float thickness = max(sceneLinear - fragLinear, 0.0);
    if (thickness <= 0.0) {
        discard;
    }
    // Refraction with normal-driven distortion, rejected when it would sample foreground geometry.
    vec2 refrUv = screenUv + N.xz * 0.045 * clamp(thickness * 0.35, 0.0, 1.0);
    refrUv = clamp(refrUv, vec2(0.001), vec2(0.999));
    if (texture(uDepthTex, refrUv).r < gl_FragCoord.z) {
        refrUv = screenUv;
    }
    vec3 refracted = texture(uOpaqueColor, refrUv).rgb;
    float transmit = exp(-thickness * uWaterParams.z);
    vec3 waterCol = mix(uDeepColor, refracted * uShallowColor, transmit);
    // Reflection from the prefiltered sky environment.
    vec3 R = reflect(-V, N);
    R.y = abs(R.y);
    vec3 reflected = textureLod(uEnvSpec, R, uWaterParams.w).rgb;
    float fresnel = 0.02 + 0.98 * pow(clamp(1.0 - max(dot(N, V), 0.0), 0.0, 1.0), 5.0);
    vec3 col = mix(waterCol, reflected, fresnel);
    // Sun specular glint.
    vec3 H = normalize(V + uSunDir);
    float NdotH = max(dot(N, H), 0.0);
    float glint = pow(NdotH, 900.0) * 14.0 + pow(NdotH, 80.0) * 0.35;
    col += uSunLightColor * glint * (0.35 + 0.65 * fresnel);
    // Shoreline and wind-streak foam.
    float shore = 1.0 - smoothstep(0.0, 1.2, thickness);
    float foamNoise = valueNoise2(vWorldPos.xz * 2.3 + uWaterParams.y * 0.25) * 0.6 + valueNoise2(vWorldPos.xz * 6.1 - uWaterParams.y * 0.2) * 0.4;
    float foam = shore * smoothstep(0.35, 0.7, foamNoise) * 0.95;
    foam += smoothstep(0.82, 0.95, foamNoise) * smoothstep(0.0, 4.0, thickness) * 0.12;
    foam = clamp(foam, 0.0, 1.0);
    vec3 foamCol = vec3(0.82, 0.9, 0.95) * (0.55 + 0.45 * clamp(dot(N, uSunDir) * 0.5 + 0.5, 0.0, 1.0));
    col = mix(col, foamCol, foam);
    fragColor = vec4(col, 1.0);
}
