// Renders one cubemap face of the analytic sky (used for IBL).
#include "common/math.glsl"
#include "common/sky.glsl"
uniform vec3 uEnvRight;
uniform vec3 uEnvUp;
uniform vec3 uEnvForward;
in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    vec3 dir = normalize(uEnvForward + uEnvRight * (vUv.x * 2.0 - 1.0) + uEnvUp * (vUv.y * 2.0 - 1.0));
    vec3 col = skyRadiance(dir, true, false);
    // Clamp fireflies from the sun disc; keep HDR range for bloom-worthy reflections.
    col = min(col, vec3(64.0));
    fragColor = vec4(col, 1.0);
}
