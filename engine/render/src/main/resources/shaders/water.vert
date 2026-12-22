// Aurora Engine — water surface plane (instanced unit quad on the XZ plane)
layout(location = 0) in vec3 aPos;
layout(location = 4) in vec4 iM0;
layout(location = 5) in vec4 iM1;
layout(location = 6) in vec4 iM2;
layout(location = 7) in vec4 iM3;
uniform mat4 uViewProj;
out vec3 vWorldPos;
out vec2 vUv;
void main() {
    mat4 model = mat4(iM0, iM1, iM2, iM3);
    vec4 wp = model * vec4(aPos, 1.0);
    vWorldPos = wp.xyz;
    vUv = aPos.xz;
    gl_Position = uViewProj * wp;
}
