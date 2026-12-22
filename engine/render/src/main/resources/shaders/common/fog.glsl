#ifndef AURORA_FOG_GLSL
#define AURORA_FOG_GLSL
// Aurora Engine — analytic exponential height fog with sun in-scattering
uniform vec3 uFogColor;
uniform vec3 uFogSunColor;
uniform float uFogDensity;
uniform float uFogHeightFalloff;
uniform float uFogBaseHeight;
uniform float uFogSunScatter;
uniform float uFogMaxOpacity;

float fogOpticalDepth(vec3 camPos, vec3 rayDir, float dist) {
    float b = max(uFogHeightFalloff, 1e-4);
    float h0 = camPos.y - uFogBaseHeight;
    float base = exp(-b * clamp(h0, -40.0, 200.0));
    float dy = rayDir.y;
    float k;
    if (abs(dy) < 1e-3) {
        k = dist;
    } else {
        k = (1.0 - exp(-b * dy * dist)) / (b * dy);
    }
    return max(uFogDensity * base * k, 0.0);
}

vec3 applyFog(vec3 color, vec3 worldPos, vec3 camPos, vec3 sunDir) {
    vec3 ray = worldPos - camPos;
    float dist = length(ray);
    if (dist < 1e-3) {
        return color;
    }
    vec3 dir = ray / dist;
    float od = min(fogOpticalDepth(camPos, dir, dist), 12.0);
    float amount = min(1.0 - exp(-od), uFogMaxOpacity);
    float sunAmt = pow(max(dot(dir, sunDir), 0.0), 6.0) * uFogSunScatter;
    vec3 fogCol = mix(uFogColor, uFogSunColor, clamp(sunAmt, 0.0, 1.0));
    return mix(color, fogCol, amount);
}
#endif // AURORA_FOG_GLSL
