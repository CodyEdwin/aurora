// Log-average scene luminance downsample (4x4 taps per output texel, firefly-clamped).
#include "common/math.glsl"
uniform sampler2D uSource;
uniform vec2 uTexelSize;
in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    float sum = 0.0;
    for (int y = 0; y < 4; y++) {
        for (int x = 0; x < 4; x++) {
            vec2 uv = vUv + (vec2(float(x), float(y)) - 1.5) * uTexelSize;
            vec3 c = texture(uSource, uv).rgb;
            float l = luminance(c);
            l = clamp(l, 0.0005, 64.0);
            sum += log(l);
        }
    }
    fragColor = vec4(sum / 16.0, 0.0, 0.0, 1.0);
}
