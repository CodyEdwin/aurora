// Split-sum BRDF integration LUT: R = scale, G = bias for (NdotV, roughness).
#include "common/math.glsl"
in vec2 vUv;
layout(location = 0) out vec4 fragColor;
float radicalInverseVdC(int bits) {
    bits = (bits << 16) | (bits >> 16);
    bits = ((bits & 0x55555555) << 1) | ((bits & 0xAAAAAAAA) >> 1);
    bits = ((bits & 0x33333333) << 2) | ((bits & 0xCCCCCCCC) >> 2);
    bits = ((bits & 0x0F0F0F0F) << 4) | ((bits & 0xF0F0F0F0) >> 4);
    bits = ((bits & 0x00FF00FF) << 8) | ((bits & 0xFF00FF00) >> 8);
    return float(bits) * 2.3283064365386963e-10;
}
vec2 hammersley(int i, int n) { return vec2(float(i) / float(n), radicalInverseVdC(i)); }
vec3 importanceSampleGGX(vec2 xi, vec3 N, float roughness) {
    float a = roughness * roughness;
    float phi = TWO_PI * xi.x;
    float cosTheta = sqrt((1.0 - xi.y) / (1.0 + (a * a - 1.0) * xi.y));
    float sinTheta = sqrt(max(0.0, 1.0 - cosTheta * cosTheta));
    vec3 H = vec3(cos(phi) * sinTheta, sin(phi) * sinTheta, cosTheta);
    vec3 up = abs(N.z) < 0.999 ? vec3(0.0, 0.0, 1.0) : vec3(1.0, 0.0, 0.0);
    vec3 tangent = normalize(cross(up, N));
    vec3 bitangent = cross(N, tangent);
    return normalize(tangent * H.x + bitangent * H.y + N * H.z);
}
float geometrySchlickGGX(float NdotV, float k) { return NdotV / (NdotV * (1.0 - k) + k); }
float geometrySmith(float NdotV, float NdotL, float roughness) {
    float r = roughness + 1.0;
    float k = (r * r) / 8.0;
    return geometrySchlickGGX(NdotV, k) * geometrySchlickGGX(NdotL, k);
}

vec2 integrateBRDF(float NdotV, float roughness) {
    vec3 V = vec3(sqrt(max(0.0, 1.0 - NdotV * NdotV)), NdotV, 0.0);
    float A = 0.0, B = 0.0;
    const int SAMPLES = 128;
    for (int i = 0; i < SAMPLES; i++) {
        vec2 xi = hammersley(i, SAMPLES);
        vec3 H = importanceSampleGGX(xi, vec3(0.0, 0.0, 1.0), roughness);
        vec3 L = normalize(2.0 * dot(V, H) * H - V);
        float NdotL = max(L.y, 0.0);
        float NdotH = max(H.y, 0.0);
        float VdotH = max(dot(V, H), 0.0);
        if (NdotL > 0.0) {
            float G = geometrySmith(NdotV, NdotL, roughness);
            float Gv = G * VdotH / max(NdotH, 1e-4);
            float Gvis = Gv / max(NdotV, 1e-4);
            float Fc = pow(1.0 - VdotH, 5.0);
            A += (1.0 - Fc) * Gvis;
            B += Fc * Gvis;
        }
    }
    return vec2(A, B) / float(SAMPLES);
}
void main() {
    vec2 r = integrateBRDF(clamp(vUv.x, 0.002, 0.998), clamp(vUv.y, 0.002, 0.998));
    fragColor = vec4(r.x, r.y, 0.0, 1.0);
}
