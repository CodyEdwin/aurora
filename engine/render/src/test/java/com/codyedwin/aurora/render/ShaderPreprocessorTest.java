package com.codyedwin.aurora.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.render.shader.ShaderPreprocessor;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ShaderPreprocessorTest {
    private static final Map<String, String> INCLUDES = Map.of(
            "common/math.glsl", "float saturate(float x) { return clamp(x, 0.0, 1.0); }\n#include \"common/inner.glsl\"\n",
            "common/inner.glsl", "float two() { return 2.0; }\n");

    @Test
    void desktopAndGlesPreludesAreInjected() {
        String body = "#version 300 es\nprecision highp float;\nout vec4 o;\nvoid main() { o = vec4(1.0); }\n";
        String desktop = ShaderPreprocessor.process(body, ShaderPreprocessor.Mode.DESKTOP, INCLUDES::get);
        assertTrue(desktop.startsWith("#version 330 core\n#define AURORA_DESKTOP 1\n"));
        assertFalse(desktop.contains("#version 300 es"));
        assertFalse(desktop.contains("precision highp float;"));
        String gles = ShaderPreprocessor.process(body, ShaderPreprocessor.Mode.GLES, INCLUDES::get);
        assertTrue(gles.startsWith("#version 300 es\nprecision highp float;"));
        assertTrue(gles.contains("precision highp sampler2DArrayShadow;"));
        assertTrue(gles.contains("#define AURORA_GLES 1"));
    }

    @Test
    void includesExpandRecursivelyAndDetectProblems() {
        String src = "#include \"common/math.glsl\"\nvoid main() {}\n";
        String out = ShaderPreprocessor.process(src, ShaderPreprocessor.Mode.GLES, INCLUDES::get);
        assertTrue(out.contains("float saturate"));
        assertTrue(out.contains("float two()"));
        assertTrue(out.indexOf("// ---- begin include common/math.glsl") < out.indexOf("void main"));
        // Missing include.
        assertThrows(IllegalStateException.class, () -> ShaderPreprocessor.process("#include \"missing.glsl\"\n", ShaderPreprocessor.Mode.GLES, INCLUDES::get));
        // Direct cycle.
        Map<String, String> cyclic = Map.of("a.glsl", "#include \"b.glsl\"\n", "b.glsl", "#include \"a.glsl\"\n");
        assertThrows(IllegalStateException.class, () -> ShaderPreprocessor.process("#include \"a.glsl\"\n", ShaderPreprocessor.Mode.GLES, cyclic::get));
        assertEquals(2, ShaderPreprocessor.collectIncludes(src, INCLUDES::get).size());
    }
}
