package com.codyedwin.aurora.assets;

/** Decoded RGBA8888 image (row-major, top-left origin as stored in PNG). */
public final class ImageData {
    public final int width;
    public final int height;
    /** RGBA8 bytes, 4 per pixel, top-to-bottom. */
    public final byte[] rgba;

    public ImageData(int width, int height, byte[] rgba) {
        if (rgba.length != width * height * 4) {
            throw new IllegalArgumentException("RGBA buffer size mismatch: " + rgba.length + " vs " + (width * height * 4));
        }
        this.width = width;
        this.height = height;
        this.rgba = rgba;
    }
}
