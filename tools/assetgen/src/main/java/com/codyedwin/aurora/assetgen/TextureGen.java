package com.codyedwin.aurora.assetgen;

import com.codyedwin.aurora.core.math.Noise;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Procedural tileable PBR texture generator for the Starfall sci-fi (NASA-punk) palette.
 * Every material produces albedo (sRGB), tangent-space normal map, packed mask (R=roughness,
 * G=metallic, B=ambient occlusion, A=height) and optionally an emissive map.
 */
public final class TextureGen {
    public static final int SIZE = 512;

    /** Material metadata emitted to materials.json. */
    public record MaterialInfo(String name, float tileMeters, float normalStrength, float emissiveStrength, String description) {
    }

    private final Path texturesDir;
    private final Path materialsDir;
    private final Noise.Worley worley = new Noise.Worley();

    public TextureGen(Path outRoot) {
        this.texturesDir = outRoot.resolve("generated/textures");
        this.materialsDir = outRoot.resolve("generated/materials");
    }

    private static final String[] MATERIALS = {
            "hull_panel", "hull_dark", "painted_metal", "hazard_stripe", "deck_plating",
            "interior_panel", "solar_cells", "concrete_pad", "rock_basalt", "regolith",
            "alien_grass", "cobalt_ore", "crystal", "monolith", "alien_bark"
    };

    private static final MaterialInfo[] INFOS = {
            new MaterialInfo("hull_panel", 3.0f, 4.0f, 0f, "Off-white composite hull panels with seams, rivets and grime"),
            new MaterialInfo("hull_dark", 3.0f, 4.0f, 0f, "Dark gunmetal hull panels with brushed wear"),
            new MaterialInfo("painted_metal", 1.5f, 4.0f, 0f, "Amber industrial painted metal with chipped paint and scratches"),
            new MaterialInfo("hazard_stripe", 1.0f, 2.5f, 0f, "Worn yellow/black diagonal hazard stripes"),
            new MaterialInfo("deck_plating", 1.5f, 6.0f, 0f, "Steel deck plates with raised diamond tread"),
            new MaterialInfo("interior_panel", 1.5f, 3.0f, 0f, "Clean light-grey interior wall panels with vents and screws"),
            new MaterialInfo("solar_cells", 1.2f, 2.0f, 0f, "Dark photovoltaic cell grid with silver busbars"),
            new MaterialInfo("concrete_pad", 3.0f, 3.5f, 0f, "Weathered concrete slabs with joints, stains and hairline cracks"),
            new MaterialInfo("rock_basalt", 6.0f, 4.5f, 0f, "Dark volcanic basalt with strata and fracture lines"),
            new MaterialInfo("regolith", 6.0f, 1.5f, 0f, "Ochre-grey alien regolith with ripples and pebbles"),
            new MaterialInfo("alien_grass", 3.5f, 3.2f, 0f, "Olive and teal alien moss-grass turf with dry patches"),
            new MaterialInfo("cobalt_ore", 2.0f, 6.0f, 1.0f, "Dark rock veined with glowing cyan cobalt crystal"),
            new MaterialInfo("crystal", 1.0f, 5.0f, 0f, "Faceted cyan-blue crystal with bright ridges"),
            new MaterialInfo("monolith", 2.0f, 2.0f, 1.0f, "Black alien obsidian with glowing cyan rune lines"),
            new MaterialInfo("alien_bark", 1.5f, 5.0f, 0f, "Twisted teal-brown alien tree bark")
    };

    public static String[] materialNames() {
        return MATERIALS.clone();
    }

    public static MaterialInfo[] materialInfos() {
        return INFOS.clone();
    }

    public void generateAll(boolean force) throws IOException {
        Files.createDirectories(texturesDir);
        Files.createDirectories(materialsDir);
        for (String name : MATERIALS) {
            Path albedo = texturesDir.resolve(name + "_albedo.png");
            if (!force && Files.exists(albedo) && Files.exists(texturesDir.resolve(name + "_normal.png"))
                    && Files.exists(texturesDir.resolve(name + "_mask.png"))) {
                continue;
            }
            long start = System.currentTimeMillis();
            generate(name);
            System.out.println("[assetgen] texture " + name + " (" + (System.currentTimeMillis() - start) + " ms)");
        }
        StringBuilder json = new StringBuilder("{\n  \"materials\": [\n");
        for (int i = 0; i < INFOS.length; i++) {
            MaterialInfo m = INFOS[i];
            json.append("    {\"name\": \"").append(m.name()).append("\", \"tileMeters\": ").append(m.tileMeters())
                    .append(", \"normalStrength\": ").append(m.normalStrength()).append(", \"emissiveStrength\": ")
                    .append(m.emissiveStrength()).append(", \"description\": \"").append(m.description()).append("\"}")
                    .append(i + 1 < INFOS.length ? "," : "").append('\n');
        }
        json.append("  ]\n}\n");
        Files.writeString(materialsDir.resolve("materials.json"), json);
    }

    // ------------------------------------------------------------------ pixel buffers

    private static final class Layers {
        final int size;
        final float[] h;
        final float[] r;
        final float[] g;
        final float[] b;
        final float[] rough;
        final float[] metal;
        final float[] emR;
        final float[] emG;
        final float[] emB;
        final boolean hasEmissive;

