// Physically based bloom — 9-tap tent upsample of the smaller mip added to this mip level.
#include "common/math.glsl"
uniform sampler2D uSource;
uniform sampler2D uBase;
uniform vec2 uTexelSize;
uniform float uIntensity;
in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    vec2 t = uTexelSize;
    vec3 s = texture(uSource, vUv).rgb * 4.0;
    s += texture(uSource, vUv + t * vec2(-1.0, 0.0)).rgb * 2.0;
    s += texture(uSource, vUv + t * vec2(1.0, 0.0)).rgb * 2.0;
    s += texture(uSource, vUv + t * vec2(0.0, -1.0)).rgb * 2.0;
    s += texture(uSource, vUv + t * vec2(0.0, 1.0)).rgb * 2.0;
    s += texture(uSource, vUv + t * vec2(-1.0, -1.0)).rgb;
    s += texture(uSource, vUv + t * vec2(1.0, -1.0)).rgb;
    s += texture(uSource, vUv + t * vec2(-1.0, 1.0)).rgb;
    s += texture(uSource, vUv + t * vec2(1.0, 1.0)).rgb;
    vec3 base = texture(uBase, vUv).rgb;
    fragColor = vec4(base + s / 16.0 * uIntensity, 1.0);
}
