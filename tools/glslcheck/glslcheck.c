/*
 * glslcheck — validates every Aurora Engine shader pair under a real OpenGL ES 3.0 context.
 *
 * Creates a surfaceless EGL display + GLES 3.0 context (Mesa llvmpipe works headless), expands
 * #include "..." directives exactly like ShaderPreprocessor.java, prepends the Android GLES
 * prelude, compiles both stages and links the program. Exit status is non-zero on any failure.
 *
 * Usage: EGL_PLATFORM=surfaceless glslcheck <shadersDir> [--verbose]
 */
#define _GNU_SOURCE
#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include <dirent.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>

static const char *GLES_PRELUDE =
    "#version 300 es\n"
    "precision highp float;\n"
    "precision highp int;\n"
    "precision highp sampler2D;\n"
    "precision highp sampler2DArray;\n"
    "precision highp samplerCube;\n"
    "precision highp sampler3D;\n"
    "precision highp sampler2DShadow;\n"
    "precision highp sampler2DArrayShadow;\n"
    "precision highp samplerCubeShadow;\n"
    "#define AURORA_GLES 1\n";

typedef struct {
    char *data;
    size_t len;
    size_t cap;
} Buf;

static void buf_init(Buf *b) {
    b->cap = 4096;
    b->len = 0;
    b->data = (char *) malloc(b->cap);
    b->data[0] = '\0';
}

static void buf_append(Buf *b, const char *s, size_t n) {
    if (b->len + n + 1 > b->cap) {
        while (b->len + n + 1 > b->cap) b->cap *= 2;
        b->data = (char *) realloc(b->data, b->cap);
    }
    memcpy(b->data + b->len, s, n);
    b->len += n;
    b->data[b->len] = '\0';
}

static void buf_append_str(Buf *b, const char *s) {
    buf_append(b, s, strlen(s));
}

static char *read_file(const char *path, long *outLen) {
    FILE *f = fopen(path, "rb");
    if (!f) return NULL;
    fseek(f, 0, SEEK_END);
    long len = ftell(f);
    fseek(f, 0, SEEK_SET);
    char *data = (char *) malloc((size_t) len + 1);
    if (!data) {
        fclose(f);
        return NULL;
    }
    size_t got = fread(data, 1, (size_t) len, f);
    data[got] = '\0';
    fclose(f);
    if (outLen) *outLen = (long) got;
    return data;
}

static int ends_with(const char *s, const char *suffix) {
    size_t ls = strlen(s), lf = strlen(suffix);
    return ls >= lf && strcmp(s + ls - lf, suffix) == 0;
}

static int is_include_line(const char *line, size_t len, char *out, size_t outCap) {
    size_t i = 0;
    while (i < len && (line[i] == ' ' || line[i] == '\t')) i++;
    if (len - i < 10 || strncmp(line + i, "#include", 8) != 0) return 0;
    i += 8;
    while (i < len && (line[i] == ' ' || line[i] == '\t')) i++;
    if (i >= len || line[i] != '"') return 0;
    i++;
    size_t start = i;
    while (i < len && line[i] != '"') i++;
    if (i >= len) return 0;
    size_t n = i - start;
    if (n >= outCap) n = outCap - 1;
    memcpy(out, line + start, n);
    out[n] = '\0';
    return 1;
}

static int is_stripped_line(const char *line, size_t len) {
    size_t i = 0;
    while (i < len && (line[i] == ' ' || line[i] == '\t')) i++;
    if (len - i >= 8 && strncmp(line + i, "#version", 8) == 0) return 1;
    if (len - i >= 10 && strncmp(line + i, "precision ", 10) == 0) return 1;
    return 0;
}

static int expand_file(const char *dir, const char *rel, char **stack, int stackLen, Buf *out, char *err, size_t errCap) {
    if (stackLen > 24) {
        snprintf(err, errCap, "include nesting too deep at %s", rel);
        return 0;
    }
    for (int i = 0; i < stackLen; i++) {
        if (strcmp(stack[i], rel) == 0) {
            snprintf(err, errCap, "cyclic include of %s", rel);
            return 0;
        }
    }
    char path[4096];
    snprintf(path, sizeof(path), "%s/%s", dir, rel);
    long len = 0;
    char *text = read_file(path, &len);
    if (!text) {
        snprintf(err, errCap, "cannot read include %s", path);
        return 0;
    }
    stack[stackLen] = strdup(rel);
    char includeName[512];
    const char *p = text;
    while (*p) {
        const char *nl = strchr(p, '\n');
        size_t lineLen = nl ? (size_t) (nl - p) : strlen(p);
        if (is_include_line(p, lineLen, includeName, sizeof(includeName))) {
            buf_append_str(out, "// ---- begin include ");
            buf_append_str(out, includeName);
            buf_append_str(out, "\n");
            if (!expand_file(dir, includeName, stack, stackLen + 1, out, err, errCap)) {
                free(text);
                return 0;
            }
            buf_append_str(out, "// ---- end include ");
            buf_append_str(out, includeName);
            buf_append_str(out, "\n");
        } else if (!is_stripped_line(p, lineLen)) {
            buf_append(out, p, lineLen);
            buf_append(out, "\n", 1);
        }
        p = nl ? nl + 1 : p + lineLen;
    }
    free(text);
    return 1;
}