        Layers(int size, boolean hasEmissive) {
            this.size = size;
            int n = size * size;
            h = new float[n];
            r = new float[n];
            g = new float[n];
            b = new float[n];
            rough = new float[n];
            metal = new float[n];
            this.hasEmissive = hasEmissive;
            emR = hasEmissive ? new float[n] : null;
            emG = hasEmissive ? new float[n] : null;
            emB = hasEmissive ? new float[n] : null;
        }
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float sstep(float e0, float e1, float x) {
        float t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3f - 2f * t);
    }

    private static float fract(float v) {
        return v - (float) Math.floor(v);
    }

    private static float n01(float n) {
        return clamp01(n * 0.5f + 0.5f);
    }

    private static float fbm(float u, float v, int period, int oct, int seed) {
        return Noise.fbm2Tiled(u, v, period, oct, 0.5f, seed);
    }

    /** Soft seam mask around a repeating line at every 1/divisions of a value in [0,1). */
    private static float seam(float t, float width) {
        float f = fract(t);
        float d = Math.min(f, 1f - f);
        return 1f - sstep(0f, width, d);
    }

    /** Generates one material's albedo/normal/mask (and emissive) PNGs into this generator's output root. */
    void generate(String name) throws IOException {
        Files.createDirectories(texturesDir);
        int S = SIZE;
        boolean emissive = name.equals("cobalt_ore") || name.equals("monolith");
        Layers L = new Layers(S, emissive);
        float normalStrength = 3f;
        for (MaterialInfo info : INFOS) {
            if (info.name().equals(name)) {
                normalStrength = info.normalStrength();
            }
        }
        for (int y = 0; y < S; y++) {
            float v = (y + 0.5f) / S;
            for (int x = 0; x < S; x++) {
                float u = (x + 0.5f) / S;
                int i = y * S + x;
                switch (name) {
                    case "hull_panel" -> paintHull(L, i, u, v, false);
                    case "hull_dark" -> paintHull(L, i, u, v, true);
                    case "painted_metal" -> paintPaintedMetal(L, i, u, v);
                    case "hazard_stripe" -> paintHazard(L, i, u, v);
                    case "deck_plating" -> paintDeck(L, i, u, v);
                    case "interior_panel" -> paintInterior(L, i, u, v);
                    case "solar_cells" -> paintSolar(L, i, u, v);
                    case "concrete_pad" -> paintConcrete(L, i, u, v);
                    case "rock_basalt" -> paintBasalt(L, i, u, v);
                    case "regolith" -> paintRegolith(L, i, u, v);
                    case "alien_grass" -> paintAlienGrass(L, i, u, v);
                    case "cobalt_ore" -> paintCobaltOre(L, i, u, v);
                    case "crystal" -> paintCrystal(L, i, u, v);
                    case "monolith" -> paintMonolith(L, i, u, v);
                    case "alien_bark" -> paintAlienBark(L, i, u, v);
                    default -> throw new IllegalArgumentException(name);
                }
            }
        }
        writeOutputs(name, L, normalStrength);
    }

    // ------------------------------------------------------------------ material painters

    private void paintHull(Layers L, int i, float u, float v, boolean dark) {
        int seed = dark ? 401 : 101;
        // 2x2 large panels with a half-offset brick arrangement.
        float row = (float) Math.floor(v * 2f);
        float uu = u * 2f + (row % 2f) * 0.5f;
        float pu = uu - (float) Math.floor(uu);
        float pv = fract(v * 2f);
        float seamDist = Math.min(Math.min(pu, 1f - pu) * 0.5f, Math.min(pv, 1f - pv) * 0.5f);
        float seam = 1f - sstep(0f, 0.014f, seamDist);
        float bevel = sstep(0.012f, 0.05f, seamDist);
        // Subtle panel tint variation.
        int pid = Noise.hash((int) Math.floor(uu), (int) row, seed);
        float tint = ((pid & 0xFF) / 255f - 0.5f) * 0.06f;
        // Rivets near the panel corners.
        float rvx = Math.min(pu, 1f - pu);
        float rvy = Math.min(pv, 1f - pv);
        float rdist = (float) Math.sqrt((rvx - 0.07f) * (rvx - 0.07f) + (rvy - 0.07f) * (rvy - 0.07f));
        float rivet = 1f - sstep(0.008f, 0.018f, rdist);
        // Brushed micro detail and grime.
        float brushed = fbm(u, v, 32, 3, seed + 7);
        float grime = sstep(0.05f, 0.75f, n01(fbm(u, v, 6, 4, seed + 13)) * (1.1f - bevel * 0.5f));
        float scratch = sstep(0.86f, 0.95f, n01(fbm(u * 2f + v, v * 0.25f, 24, 2, seed + 19)));
        L.h[i] = 0.55f + bevel * 0.22f + rivet * 0.25f + brushed * 0.015f - seam * 0.5f;
        float baseR = dark ? 0.085f : 0.78f;
        float baseG = dark ? 0.095f : 0.765f;
        float baseB = dark ? 0.11f : 0.73f;
        float r = baseR + tint + brushed * 0.02f;
        float g = baseG + tint + brushed * 0.02f;
        float b = baseB + tint * 0.8f + brushed * 0.02f;
        // Darker seams and grime streaks near seams, lighter rivets.
        r = mix(r, dark ? 0.035f : 0.46f, seam * 0.7f);
        g = mix(g, dark ? 0.037f : 0.44f, seam * 0.7f);
        b = mix(b, dark ? 0.042f : 0.41f, seam * 0.7f);
        float dirt = clamp01(grime * 0.35f + scratch * 0.25f);
        if (dark) {
            r = mix(r, 0.2f, dirt * 0.35f);
            g = mix(g, 0.14f, dirt * 0.35f);
            b = mix(b, 0.09f, dirt * 0.35f);
        } else {
            r = mix(r, 0.42f, dirt * 0.4f);
            g = mix(g, 0.36f, dirt * 0.4f);
            b = mix(b, 0.29f, dirt * 0.4f);
        }
        r = mix(r, baseR + 0.1f, rivet * 0.5f);
        g = mix(g, baseG + 0.1f, rivet * 0.5f);
        b = mix(b, baseB + 0.1f, rivet * 0.5f);
        L.r[i] = r;
        L.g[i] = g;
        L.b[i] = b;
        L.rough[i] = clamp01((dark ? 0.38f : 0.42f) + brushed * 0.08f + grime * 0.22f + scratch * 0.25f - tint);
        L.metal[i] = clamp01((dark ? 0.85f : 0.3f) - grime * 0.2f + scratch * 0.5f);
    }

