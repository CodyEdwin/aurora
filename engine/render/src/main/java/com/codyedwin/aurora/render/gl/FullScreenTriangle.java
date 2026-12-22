package com.codyedwin.aurora.render.gl;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.utils.Disposable;

/**
 * Attribute-less fullscreen triangle. Vertex shaders using it compute clip-space positions from
 * {@code gl_VertexID}: x = (id << 1) & 2, y = id & 2, uv = vec2(x, y), position = vec4(uv * 2 - 1, 1, 1).
 */
public final class FullScreenTriangle implements Disposable {
    private final int vao;
    private boolean disposed;

    public FullScreenTriangle() {
        vao = Gl.genVertexArray();
    }

    public void draw() {
        GL30 gl = Gl.gl();
        gl.glBindVertexArray(vao);
        gl.glDrawArrays(GL20.GL_TRIANGLES, 0, 3);
        gl.glBindVertexArray(0);
    }

    @Override
    public void dispose() {
        if (!disposed) {
            Gl.deleteVertexArray(vao);
            disposed = true;
        }
    }
}
