package com.codyedwin.aurora.assetgen;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Regression tests for the procedural terrain PBR textures: every terrain layer is sampled with
 * GL_REPEAT on a 6 m / 3.5 m / 2 m world grid, so the left/right and top/bottom edges must be as
 * continuous as neighbouring interior pixels. A non-periodic ripple term in the regolith painter
 * (v * 1.5 flipped sign at the V wrap) previously produced visible grid seams across the ground
 * on device; these assertions fail if any terrain texture stops tiling.
 */
class TextureGenSeamTest {
    private static final String[] TERRAIN_LAYERS = {"regolith", "alien_grass", "rock_basalt", "cobalt_ore"};

    @Test
    void terrainTexturesTileSeamlesslyAcrossEveryChannel(@TempDir Path tmp) throws Exception {
        TextureGen gen = new TextureGen(tmp);
        for (String layer : TERRAIN_LAYERS) {
            gen.generate(layer);
            for (String suffix : new String[] {"_albedo.png", "_normal.png", "_mask.png"}) {
                Path file = tmp.resolve("generated/textures").resolve(layer + suffix);
                assertTrue(Files.exists(file), "missing generated texture " + file);
                BufferedImage im = ImageIO.read(file.toFile());
                assertTrue(im.getWidth() >= 256 && im.getHeight() >= 256, "texture too small: " + file);
                checkSeams(layer + suffix, im);
            }
        }
    }

    private static void checkSeams(String label, BufferedImage im) {
        int w = im.getWidth(), h = im.getHeight();
        double[] stds = new double[4];
        for (int ch = 0; ch < 4; ch++) {
            int shift = 24 - ch * 8;
            double colSeam = 0, colAdj = 0, rowSeam = 0, rowAdj = 0;
            double sum = 0, sumSq = 0;
            for (int y = 0; y < h; y++) {
                int first = (im.getRGB(0, y) >>> shift) & 255;
                int last = (im.getRGB(w - 1, y) >>> shift) & 255;
                int next = (im.getRGB(1, y) >>> shift) & 255;
                colSeam += Math.abs(first - last);
                colAdj += Math.abs(first - next);
            }
            for (int x = 0; x < w; x++) {
                int first = (im.getRGB(x, 0) >>> shift) & 255;
                int last = (im.getRGB(x, h - 1) >>> shift) & 255;
                int next = (im.getRGB(x, 1) >>> shift) & 255;
                rowSeam += Math.abs(first - last);
                rowAdj += Math.abs(first - next);
            }
            for (int y = 0; y < h; y += 4) {
                for (int x = 0; x < w; x += 4) {
                    int v = (im.getRGB(x, y) >>> shift) & 255;
                    sum += v;
                    sumSq += v * v;
                }
            }
            colSeam /= h;
            colAdj /= h;
            rowSeam /= w;
            rowAdj /= w;
            int n = (h / 4) * (w / 4);
            double mean = sum / n;
            double std = Math.sqrt(Math.max(0, sumSq / n - mean * mean));
            String where = label + " ch" + ch;
            // Seam continuity: the wrap edge must not be a large jump compared to the adjacent interior pixels.
            assertTrue(colSeam <= colAdj * 2.0 + 1.0,
                    where + " vertical seam " + colSeam + " vs adjacent " + colAdj);
            assertTrue(rowSeam <= rowAdj * 2.0 + 1.0,
                    where + " horizontal seam " + rowSeam + " vs adjacent " + rowAdj);
            stds[ch] = std;
        }
        // Guard against a degenerate (flat) texture passing the continuity checks trivially: RGB data
        // must carry detail (metal maps are legitimately constant 0, so only one channel has to vary).
        double maxStd = Math.max(stds[1], Math.max(stds[2], stds[3]));
        assertTrue(maxStd > 1.0, label + " looks flat (RGB stds=" + stds[1] + "," + stds[2] + "," + stds[3] + ")");
    }
}
