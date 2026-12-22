// Aurora Engine — UI fragment stage: solid color or textured quad (straight alpha, sRGB output)
uniform sampler2D uTexture;
uniform float uUseTexture;
uniform float uAlphaMask; // 1 = use only texture alpha as glyph mask
in vec2 vUv;
in vec4 vColor;
layout(location = 0) out vec4 fragColor;
void main() {
    vec4 c = vColor;
    if (uUseTexture > 0.5) {
        vec4 t = texture(uTexture, vUv);
        if (uAlphaMask > 0.5) {
            c.a *= t.a;
        } else {
            c *= t;
        }
    }
    fragColor = c;
}
