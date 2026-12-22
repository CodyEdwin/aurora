package com.codyedwin.aurora.assets;

import com.badlogic.gdx.graphics.Pixmap;
import java.nio.ByteBuffer;

/** Decodes PNG/JPG/BMP bytes into RGBA8888 via LibGDX Pixmap (works on desktop and Android). */
public final class ImageLoader {
    private ImageLoader() {
    }

    public static ImageData load(byte[] encoded) {
        Pixmap source = new Pixmap(encoded, 0, encoded.length);
        try {
            Pixmap rgba;
            if (source.getFormat() == Pixmap.Format.RGBA8888) {
                rgba = source;
            } else {
                rgba = new Pixmap(source.getWidth(), source.getHeight(), Pixmap.Format.RGBA8888);
                rgba.setBlending(Pixmap.Blending.None);
                rgba.drawPixmap(source, 0, 0);
            }
            try {
                ByteBuffer pixels = rgba.getPixels();
                byte[] bytes = new byte[rgba.getWidth() * rgba.getHeight() * 4];
                pixels.position(0);
                pixels.get(bytes);
                return new ImageData(rgba.getWidth(), rgba.getHeight(), bytes);
            } finally {
                if (rgba != source) {
                    rgba.dispose();
                }
            }
        } finally {
            source.dispose();
        }
    }
}