    private void paintPaintedMetal(Layers L, int i, float u, float v) {
        int seed = 211;
        float wear = n01(fbm(u, v, 5, 4, seed));
        float flakes = n01(fbm(u + wear * 0.08f, v - wear * 0.05f, 14, 4, seed + 3));
        float chip = sstep(0.66f, 0.72f, flakes * 0.85f + wear * 0.25f);
        float chipEdge = sstep(0.6f, 0.67f, flakes * 0.85f + wear * 0.25f) - chip;
        float brushed = fbm(u, v, 28, 3, seed + 11);
        float scratchField = n01(fbm(u * 3f, v * 0.35f, 20, 2, seed + 17));
        float scratch = sstep(0.84f, 0.93f, scratchField);
        float grime = n01(fbm(u, v, 7, 4, seed + 23));
        L.h[i] = 0.58f + brushed * 0.02f - chip * 0.2f - scratch * 0.12f + sstep(0.5f, 0.8f, wear) * 0.05f;
        float pr = 0.82f, pg = 0.31f, pb = 0.05f;
        float mr = 0.46f, mg = 0.47f, mb = 0.5f;
        float r = pr * (0.86f + brushed * 0.14f) - grime * 0.14f;
        float g = pg * (0.86f + brushed * 0.14f) - grime * 0.11f;
        float b = pb * (0.86f + brushed * 0.14f) - grime * 0.02f;
        r = mix(r, mr, chip);
        g = mix(g, mg, chip);
        b = mix(b, mb, chip);
        float edge = clamp01(chipEdge) * 0.6f;
        r = mix(r, 0.16f, edge);
        g = mix(g, 0.08f, edge);
        b = mix(b, 0.04f, edge);
        r = mix(r, 0.62f, scratch * 0.8f);
        g = mix(g, 0.62f, scratch * 0.8f);
        b = mix(b, 0.64f, scratch * 0.8f);
        L.r[i] = r;
        L.g[i] = g;
        L.b[i] = b;
        L.rough[i] = clamp01(0.44f + grime * 0.16f + chip * (0.2f - grime * 0.1f) + scratch * 0.2f);
        L.metal[i] = clamp01(0.15f + chip * 0.75f + scratch * 0.7f);
    }

    private void paintHazard(Layers L, int i, float u, float v) {
        int seed = 307;
        float stripe = fract((u + v) * 3f);
        float isYellow = sstep(0.47f, 0.5f, stripe) * (1f - sstep(0.97f, 1.0f, stripe));
        float wear = n01(fbm(u, v, 6, 4, seed));
        float scratch = sstep(0.83f, 0.93f, n01(fbm(u * 2f, v * 0.3f + u, 22, 2, seed + 5)));
        float grime = sstep(0.5f, 0.9f, n01(fbm(u, v, 8, 4, seed + 9)));
        float chipped = sstep(0.72f, 0.8f, wear * 0.7f + n01(fbm(u, v, 24, 3, seed + 13)) * 0.45f);
        float yr = 0.86f, yg = 0.62f, yb = 0.05f;
        float kr = 0.055f, kg = 0.055f, kb = 0.062f;
        float r = mix(kr, yr, isYellow);
        float g = mix(kg, yg, isYellow);
        float b = mix(kb, yb, isYellow);
        float edgeWear = sstep(0.35f, 0.65f, wear);
        r = mix(r, r * 0.55f + 0.08f, edgeWear * 0.35f + grime * 0.3f);
        g = mix(g, g * 0.55f + 0.07f, edgeWear * 0.35f + grime * 0.3f);
        b = mix(b, b * 0.55f + 0.06f, edgeWear * 0.35f + grime * 0.3f);
        r = mix(r, 0.4f, chipped * 0.8f);
        g = mix(g, 0.4f, chipped * 0.8f);
        b = mix(b, 0.42f, chipped * 0.8f);
        r = mix(r, 0.58f, scratch * 0.7f);
        g = mix(g, 0.58f, scratch * 0.7f);
        b = mix(b, 0.6f, scratch * 0.7f);
        L.h[i] = 0.56f - chipped * 0.2f - scratch * 0.12f + wear * 0.04f;
        L.r[i] = r;
        L.g[i] = g;
        L.b[i] = b;
        L.rough[i] = clamp01(0.5f + grime * 0.2f + scratch * 0.2f);
        L.metal[i] = clamp01(0.15f + chipped * 0.7f + scratch * 0.6f);
    }

