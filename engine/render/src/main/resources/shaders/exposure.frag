// Eye adaptation: blends the previous exposure toward key / averageLuminance * 2^bias.
uniform sampler2D uLum;
uniform sampler2D uPrevExposure;
uniform float uDt;
uniform float uAdaptRate;
uniform vec4 uExposureParams; // x: key, y: minExposure, z: maxExposure, w: EV bias
in vec2 vUv;
layout(location = 0) out vec4 fragColor;
void main() {
    float lum = max(texelFetch(uLum, ivec2(0, 0), 0).r, 1e-4);
    float target = clamp(uExposureParams.x / lum * exp2(uExposureParams.w), uExposureParams.y, uExposureParams.z);
    float prev = texelFetch(uPrevExposure, ivec2(0, 0), 0).r;
    if (prev <= 0.0) {
        prev = target;
    }
    float t = 1.0 - exp(-uDt * uAdaptRate);
    float result = prev + (target - prev) * t;
    fragColor = vec4(result, 0.0, 0.0, 1.0);
}
