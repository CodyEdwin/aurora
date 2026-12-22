package com.codyedwin.aurora.render.gl;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.utils.Disposable;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * Indexed triangle/line mesh stored in a VAO with interleaved float attributes and optional
 * per-instance attribute streams (locations starting at {@code instanceBaseLocation}).
 */
public final class GpuMesh implements Disposable {
    private final int vao;
    private final int vbo;
    private final int ibo;
    private final VertexLayout layout;
    private final int vertexCount;
    private final int indexCount;
    private final int instanceBaseLocation;

    private int instanceVbo = -1;
    private VertexLayout instanceLayout;
    private int instanceCapacity;
    private int instanceStrideFloats;

    public GpuMesh(VertexLayout layout, float[] vertices, int[] indices) {
        this(layout, vertices, indices, 8);
    }

    public GpuMesh(VertexLayout layout, float[] vertices, int[] indices, int instanceBaseLocation) {
        GL30 gl = Gl.gl();
        this.layout = layout;
        this.instanceBaseLocation = instanceBaseLocation;
        this.vertexCount = layout.vertexCount(vertices.length);
        this.indexCount = indices.length;
        vao = Gl.genVertexArray();
        vbo = gl.glGenBuffer();
        ibo = gl.glGenBuffer();
        gl.glBindVertexArray(vao);
        gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
        FloatBuffer vbuf = Gl.floats(vertices);
        gl.glBufferData(GL20.GL_ARRAY_BUFFER, vertices.length * 4, vbuf, GL20.GL_STATIC_DRAW);
        for (VertexLayout.Attribute a : layout.attributes()) {
            gl.glEnableVertexAttribArray(a.location);
            gl.glVertexAttribPointer(a.location, a.components, GL20.GL_FLOAT, false, layout.strideBytes(), a.offsetFloats * 4);
        }
        gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        IntBuffer ibuf = Gl.ints(indices);
        gl.glBufferData(GL20.GL_ELEMENT_ARRAY_BUFFER, indices.length * 4, ibuf, GL20.GL_STATIC_DRAW);
        gl.glBindVertexArray(0);
        gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
        gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, 0);
    }

    public VertexLayout layout() {
        return layout;
    }

    public int vertexCount() {
        return vertexCount;
    }

    public int indexCount() {
        return indexCount;
    }

    public int triangleCount() {
        return indexCount / 3;
    }

    public int vao() {
        return vao;
    }

    /** Creates or replaces the per-instance attribute stream. */
    public void setInstances(VertexLayout instLayout, float[] data, int instanceCapacity) {
        GL30 gl = Gl.gl();
        this.instanceLayout = instLayout;
        this.instanceCapacity = instanceCapacity;
        this.instanceStrideFloats = instLayout.strideFloats();
        if (instanceVbo < 0) {
            instanceVbo = gl.glGenBuffer();
        }
        gl.glBindVertexArray(vao);
        gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, instanceVbo);
        FloatBuffer buf = Gl.floats(data);
        gl.glBufferData(GL20.GL_ARRAY_BUFFER, instanceCapacity * instanceStrideFloats * 4, buf, GL20.GL_DYNAMIC_DRAW);
        VertexLayout.Attribute[] attrs = instLayout.attributes();
        for (int i = 0; i < attrs.length; i++) {
            VertexLayout.Attribute a = attrs[i];
            int loc = instanceBaseLocation + i;
            gl.glEnableVertexAttribArray(loc);
            gl.glVertexAttribPointer(loc, a.components, GL20.GL_FLOAT, false, instLayout.strideBytes(), a.offsetFloats * 4);
            gl.glVertexAttribDivisor(loc, 1);
        }
        gl.glBindVertexArray(0);
        gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
    }

    /** Uploads up to {@code count} instances (must not exceed the capacity given to {@link #setInstances}). */
    public void updateInstances(float[] data, int count) {
        if (instanceVbo < 0) {
            throw new IllegalStateException("No instance stream attached");
        }
        if (count > instanceCapacity) {
            throw new IllegalArgumentException("count " + count + " exceeds instance capacity " + instanceCapacity);
        }
        GL30 gl = Gl.gl();
        gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, instanceVbo);
        int floats = count * instanceStrideFloats;
        FloatBuffer buf = java.nio.ByteBuffer.allocateDirect(floats * 4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
        buf.put(data, 0, floats).flip();
        gl.glBufferSubData(GL20.GL_ARRAY_BUFFER, 0, floats * 4, buf);
        gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, 0);
    }

    public void draw(int primitiveType) {
        GL30 gl = Gl.gl();
        gl.glBindVertexArray(vao);
        gl.glDrawElements(primitiveType, indexCount, GL20.GL_UNSIGNED_INT, 0);
        gl.glBindVertexArray(0);
    }

    public void drawInstanced(int primitiveType, int instances) {
        if (instances <= 0) {
            return;
        }
        GL30 gl = Gl.gl();
        gl.glBindVertexArray(vao);
        gl.glDrawElementsInstanced(primitiveType, indexCount, GL20.GL_UNSIGNED_INT, 0, instances);
        gl.glBindVertexArray(0);
    }

    @Override
    public void dispose() {
        GL30 gl = Gl.gl();
        if (instanceVbo >= 0) {
            gl.glDeleteBuffer(instanceVbo);
        }
        gl.glDeleteBuffer(vbo);
        gl.glDeleteBuffer(ibo);
        Gl.deleteVertexArray(vao);
    }
}
