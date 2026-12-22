package com.codyedwin.aurora.render.gl;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;

/** Thin state helpers around the fixed-function pipeline so passes stay explicit and GLES-safe. */
public final class RenderState {
    private RenderState() {
    }

    public static void depthTest(boolean enable) {
        if (enable) {
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        } else {
            Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        }
    }

    public static void depthFunc(int func) {
        Gdx.gl.glDepthFunc(func);
    }

    public static void depthMask(boolean write) {
        Gdx.gl.glDepthMask(write);
    }

    public static void cull(int mode) {
        if (mode == GL20.GL_NONE) {
            Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        } else {
            Gdx.gl.glEnable(GL20.GL_CULL_FACE);
            Gdx.gl.glCullFace(mode);
            Gdx.gl.glFrontFace(GL20.GL_CCW);
        }
    }

    public static void blend(int src, int dst) {
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(src, dst);
    }

    public static void blendAdditive() {
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_ONE, GL20.GL_ONE);
    }

    public static void blendAlpha() {
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFuncSeparate(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
    }

    public static void blendPremultiplied() {
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
    }

    public static void noBlend() {
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    /**
     * All color math is done manually in shaders (linear to sRGB on the final pass), so framebuffer
     * sRGB encoding is never enabled and the default framebuffer stays linear on every backend.
     */
    public static void srgbWrite(boolean enable) {
        if (enable) {
            throw new UnsupportedOperationException("Hardware sRGB writes are not used; tonemap pass encodes sRGB manually");
        }
    }
}
