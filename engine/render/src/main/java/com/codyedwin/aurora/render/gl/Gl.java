package com.codyedwin.aurora.render.gl;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/** GL30 access helpers and direct-buffer utilities. */
public final class Gl {
    private Gl() {
    }

    public static GL30 gl() {
        GL30 gl = Gdx.gl30;
        if (gl == null) {
            throw new IllegalStateException("GL30 is not available (need GLES 3.0 on Android or OpenGL 3.3 core on desktop)");
        }
        return gl;
    }

    /** Throws when a pending GL error is present. Call after pass setup in development/testing. */
    public static void check(String tag) {
        int err = Gdx.gl.glGetError();
        if (err != GL20.GL_NO_ERROR) {
            throw new IllegalStateException("GL error after " + tag + ": 0x" + Integer.toHexString(err));
        }
    }

    public static int lastError() {
        return Gdx.gl.glGetError();
    }

    public static FloatBuffer floats(float[] data) {
        FloatBuffer buffer = ByteBuffer.allocateDirect(data.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        buffer.put(data).flip();
        return buffer;
    }

    public static IntBuffer ints(int[] data) {
        IntBuffer buffer = ByteBuffer.allocateDirect(data.length * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
        buffer.put(data).flip();
        return buffer;
    }

    public static ByteBuffer bytes(byte[] data) {
        ByteBuffer buffer = ByteBuffer.allocateDirect(data.length).order(ByteOrder.nativeOrder());
        buffer.put(data).flip();
        return buffer;
    }

    public static IntBuffer intScratch() {
        return ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asIntBuffer();
    }

    /** Allocates one VAO (LibGDX's GL30 only exposes the batch variant). */
    public static int genVertexArray() {
        IntBuffer buf = intScratch();
        buf.clear();
        gl().glGenVertexArrays(1, buf);
        return buf.get(0);
    }

    /** Deletes one VAO. */
    public static void deleteVertexArray(int vao) {
        IntBuffer buf = intScratch();
        buf.clear();
        buf.put(0, vao);
        buf.limit(1);
        gl().glDeleteVertexArrays(1, buf);
    }
}