    private void paintDeck(Layers L, int i, float u, float v) {
        int seed = 409;
        float row = (float) Math.floor(v * 2f);
        float uu = u * 2f + (row % 2f) * 0.5f;
        float pu = fract(uu);
        float pv = fract(v * 2f);
        float dseam = Math.min(Math.min(pu, 1f - pu) * 0.5f, Math.min(pv, 1f - pv) * 0.5f);
        float seam = 1f - sstep(0f, 0.018f, dseam);
        // Raised diamond tread: 8x8 cells per tile, alternating offsets, rotated 45 degrees.
        float cx = fract(uu * 6f) - 0.5f;
        float cy = fract(v * 12f) - 0.5f;
        float rx = (cx + cy) * 0.70710678f;
        float ry = (cx - cy) * 0.70710678f;
        float diamond = 1f - sstep(0.0f, 0.16f, Math.abs(rx) + Math.abs(ry) * 2.4f);
        diamond *= 1f - sstep(0.05f, 0.16f, Math.abs(rx) * 2.4f + Math.abs(ry));
        float brushed = fbm(u, v, 24, 3, seed);
        float wear = n01(fbm(u, v, 5, 4, seed + 3));
        float rust = sstep(0.62f, 0.85f, wear) * n01(fbm(u, v, 16, 3, seed + 7));
        L.h[i] = 0.45f + (1f - seam) * 0.2f + diamond * 0.28f + brushed * 0.02f;
        float base = 0.34f + brushed * 0.03f;
        float r = base, g = base + 0.008f, b = base + 0.03f;
        float edge = sstep(0.5f, 0.9f, diamond) * 0.12f;
        r += edge;
        g += edge;
        b += edge;
        r = mix(r, 0.30f, rust * 0.5f);
        g = mix(g, 0.17f, rust * 0.5f);
        b = mix(b, 0.09f, rust * 0.5f);
        r = mix(r, 0.03f, seam * 0.9f);
        g = mix(g, 0.03f, seam * 0.9f);
        b = mix(b, 0.035f, seam * 0.9f);
        L.r[i] = r;
        L.g[i] = g;
        L.b[i] = b;
        L.rough[i] = clamp01(0.42f + brushed * 0.08f + rust * 0.35f + seam * 0.2f);
        L.metal[i] = clamp01(0.88f - rust * 0.55f - seam * 0.3f);
    }

    private void paintInterior(Layers L, int i, float u, float v) {
        int seed = 503;
        float row = (float) Math.floor(v * 2f);
        float uu = u * 2f + (row % 2f) * 0.5f;
        float pu = fract(uu);
        float pv = fract(v * 2f);
        float dseam = Math.min(Math.min(pu, 1f - pu) * 0.5f, Math.min(pv, 1f - pv) * 0.5f);
        float seam = 1f - sstep(0f, 0.014f, dseam);
        float bevel = sstep(0.012f, 0.05f, dseam);
        // Screws at panel corners.
        float sx = Math.min(pu, 1f - pu) - 0.06f;
        float sy = Math.min(pv, 1f - pv) - 0.08f;
        float screw = 1f - sstep(0.007f, 0.015f, (float) Math.sqrt(sx * sx + sy * sy));
        // Vent slats on alternating panels (rows), in the middle band.
        int panelHash = Noise.hash((int) Math.floor(uu), (int) row, seed);
        float vent = 0f;
        if ((panelHash & 3) == 1) {
            float band = 1f - sstep(0.06f, 0.1f, Math.abs(pv - 0.5f));
            float slat = sstep(0.35f, 0.5f, Math.abs(fract(pv * 22f) - 0.5f));
            vent = band * slat * (1f - sstep(0.3f, 0.36f, Math.abs(pu - 0.5f)));
        }
        float brushed = fbm(u, v, 26, 3, seed + 5);
        float grime = n01(fbm(u, v, 6, 4, seed + 9));
        L.h[i] = 0.55f + bevel * 0.2f + screw * 0.2f - seam * 0.45f - vent * 0.3f + brushed * 0.015f;
        float base = 0.56f + brushed * 0.03f;
        float r = base, g = base + 0.012f, b = base + 0.03f;
        // Subtle cool stripe along the panel bottom.
        float stripe = (1f - sstep(0.006f, 0.012f, Math.abs(pv - 0.16f))) * (1f - sstep(0.2f, 0.4f, Math.abs(pu - 0.5f) - 0.1f));
        r = mix(r, 0.15f, stripe * 0.6f);
        g = mix(g, 0.42f, stripe * 0.6f);
        b = mix(b, 0.55f, stripe * 0.6f);
        float dirt = clamp01(grime * 0.3f + seam * 0.4f + vent * 0.8f);
        r = mix(r, 0.09f, dirt * 0.7f);
        g = mix(g, 0.09f, dirt * 0.7f);
        b = mix(b, 0.10f, dirt * 0.7f);
        L.r[i] = r;
        L.g[i] = g;
        L.b[i] = b;
        L.rough[i] = clamp01(0.5f + grime * 0.15f + vent * 0.3f);
        L.metal[i] = clamp01(0.22f + screw * 0.6f);
    }

