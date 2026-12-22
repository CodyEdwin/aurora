// Aurora Engine — instanced wind-animated foliage cards (alpha-masked grass / alien flora)
layout(location = 0) in vec3 aPos; // quad: x in [-0.5,0.5], y in [0,1], z = 0 (uv in aUv)
layout(location = 1) in vec2 aUv;
layout(location = 4) in vec4 iBase;  // xyz base position, w = height scale
layout(location = 5) in vec4 iOrient; // x = cos(yaw), y = sin(yaw), z = width, w = sway phase
layout(location = 6) in vec4 iTint;   // rgb tint, a = lean / stiffness
uniform mat4 uViewProj;
uniform float uTime;
uniform vec2 uWindDir;
uniform float uWindStrength;
out vec3 vWorldPos;
out vec3 vNormal;
out vec4 vTangent;
out vec2 vUv;
out vec4 vTint;
out vec3 vExtra;
void main() {
    float h = aPos.y;
    float c = iOrient.x;
    float s = iOrient.y;
    vec3 local = vec3(aPos.x * iOrient.z, h * iBase.w, 0.0);
    // Rotate around Y by yaw.
    vec3 rotated = vec3(local.x * c - local.z * s, local.y, local.x * s + local.z * c);
    float phase = iOrient.w + iBase.x * 0.23 + iBase.z * 0.31;
    float gust = sin(uTime * 1.7 + phase) * 0.6 + sin(uTime * 3.1 + phase * 1.7) * 0.3 + sin(uTime * 0.6 + iBase.x * 0.05) * 0.3;
    float bend = (0.08 + 0.1 * h) * uWindStrength * (gust * 0.12 + 0.08) * h * h;
    vec3 wind = vec3(uWindDir.x, 0.0, uWindDir.y) * bend * iBase.w;
    vec3 wp = iBase.xyz + rotated + wind;
    vWorldPos = wp;
    // Normal leans slightly with the wind for nicer lighting on swaying blades.
    vNormal = normalize(vec3(-uWindDir.x * bend * 0.6, 1.0, -uWindDir.y * bend * 0.6));
    vTangent = vec4(c, 0.0, s, 1.0);
    vUv = aUv;
    vTint = iTint;
    vExtra = vec3(h, 0.0, 0.0);
    gl_Position = uViewProj * vec4(wp, 1.0);
}
