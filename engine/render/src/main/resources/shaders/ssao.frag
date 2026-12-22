// Aurora Engine — SSAO (hemisphere kernel in view space, half resolution)
#include "common/math.glsl"
uniform sampler2D uDepthTex;
uniform sampler2D uNormalTex;
uniform mat4 uInvProj;
uniform mat4 uView;
uniform mat4 uProj;
uniform vec3 uKernel[16];
uniform vec2 uViewportSize;
uniform vec4 uParams; // x: radius, y: bias, z: intensity, w: sampleCount (unused, fixed 16)
in vec2 vUv;
layout(location = 0) out vec4 fragColor;

void main() {
    float depth = texture(uDepthTex, vUv).r;
    if (depth >= 0.999999) {
        fragColor = vec4(1.0, 1.0, 1.0, 1.0);
        return;
    }
    vec4 clip = vec4(vUv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 vp = uInvProj * clip;
    vec3 viewPos = vp.xyz / vp.w;
    vec3 worldN = octDecode(texture(uNormalTex, vUv).rg);
    vec3 N = normalize(mat3(uView) * worldN);
    // Random rotation around N using interleaved gradient noise (no noise texture needed).
    float angle = ign(gl_FragCoord.xy) * TWO_PI;
    vec3 randVec = normalize(vec3(cos(angle), sin(angle), 0.0));
    vec3 T = normalize(randVec - N * dot(randVec, N));
    vec3 B = cross(N, T);
    float radius = uParams.x;
    float bias = uParams.y;
    float occlusion = 0.0;
    for (int i = 0; i < 16; i++) {
        vec3 k = uKernel[i];
        vec3 samplePos = viewPos + (T * k.x + B * k.y + N * k.z) * radius;
        vec4 off = uProj * vec4(samplePos, 1.0);
        vec2 suv = (off.xy / off.w) * 0.5 + 0.5;
        if (suv.x < 0.0 || suv.x > 1.0 || suv.y < 0.0 || suv.y > 1.0) {
            continue;
        }
        float sceneDepth = texture(uDepthTex, suv).r;
        vec4 svp = uInvProj * vec4(suv * 2.0 - 1.0, sceneDepth * 2.0 - 1.0, 1.0);
        float sceneViewZ = svp.z / svp.w;
        float rangeCheck = smoothstep(0.0, 1.0, radius / max(abs(viewPos.z - sceneViewZ), 1e-4));
        occlusion += (sceneViewZ >= samplePos.z + bias ? 1.0 : 0.0) * rangeCheck;
    }
    float ao = 1.0 - (occlusion / 16.0) * uParams.z;
    ao = clamp(ao, 0.0, 1.0);
    fragColor = vec4(ao, ao, ao, 1.0);
}