static int compile_stage(GLenum stage, const char *source, const char *label, GLuint *out) {
    GLuint sh = glCreateShader(stage);
    glShaderSource(sh, 1, &source, NULL);
    glCompileShader(sh);
    GLint ok = 0;
    glGetShaderiv(sh, GL_COMPILE_STATUS, &ok);
    if (!ok) {
        GLint logLen = 0;
        glGetShaderiv(sh, GL_INFO_LOG_LENGTH, &logLen);
        char *log = (char *) malloc((size_t) logLen + 1);
        GLsizei written = 0;
        glGetShaderInfoLog(sh, logLen, &written, log);
        log[written < logLen ? written : logLen] = '\0';
        fprintf(stderr, "  [%s %s] %s\n", label, stage == GL_VERTEX_SHADER ? "vertex" : "fragment", log);
        free(log);
        glDeleteShader(sh);
        return 0;
    }
    *out = sh;
    return 1;
}

static int check_pair(const char *dir, const char *base, const char *vertBase, int verbose) {
    char err[1024];
    char relV[512], relF[512];
    snprintf(relV, sizeof(relV), "%s.vert", vertBase);
    snprintf(relF, sizeof(relF), "%s.frag", base);
    Buf vb, fb;
    buf_init(&vb);
    buf_init(&fb);
    char *stack[32];
    memset(stack, 0, sizeof(stack));
    if (!expand_file(dir, relV, stack, 0, &vb, err, sizeof(err))) {
        fprintf(stderr, "FAIL %s (%s): %s\n", base, relV, err);
        free(vb.data);
        free(fb.data);
        return 0;
    }
    if (!expand_file(dir, relF, stack, 0, &fb, err, sizeof(err))) {
        fprintf(stderr, "FAIL %s (%s): %s\n", base, relF, err);
        free(vb.data);
        free(fb.data);
        return 0;
    }
    size_t fullVLen = strlen(GLES_PRELUDE) + vb.len + 2;
    size_t fullFLen = strlen(GLES_PRELUDE) + fb.len + 2;
    char *fullV = (char *) malloc(fullVLen);
    char *fullF = (char *) malloc(fullFLen);
    snprintf(fullV, fullVLen, "%s%s\n", GLES_PRELUDE, vb.data);
    snprintf(fullF, fullFLen, "%s%s\n", GLES_PRELUDE, fb.data);
    GLuint vs = 0, fs = 0;
    int ok = 1;
    if (!compile_stage(GL_VERTEX_SHADER, fullV, base, &vs)) ok = 0;
    if (!compile_stage(GL_FRAGMENT_SHADER, fullF, base, &fs)) ok = 0;
    GLuint prog = 0;
    if (ok) {
        prog = glCreateProgram();
        glAttachShader(prog, vs);
        glAttachShader(prog, fs);
        glLinkProgram(prog);
        GLint linked = 0;
        glGetProgramiv(prog, GL_LINK_STATUS, &linked);
        if (!linked) {
            GLint logLen = 0;
            glGetProgramiv(prog, GL_INFO_LOG_LENGTH, &logLen);
            char *log = (char *) malloc((size_t) logLen + 1);
            GLsizei written = 0;
            glGetProgramInfoLog(prog, logLen, &written, log);
            log[written < logLen ? written : logLen] = '\0';
            fprintf(stderr, "  [%s link] %s\n", base, log);
            free(log);
            ok = 0;
        }
    }
    /* Always drain the GL error queue so one shader's error cannot leak into the next check. */
    GLenum glErr = glGetError();
    if (glErr != GL_NO_ERROR) {
        fprintf(stderr, "FAIL %s: GL error 0x%x during compile/link\n", base, glErr);
        ok = 0;
    }
    if (prog) glDeleteProgram(prog);
    if (vs) glDeleteShader(vs);
    if (fs) glDeleteShader(fs);
    free(fullV);
    free(fullF);
    free(vb.data);
    free(fb.data);
    if (ok) {
        if (verbose) printf("OK   %s\n", base);
        return 1;
    }
    return 0;
}

