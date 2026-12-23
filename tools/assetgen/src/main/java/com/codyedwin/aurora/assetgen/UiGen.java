package com.codyedwin.aurora.assetgen;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Procedural UI art generator. Currently produces the first-person cockpit canopy frame drawn over
 * the 3D orbit view in {@code OrbitHud.renderCockpit}:
 *
 * <ul>
 *   <li>1600x720 RGBA with a clear trapezoid canopy window (design centre 800,300),</li>
 *   <li>a 16:9-safe central zone (design x 160..1440): all instruments (gauges, radar, hull bars)
 *       sit inside it so the frame survives horizontal cover-cropping on 16:9 screens,</li>
 *   <li>instrument wells at fixed design positions shared with {@code OrbitHud}:
 *       speed gauge (610,596,r64), throttle gauge (990,596,r64), radar (1320,614,r66),</li>
 *   <li>gunmetal A-pillars, brow with cyan light strip, dashboard with binnacle hood, inset
 *       panels, vents, rivets, caution chevrons and edge-lit glass lips.</li>
 * </ul>
 */
public final class UiGen {
    public static final int WIDTH = 1600;
    public static final int HEIGHT = 720;
    // Shared instrument well positions in design space (see OrbitHud.cockpitDesignX).
    public static final float SPEED_X = 610f, SPEED_Y = 596f, SPEED_R = 64f;
    public static final float THROTTLE_X = 990f, THROTTLE_Y = 596f, THROTTLE_R = 64f;
    public static final float RADAR_X = 1320f, RADAR_Y = 614f, RADAR_R = 66f;

    private static final Color METAL_DARK = new Color(10, 13, 19);
    private static final Color METAL_MID = new Color(28, 35, 47);
    private static final Color METAL_LIGHT = new Color(58, 70, 88);
    private static final Color CYAN = new Color(90, 220, 240);
    private static final Color AMBER = new Color(255, 168, 62);

    public UiGen() {
    }

    /** Writes the cockpit frame PNG into {@code outRoot/generated/ui/cockpit_frame.png}. */
    public void generateCockpitFrame(Path outRoot) throws IOException {
        Path dir = outRoot.resolve("generated/ui");
        Files.createDirectories(dir);
        BufferedImage img = renderCockpitFrame();
        ImageIO.write(img, "png", dir.resolve("cockpit_frame.png").toFile());
    }

    /** Builds the cockpit frame image (exposed for tests). */
    public static BufferedImage renderCockpitFrame() {
        BufferedImage img = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        // ---- opaque frame base ----
        g.setPaint(new GradientPaint(0, 0, new Color(16, 21, 30), 0, HEIGHT, new Color(7, 9, 14)));
        g.fillRect(0, 0, WIDTH, HEIGHT);

        // ---- clear the canopy window ----
        Path2D window = new Path2D.Float();
        window.moveTo(322, 84);
        window.lineTo(1278, 84);
        window.quadTo(1320, 86, 1334, 128);
        window.lineTo(1408, 470);
        window.quadTo(1412, 492, 1388, 496);
        window.lineTo(212, 496);
        window.quadTo(188, 492, 192, 470);
        window.lineTo(266, 128);
        window.quadTo(280, 86, 322, 84);
        window.closePath();
        g.setComposite(AlphaComposite.Clear);
        g.fill(window);
        g.setComposite(AlphaComposite.SrcOver);

        // ---- canopy glass lip: soft inner shadow + thin rim light ----
        g.setStroke(new BasicStroke(18f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(4, 7, 12, 120));
        g.draw(window);
        g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(96, 150, 176, 150));
        g.draw(window);
        g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(165, 225, 245, 130));
        g.draw(window);

