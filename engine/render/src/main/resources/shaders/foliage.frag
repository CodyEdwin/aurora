// Aurora Engine — alpha-masked foliage G-buffer output with fake translucency tint
#include "common/math.glsl"
in vec3 vWorldPos;
in vec3 vNormal;
in vec4 vTangent;
in vec2 vUv;
in vec4 vTint;
in vec3 vExtra;
uniform sampler2D uAlbedo;
layout(location = 0) out vec4 oAlbedoMetal;
layout(location = 1) out vec4 oNormalRough;
layout(location = 2) out vec4 oEmissive;
void main() {
    vec4 t = texture(uAlbedo, vUv);
    if (t.a < 0.42) {
        discard;
    }
    vec3 albedo = srgbToLinear(t.rgb) * vTint.rgb;
    // Darken toward the root, lighten at the tip.
    albedo *= mix(0.55, 1.15, vExtra.x);
    vec3 N = normalize(vNormal);
    oAlbedoMetal = vec4(albedo, 0.0);
    oNormalRough = vec4(octEncode(N), 0.82, 1.0);
    oEmissive = vec4(0.0, 0.0, 0.0, 1.0);
}