    private void paintSolar(Layers L, int i, float u, float v) {
        int seed = 601;
        float cu = fract(u * 4f);
        float cv = fract(v * 4f);
        float du = Math.min(cu, 1f - cu);
        float dv = Math.min(cv, 1f - cv);
        float gap = 1f - sstep(0.0f, 0.07f, Math.min(du, dv));
        float rounded = 1f - sstep(0.0f, 0.09f, (float) Math.sqrt(Math.max(0f, 0.1f - du) * Math.max(0f, 0.1f - du) + Math.max(0f, 0.1f - dv) * Math.max(0f, 0.1f - dv)));
        float cell = clamp01(1f - Math.max(gap, rounded));
        float busbar = 1f - sstep(0.012f, 0.022f, Math.min(Math.abs(cu - 0.33f), Math.abs(cu - 0.67f))) * 0f;
        float finger = 1f - sstep(0.008f, 0.016f, Math.abs(cv - 0.25f));
        finger = Math.max(finger, 1f - sstep(0.008f, 0.016f, Math.abs(cv - 0.75f)));
        float grid = Math.max(busbar, finger * 0.7f) * cell;
        float cellGrad = 0.75f + 0.25f * (1f - (float) Math.sqrt((cu - 0.5f) * (cu - 0.5f) + (cv - 0.5f) * (cv - 0.5f)) * 1.2f);
        float n = fbm(u, v, 16, 3, seed);
        L.h[i] = 0.5f + cell * 0.22f + grid * 0.05f + n * 0.01f;
        float cr = 0.035f * cellGrad + 0.03f, cg = 0.085f * cellGrad + 0.055f, cb = 0.24f * cellGrad + 0.13f;
        cr += n * 0.012f;
        cg += n * 0.018f;
        cb += n * 0.035f;
        float silver = 0.62f + n * 0.08f;
        float r = mix(0.14f, cr, cell);
        float g = mix(0.145f, cg, cell);
        float b = mix(0.16f, cb, cell);
        r = mix(r, silver, grid);
        g = mix(g, silver * 1.01f, grid);
        b = mix(b, silver * 1.05f, grid);
        L.r[i] = r;
        L.g[i] = g;
        L.b[i] = b;
        L.rough[i] = clamp01(0.14f + (1f - cell) * 0.4f + grid * 0.3f + n * 0.03f);
        L.metal[i] = clamp01(cell * 0.15f + grid * 0.85f);
    }

    private void paintConcrete(Layers L, int i, float u, float v) {
        int seed = 701;
        float row = (float) Math.floor(v * 2f);
        float uu = u * 2f + (row % 2f) * 0.5f;
        float pu = fract(uu);
        float pv = fract(v * 2f);
        float dseam = Math.min(Math.min(pu, 1f - pu) * 0.5f, Math.min(pv, 1f - pv) * 0.5f);
        float joint = 1f - sstep(0.0f, 0.022f, dseam);
        float bevel = sstep(0.01f, 0.035f, dseam);
        float big = fbm(u, v, 4, 5, seed);
        float fine = fbm(u, v, 40, 3, seed + 3);
        Noise.worley2(u * 5f, v * 5f, 5, seed + 5, worley);
        float crackField = worley.f2 - worley.f1;
        float cracks = (1f - sstep(0.0f, 0.035f, crackField)) * sstep(0.35f, 0.65f, n01(fbm(u, v, 3, 3, seed + 9)));
        float stain = sstep(0.45f, 0.85f, n01(fbm(u, v, 6, 4, seed + 11)));
        float speck = n01(fbm(u, v, 64, 2, seed + 13));
        L.h[i] = 0.52f + bevel * 0.2f + big * 0.08f + fine * 0.05f - joint * 0.45f - cracks * 0.2f;
        float base = 0.43f + big * 0.08f + (speck - 0.5f) * 0.08f;
        float r = base + 0.015f, g = base + 0.008f, b = base - 0.01f;
        r = mix(r, 0.22f, stain * 0.4f);
        g = mix(g, 0.2f, stain * 0.4f);
        b = mix(b, 0.17f, stain * 0.4f);
        r = mix(r, 0.06f, Math.max(joint, cracks) * 0.85f);
        g = mix(g, 0.06f, Math.max(joint, cracks) * 0.85f);
        b = mix(b, 0.06f, Math.max(joint, cracks) * 0.85f);
        L.r[i] = r;
        L.g[i] = g;
        L.b[i] = b;
        L.rough[i] = clamp01(0.82f + fine * 0.1f - stain * 0.15f);
        L.metal[i] = 0.02f;
    }

    private void paintBasalt(Layers L, int i, float u, float v) {
        int seed = 809;
        float warp = fbm(u, v, 4, 4, seed);
        float ridge = Noise.fbm2Tiled(u + warp * 0.06f, v + warp * 0.04f, 5, 5, 0.55f, seed + 3) * 0.5f + 0.5f;
        float ridged = 1f - Math.abs(fbm(u, v, 7, 4, seed + 5));
        Noise.worley2(u * 6f + warp * 0.4f, v * 6f + warp * 0.3f, 6, seed + 7, worley);
        float cracks = 1f - sstep(0.0f, 0.05f, worley.f2 - worley.f1);
        float detail = fbm(u, v, 48, 3, seed + 11);
        float strata = 0.5f + 0.5f * (float) Math.sin((v * 4f + warp * 0.6f) * 6.2831853f);
        L.h[i] = 0.42f + ridge * 0.28f + ridged * 0.22f + detail * 0.05f - cracks * 0.24f + strata * 0.04f;
        float base = 0.115f + ridge * 0.075f + detail * 0.03f + strata * 0.022f;
        float r = base + 0.004f, g = base + 0.012f, b = base + 0.03f;
        // Lighter mineral veins and dark cracks.
        float vein = sstep(0.7f, 0.9f, ridged) * 0.55f;
        r = mix(r, 0.32f, vein * 0.45f);
        g = mix(g, 0.28f, vein * 0.45f);
        b = mix(b, 0.22f, vein * 0.45f);
        r = mix(r, 0.015f, cracks * 0.9f);
        g = mix(g, 0.016f, cracks * 0.9f);
        b = mix(b, 0.02f, cracks * 0.9f);
        L.r[i] = r;
        L.g[i] = g;
        L.b[i] = b;
        L.rough[i] = clamp01(0.78f + detail * 0.08f - vein * 0.2f);
        L.metal[i] = clamp01(0.04f + vein * 0.25f);
    }

