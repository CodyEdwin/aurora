// Aurora Engine — terrain chunk vertex stage (world-space vertices, splat weights)
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec4 aSplat;
uniform mat4 uViewProj;
out vec3 vWorldPos;
out vec3 vNormal;
out vec4 vSplat;
out vec2 vUv;
void main() {
    vWorldPos = aPos;
    vNormal = normalize(aNormal);
    vSplat = aSplat;
    vUv = aUv;
    gl_Position = uViewProj * vec4(aPos, 1.0);
}
