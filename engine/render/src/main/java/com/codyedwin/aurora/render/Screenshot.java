package com.codyedwin.aurora.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import java.nio.file.Path;

/** Captures the current back buffer or a downscaled copy to a PNG file. */
public final class Screenshot {
    private Screenshot() {
    }

    /** Writes the back buffer to {@code path}. Must be called inside render() before the buffer swap. */
    public static boolean writePng(Path path, int width, int height, int downscale) {
        int w = Math.max(1, width / Math.max(1, downscale));
        int h = Math.max(1, height / Math.max(1, downscale));
        Pixmap full = Pixmap.createFromFrameBuffer(0, 0, width, height);
        Pixmap out = full;
        if (downscale > 1) {
            out = new Pixmap(w, h, Pixmap.Format.RGBA8888);
            out.setFilter(Pixmap.Filter.BiLinear);
            out.drawPixmap(full, 0, 0, full.getWidth(), full.getHeight(), 0, 0, w, h);
        }
        FileHandle file = Gdx.files.absolute(path.toAbsolutePath().toString());
        FileHandle parent = file.parent();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        PixmapIO.writePNG(file, out, 6, true);
        if (out != full) {
            out.dispose();
        }
        full.dispose();
        return true;
    }
}