    private void paintRegolith(Layers L, int i, float u, float v) {
        int seed = 907;
        float warp = fbm(u, v, 4, 3, seed);
        // Both wave counts must be integers so the ripples wrap seamlessly across the tile's V edge
        // (the previous v * 1.5 term flipped sign at the wrap, producing visible ground grid seams).
        float ripple = 0.5f + 0.5f * (float) Math.sin((u * 6f + warp * 1.6f + v * 5f) * 6.2831853f);
        ripple *= ripple;
        float dunes = fbm(u, v, 4, 4, seed + 3) * 0.5f + 0.5f;
        float grit = fbm(u, v, 64, 3, seed + 5);
        Noise.worley2(u * 18f, v * 18f, 18, seed + 7, worley);
        float pebble = (1f - sstep(0.04f, 0.12f, worley.f1)) * sstep(0.68f, 0.86f, worley.cellHash);
        Noise.worley2(u * 5f, v * 5f, 5, seed + 9, worley);
        float rock = (1f - sstep(0.08f, 0.2f, worley.f1)) * sstep(0.6f, 0.85f, worley.cellHash);
        float h = 0.5f + dunes * 0.14f + ripple * 0.02f + grit * 0.035f + pebble * 0.1f + rock * 0.24f;
        L.h[i] = h;
        float base = 0.4f + dunes * 0.1f + grit * 0.04f;
        float r = base + 0.12f + ripple * 0.02f;
        float g = base + 0.065f + ripple * 0.015f;
        float b = base + 0.005f;
        r = mix(r, 0.28f, pebble * 0.6f);
        g = mix(g, 0.25f, pebble * 0.6f);
        b = mix(b, 0.23f, pebble * 0.6f);
        r = mix(r, 0.33f, rock * 0.8f);
        g = mix(g, 0.25f, rock * 0.8f);
        b = mix(b, 0.17f, rock * 0.8f);
        L.r[i] = r;
        L.g[i] = g;
        L.b[i] = b;
        L.rough[i] = clamp01(0.9f - grit * 0.06f - pebble * 0.2f);
        L.metal[i] = 0.02f + rock * 0.1f;
    }

    private void paintAlienGrass(Layers L, int i, float u, float v) {
        int seed = 1013;
        float clump = n01(fbm(u, v, 8, 4, seed));
        Noise.worley2(u * 14f, v * 14f, 14, seed + 3, worley);
        float tuft = 1f - sstep(0.1f, 0.55f, worley.f1);
        float blades = n01(fbm(u * 4f, v * 4f, 48, 2, seed + 5));
        float dry = sstep(0.55f, 0.8f, n01(fbm(u, v, 5, 4, seed + 7)));
        float pebble = sstep(0.82f, 0.9f, n01(fbm(u, v, 36, 2, seed + 9)));
        L.h[i] = 0.35f + clump * 0.2f + tuft * 0.3f + blades * 0.12f;
        float gr = 0.17f + clump * 0.1f + blades * 0.08f;
        float gg = 0.25f + clump * 0.12f + blades * 0.1f;
        float gb = 0.10f + clump * 0.05f + blades * 0.06f;
        // Teal alien tint in some clumps.
        float teal = sstep(0.5f, 0.8f, n01(fbm(u, v, 6, 3, seed + 11)));
        gr = mix(gr, gr * 0.55f, teal);
        gg = mix(gg, gg * 1.05f + 0.03f, teal);
        gb = mix(gb, gb + 0.1f, teal);
        // Dry yellow patches.
        gr = mix(gr, 0.4f, dry * 0.55f);
        gg = mix(gg, 0.33f, dry * 0.5f);
        gb = mix(gb, 0.12f, dry * 0.4f);
        gr = mix(gr, 0.3f, pebble * 0.7f);
        gg = mix(gg, 0.27f, pebble * 0.7f);
        gb = mix(gb, 0.23f, pebble * 0.7f);
        L.r[i] = gr;
        L.g[i] = gg;
        L.b[i] = gb;
        L.rough[i] = clamp01(0.82f + blades * 0.08f - teal * 0.06f);
        L.metal[i] = 0.0f;
    }