        // ---- dashboard (lower third) with gradient and top highlight ----
        Path2D dash = new Path2D.Float();
        dash.moveTo(0, 520);
        dash.lineTo(150, 494);
        dash.lineTo(1450, 494);
        dash.lineTo(WIDTH, 520);
        dash.lineTo(WIDTH, HEIGHT);
        dash.lineTo(0, HEIGHT);
        dash.closePath();
        g.setPaint(new GradientPaint(0, 494, new Color(34, 43, 58), 0, HEIGHT, new Color(9, 12, 18)));
        g.fill(dash);
        g.setStroke(new BasicStroke(2.2f));
        g.setColor(new Color(88, 116, 142, 190));
        g.drawLine(0, 520, 150, 494);
        g.drawLine(150, 494, 1450, 494);
        g.drawLine(1450, 494, WIDTH, 520);
        g.setColor(new Color(8, 10, 15, 220));
        g.setStroke(new BasicStroke(6f));
        g.drawLine(0, 523, 148, 497);
        g.drawLine(1452, 497, WIDTH, 523);

        // Ambient cyan light strip recessed along the dash top between the binnacle shoulders
        // (manual two-sided glow: left fade, solid centre, right fade).
        g.setPaint(new GradientPaint(230, 0, new Color(80, 210, 235, 0), 470, 0, new Color(96, 228, 248, 160)));
        g.fillRect(230, 506, 240, 4);
        g.setColor(new Color(110, 236, 252, 200));
        g.fillRect(470, 505, 660, 5);
        g.setPaint(new GradientPaint(1130, 0, new Color(96, 228, 248, 160), 1370, 0, new Color(80, 210, 235, 0)));
        g.fillRect(1130, 506, 240, 4);

        // ---- center binnacle hood ----
        Path2D binnacle = new Path2D.Float();
        binnacle.moveTo(540, 502);
        binnacle.quadTo(590, 452, 680, 446);
        binnacle.lineTo(920, 446);
        binnacle.quadTo(1010, 452, 1060, 502);
        binnacle.closePath();
        g.setPaint(new GradientPaint(0, 446, new Color(40, 50, 66), 0, 502, new Color(16, 21, 30)));
        g.fill(binnacle);
        g.setStroke(new BasicStroke(2.4f));
        g.setColor(new Color(96, 124, 152, 180));
        g.draw(binnacle);
        // Soft cyan under-light beneath the hood lip.
        g.setPaint(new GradientPaint(0, 502, new Color(80, 220, 245, 70), 0, 528, new Color(80, 220, 245, 0)));
        g.fillRect(600, 502, 400, 24);

        // ---- instrument wells (recessed dark glass + bevel rings; needles/arcs are live UI) ----
        drawWell(g, SPEED_X, SPEED_Y, SPEED_R, 4);
        drawWell(g, THROTTLE_X, THROTTLE_Y, THROTTLE_R, 4);
        drawWell(g, RADAR_X, RADAR_Y, RADAR_R, 4);
        // Small status display recess in the binnacle between the gauges.
        g.setColor(new Color(6, 9, 13, 235));
        g.fill(new RoundRectangle2D.Float(754, 512, 92, 44, 10, 10));
        g.setStroke(new BasicStroke(1.6f));
        g.setColor(new Color(70, 110, 132, 200));
        g.draw(new RoundRectangle2D.Float(754, 512, 92, 44, 10, 10));

        // ---- panel seams, bolts and inset consoles ----
        // Left console plate (hull/shield bars are drawn live over it).
        drawPlate(g, 188, 542, 300, 142, 14, new Color(12, 16, 23, 220), new Color(70, 88, 108, 170));
        drawScrews(g, 202, 556, 272, 114);
        // Right console plate (under the radar, holds readouts).
        drawPlate(g, 1204, 548, 220, 140, 14, new Color(12, 16, 23, 220), new Color(70, 88, 108, 170));
        drawScrews(g, 1218, 562, 192, 112);
        // Vent slats low on the dash between the gauges and the centre kick panel.
        drawVent(g, 604, 664, 164, 44);
        drawVent(g, 832, 664, 164, 44);
        // Lower centre kick panel seams.
        g.setStroke(new BasicStroke(1.2f));
        g.setColor(new Color(64, 80, 100, 120));
        g.drawLine(620, 690, 980, 690);
        g.drawLine(560, 660, 560, 706);
        g.drawLine(1040, 660, 1040, 706);
        g.setColor(new Color(8, 10, 15, 180));
        g.drawLine(620, 693, 980, 693);
        // Toggle switch rows on the outer dash shoulders.
        for (int i = 0; i < 5; i++) {
            float x = 96 + i * 16;
            g.setColor(new Color(46, 58, 74));
            g.fill(new RoundRectangle2D.Float(x, 596, 8, 22, 4, 4));
            g.setColor(i % 2 == 0 ? new Color(96, 232, 250, 220) : new Color(255, 176, 70, 200));
            g.fill(new RoundRectangle2D.Float(x + 1.5f, i % 2 == 0 ? 598 : 607, 5, 9, 3, 3));
        }
        for (int i = 0; i < 5; i++) {
            float x = 1480 + i * 16;
            g.setColor(new Color(46, 58, 74));
            g.fill(new RoundRectangle2D.Float(x, 596, 8, 22, 4, 4));
            g.setColor(i % 2 == 1 ? new Color(96, 232, 250, 220) : new Color(255, 176, 70, 200));
            g.fill(new RoundRectangle2D.Float(x + 1.5f, i % 2 == 1 ? 598 : 607, 5, 9, 3, 3));
        }

