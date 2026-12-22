// Depth-aware bilateral blur for SSAO.
#include "common/math.glsl"
uniform sampler2D uSsaoTex;
uniform sampler2D uDepthTex;
uniform vec2 uTexelSize;
in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    float centerDepth = texture(uDepthTex, vUv).r;
    float sum = 0.0;
    float weightSum = 0.0;
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            vec2 uv = vUv + vec2(float(x), float(y)) * uTexelSize;
            float d = texture(uDepthTex, uv).r;
            float w = exp(-abs(d - centerDepth) * 900.0) * (1.0 / (1.0 + float(x * x + y * y)));
            sum += texture(uSsaoTex, uv).r * w;
            weightSum += w;
        }
    }
    float ao = sum / max(weightSum, 1e-4);
    fragColor = vec4(ao, ao, ao, 1.0);
}
