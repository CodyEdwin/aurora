package com.codyedwin.aurora.render.shader;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Composes platform-specific GLSL from one portable shader body written in the GLSL ES 3.00 style
 * ({@code #version} omitted, {@code in}/{@code out}, {@code texture()}, {@code layout(location=N)}).
 *
 * <ul>
 *   <li>Desktop: prepends {@code #version 330 core}.</li>
 *   <li>Android / GLES: prepends {@code #version 300 es} and highp precision statements.</li>
 * </ul>
 *
 * Supports single-line {@code #include "path"} directives resolved through a caller supplied loader.
 * The same rules are mirrored by the {@code tools/glslcheck} validator so both paths stay in sync.
 */
public final class ShaderPreprocessor {
    public enum Mode {
        DESKTOP, GLES
    }

    public static final String DESKTOP_PRELUDE = "#version 330 core\n#define AURORA_DESKTOP 1\n";

    public static final String GLES_PRELUDE = "#version 300 es\n"
            + "precision highp float;\n"
            + "precision highp int;\n"
            + "precision highp sampler2D;\n"
            + "precision highp sampler2DArray;\n"
            + "precision highp samplerCube;\n"
            + "precision highp sampler3D;\n"
            + "precision highp sampler2DShadow;\n"
            + "precision highp sampler2DArrayShadow;\n"
            + "precision highp samplerCubeShadow;\n"
            + "#define AURORA_GLES 1\n";

    private static final Pattern INCLUDE = Pattern.compile("^\\s*#include\\s+\"([^\"]+)\"\\s*$");
    private static final int MAX_INCLUDE_DEPTH = 24;

    private ShaderPreprocessor() {
    }

    /**
     * Expands includes and prepends the platform prelude.
     *
     * @param source         shader body without a {@code #version} line (any found is ignored)
     * @param mode           target shading language profile
     * @param includeLoader  resolves an include path (e.g. {@code common/math.glsl}) to its source, or null if missing
     */
    public static String process(String source, Mode mode, Function<String, String> includeLoader) {
        StringBuilder body = new StringBuilder(source.length() + 256);
        Deque<String> stack = new ArrayDeque<>();
        expand(source, includeLoader, stack, body, 0);
        String cleaned = stripVersion(body.toString());
        return (mode == Mode.GLES ? GLES_PRELUDE : DESKTOP_PRELUDE) + cleaned + "\n";
    }

    private static void expand(String source, Function<String, String> loader, Deque<String> stack, StringBuilder out, int depth) {
        if (depth > MAX_INCLUDE_DEPTH) {
            throw new IllegalStateException("Shader include nesting too deep: " + stack);
        }
        String[] lines = source.split("\n", -1);
        for (String line : lines) {
            Matcher m = INCLUDE.matcher(line);
            if (m.matches()) {
                String name = m.group(1);
                if (stack.contains(name)) {
                    throw new IllegalStateException("Cyclic shader include: " + name + " via " + stack);
                }
                String included = loader == null ? null : loader.apply(name);
                if (included == null) {
                    throw new IllegalStateException("Shader include not found: " + name);
                }
                stack.push(name);
                out.append("// ---- begin include ").append(name).append('\n');
                expand(included, loader, stack, out, depth + 1);
                out.append("// ---- end include ").append(name).append('\n');
                stack.pop();
            } else {
                out.append(line).append('\n');
            }
        }
    }

    /** Removes any prologue lines the body may carry: #version, #extension and precision statements. */
    private static String stripVersion(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (String line : text.split("\n", -1)) {
            String t = line.trim();
            if (t.startsWith("#version") || t.startsWith("precision ")) {
                continue;
            }
            sb.append(line).append('\n');
        }
        return sb.toString();
    }

    /** Collects every include name referenced (transitively) by a source, resolving through {@code loader}. */
    public static Set<String> collectIncludes(String source, Function<String, String> loader) {
        Set<String> names = new HashSet<>();
        Deque<String> stack = new ArrayDeque<>();
        collect(source, loader, stack, names, 0);
        return names;
    }

    private static void collect(String source, Function<String, String> loader, Deque<String> stack, Set<String> names, int depth) {
        if (depth > MAX_INCLUDE_DEPTH) {
            return;
        }
        for (String line : source.split("\n", -1)) {
            Matcher m = INCLUDE.matcher(line);
            if (m.matches()) {
                String name = m.group(1);
                if (names.add(name) && !stack.contains(name)) {
                    String included = loader.apply(name);
                    if (included != null) {
                        stack.push(name);
                        collect(included, loader, stack, names, depth + 1);
                        stack.pop();
                    }
                }
            }
        }
    }
}
