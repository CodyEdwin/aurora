// Cosine-weighted hemisphere convolution of the sky cubemap into an irradiance cubemap.
#include "common/math.glsl"
uniform samplerCube uEnv;
uniform vec3 uEnvRight;
uniform vec3 uEnvUp;
uniform vec3 uEnvForward;
in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    vec3 N = normalize(uEnvForward + uEnvRight * (vUv.x * 2.0 - 1.0) + uEnvUp * (vUv.y * 2.0 - 1.0));
    vec3 up = abs(N.y) < 0.999 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
    vec3 right = normalize(cross(up, N));
    vec3 realUp = cross(N, right);
    vec3 irr = vec3(0.0);
    float weight = 0.0;
    const int PHI = 14;
    const int THETA = 7;
    for (int p = 0; p < PHI; p++) {
        float phi = (float(p) + 0.5) / float(PHI) * TWO_PI;
        for (int t = 0; t < THETA; t++) {
            float u = (float(t) + 0.5) / float(THETA);
            float theta = u * PI * 0.5;
            float st = sin(theta);
            float ct = cos(theta);
            vec3 d = vec3(st * cos(phi), st * sin(phi), ct);
            vec3 L = d.x * right + d.y * realUp + d.z * N;
            irr += texture(uEnv, L).rgb * ct * st;
            weight += ct * st;
        }
    }
    fragColor = vec4(irr / max(weight, 1e-4), 1.0);
}
