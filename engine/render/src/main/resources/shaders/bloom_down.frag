// Physically based bloom — 13-tap downsample with soft-knee prefilter on the first pass.
#include "common/math.glsl"
uniform sampler2D uSource;
uniform vec2 uTexelSize;
uniform vec4 uParams; // x: threshold, y: knee, z: prefilter (1 = first pass), w: unused
in vec2 vUv;
layout(location = 0) out vec4 fragColor;

vec3 prefilter(vec3 c) {
    float br = max(c.r, max(c.g, c.b));
    float soft = clamp(br - uParams.x + uParams.y, 0.0, 2.0 * uParams.y);
    soft = soft * soft / (4.0 * uParams.y + 1e-4);
    float contrib = max(soft, br - uParams.x) / max(br, 1e-4);
    return c * contrib;
}

vec3 tap(vec2 uv) {
    vec3 c = texture(uSource, uv).rgb;
    return uParams.z > 0.5 ? prefilter(c) : c;
}

void main() {
    vec2 t = uTexelSize;
    vec3 a = tap(vUv + t * vec2(-2.0, 2.0));
    vec3 b = tap(vUv + t * vec2(0.0, 2.0));
    vec3 c = tap(vUv + t * vec2(2.0, 2.0));
    vec3 d = tap(vUv + t * vec2(-2.0, 0.0));
    vec3 e = tap(vUv);
    vec3 f = tap(vUv + t * vec2(2.0, 0.0));
    vec3 g = tap(vUv + t * vec2(-2.0, -2.0));
    vec3 h = tap(vUv + t * vec2(0.0, -2.0));
    vec3 i = tap(vUv + t * vec2(2.0, -2.0));
    vec3 j = tap(vUv + t * vec2(-1.0, 1.0));
    vec3 k = tap(vUv + t * vec2(1.0, 1.0));
    vec3 l = tap(vUv + t * vec2(-1.0, -1.0));
    vec3 m = tap(vUv + t * vec2(1.0, -1.0));
    vec3 col = e * 0.125 + (a + c + g + i) * 0.03125 + (b + d + f + h) * 0.0625 + (j + k + l + m) * 0.125;
    fragColor = vec4(max(col, vec3(0.0)), 1.0);
}
