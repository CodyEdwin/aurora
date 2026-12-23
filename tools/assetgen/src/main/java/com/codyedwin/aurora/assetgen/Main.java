package com.codyedwin.aurora.assetgen;

import java.nio.file.Path;

/**
 * Entry point of the procedural asset pipeline.
 *
 * <p>Usage: {@code Main <assetsRoot> [--force] [--only textures|models]} — writes PBR textures to
 * {@code generated/textures}, material manifests to {@code generated/materials} and GLB models to
 * {@code generated/models}.
 */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) throws Exception {
        Path out = Path.of(args.length > 0 ? args[0] : "assets");
        boolean force = false;
        String only = "";
        for (int i = 0; i < args.length; i++) {
            if ("--force".equals(args[i])) {
                force = true;
            } else if ("--only".equals(args[i]) && i + 1 < args.length) {
                only = args[++i];
            }
        }
        long start = System.currentTimeMillis();
        if (only.isEmpty() || only.equals("textures")) {
            new TextureGen(out).generateAll(force);
        }
        if (only.isEmpty() || only.equals("models")) {
            new ModelGen(out).generateAll(force);
        }
        if (only.isEmpty() || only.equals("ui")) {
            if (force || !java.nio.file.Files.exists(out.resolve("generated/ui/ui_font.png"))) {
                FontAndFoliageGen.generateFont(out, FontAndFoliageGen.FONT_REGULAR, "ui_font");
                FontAndFoliageGen.generateFont(out, FontAndFoliageGen.FONT_BOLD, "ui_font_bold");
            }
            if (force || !java.nio.file.Files.exists(out.resolve("generated/textures/grass_blades.png"))) {
                FontAndFoliageGen.generateGrassCard(out);
            }
            if (force || !java.nio.file.Files.exists(out.resolve("generated/ui/cockpit_frame.png"))) {
                new UiGen().generateCockpitFrame(out);
            }
        }
        System.out.println("[assetgen] done in " + (System.currentTimeMillis() - start) + " ms -> " + out.toAbsolutePath());
    }
}
