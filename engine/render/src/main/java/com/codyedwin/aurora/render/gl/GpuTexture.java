package com.codyedwin.aurora.render.gl;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.utils.Disposable;
import java.nio.ByteBuffer;

/** GPU 2D texture wrapper supporting color, float and depth formats with optional mip chains. */
public final class GpuTexture implements Disposable {
    public enum Format {
        RGBA8(GL30.GL_RGBA8, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, 4, false),
        RGBA16F(GL30.GL_RGBA16F, GL20.GL_RGBA, GL20.GL_FLOAT, 8, true),
        R8(GL30.GL_R8, GL30.GL_RED, GL20.GL_UNSIGNED_BYTE, 1, false),
        RG8(GL30.GL_RG8, GL30.GL_RG, GL20.GL_UNSIGNED_BYTE, 2, false),
        RG16F(GL30.GL_RG16F, GL30.GL_RG, GL20.GL_FLOAT, 4, true),
        R16F(GL30.GL_R16F, GL30.GL_RED, GL20.GL_FLOAT, 2, true),
        DEPTH24(GL30.GL_DEPTH_COMPONENT24, GL20.GL_DEPTH_COMPONENT, GL20.GL_UNSIGNED_INT, 4, false);

        public final int internalFormat;
        public final int format;
        public final int type;
        public final int bytesPerPixel;
        public final boolean floatFormat;

        Format(int internalFormat, int format, int type, int bytesPerPixel, boolean floatFormat) {
            this.internalFormat = internalFormat;
            this.format = format;
            this.type = type;
            this.bytesPerPixel = bytesPerPixel;
            this.floatFormat = floatFormat;
        }
    }

    private int handle;
    private final int target;
    private final int width;
    private final int height;
    private final Format format;
    private final boolean mipmapped;

