package com.codyedwin.aurora.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.Disposable;
import com.codyedwin.aurora.render.gl.FullScreenTriangle;
import com.codyedwin.aurora.render.gl.Gl;
import com.codyedwin.aurora.render.gl.GpuTexture;
import com.codyedwin.aurora.render.shader.ShaderLibrary;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * 2D overlay batch in pixel coordinates (origin top-left, y down) rendered with the engine's
 * GLES-3.0-safe UI shaders. All primitives are queued into one dynamic vertex stream and flushed
 * in runs per texture, so a HUD of shapes + text costs only a handful of draw calls. Colours are
 * sRGB values with straight alpha; blending is SRC_ALPHA / ONE_MINUS_SRC_ALPHA. Used after the
 * post-processing pass (on the default framebuffer) for the HUD, menus and touch overlay.
 */
public final class UiBatch implements Disposable {
    private static final int FLOATS_PER_VERTEX = 8; // x, y, u, v, r, g, b, a
    private static final int FLOATS_PER_QUAD = FLOATS_PER_VERTEX * 4;

    private final ShaderProgram program;
    private final int vao;
    private final int vbo;
    private final int ibo;
    private final GpuTexture white;
    private final int whiteHandle;

    private float[] vertices = new float[256 * FLOATS_PER_QUAD];
    private int[] indices = new int[256 * 6];
    private int quadCapacity = 256;
    private int quadCount;
    private int vertexCount;
    private int indexCount;
    private int currentTexture = -1;
    private float viewportW = 1280f;
    private float viewportH = 720f;
    private boolean drawing;

