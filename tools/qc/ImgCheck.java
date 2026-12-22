import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Aurora image QC: single-file Java tool (run with `java tools/qc/ImgCheck.java <files-or-dir>`).
 * Asserts that rendered frames are not black/blank/blown-out and contain enough tonal and colour
 * variety to represent a real lit scene. Exits non-zero when any image fails.
 */
public class ImgCheck {
    static final class Stats {
        String name;
        double meanLuma, stdLuma, sat, edges, clipHigh, clipLow, bright;
        boolean pass;
    }

    static Stats analyze(File file) throws Exception {
        BufferedImage img = ImageIO.read(file);
        Stats s = new Stats();
        s.name = file.getName();
        if (img == null) {
            return s;
        }
        int w = img.getWidth(), h = img.getHeight();
        double sum = 0, sumSq = 0, satSum = 0, edgeSum = 0;
        int clipHigh = 0, clipLow = 0, bright = 0, edgeCount = 0;
        double[] luma = new double[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = img.getRGB(x, y);
                double r = ((rgb >> 16) & 255) / 255.0, g = ((rgb >> 8) & 255) / 255.0, b = (rgb & 255) / 255.0;
                double l = 0.2126 * r + 0.7152 * g + 0.0722 * b;
                luma[y * w + x] = l;
                sum += l;
                sumSq += l * l;
                double mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
                satSum += mx > 1e-4 ? (mx - mn) / mx : 0;
                if (r > 0.985 && g > 0.985 && b > 0.985) clipHigh++;
                if (r < 0.015 && g < 0.015 && b < 0.015) clipLow++;
                if (l > 0.82) bright++;
            }
        }
        for (int y = 1; y < h - 1; y += 2) {
            for (int x = 1; x < w - 1; x += 2) {
                double gx = luma[y * w + x + 1] - luma[y * w + x - 1];
                double gy = luma[(y + 1) * w + x] - luma[(y - 1) * w + x];
                edgeSum += Math.sqrt(gx * gx + gy * gy);
                edgeCount++;
            }
        }
        int n = w * h;
        s.meanLuma = sum / n;
        s.stdLuma = Math.sqrt(Math.max(0, sumSq / n - s.meanLuma * s.meanLuma));
        s.sat = satSum / n;
        s.edges = edgeSum / Math.max(1, edgeCount);
        s.clipHigh = clipHigh / (double) n;
        s.clipLow = clipLow / (double) n;
        s.bright = bright / (double) n;
        // Menu/overlay screens are intentionally dark and mostly low-frequency: require a small but
        // non-zero bright fraction (lit text/edges) and a lower edge-density floor than 3D vistas.
        s.pass = s.meanLuma >= 0.06 && s.meanLuma <= 0.85 && s.stdLuma >= 0.06
                && s.clipHigh <= 0.28 && s.clipLow <= 0.28 && s.sat >= 0.05
                && s.edges >= 0.010 && s.bright >= 0.0003;
        return s;
    }

    public static void main(String[] args) throws Exception {
        List<File> files = new ArrayList<>();
        for (String a : args) {
            File f = new File(a);
            if (f.isDirectory()) {
                File[] list = f.listFiles((d, name) -> name.endsWith(".png"));
                if (list != null) {
                    Arrays.sort(list);
                    files.addAll(Arrays.asList(list));
                }
            } else if (f.isFile()) {
                files.add(f);
            }
        }
        if (files.isEmpty()) {
            System.out.println("ImgCheck: no PNG images found");
            System.exit(2);
        }
        int failed = 0;
        System.out.printf("%-22s %6s %6s %6s %7s %8s %8s %7s  %s%n", "image", "mean", "std", "sat", "edges", "clipHi", "clipLo", "bright", "result");
        for (File f : files) {
            Stats s = analyze(f);
            if (!s.pass) failed++;
            System.out.printf(java.util.Locale.ROOT, "%-22s %6.3f %6.3f %6.3f %7.4f %8.4f %8.4f %7.4f  %s%n",
                    s.name, s.meanLuma, s.stdLuma, s.sat, s.edges, s.clipHigh, s.clipLow, s.bright, s.pass ? "PASS" : "FAIL");
        }
        System.out.println("ImgCheck: " + (files.size() - failed) + "/" + files.size() + " images passed");
        System.exit(failed == 0 ? 0 : 1);
    }
}
