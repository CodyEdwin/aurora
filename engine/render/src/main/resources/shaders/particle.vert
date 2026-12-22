// Aurora Engine — camera-facing particle billboards (instanced)
layout(location = 0) in vec3 aPos; // quad in [-0.5, 0.5]
layout(location = 1) in vec2 aUv;
layout(location = 4) in vec4 iPosSize; // xyz center, w size
layout(location = 5) in vec4 iColor;   // rgba (rgb emissive radiance)
layout(location = 6) in vec4 iExtra;   // x: stretch, y: shape (0 soft disc, 1 core), z: rotation, w: unused
uniform mat4 uViewProj;
uniform vec3 uCamRight;
uniform vec3 uCamUp;
out vec2 vUv;
out vec4 vColor;
out vec2 vShape;
out vec3 vWorldPos;
void main() {
    float r = iExtra.z;
    float cr = cos(r), sr = sin(r);
    vec2 q = vec2(aPos.x * cr - aPos.y * sr, aPos.x * sr + aPos.y * cr);
    vec3 wp = iPosSize.xyz + (uCamRight * q.x * iExtra.x + uCamUp * q.y) * iPosSize.w;
    vUv = aUv;
    vColor = iColor;
    vShape = iExtra.yz;
    vWorldPos = wp;
    gl_Position = uViewProj * vec4(wp, 1.0);
}