    private GpuTexture(int target, int width, int height, Format format, int filter, int wrapS, int wrapT, boolean mipmaps, byte[] pixels) {
        GL30 gl = Gl.gl();
        this.target = target;
        this.width = width;
        this.height = height;
        this.format = format;
        this.mipmapped = mipmaps;
        handle = gl.glGenTexture();
        gl.glBindTexture(target, handle);
        gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, 1);
        ByteBuffer buffer = null;
        if (pixels != null) {
            buffer = Gl.bytes(pixels);
        }
        gl.glTexImage2D(target, 0, format.internalFormat, width, height, 0, format.format, format.type, buffer);
        gl.glTexParameteri(target, GL20.GL_TEXTURE_MIN_FILTER, mipmaps ? GL20.GL_LINEAR_MIPMAP_LINEAR : filter);
        gl.glTexParameteri(target, GL20.GL_TEXTURE_MAG_FILTER, filter);
        gl.glTexParameteri(target, GL20.GL_TEXTURE_WRAP_S, wrapS);
        gl.glTexParameteri(target, GL20.GL_TEXTURE_WRAP_T, wrapT);
        if (format == Format.DEPTH24) {
            gl.glTexParameteri(target, GL30.GL_TEXTURE_COMPARE_MODE, GL20.GL_NONE);
        }
        if (mipmaps) {
            gl.glGenerateMipmap(target);
        }
        gl.glBindTexture(target, 0);
    }

    /** Creates a color texture; {@code filter} is GL_NEAREST or GL_LINEAR. */
    public static GpuTexture color(int width, int height, Format format, int filter, int wrap, boolean mipmaps, byte[] pixels) {
        return new GpuTexture(GL20.GL_TEXTURE_2D, width, height, format, filter, wrap, wrap, mipmaps, pixels);
    }

    /** Texture for use as a render target attachment (clamped, linear, no mips). */
    public static GpuTexture target(int width, int height, Format format, int filter) {
        return new GpuTexture(GL20.GL_TEXTURE_2D, width, height, format, filter, GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE, false, null);
    }

    /** Depth texture usable with sampler2D (compare mode NONE). */
    public static GpuTexture depth(int width, int height) {
        return new GpuTexture(GL20.GL_TEXTURE_2D, width, height, Format.DEPTH24, GL20.GL_NEAREST, GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE, false, null);
    }

    /** RGBA8 texture with mipmaps from an RGBA8888 pixmap. */
    public static GpuTexture fromPixmap(Pixmap pixmap, boolean mipmaps, boolean repeat) {
        if (pixmap.getFormat() != Pixmap.Format.RGBA8888) {
            Pixmap converted = new Pixmap(pixmap.getWidth(), pixmap.getHeight(), Pixmap.Format.RGBA8888);
            converted.setBlending(Pixmap.Blending.None);
            converted.drawPixmap(pixmap, 0, 0);
            GpuTexture tex = fromPixmap(converted, mipmaps, repeat);
            converted.dispose();
            return tex;
        }
        ByteBuffer buf = pixmap.getPixels();
        byte[] bytes = new byte[buf.remaining()];
        buf.get(bytes);
        buf.rewind();
        int wrap = repeat ? GL20.GL_REPEAT : GL20.GL_CLAMP_TO_EDGE;
        return new GpuTexture(GL20.GL_TEXTURE_2D, pixmap.getWidth(), pixmap.getHeight(), Format.RGBA8, GL20.GL_LINEAR, wrap, wrap, mipmaps, bytes);
    }

    /** Creates a cube map with the given per-face size and mip chain; uploads RGBA8 faces if provided. */
    public static GpuTexture cubeMap(int size, Format format, int filter, boolean mipmaps, byte[][] faces) {
        GL30 gl = Gl.gl();
        int handle = gl.glGenTexture();
        gl.glBindTexture(GL30.GL_TEXTURE_CUBE_MAP, handle);
        gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, 1);
        gl.glTexParameteri(GL30.GL_TEXTURE_CUBE_MAP, GL20.GL_TEXTURE_MIN_FILTER, mipmaps ? GL20.GL_LINEAR_MIPMAP_LINEAR : filter);
        gl.glTexParameteri(GL30.GL_TEXTURE_CUBE_MAP, GL20.GL_TEXTURE_MAG_FILTER, filter);
        gl.glTexParameteri(GL30.GL_TEXTURE_CUBE_MAP, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
        gl.glTexParameteri(GL30.GL_TEXTURE_CUBE_MAP, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
        for (int face = 0; face < 6; face++) {
            ByteBuffer data = faces == null ? null : Gl.bytes(faces[face]);
            gl.glTexImage2D(GL30.GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, 0, format.internalFormat, size, size, 0, format.format, format.type, data);
        }
        if (mipmaps) {
            gl.glGenerateMipmap(GL30.GL_TEXTURE_CUBE_MAP);
        }
        gl.glBindTexture(GL30.GL_TEXTURE_CUBE_MAP, 0);
        GpuTexture tex = new GpuTexture(GL30.GL_TEXTURE_CUBE_MAP, size, size, format, filter, GL20.GL_CLAMP_TO_EDGE, GL20.GL_CLAMP_TO_EDGE, mipmaps, null, handle);
        return tex;
    }

    private GpuTexture(int target, int width, int height, Format format, int filter, int wrapS, int wrapT, boolean mipmaps, byte[] pixels, int existingHandle) {
        // Used by cubeMap(): fields are final, so this private constructor shares setup via the other path.
        this.target = target;
        this.width = width;
        this.height = height;
        this.format = format;
        this.mipmapped = mipmaps;
        this.handle = existingHandle;
    }

    public int handle() {
        return handle;
    }

    public int target() {
        return target;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public Format format() {
        return format;
    }

    public boolean mipmapped() {
        return mipmapped;
    }

    /** Binds this texture to the given texture unit on its target. */
    public void bind(int unit) {
        GL30 gl = Gl.gl();
        gl.glActiveTexture(GL20.GL_TEXTURE0 + unit);
        gl.glBindTexture(target, handle);
    }

    @Override
    public void dispose() {
        GL30 gl = Gl.gl();
        if (handle != 0) {
            gl.glDeleteTexture(handle);
            handle = 0;
        }
    }
}
