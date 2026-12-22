package com.codyedwin.aurora.render.shader;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.Disposable;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loads, preprocesses, compiles, links and caches shader programs. Shader sources live in
 * {@code /shaders} on the classpath; an optional directory given by the {@code aurora.shaders.dir}
 * system property overrides them for fast iteration during development.
 */
public final class ShaderLibrary implements Disposable {
    private final ShaderPreprocessor.Mode mode;
    private final Path overrideDir;
    private final Map<String, String> rawSources = new HashMap<>();
    private final Map<String, ShaderProgram> programs = new LinkedHashMap<>();
    private final Map<String, String> processed = new HashMap<>();

    public static final class ShaderException extends RuntimeException {
        public ShaderException(String message) {
            super(message);
        }
    }

    public ShaderLibrary(ShaderPreprocessor.Mode mode) {
        this.mode = mode;
        String dir = System.getProperty("aurora.shaders.dir", "");
        this.overrideDir = dir.isEmpty() ? null : Path.of(dir);
    }

    /** Detects whether the current GL context is OpenGL ES (Android) or desktop OpenGL core. */
    public static ShaderPreprocessor.Mode detectMode() {
        String version = Gdx.gl == null ? null : Gdx.gl.glGetString(GL20.GL_VERSION);
        return version != null && version.contains("OpenGL ES") ? ShaderPreprocessor.Mode.GLES : ShaderPreprocessor.Mode.DESKTOP;
    }

    public ShaderPreprocessor.Mode mode() {
        return mode;
    }

    /** Reads a raw shader resource (no include expansion) from the override directory or classpath. */
    public String raw(String name) {
        String cached = rawSources.get(name);
        if (cached != null) {
            return cached;
        }
        String text = readResource(name);
        if (text == null) {
            throw new ShaderException("Shader resource not found: " + name + " (looked in " + (overrideDir != null ? overrideDir + " and " : "")
                    + "classpath:/shaders/)");
        }
        rawSources.put(name, text);
        return text;
    }

    private String readResource(String name) {
        if (overrideDir != null) {
            Path p = overrideDir.resolve(name);
            if (Files.isReadable(p)) {
                try {
                    return Files.readString(p, StandardCharsets.UTF_8);
                } catch (IOException e) {
                    throw new ShaderException("Failed to read " + p + ": " + e.getMessage());
                }
            }
        }
        try (InputStream in = ShaderLibrary.class.getResourceAsStream("/shaders/" + name)) {
            if (in == null) {
                return null;
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
            return sb.toString();
        } catch (IOException e) {
            throw new ShaderException("Failed to read shader resource " + name + ": " + e.getMessage());
        }
    }

    /** Returns the fully preprocessed GLSL for a shader body (includes expanded, prelude prepended). */
    public String preprocess(String name) {
        String cached = processed.get(name);
        if (cached != null) {
            return cached;
        }
        String source = raw(name);
        String result = ShaderPreprocessor.process(source, mode, this::rawInclude);
        processed.put(name, result);
        return result;
    }

    private String rawInclude(String include) {
        String text = raw(include);
        // Nested includes are expanded by the preprocessor as the included text is re-scanned.
        return text;
    }

    /** Returns (compiling on first use) the program for a vertex/fragment pair such as ("sky.vert", "sky.frag"). */
    public ShaderProgram program(String vertexName, String fragmentName) {
        String key = vertexName + "|" + fragmentName;
        ShaderProgram existing = programs.get(key);
        if (existing != null) {
            return existing;
        }
        ShaderProgram program = compileSources(vertexName, preprocess(vertexName), preprocess(fragmentName));
        programs.put(key, program);
        return program;
    }

    /** Compiles an ad-hoc vertex/fragment body pair with the current platform prelude. */
    public ShaderProgram compileBodies(String label, String vertexBody, String fragmentBody) {
        String v = ShaderPreprocessor.process(vertexBody, mode, this::rawInclude);
        String f = ShaderPreprocessor.process(fragmentBody, mode, this::rawInclude);
        return compileSources(label, v, f);
    }

    private ShaderProgram compileSources(String label, String vertexSource, String fragmentSource) {
        // Compile manually so failures report the complete info logs for both stages.
        GL20 gl = Gdx.gl20;
        int vs = gl.glCreateShader(GL20.GL_VERTEX_SHADER);
        gl.glShaderSource(vs, vertexSource);
        gl.glCompileShader(vs);
        String vlog = gl.glGetShaderInfoLog(vs);
        int fs = gl.glCreateShader(GL20.GL_FRAGMENT_SHADER);
        gl.glShaderSource(fs, fragmentSource);
        gl.glCompileShader(fs);
        String flog = gl.glGetShaderInfoLog(fs);
        java.nio.IntBuffer status = com.badlogic.gdx.utils.BufferUtils.newIntBuffer(1);
        gl.glGetShaderiv(vs, GL20.GL_COMPILE_STATUS, status);
        boolean vOk = status.get(0) != 0;
        gl.glGetShaderiv(fs, GL20.GL_COMPILE_STATUS, status);
        boolean fOk = status.get(0) != 0;
        if (!vOk || !fOk) {
            gl.glDeleteShader(vs);
            gl.glDeleteShader(fs);
            throw new ShaderException("Shader compile failed for '" + label + "' (" + mode + ")\n"
                    + (vOk ? "" : "VERTEX LOG:\n" + vlog + "\n" + numbered(vertexSource, vlog))
                    + (fOk ? "" : "FRAGMENT LOG:\n" + flog + "\n" + numbered(fragmentSource, flog)));
        }
        // Link through LibGDX so uniform reflection and managed lifecycle are available.
        ShaderProgram program = new ShaderProgram(vertexSource, fragmentSource);
        gl.glDeleteShader(vs);
        gl.glDeleteShader(fs);
        if (!program.isCompiled()) {
            String log = program.getLog();
            program.dispose();
            throw new ShaderException("Shader link failed for '" + label + "' (" + mode + ")\n" + log);
        }
        return program;
    }

    private static String numbered(String source, String log) {
        // Only dump the source when it is reasonably small or when a line number can be extracted from the log.
        String[] lines = source.split("\n");
        StringBuilder sb = new StringBuilder();
        sb.append("--- source (").append(lines.length).append(" lines) ---\n");
        int shown = 0;
        for (int i = 0; i < lines.length && shown < 400; i++, shown++) {
            sb.append(i + 1).append(": ").append(lines[i]).append('\n');
        }
        return sb.toString();
    }

    /** Disposes all cached programs. */
    @Override
    public void dispose() {
        for (ShaderProgram p : programs.values()) {
            p.dispose();
        }
        programs.clear();
    }
}
