// Reduces the 64x64 log-luminance buffer to a single texel (geometric mean luminance).
uniform sampler2D uSource;
in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    float sum = 0.0;
    for (int y = 0; y < 64; y++) {
        for (int x = 0; x < 64; x++) {
            sum += texelFetch(uSource, ivec2(x, y), 0).r;
        }
    }
    fragColor = vec4(exp(sum / 4096.0), 0.0, 0.0, 1.0);
}