    private void paintCobaltOre(Layers L, int i, float u, float v) {
        int seed = 1103;
        float big = fbm(u, v, 4, 5, seed) * 0.5f + 0.5f;
        float detail = fbm(u, v, 40, 3, seed + 3);
        float warp = fbm(u, v, 5, 3, seed + 5);
        Noise.worley2(u * 5f + warp * 0.35f, v * 5f + warp * 0.35f, 5, seed + 7, worley);
        float vein = 1f - sstep(0.0f, 0.075f, worley.f2 - worley.f1);
        float veinRegion = sstep(0.38f, 0.62f, n01(fbm(u, v, 3, 3, seed + 9)));
        float glow = clamp01(vein * veinRegion * (0.75f + 0.25f * n01(fbm(u * 2f, v * 2f, 20, 2, seed + 11))));
        float pulse = 0.7f + 0.3f * (float) Math.sin(glow * 9f + big * 4f);
        L.h[i] = 0.36f + big * 0.22f + detail * 0.07f + glow * 0.3f;
        float base = 0.1f + big * 0.07f + detail * 0.03f;
        float r = base + 0.005f, g = base + 0.01f, b = base + 0.025f;
        r = mix(r, 0.05f, glow * 0.6f);
        g = mix(g, 0.62f * pulse, glow * 0.9f);
        b = mix(b, 0.82f * pulse, glow * 0.9f);
        L.r[i] = r;
        L.g[i] = g;
        L.b[i] = b;
        L.emR[i] = 0.08f * glow * pulse;
        L.emG[i] = 0.72f * glow * pulse;
        L.emB[i] = 0.95f * glow * pulse;
        L.rough[i] = clamp01(0.76f + detail * 0.08f - glow * 0.55f);
        L.metal[i] = clamp01(0.05f + glow * 0.2f);
    }

    private void paintCrystal(Layers L, int i, float u, float v) {
        int seed = 1201;
        float warp = fbm(u, v, 4, 3, seed);
        Noise.worley2(u * 6f + warp * 0.25f, v * 6f + warp * 0.25f, 6, seed + 3, worley);
        float edge = 1f - sstep(0.0f, 0.08f, worley.f2 - worley.f1);
        float facet = sstep(0.1f, 0.9f, worley.f1);
        float streak = n01(fbm(u * 3f + v, v * 2f, 24, 3, seed + 5));
        L.h[i] = 0.32f + (1f - worley.f1) * 0.42f + edge * 0.18f + streak * 0.05f;
        float depth = clamp01(1f - worley.f1);
        float r = mix(0.04f, 0.22f, depth) + streak * 0.08f;
        float g = mix(0.28f, 0.72f, depth) + streak * 0.12f;
        float b = mix(0.55f, 0.9f, depth) + streak * 0.05f;
        r = mix(r, 0.65f, edge * 0.55f);
        g = mix(g, 0.95f, edge * 0.55f);
        b = mix(b, 1.0f, edge * 0.55f);
        L.r[i] = clamp01(r);
        L.g[i] = clamp01(g);
        L.b[i] = clamp01(b);
        L.rough[i] = clamp01(0.1f + facet * 0.14f + streak * 0.05f);
        L.metal[i] = 0.05f;
    }

    private void paintMonolith(Layers L, int i, float u, float v) {
        int seed = 1301;
        float big = fbm(u, v, 3, 4, seed);
        float fine = fbm(u, v, 48, 3, seed + 3);
        float scratch = sstep(0.88f, 0.96f, n01(fbm(u * 3f, v * 0.5f, 26, 2, seed + 5)));
        // Geometric rune bands: horizontal lines with vertical ticks, tiled every 1/3 of the tile.
        float bandCoord = fract(v * 3f);
        float band = 1f - sstep(0.03f, 0.055f, Math.abs(bandCoord - 0.5f));
        float cellU = fract(u * 8f);
        float tick = (1f - sstep(0.05f, 0.1f, Math.abs(cellU - 0.5f))) * (1f - sstep(0.1f, 0.14f, Math.abs(bandCoord - 0.5f)));
        float glyphBits = sstep(0.55f, 0.62f, n01(fbm(u * 4f, v * 4f, 8, 2, seed + 7)));
        float rune = clamp01(band * (0.55f + 0.45f * glyphBits) + tick * 0.9f);
        float pulse = 0.72f + 0.28f * (float) Math.sin(v * 18.85f + big * 3f);
        L.h[i] = 0.5f + big * 0.08f + fine * 0.02f - rune * 0.3f - scratch * 0.08f;
        float base = 0.022f + big * 0.012f + fine * 0.008f;
        L.r[i] = base;
        L.g[i] = base + 0.004f;
        L.b[i] = base + 0.012f;
        L.emR[i] = 0.06f * rune * pulse;
        L.emG[i] = 0.8f * rune * pulse;
        L.emB[i] = 1.0f * rune * pulse;
        L.rough[i] = clamp01(0.16f + fine * 0.06f + scratch * 0.3f + rune * 0.2f);
        L.metal[i] = clamp01(0.2f + rune * 0.1f);
    }

    private void paintAlienBark(Layers L, int i, float u, float v) {
        int seed = 1409;
        float warp = fbm(u, v, 4, 4, seed);
        float streak = n01(fbm(u * 6f + warp * 0.3f, v, 8, 5, seed + 3));
        float ridges = 1f - Math.abs(streak * 2f - 1f);
        float fine = fbm(u, v, 40, 3, seed + 5);
        float knots = sstep(0.82f, 0.93f, n01(fbm(u, v, 10, 3, seed + 7)));
        L.h[i] = 0.35f + ridges * 0.4f + fine * 0.06f + knots * 0.15f;
        float base = 0.12f + ridges * 0.14f + fine * 0.04f;
        float r = base + 0.03f, g = base + 0.045f, b = base + 0.02f;
        float lichen = sstep(0.55f, 0.8f, n01(fbm(u, v, 6, 3, seed + 9)));
        r = mix(r, r * 0.6f, lichen);
        g = mix(g, g * 1.15f + 0.02f, lichen);
        b = mix(b, b + 0.05f, lichen);
        L.r[i] = r;
        L.g[i] = g;
        L.b[i] = b;
        L.rough[i] = clamp01(0.85f + fine * 0.07f);
        L.metal[i] = 0.0f;
    }

