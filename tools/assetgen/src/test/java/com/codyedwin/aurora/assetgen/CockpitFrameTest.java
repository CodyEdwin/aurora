package com.codyedwin.aurora.assetgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Verifies the procedural cockpit canopy frame: alpha window, opaque frame, instrument wells. */
class CockpitFrameTest {
    private static int alpha(BufferedImage im, int x, int y) {
        return (im.getRGB(x, y) >>> 24) & 255;
    }

    @Test
    void cockpitFrameHasClearCanopyOpaqueStructureAndSafeWellLayout(@TempDir Path tmp) throws Exception {
        UiGen gen = new UiGen();
        gen.generateCockpitFrame(tmp);
        Path file = tmp.resolve("generated/ui/cockpit_frame.png");
        assertTrue(Files.exists(file));
        BufferedImage im = ImageIO.read(file.toFile());
        assertEquals(UiGen.WIDTH, im.getWidth());
        assertEquals(UiGen.HEIGHT, im.getHeight());
        assertTrue(im.getColorModel().hasAlpha(), "frame needs alpha for the canopy window");
        // Canopy window centre is fully transparent; frame corners, pillars, brow and dash are opaque.
        assertEquals(0, alpha(im, 800, 300), "canopy window centre");
        assertEquals(0, alpha(im, 500, 180), "upper-left window");
        assertEquals(0, alpha(im, 1150, 180), "upper-right window");
        assertEquals(255, alpha(im, 6, 6), "top-left frame");
        assertEquals(255, alpha(im, 1594, 714), "bottom-right dash");
        assertEquals(255, alpha(im, 90, 360), "left A-pillar");
        assertEquals(255, alpha(im, 1510, 360), "right A-pillar");
        assertEquals(255, alpha(im, 800, 40), "top brow");
        assertEquals(255, alpha(im, 800, 640), "dashboard");
        // Instrument wells are recessed (opaque, dark) at the shared design coordinates.
        int[][] wells = {{610, 596}, {990, 596}, {1320, 614}};
        for (int[] well : wells) {
            assertEquals(255, alpha(im, well[0], well[1]), "well must be opaque");
            int rgb = im.getRGB(well[0], well[1]);
            int lum = (((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3;
            assertTrue(lum < 80, "well " + well[0] + "," + well[1] + " should be dark glass, lum=" + lum);
        }
        // 16:9-safe zone: the 1600x720 frame is cropped to x 160..1440 on 16:9 screens, so all wells
        // (plus bezel radius) must lie inside that central zone.
        assertTrue(UiGen.SPEED_X - UiGen.SPEED_R - 12 > 160 && UiGen.SPEED_X + UiGen.SPEED_R + 12 < 1440);
        assertTrue(UiGen.THROTTLE_X - UiGen.THROTTLE_R - 12 > 160 && UiGen.THROTTLE_X + UiGen.THROTTLE_R + 12 < 1440);
        assertTrue(UiGen.RADAR_X - UiGen.RADAR_R - 12 > 160 && UiGen.RADAR_X + UiGen.RADAR_R + 12 < 1440);
        // Generation is deterministic (same bytes twice).
        byte[] first = Files.readAllBytes(file);
        gen.generateCockpitFrame(tmp);
        byte[] second = Files.readAllBytes(file);
        assertEquals(first.length, second.length);
        assertTrue(java.util.Arrays.equals(first, second), "cockpit frame generation must be deterministic");
    }
}