        // ---- side A-pillars: structural ribs, cyan strips, caution chevrons, bolts ----
        drawPillars(g);

        // ---- top brow: center sensor bar, status LEDs, corner braces ----
        drawBrow(g);

        // ---- glass edge tint on the cleared window (very subtle reflection wedges) ----
        g.setComposite(AlphaComposite.SrcOver);
        Path2D glare = new Path2D.Float();
        glare.moveTo(336, 92);
        glare.lineTo(520, 92);
        glare.lineTo(300, 300);
        glare.closePath();
        g.setPaint(new GradientPaint(340, 90, new Color(200, 235, 255, 16), 420, 300, new Color(200, 235, 255, 0)));
        g.fill(glare);
        Path2D glare2 = new Path2D.Float();
        glare2.moveTo(1200, 92);
        glare2.lineTo(1272, 92);
        glare2.lineTo(1345, 420);
        glare2.closePath();
        g.setPaint(new GradientPaint(1250, 90, new Color(180, 225, 255, 12), 1310, 420, new Color(180, 225, 255, 0)));
        g.fill(glare2);

        g.dispose();
        return img;
    }

    private static void drawWell(Graphics2D g, float cx, float cy, float r, int tickCount) {
        // Bezel: outer bevel, recessed glass, inner shadow.
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), r + 10f, new float[] {0.72f, 0.9f, 1f},
                new Color[] {new Color(10, 14, 20), new Color(46, 60, 78), new Color(14, 19, 27)}));
        g.fill(new Ellipse2D.Float(cx - r - 10, cy - r - 10, (r + 10) * 2, (r + 10) * 2));
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx - r * 0.25f, cy - r * 0.3f), r * 1.25f,
                new float[] {0f, 0.65f, 1f}, new Color[] {new Color(26, 46, 60), new Color(9, 20, 30), new Color(4, 8, 13)}));
        g.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
        g.setStroke(new BasicStroke(2.4f));
        g.setColor(new Color(104, 138, 166, 200));
        g.draw(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
        g.setStroke(new BasicStroke(1.2f));
        g.setColor(new Color(88, 222, 242, 90));
        g.draw(new Ellipse2D.Float(cx - r + 5, cy - r + 5, (r - 5) * 2, (r - 5) * 2));
        // Tiny bezel bolts.
        for (int i = 0; i < 4; i++) {
            double a = Math.PI * 0.25 + i * Math.PI * 0.5;
            float bx = cx + (float) Math.cos(a) * (r + 5.5f);
            float by = cy + (float) Math.sin(a) * (r + 5.5f);
            g.setColor(new Color(88, 104, 122));
            g.fill(new Ellipse2D.Float(bx - 2.2f, by - 2.2f, 4.4f, 4.4f));
            g.setColor(new Color(12, 16, 22));
            g.fill(new Ellipse2D.Float(bx - 0.9f, by - 0.9f, 1.8f, 1.8f));
        }
    }

    private static void drawPlate(Graphics2D g, float x, float y, float w, float h, float arc, Color fill, Color edge) {
        RoundRectangle2D.Float rr = new RoundRectangle2D.Float(x, y, w, h, arc, arc);
        g.setColor(fill);
        g.fill(rr);
        g.setStroke(new BasicStroke(1.8f));
        g.setColor(edge);
        g.draw(rr);
        g.setStroke(new BasicStroke(1f));
        g.setColor(new Color(4, 6, 10, 180));
        g.draw(new RoundRectangle2D.Float(x + 2, y + 2, w - 4, h - 4, arc, arc));
    }

    private static void drawScrews(Graphics2D g, float x, float y, float innerW, float innerH) {
        float[][] pts = {{x, y}, {x + innerW, y}, {x, y + innerH}, {x + innerW, y + innerH}};
        for (float[] p : pts) {
            g.setColor(new Color(84, 102, 122));
            g.fill(new Ellipse2D.Float(p[0] - 3.2f, p[1] - 3.2f, 6.4f, 6.4f));
            g.setColor(new Color(10, 14, 20));
            g.fill(new Ellipse2D.Float(p[0] - 1.3f, p[1] - 1.3f, 2.6f, 2.6f));
        }
    }

    private static void drawVent(Graphics2D g, float x, float y, float w, float h) {
        g.setColor(new Color(8, 11, 16, 230));
        g.fill(new RoundRectangle2D.Float(x, y, w, h, 10, 10));
        g.setStroke(new BasicStroke(1.4f));
        g.setColor(new Color(66, 84, 104, 170));
        g.draw(new RoundRectangle2D.Float(x, y, w, h, 10, 10));
        int slats = Math.max(2, (int) ((h - 10f) / 9f));
        float pitch = (h - 10f) / slats;
        for (int i = 0; i < slats; i++) {
            float sy = y + 6 + i * pitch;
            g.setColor(new Color(36, 46, 60));
            g.fill(new RoundRectangle2D.Float(x + 10, sy, w - 20, 4.2f, 3, 3));
            g.setColor(new Color(8, 10, 15));
            g.fill(new RoundRectangle2D.Float(x + 10, sy + 2.8f, w - 20, 1.6f, 2, 2));
        }
    }

    private static void drawPillars(Graphics2D g) {
        // Structural ribs following the slanted A-pillars.
        g.setStroke(new BasicStroke(1.6f));
        for (int side = 0; side < 2; side++) {
            boolean left = side == 0;
            float sx = left ? 1 : -1;
            float bx = left ? 0 : WIDTH;
            // main seam
            float[] xs = left ? new float[] {70, 138, 250} : new float[] {WIDTH - 70, WIDTH - 138, WIDTH - 250};
            float[] ys = {70, 300, 520};
            g.setColor(new Color(74, 92, 114, 150));
            g.draw(new java.awt.geom.Line2D.Float(xs[0], ys[0], xs[1], ys[1]));
            g.draw(new java.awt.geom.Line2D.Float(xs[1], ys[1], xs[2], ys[2]));
            g.setColor(new Color(6, 8, 12, 190));
            g.draw(new java.awt.geom.Line2D.Float(xs[0] + 3 * sx, ys[0], xs[1] + 3 * sx, ys[1]));
            g.draw(new java.awt.geom.Line2D.Float(xs[1] + 3 * sx, ys[1], xs[2] + 3 * sx, ys[2]));
            // glowing cyan conduit strip
            float lx0 = left ? 96 : WIDTH - 104;
            float lx1 = left ? 132 : WIDTH - 140;
            g.setPaint(new GradientPaint(lx0, 150, new Color(70, 210, 236, 20), lx0, 470, new Color(96, 232, 250, 180)));
            g.setStroke(new BasicStroke(4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new java.awt.geom.Line2D.Float(left ? 104 : WIDTH - 112, 150, left ? 150 : WIDTH - 158, 470));
            g.setColor(new Color(150, 240, 255, 120));
            g.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new java.awt.geom.Line2D.Float(left ? 101 : WIDTH - 109, 150, left ? 147 : WIDTH - 155, 470));
            // bolts up the pillar
            for (int i = 0; i < 5; i++) {
                float by = 120 + i * 80;
                float bx2 = left ? 40 + (by - 120) * 0.06f : WIDTH - 46 - (by - 120) * 0.06f;
                g.setColor(new Color(74, 90, 110));
                g.fill(new Ellipse2D.Float(bx2 - 4, by - 4, 8, 8));
                g.setColor(new Color(10, 13, 19));
                g.fill(new Ellipse2D.Float(bx2 - 1.6f, by - 1.6f, 3.2f, 3.2f));
            }
            // caution chevrons near the lower pillar
            float cx0 = left ? 24 : WIDTH - 150;
            float cy0 = 540;
            g.setClip(new Path2D.Float(new Polygon(
                    left ? new int[] {0, 150, 178, 20} : new int[] {WIDTH, WIDTH - 150, WIDTH - 178, WIDTH - 20},
                    new int[] {565, 500, 528, 596}, 4)));
            g.setColor(new Color(16, 19, 24));
            g.fillRect((int) cx0, (int) cy0 - 40, 160, 110);
            g.setColor(new Color(214, 152, 52, 170));
            for (int k = -2; k < 9; k++) {
                g.fill(new java.awt.Polygon(new int[] {(int) cx0 + k * 26, (int) cx0 + k * 26 + 12, (int) cx0 + k * 26 + 76,
                        (int) cx0 + k * 26 + 64}, new int[] {(int) cy0 - 40, (int) cy0 - 40, (int) cy0 + 70, (int) cy0 + 70}, 4));
            }
            g.setClip(null);
            // cyan edge glow near the window lip on the pillar
            g.setStroke(new BasicStroke(2f));
            g.setPaint(new GradientPaint(left ? 190 : WIDTH - 190, 0, new Color(90, 220, 245, 100),
                    left ? 280 : WIDTH - 280, 0, new Color(90, 220, 245, 20)));
            g.draw(new java.awt.geom.Line2D.Float(left ? 196 : WIDTH - 196, 470, left ? 270 : WIDTH - 270, 128));
        }
        g.setStroke(new BasicStroke(1f));
    }

    private static void drawBrow(Graphics2D g) {
        // Top brow plate seam and recessed sensor bar.
        g.setColor(new Color(8, 11, 16, 220));
        g.fill(new RoundRectangle2D.Float(650, 12, 300, 26, 12, 12));
        g.setStroke(new BasicStroke(1.6f));
        g.setColor(new Color(70, 92, 114, 190));
        g.draw(new RoundRectangle2D.Float(650, 12, 300, 26, 12, 12));
        // Sensor lens glow.
        g.setPaint(new RadialGradientPaint(new Point2D.Float(800, 25), 20f, new float[] {0f, 0.6f, 1f},
                new Color[] {new Color(160, 244, 255, 220), new Color(70, 200, 230, 110), new Color(40, 120, 150, 0)}));
        g.fill(new Ellipse2D.Float(780, 13, 40, 24));
        g.setColor(new Color(180, 248, 255, 220));
        g.fill(new Ellipse2D.Float(792, 19, 16, 12));
        // Status LEDs along the brow.
        for (int i = 0; i < 8; i++) {
            float lx = 600 + i * 12 + (i > 3 ? 380 : 0);
            g.setColor((i % 3 == 0) ? new Color(255, 176, 70, 220) : new Color(92, 226, 246, 190));
            g.fill(new java.awt.geom.RoundRectangle2D.Float(lx, 21, 6, 8, 3, 3));
        }
        // Corner braces.
        g.setStroke(new BasicStroke(2f));
        g.setColor(new Color(90, 112, 136, 170));
        g.drawLine(18, 18, 160, 18);
        g.drawLine(18, 18, 18, 64);
        g.drawLine(WIDTH - 18, 18, WIDTH - 160, 18);
        g.drawLine(WIDTH - 18, 18, WIDTH - 18, 64);
        g.setColor(new Color(6, 8, 12, 200));
        g.setStroke(new BasicStroke(1f));
        g.drawLine(20, 66, 300, 80);
        g.drawLine(WIDTH - 20, 66, WIDTH - 300, 80);
    }
}
