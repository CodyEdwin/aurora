// Aurora Engine — skinned G-buffer vertex stage (GPU skinning, up to 32 bones)
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec2 aUv;
layout(location = 3) in vec4 aTangent;
layout(location = 9) in vec4 aJoints;
layout(location = 10) in vec4 aWeights;
layout(location = 4) in vec4 iM0;
layout(location = 5) in vec4 iM1;
layout(location = 6) in vec4 iM2;
layout(location = 7) in vec4 iM3;
layout(location = 8) in vec4 iTint;
uniform mat4 uViewProj;
uniform mat4 uBones[32];
out vec3 vWorldPos;
out vec3 vNormal;
out vec4 vTangent;
out vec2 vUv;
out vec4 vTint;
out vec3 vExtra;
void main() {
    mat4 model = mat4(iM0, iM1, iM2, iM3);
    int j0 = int(aJoints.x + 0.5);
    int j1 = int(aJoints.y + 0.5);
    int j2 = int(aJoints.z + 0.5);
    int j3 = int(aJoints.w + 0.5);
    mat4 skin = uBones[j0] * aWeights.x + uBones[j1] * aWeights.y + uBones[j2] * aWeights.z + uBones[j3] * aWeights.w;
    mat4 full = model * skin;
    vec4 wp = full * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vNormal = normalize(mat3(full) * aNormal);
    vTangent = vec4(normalize(mat3(full) * aTangent.xyz), aTangent.w);
    vUv = aUv;
    vTint = iTint;
    vExtra = vec3(0.0, 1.0, 0.0);
    gl_Position = uViewProj * wp;
}