    // ------------------------------------------------------------------ outputs

    private void writeOutputs(String name, Layers L, float normalStrength) throws IOException {
        int S = L.size;
        BufferedImage albedo = new BufferedImage(S, S, BufferedImage.TYPE_INT_RGB);
        BufferedImage normal = new BufferedImage(S, S, BufferedImage.TYPE_INT_RGB);
        BufferedImage mask = new BufferedImage(S, S, BufferedImage.TYPE_INT_ARGB);
        BufferedImage emissive = L.hasEmissive ? new BufferedImage(S, S, BufferedImage.TYPE_INT_RGB) : null;

        // Ambient occlusion from height vs. blurred height (wrap-around box blur, radius 5).
        float[] blurred = new float[S * S];
        int radius = 5;
        int window = radius * 2 + 1;
        float[] temp = new float[S * S];
        for (int y = 0; y < S; y++) {
            float sum = 0f;
            for (int dx = -radius; dx <= radius; dx++) {
                sum += L.h[y * S + Math.floorMod(dx, S)];
            }
            for (int x = 0; x < S; x++) {
                temp[y * S + x] = sum / window;
                sum += L.h[y * S + Math.floorMod(x + radius + 1, S)] - L.h[y * S + Math.floorMod(x - radius, S)];
            }
        }
        for (int x = 0; x < S; x++) {
            float sum = 0f;
            for (int dy = -radius; dy <= radius; dy++) {
                sum += temp[Math.floorMod(dy, S) * S + x];
            }
            for (int y = 0; y < S; y++) {
                blurred[y * S + x] = sum / window;
                sum += temp[Math.floorMod(y + radius + 1, S) * S + x] - temp[Math.floorMod(y - radius, S) * S + x];
            }
        }
        float aoStrength = name.equals("hull_panel") || name.equals("hull_dark") || name.equals("solar_cells") ? 2.2f : 3.4f;
        float slopeScale = normalStrength * (S / 512f) * 0.06f;
        for (int y = 0; y < S; y++) {
            int ym = Math.floorMod(y - 1, S);
            int yp = Math.floorMod(y + 1, S);
            // Row 0 is the top of the image: v grows upward, so dh/dv = (h[ym] - h[yp]) * 0.5 * S.
            for (int x = 0; x < S; x++) {
                int xm = Math.floorMod(x - 1, S);
                int xp = Math.floorMod(x + 1, S);
                int i = y * S + x;
                float dhdu = (L.h[y * S + xp] - L.h[y * S + xm]) * 0.5f * S;
                float dhdv = (L.h[ym * S + x] - L.h[yp * S + x]) * 0.5f * S;
                float nx = -dhdu * slopeScale;
                float ny = -dhdv * slopeScale;
                float nz = 1f;
                float inv = 1f / (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                nx *= inv;
                ny *= inv;
                nz *= inv;
                int nr = (int) (clamp01(nx * 0.5f + 0.5f) * 255f + 0.5f);
                int ng = (int) (clamp01(ny * 0.5f + 0.5f) * 255f + 0.5f);
                int nb = (int) (clamp01(nz * 0.5f + 0.5f) * 255f + 0.5f);
                normal.setRGB(x, y, (nr << 16) | (ng << 8) | nb);

                int ar = (int) (clamp01(L.r[i]) * 255f + 0.5f);
                int ag = (int) (clamp01(L.g[i]) * 255f + 0.5f);
                int ab = (int) (clamp01(L.b[i]) * 255f + 0.5f);
                albedo.setRGB(x, y, (ar << 16) | (ag << 8) | ab);

                float ao = clamp01(1f - (blurred[i] - L.h[i]) * aoStrength);
                int mr = (int) (clamp01(L.rough[i]) * 255f + 0.5f);
                int mg = (int) (clamp01(L.metal[i]) * 255f + 0.5f);
                int mb = (int) (clamp01(ao) * 255f + 0.5f);
                int ma = (int) (clamp01(L.h[i] * 0.5f + 0.25f) * 255f + 0.5f);
                mask.setRGB(x, y, (ma << 24) | (mr << 16) | (mg << 8) | mb);

                if (emissive != null) {
                    int er = (int) (clamp01(L.emR[i]) * 255f + 0.5f);
                    int eg = (int) (clamp01(L.emG[i]) * 255f + 0.5f);
                    int eb = (int) (clamp01(L.emB[i]) * 255f + 0.5f);
                    emissive.setRGB(x, y, (er << 16) | (eg << 8) | eb);
                }
            }
        }
        ImageIO.write(albedo, "png", texturesDir.resolve(name + "_albedo.png").toFile());
        ImageIO.write(normal, "png", texturesDir.resolve(name + "_normal.png").toFile());
        ImageIO.write(mask, "png", texturesDir.resolve(name + "_mask.png").toFile());
        if (emissive != null) {
            ImageIO.write(emissive, "png", texturesDir.resolve(name + "_emissive.png").toFile());
        }
    }
}
