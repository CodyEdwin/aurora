// Screen-space sun shafts (radial blur of bright sky/emissive samples toward the sun).
#include "common/math.glsl"
uniform sampler2D uHdr;
uniform vec3 uSunScreen; // xy: uv of the sun, z: 1 when active
uniform vec3 uShaftColor;
uniform vec2 uAspect;
uniform float uThreshold;
in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    if (uSunScreen.z < 0.5) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    vec2 delta = (vUv - uSunScreen.xy) * (0.92 / 24.0);
    vec2 uv = vUv;
    float decay = 1.0;
    vec3 acc = vec3(0.0);
    float total = 0.0;
    for (int i = 0; i < 24; i++) {
        uv -= delta;
        vec3 s = texture(uHdr, clamp(uv, vec2(0.001), vec2(0.999))).rgb;
        float l = luminance(s);
        float m = smoothstep(uThreshold, uThreshold * 3.0, l);
        acc += min(s, vec3(8.0)) * m * decay;
        total += decay;
        decay *= 0.94;
    }
    acc /= max(total, 1e-4);
    vec2 sunD = (vUv - uSunScreen.xy) * uAspect;
    float radial = exp(-dot(sunD, sunD) * 2.2);
    fragColor = vec4(acc * uShaftColor * radial * 0.55, 1.0);
}
