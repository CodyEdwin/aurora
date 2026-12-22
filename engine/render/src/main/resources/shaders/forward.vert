// Aurora Engine — forward-shaded geometry (first-person viewmodel, debug meshes)
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec4 aTangent;
layout(location = 4) in vec4 iM0;
layout(location = 5) in vec4 iM1;
layout(location = 6) in vec4 iM2;
layout(location = 7) in vec4 iM3;
layout(location = 8) in vec4 iTint;
uniform mat4 uViewProj;
out vec3 vWorldPos;
out vec3 vNormal;
out vec4 vTangent;
out vec2 vUv;
out vec4 vTint;
out vec3 vExtra;
void main() {
    mat4 model = mat4(iM0, iM1, iM2, iM3);
    vec4 wp = model * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = normalize(mat3(model) * aNormal);
    vTangent = vec4(normalize(mat3(model) * aTangent.xyz), aTangent.w);
    vUv = aUv;
    vTint = iTint;
    vExtra = vec3(0.0);
    gl_Position = uViewProj * wp;
}