int main(int argc, char **argv) {
    if (argc < 2) {
        fprintf(stderr, "usage: glslcheck <shadersDir> [--verbose]\n");
        return 2;
    }
    const char *dir = argv[1];
    int verbose = argc > 2 && strcmp(argv[2], "--verbose") == 0;
    setenv("EGL_PLATFORM", "surfaceless", 0);

    EGLDisplay dpy = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    EGLint maj = 0, min = 0;
    if (dpy == EGL_NO_DISPLAY || !eglInitialize(dpy, &maj, &min)) {
        fprintf(stderr, "glslcheck: eglInitialize failed (0x%x)\n", eglGetError());
        return 3;
    }
    EGLint cfgAttr[] = {EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
                        EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8,
                        EGL_DEPTH_SIZE, 24, EGL_NONE};
    EGLConfig cfg;
    EGLint numCfg = 0;
    if (!eglChooseConfig(dpy, cfgAttr, &cfg, 1, &numCfg) || numCfg < 1) {
        fprintf(stderr, "glslcheck: no ES3 EGL config\n");
        return 3;
    }
    EGLint ctxAttr[] = {EGL_CONTEXT_MAJOR_VERSION, 3, EGL_CONTEXT_MINOR_VERSION, 0, EGL_NONE};
    EGLContext ctx = eglCreateContext(dpy, cfg, EGL_NO_CONTEXT, ctxAttr);
    EGLint pbAttr[] = {EGL_WIDTH, 16, EGL_HEIGHT, 16, EGL_NONE};
    EGLSurface surf = eglCreatePbufferSurface(dpy, cfg, pbAttr);
    if (ctx == EGL_NO_CONTEXT || surf == EGL_NO_SURFACE || !eglMakeCurrent(dpy, surf, surf, ctx)) {
        fprintf(stderr, "glslcheck: failed to create/bind GLES 3.0 context (0x%x)\n", eglGetError());
        return 3;
    }
    printf("glslcheck: %s | %s\n", glGetString(GL_VERSION), glGetString(GL_SHADING_LANGUAGE_VERSION));

    DIR *d = opendir(dir);
    if (!d) {
        fprintf(stderr, "glslcheck: cannot open %s\n", dir);
        return 3;
    }
    int total = 0, passed = 0, failed = 0;
    struct dirent *ent;
    while ((ent = readdir(d)) != NULL) {
        const char *name = ent->d_name;
        if (!ends_with(name, ".frag")) continue;
        char base[512];
        size_t n = strlen(name) - 5;
        if (n >= sizeof(base)) continue;
        memcpy(base, name, n);
        base[n] = '\0';
        char vertPath[4096];
        snprintf(vertPath, sizeof(vertPath), "%s/%s.vert", dir, base);
        struct stat st;
        total++;
        /* Paired <name>.vert if present, otherwise the shared fullscreen.vert (post-processing passes). */
        if (stat(vertPath, &st) != 0) {
            if (check_pair(dir, base, "fullscreen", verbose)) passed++;
            else failed++;
            continue;
        }
        if (check_pair(dir, base, base, verbose)) passed++;
        else failed++;
    }
    rewinddir(d);
    while ((ent = readdir(d)) != NULL) {
        const char *name = ent->d_name;
        if (!ends_with(name, ".vert")) continue;
        if (strcmp(name, "fullscreen.vert") == 0) continue;
        char fragPath[4096];
        char base[512];
        size_t n = strlen(name) - 5;
        if (n >= sizeof(base)) continue;
        memcpy(base, name, n);
        base[n] = '\0';
        snprintf(fragPath, sizeof(fragPath), "%s/%s.frag", dir, base);
        struct stat st;
        if (stat(fragPath, &st) != 0) {
            fprintf(stderr, "FAIL %s: missing fragment shader %s.frag\n", base, base);
            total++;
            failed++;
        }
    }
    closedir(d);
    eglMakeCurrent(dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    eglDestroySurface(dpy, surf);
    eglDestroyContext(dpy, ctx);
    eglTerminate(dpy);
    printf("glslcheck: %d/%d shader programs compiled and linked for GLES 3.0 (%d failed)\n", passed, total, failed);
    if (total == 0) {
        fprintf(stderr, "glslcheck: no shader pairs found in %s\n", dir);
        return 1;
    }
    return failed == 0 ? 0 : 1;
}
