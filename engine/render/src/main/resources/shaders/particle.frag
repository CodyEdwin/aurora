// Aurora Engine — soft particles with depth fade (additive and alpha blended variants)
#include "common/math.glsl"
in vec2 vUv;
in vec4 vColor;
in vec2 vShape;
in vec3 vWorldPos;
uniform sampler2D uDepthTex;
uniform vec2 uViewportSize;
uniform float uNear;
uniform float uFar;
uniform float uSoftDistance;
layout(location = 0) out vec4 fragColor;
void main() {
    vec2 c = vUv - 0.5;
    float d = length(c) * 2.0;
    if (d > 1.0) {
        discard;
    }
    float soft = smoothstep(1.0, 0.0, d);
    float core = pow(max(1.0 - d, 0.0), 2.6);
    float shape = mix(soft * soft, core, vShape.x);
    // Erode the sprite edges with procedural noise for a smoky / sparky feel.
    float noise = valueNoise2(vUv * 6.0 + vColor.rg * 3.0) * 0.5 + valueNoise2(vUv * 14.0) * 0.5;
    shape *= mix(1.0, 0.55 + noise * 0.9, vShape.y);
    float sceneDepth = texture(uDepthTex, gl_FragCoord.xy / uViewportSize).r;
    float sceneLinear = linearizeDepth(sceneDepth, uNear, uFar);
    float fragLinear = linearizeDepth(gl_FragCoord.z, uNear, uFar);
    float depthFade = clamp((sceneLinear - fragLinear) / max(uSoftDistance, 1e-3), 0.0, 1.0);
    float alpha = clamp(vColor.a * shape * depthFade, 0.0, 1.0);
    fragColor = vec4(vColor.rgb * alpha, alpha);
}
