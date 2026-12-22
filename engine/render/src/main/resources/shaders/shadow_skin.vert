// Aurora Engine — skinned shadow map depth pass
layout(location = 0) in vec3 aPos;
layout(location = 9) in vec4 aJoints;
layout(location = 10) in vec4 aWeights;
layout(location = 4) in vec4 iM0;
layout(location = 5) in vec4 iM1;
layout(location = 6) in vec4 iM2;
layout(location = 7) in vec4 iM3;
uniform mat4 uViewProj;
uniform mat4 uBones[32];
void main() {
    mat4 model = mat4(iM0, iM1, iM2, iM3);
    mat4 skin = uBones[int(aJoints.x + 0.5)] * aWeights.x + uBones[int(aJoints.y + 0.5)] * aWeights.y
              + uBones[int(aJoints.z + 0.5)] * aWeights.z + uBones[int(aJoints.w + 0.5)] * aWeights.w;
    gl_Position = uViewProj * (model * skin * vec4(aPos, 1.0));
}
