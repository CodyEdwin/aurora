package com.codyedwin.aurora.assetgen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Generates the remaining non-material art: the bitmap UI font atlas (JetBrains Mono, white glyphs
 * with alpha) and the alpha-cutout grass clump card used by the instanced foliage shader.
 */
public final class FontAndFoliageGen {
    public static final String FONT_REGULAR = "/usr/share/fonts/TTF/JetBrainsMonoNerdFont-Regular.ttf";
    public static final String FONT_BOLD = "/usr/share/fonts/TTF/JetBrainsMonoNerdFont-Bold.ttf";
    public static final int FONT_COLS = 16;
    public static final int FONT_ROWS = 6;
    public static final int CELL_W = 48;
    public static final int CELL_H = 64;
    public static final int FONT_SIZE = 40;
    public static final int CHARSET_START = 32;
    public static final int CHARSET_END = 127;

    private FontAndFoliageGen() {
    }

    /** Generates font atlas + metrics for the given output name ("ui_font" or "ui_font_bold"). */
    public static void generateFont(Path outRoot, String ttfPath, String outName) throws IOException {
        Path dir = outRoot.resolve("generated/ui");
        Files.createDirectories(dir);
        Font base;
        try {
            base = Font.createFont(Font.TRUETYPE_FONT, new java.io.File(ttfPath));
        } catch (java.awt.FontFormatException e) {
            throw new IOException("Invalid font file " + ttfPath, e);
        }
        Font font = base.deriveFont((float) FONT_SIZE);
        BufferedImage atlas = new BufferedImage(FONT_COLS * CELL_W, FONT_ROWS * CELL_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = atlas.createGraphics();
        g.setColor(Color.WHITE);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setFont(font);
        FontMetrics fm = g.getFontMetrics();
        int count = CHARSET_END - CHARSET_START;
        float[] advance = new float[count];
        int ascent = fm.getAscent();
        for (int i = 0; i < count; i++) {
            char c = (char) (CHARSET_START + i);
            int col = i % FONT_COLS;
            int row = i / FONT_COLS;
            int x = col * CELL_W + 4;
            int y = row * CELL_H + 6 + ascent;
            if (c != ' ') {
                g.drawString(String.valueOf(c), x, y);
            }
            advance[i] = fm.charWidth(c) + 1.5f;
        }
        g.dispose();
        ImageIO.write(atlas, "png", dir.resolve(outName + ".png").toFile());
        StringBuilder json = new StringBuilder();
        json.append("{\n  \"cellW\": ").append(CELL_W).append(", \"cellH\": ").append(CELL_H)
                .append(", \"fontSize\": ").append(FONT_SIZE).append(", \"cols\": ").append(FONT_COLS)
                .append(", \"rows\": ").append(FONT_ROWS).append(",\n  \"advance\": [");
        for (int i = 0; i < count; i++) {
            if (i > 0) json.append(", ");
            json.append(String.format(java.util.Locale.ROOT, "%.2f", advance[i]));
        }
        json.append("]\n}\n");
        Files.writeString(dir.resolve(outName + ".json"), json);
        System.out.println("[assetgen] font " + outName + " (" + atlas.getWidth() + "x" + atlas.getHeight() + ")");
    }

    /** Generates a 256x256 alpha-cutout clump of alien grass blades (rooted at the bottom edge). */
    public static void generateGrassCard(Path outRoot) throws IOException {
        Path dir = outRoot.resolve("generated/textures");
        Files.createDirectories(dir);
        int size = 256;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Random rnd = new Random(4242L);
        int blades = 95;
        for (int i = 0; i < blades; i++) {
            double baseX = size * (0.5 + (rnd.nextDouble() - 0.5) * 0.82);
            double height = size * (0.35 + rnd.nextDouble() * 0.6);
            double lean = (rnd.nextDouble() - 0.5) * 110.0 + (baseX - size * 0.5) * 0.25;
            double bend = (rnd.nextDouble() - 0.5) * 50.0;
            Path2D.Double path = new Path2D.Double();
            path.moveTo(baseX, size + 2);
            path.quadTo(baseX + lean * 0.35 + bend, size - height * 0.55, baseX + lean, size - height);
            float t = rnd.nextFloat();
            // Dark olive/teal base to brighter sci-fi tip; some dry yellow blades.
            boolean dry = rnd.nextFloat() < 0.16f;
            Color baseCol = dry ? new Color(0.34f, 0.3f, 0.12f) : new Color(0.08f + t * 0.05f, 0.16f + t * 0.06f, 0.07f);
            Color tipCol = dry ? new Color(0.62f, 0.52f, 0.2f) : new Color(0.22f + t * 0.1f, 0.46f + t * 0.12f, 0.24f + t * 0.16f);
            // Approximate gradient with three segments.
            int segs = 3;
            for (int s = 0; s < segs; s++) {
                float f = (s + 0.5f) / segs;
                Color c = blend(baseCol, tipCol, f);
                g.setColor(c);
                float width = (1.6f + 3.4f * (1f - f)) * (0.7f + rnd.nextFloat() * 0.5f);
                g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                Path2D.Double part = new Path2D.Double();
                part.moveTo(baseX + lean * 0.35 * (s / (double) segs), size - height * (s / (double) segs));
                part.quadTo(baseX + lean * 0.35 + bend * 0.5, size - height * 0.55 * ((s + 0.5) / segs) * 1.1,
                        baseX + lean * 0.35 * ((s + 1.0) / segs) + lean * 0.65 * (float) Math.pow((s + 1.0) / segs, 1.6),
                        size - height * ((s + 1.0) / segs));
                g.draw(part);
            }
        }
        g.dispose();
        ImageIO.write(img, "png", dir.resolve("grass_blades.png").toFile());
        System.out.println("[assetgen] texture grass_blades (256x256 RGBA)");
    }

    private static Color blend(Color a, Color b, float t) {
        return new Color(
                clamp(a.getRed() / 255f + (b.getRed() - a.getRed()) / 255f * t),
                clamp(a.getGreen() / 255f + (b.getGreen() - a.getGreen()) / 255f * t),
                clamp(a.getBlue() / 255f + (b.getBlue() - a.getBlue()) / 255f * t));
    }

    private static float clamp(float v) {
        return v < 0 ? 0 : Math.min(v, 1f);
    }
}
