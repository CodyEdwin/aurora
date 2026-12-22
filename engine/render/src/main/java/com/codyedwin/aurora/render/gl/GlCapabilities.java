package com.codyedwin.aurora.render.gl;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import java.nio.IntBuffer;

/**
 * Probed GL capabilities used to select render target formats and quality defaults. The float
 * render target probe actually creates a 4x4 RGBA16F/RGBA32F framebuffer and checks completeness,
 * because extension lists are unreliable across Android drivers.
 */
public final class GlCapabilities {
    public final String vendor;
    public final String renderer;
    public final String version;
    public final String glslVersion;
    public final boolean gles;
    public final int maxTextureSize;
    public final int maxDrawBuffers;
    public final int maxColorAttachments;
    public final int maxTextureImageUnits;
    public final int maxFragmentUniformVectors;
    public final int maxVertexUniformVectors;
    public final int maxArrayTextureLayers;
    public final boolean rgba16fRenderable;
    public final boolean rgba32fRenderable;
    public final boolean rg16fRenderable;
    public final boolean r16fRenderable;

    private GlCapabilities() {
        GL30 gl = Gl.gl();
        vendor = safe(gl.glGetString(GL20.GL_VENDOR));
        renderer = safe(gl.glGetString(GL20.GL_RENDERER));
        version = safe(gl.glGetString(GL20.GL_VERSION));
        glslVersion = safe(gl.glGetString(GL20.GL_SHADING_LANGUAGE_VERSION));
        gles = version.contains("OpenGL ES");
        IntBuffer v = Gl.intScratch();
        maxTextureSize = getParam(gl, GL20.GL_MAX_TEXTURE_SIZE);
        maxDrawBuffers = getParam(gl, GL30.GL_MAX_DRAW_BUFFERS);
        maxColorAttachments = getParam(gl, GL30.GL_MAX_COLOR_ATTACHMENTS);
        maxTextureImageUnits = getParam(gl, GL20.GL_MAX_TEXTURE_IMAGE_UNITS);
        maxFragmentUniformVectors = getParam(gl, GL20.GL_MAX_FRAGMENT_UNIFORM_VECTORS);
        maxVertexUniformVectors = getParam(gl, GL20.GL_MAX_VERTEX_UNIFORM_VECTORS);
        maxArrayTextureLayers = getParam(gl, GL30.GL_MAX_ARRAY_TEXTURE_LAYERS);
        rgba16fRenderable = probeColorFormat(0x881A, GL20.GL_RGBA, 0x140B); // RGBA16F, HALF_FLOAT
        rgba32fRenderable = probeColorFormat(GL30.GL_RGBA32F, GL20.GL_RGBA, GL20.GL_FLOAT);
        rg16fRenderable = probeColorFormat(GL30.GL_RG16F, GL30.GL_RG, GL20.GL_FLOAT);
        r16fRenderable = probeColorFormat(GL30.GL_R16F, GL30.GL_RED, GL20.GL_FLOAT);
    }

    public static GlCapabilities probe() {
        return new GlCapabilities();
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static int getParam(GL30 gl, int pname) {
        IntBuffer buf = Gl.intScratch();
        gl.glGetIntegerv(pname, buf);
        return buf.get(0);
    }

    private static boolean probeColorFormat(int internalFormat, int format, int type) {
        GL30 gl = Gl.gl();
        int tex = gl.glGenTexture();
        int fbo = gl.glGenFramebuffer();
        int previous = getParam(gl, GL30.GL_FRAMEBUFFER_BINDING);
        try {
            gl.glBindTexture(GL20.GL_TEXTURE_2D, tex);
            gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, internalFormat, 4, 4, 0, format, type, (java.nio.Buffer) null);
            gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_NEAREST);
            gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_NEAREST);
            gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
            gl.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL20.GL_TEXTURE_2D, tex, 0);
            int status = gl.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
            // Clear the error flag the driver may have raised while testing an unsupported format.
            gl.glGetError();
            return status == GL30.GL_FRAMEBUFFER_COMPLETE;
        } finally {
            gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, previous);
            gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
            gl.glDeleteFramebuffer(fbo);
            gl.glDeleteTexture(tex);
        }
    }

    /** True when the device is a software rasterizer (llvmpipe/swiftshader); used by the harness/tests. */
    public boolean isSoftwareRenderer() {
        String r = renderer.toLowerCase();
        return r.contains("llvmpipe") || r.contains("softpipe") || r.contains("swiftshader") || r.contains("software");
    }

    public String summary() {
        return "GPU: " + renderer + " | API: " + version + " | GLSL: " + glslVersion + " | maxTex=" + maxTextureSize
                + " | drawBuffers=" + maxDrawBuffers + " | RGBA16F=" + rgba16fRenderable + " RGBA32F=" + rgba32fRenderable
                + " RG16F=" + rg16fRenderable + " R16F=" + r16fRenderable + " | fragUniforms=" + maxFragmentUniformVectors;
    }
}
