package com.codyedwin.aurora.render.gl;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.utils.Disposable;
import java.nio.IntBuffer;

/**
 * Offscreen render target with one or more color texture attachments (MRT), an optional depth
 * texture (for sampling in deferred lighting / SSAO) and an optional depth renderbuffer.
 * Uses only GLES-3.0-safe calls.
 */
public final class GpuFramebuffer implements Disposable {
    private int handle;
    private int width;
    private int height;
    private final GpuTexture.Format[] colorFormats;
    private final boolean depthTexture;
    private final boolean depthRenderbuffer;
    private final int colorFilter;
    private GpuTexture[] colors = new GpuTexture[0];
    private GpuTexture depth;
    private int depthRbo;

    public GpuFramebuffer(int width, int height, GpuTexture.Format[] colorFormats, boolean depthTexture, boolean depthRenderbuffer, int colorFilter) {
        this.colorFormats = colorFormats;
        this.depthTexture = depthTexture;
        this.depthRenderbuffer = depthRenderbuffer;
        this.colorFilter = colorFilter;
        create(width, height);
    }

    public GpuFramebuffer(int width, int height, GpuTexture.Format[] colorFormats, boolean depthTexture, boolean depthRenderbuffer) {
        this(width, height, colorFormats, depthTexture, depthRenderbuffer, GL20.GL_LINEAR);
    }

    private void create(int w, int h) {
        GL30 gl = Gl.gl();
        this.width = w;
        this.height = h;
        handle = gl.glGenFramebuffer();
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, handle);
        colors = new GpuTexture[colorFormats.length];
        for (int i = 0; i < colorFormats.length; i++) {
            colors[i] = GpuTexture.target(w, h, colorFormats[i], colorFilter);
            gl.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0 + i, GL20.GL_TEXTURE_2D, colors[i].handle(), 0);
        }
        if (colorFormats.length > 0) {
            int[] buffers = new int[colorFormats.length];
            for (int i = 0; i < buffers.length; i++) {
                buffers[i] = GL30.GL_COLOR_ATTACHMENT0 + i;
            }
            IntBuffer buf = Gl.ints(buffers);
            gl.glDrawBuffers(colorFormats.length, buf);
        } else {
            IntBuffer buf = Gl.ints(new int[] {GL20.GL_NONE});
            gl.glDrawBuffers(1, buf);
            gl.glReadBuffer(GL20.GL_NONE);
        }
        if (depthTexture) {
            depth = GpuTexture.depth(w, h);
            gl.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL20.GL_TEXTURE_2D, depth.handle(), 0);
        } else if (depthRenderbuffer) {
            depthRbo = gl.glGenRenderbuffer();
            gl.glBindRenderbuffer(GL20.GL_RENDERBUFFER, depthRbo);
            gl.glRenderbufferStorage(GL20.GL_RENDERBUFFER, GL30.GL_DEPTH_COMPONENT24, w, h);
            gl.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL20.GL_RENDERBUFFER, depthRbo);
            gl.glBindRenderbuffer(GL20.GL_RENDERBUFFER, 0);
        }
        int status = gl.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Framebuffer incomplete (0x" + Integer.toHexString(status) + ") " + w + "x" + h + " formats=" + java.util.Arrays.toString(colorFormats)
                    + " depthTex=" + depthTexture + " depthRb=" + depthRenderbuffer);
        }
    }

    /** Binds this target and sets the viewport to its full size. */
    public void bind() {
        GL30 gl = Gl.gl();
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, handle);
        gl.glViewport(0, 0, width, height);
    }

    /** Binds the default framebuffer and restores the given viewport. */
    public static void bindDefault(int viewportWidth, int viewportHeight) {
        GL30 gl = Gl.gl();
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        gl.glViewport(0, 0, viewportWidth, viewportHeight);
    }

    public void bindColor(int index, int unit) {
        colors[index].bind(unit);
    }

    public void bindDepth(int unit) {
        if (depth == null) {
            throw new IllegalStateException("Framebuffer has no depth texture");
        }
        depth.bind(unit);
    }

    public GpuTexture color(int index) {
        return colors[index];
    }

    public int colorCount() {
        return colors.length;
    }

    public GpuTexture depthTexture() {
        return depth;
    }

    public int handle() {
        return handle;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** Recreates the attachments at a new size. */
    public void resize(int newWidth, int newHeight) {
        if (newWidth == width && newHeight == height) {
            return;
        }
        disposeAttachments();
        create(newWidth, newHeight);
    }

    private void disposeAttachments() {
        GL30 gl = Gl.gl();
        for (GpuTexture t : colors) {
            t.dispose();
        }
        colors = new GpuTexture[0];
        if (depth != null) {
            depth.dispose();
            depth = null;
        }
        if (depthRbo != 0) {
            gl.glDeleteRenderbuffer(depthRbo);
            depthRbo = 0;
        }
        if (handle != 0) {
            gl.glDeleteFramebuffer(handle);
            handle = 0;
        }
    }

    @Override
    public void dispose() {
        disposeAttachments();
    }

    /** Copies the color attachment 0 (or depth if requested) to the default framebuffer (for debug/screenshot helpers). */
    public void blitColorToDefault(int viewportWidth, int viewportHeight) {
        GL30 gl = Gl.gl();
        gl.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, handle);
        gl.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
        gl.glBlitFramebuffer(0, 0, width, height, 0, 0, viewportWidth, viewportHeight, GL20.GL_COLOR_BUFFER_BIT, GL20.GL_LINEAR);
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        Gdx.gl.glViewport(0, 0, viewportWidth, viewportHeight);
    }
}