    public UiBatch(ShaderLibrary shaders) {
        program = shaders.program("ui.vert", "ui.frag");
        GL30 gl = Gl.gl();
        vao = Gl.genVertexArray();
        vbo = gl.glGenBuffer();
        ibo = gl.glGenBuffer();
        gl.glBindVertexArray(vao);
        gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
        gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        int stride = FLOATS_PER_VERTEX * 4;
        gl.glEnableVertexAttribArray(0);
        gl.glVertexAttribPointer(0, 2, GL20.GL_FLOAT, false, stride, 0);
        gl.glEnableVertexAttribArray(1);
        gl.glVertexAttribPointer(1, 2, GL20.GL_FLOAT, false, stride, 8);
        gl.glEnableVertexAttribArray(2);
        gl.glVertexAttribPointer(2, 4, GL20.GL_FLOAT, false, stride, 16);
        gl.glBindVertexArray(0);
        gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
        gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, 0);
        white = GpuTexture.color(1, 1, GpuTexture.Format.RGBA8, GL20.GL_NEAREST, GL20.GL_CLAMP_TO_EDGE, false,
                new byte[] {(byte) 255, (byte) 255, (byte) 255, (byte) 255});
        whiteHandle = white.handle();
    }

    /** Handle of the internal 1x1 white texture (exported for callers that need a dummy texture). */
    public int whiteTextureHandle() {
        return whiteHandle;
    }

    /** Starts a UI pass for the given viewport size in pixels. */
    public void begin(float viewportWidth, float viewportHeight) {
        this.viewportW = Math.max(1f, viewportWidth);
        this.viewportH = Math.max(1f, viewportHeight);
        drawing = true;
        quadCount = 0;
        vertexCount = 0;
        indexCount = 0;
        currentTexture = -1;
        GL20 gl = Gdx.gl;
        gl.glDisable(GL20.GL_DEPTH_TEST);
        gl.glDisable(GL20.GL_CULL_FACE);
        gl.glEnable(GL20.GL_BLEND);
        gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        gl.glViewport(0, 0, Math.round(viewportW), Math.round(viewportH));
        program.bind();
        program.setUniformf("uViewport", viewportW, viewportH);
        program.setUniformi("uTexture", 0);
        program.setUniformf("uUseTexture", 1f);
        program.setUniformf("uAlphaMask", 0f);
    }

    /** Ends the pass, flushing any queued geometry and restoring blend state. */
    public void end() {
        flush();
        drawing = false;
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    /** Selects the texture used by subsequent primitives, flushing when it changes. */
    public void setTexture(int handle) {
        if (handle != currentTexture) {
            flush();
            currentTexture = handle;
        }
    }

    private void ensureCapacity(int extraQuads) {
        if (quadCount + extraQuads <= quadCapacity) {
            return;
        }
        int newCap = Math.max(quadCount + extraQuads, quadCapacity * 2);
        vertices = java.util.Arrays.copyOf(vertices, newCap * FLOATS_PER_QUAD);
        indices = java.util.Arrays.copyOf(indices, newCap * 6);
        quadCapacity = newCap;
    }

    private void addVertex(float x, float y, float u, float v, float r, float g, float b, float a) {
        int o = vertexCount * FLOATS_PER_VERTEX;
        vertices[o] = x;
        vertices[o + 1] = y;
        vertices[o + 2] = u;
        vertices[o + 3] = v;
        vertices[o + 4] = r;
        vertices[o + 5] = g;
        vertices[o + 6] = b;
        vertices[o + 7] = a;
        vertexCount++;
    }

    private void addQuadIndices() {
        int base = quadCount * 4;
        int o = indexCount;
        indices[o] = base;
        indices[o + 1] = base + 1;
        indices[o + 2] = base + 2;
        indices[o + 3] = base;
        indices[o + 4] = base + 2;
        indices[o + 5] = base + 3;
        indexCount += 6;
        quadCount++;
    }

    /** Queues a textured quad (uv in 0..1 relative to the bound texture). */
    public void texturedQuad(int textureHandle, float x, float y, float w, float h, float u0, float v0, float u1, float v1,
                             float r, float g, float b, float a) {
        if (!drawing) return;
        setTexture(textureHandle);
        ensureCapacity(1);
        addVertex(x, y, u0, v0, r, g, b, a);
        addVertex(x + w, y, u1, v0, r, g, b, a);
        addVertex(x + w, y + h, u1, v1, r, g, b, a);
        addVertex(x, y + h, u0, v1, r, g, b, a);
        addQuadIndices();
    }

    /** Queues a solid coloured rectangle. */
    public void rect(float x, float y, float w, float h, float r, float g, float b, float a) {
        texturedQuad(whiteHandle, x, y, w, h, 0f, 0f, 1f, 1f, r, g, b, a);
    }

    /** Queues a solid rectangle outline (four thin bars). */
    public void frame(float x, float y, float w, float h, float thickness, float r, float g, float b, float a) {
        rect(x, y, w, thickness, r, g, b, a);
        rect(x, y + h - thickness, w, thickness, r, g, b, a);
        rect(x, y, thickness, h, r, g, b, a);
        rect(x + w - thickness, y, thickness, h, r, g, b, a);
    }

    /** Queues an arbitrarily rotated line segment as a quad. */
    public void line(float x0, float y0, float x1, float y1, float thickness, float r, float g, float b, float a) {
        if (!drawing) return;
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-4f) return;
        float nx = -dy / len * thickness * 0.5f;
        float ny = dx / len * thickness * 0.5f;
        setTexture(whiteHandle);
        ensureCapacity(1);
        addVertex(x0 + nx, y0 + ny, 0f, 0f, r, g, b, a);
        addVertex(x1 + nx, y1 + ny, 1f, 0f, r, g, b, a);
        addVertex(x1 - nx, y1 - ny, 1f, 1f, r, g, b, a);
        addVertex(x0 - nx, y0 - ny, 0f, 1f, r, g, b, a);
        addQuadIndices();
    }

    /**
     * Queues a filled circle (or ring when {@code innerRadius > 0}). Angles are radians measured
     * clockwise from 12 o'clock, matching compass/clock conventions.
     */
    public void circle(float cx, float cy, float radius, float innerRadius, float r, float g, float b, float a) {
        ring(cx, cy, innerRadius, radius, 0f, 6.2831853f, r, g, b, a, Math.max(12, (int) (radius * 0.9f) + 8));
    }

    /** Queues a circular arc ring between two radii and angles (radians, clockwise from up). */
    public void ring(float cx, float cy, float innerRadius, float outerRadius, float startAngle, float endAngle,
                     float r, float g, float b, float a, int segments) {
        if (!drawing || segments <= 0) return;
        setTexture(whiteHandle);
        ensureCapacity(segments);
        float step = (endAngle - startAngle) / segments;
        float prevSin = (float) Math.sin(startAngle), prevCos = (float) Math.cos(startAngle);
        for (int i = 0; i < segments; i++) {
            float ang = startAngle + step * (i + 1);
            float s = (float) Math.sin(ang), c = (float) Math.cos(ang);
            // Screen coordinates: x = cx + sin(a) * radius, y = cy - cos(a) * radius.
            float ix0 = cx + prevSin * innerRadius, iy0 = cy - prevCos * innerRadius;
            float ox0 = cx + prevSin * outerRadius, oy0 = cy - prevCos * outerRadius;
            float ix1 = cx + s * innerRadius, iy1 = cy - c * innerRadius;
            float ox1 = cx + s * outerRadius, oy1 = cy - c * outerRadius;
            addVertex(ox0, oy0, 0f, 0f, r, g, b, a);
            addVertex(ox1, oy1, 0f, 0f, r, g, b, a);
            addVertex(ix1, iy1, 0f, 0f, r, g, b, a);
            addVertex(ix0, iy0, 0f, 0f, r, g, b, a);
            addQuadIndices();
            prevSin = s;
            prevCos = c;
        }
    }

    /** Flushes queued geometry: uploads vertex/index buffers and issues one draw call. */
    public void flush() {
        if (!drawing || indexCount == 0) {
            return;
        }
        GL30 gl = Gl.gl();
        int vFloats = vertexCount * FLOATS_PER_VERTEX;
        FloatBuffer vb = ByteBuffer.allocateDirect(vFloats * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        vb.put(vertices, 0, vFloats).flip();
        IntBuffer ib = ByteBuffer.allocateDirect(indexCount * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
        ib.put(indices, 0, indexCount).flip();
        gl.glBindVertexArray(vao);
        gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
        gl.glBufferData(GL20.GL_ARRAY_BUFFER, vFloats * 4, vb, GL20.GL_DYNAMIC_DRAW);
        gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        gl.glBufferData(GL20.GL_ELEMENT_ARRAY_BUFFER, indexCount * 4, ib, GL20.GL_DYNAMIC_DRAW);
        gl.glActiveTexture(GL20.GL_TEXTURE0);
        gl.glBindTexture(GL20.GL_TEXTURE_2D, currentTexture >= 0 ? currentTexture : whiteHandle);
        program.bind();
        program.setUniformf("uViewport", viewportW, viewportH);
        program.setUniformi("uTexture", 0);
        program.setUniformf("uUseTexture", 1f);
        program.setUniformf("uAlphaMask", 0f);
        gl.glDrawElements(GL20.GL_TRIANGLES, indexCount, GL20.GL_UNSIGNED_INT, 0);
        gl.glBindVertexArray(0);
        quadCount = 0;
        vertexCount = 0;
        indexCount = 0;
    }

    @Override
    public void dispose() {
        GL30 gl = Gl.gl();
        gl.glDeleteBuffer(vbo);
        gl.glDeleteBuffer(ibo);
        Gl.deleteVertexArray(vao);
        white.dispose();
    }
}
