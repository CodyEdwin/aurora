package com.codyedwin.aurora.ui;

import java.util.ArrayList;
import java.util.List;

/** Word-wrapping helper for HUD/menu text blocks (pure logic, no GL). */
public final class TextUtil {
    private TextUtil() {
    }

    /** Measures string width in pixels (implemented by {@link FontAtlas} at runtime, faked in tests). */
    @FunctionalInterface
    public interface Width {
        float width(String text, float scale);
    }

    /** Splits {@code text} into lines that fit {@code maxWidth} pixels at {@code scale} (keeps explicit '\n' breaks). */
    public static List<String> wrap(FontAtlas font, String text, float scale, float maxWidth) {
        return wrap(font::width, text, scale, maxWidth);
    }

    /** Pure wrapping core using any width function (unit-testable without a GL font atlas). */
    public static List<String> wrap(Width measurer, String text, float scale, float maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return lines;
        }
        for (String paragraph : text.split("\n", -1)) {
            if (paragraph.isEmpty()) {
                lines.add("");
                continue;
            }
            String[] words = paragraph.split(" ");
            StringBuilder line = new StringBuilder();
            for (String word : words) {
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (line.length() > 0 && measurer.width(candidate, scale) > maxWidth) {
                    lines.add(line.toString());
                    line.setLength(0);
                    line.append(word);
                } else {
                    line.setLength(0);
                    line.append(candidate);
                }
            }
            if (line.length() > 0) {
                lines.add(line.toString());
            }
        }
        return lines;
    }
}
