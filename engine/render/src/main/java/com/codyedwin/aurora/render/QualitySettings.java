package com.codyedwin.aurora.render;

/**
 * Quality presets and per-feature toggles for the renderer.
 *
 * <p>Presets are ordered from cheapest to most expensive: {@code MOBILE < LOW < MEDIUM < HIGH < ULTRA}.
 * {@link #MOBILE} is the Android default and trades resolution, shadow cascades, light count, SSAO,
 * sun shafts, post effects and environment bake size for frame rate while keeping the PBR look
 * (shadowed sun, bloom, ACES, IBL, grass, particles, water). The adaptive resolution governor can
 * lower the effective render scale below {@link #renderScale} but never above it.
 */
public final class QualitySettings {
    public enum Preset {
        MOBILE, LOW, MEDIUM, HIGH, ULTRA;

        /** Display label used by the pause menu and CLI flags. */
        public String label() {
            return name();
        }

        /** Next preset in the cycle (wraps from ULTRA back to MOBILE). */
        public Preset next() {
            Preset[] all = values();
            return all[(ordinal() + 1) % all.length];
        }

        /** Parses a preset name case-insensitively; returns {@code fallback} for unknown/null input. */
        public static Preset parse(String text, Preset fallback) {
            if (text == null) {
                return fallback;
            }
            for (Preset p : values()) {
                if (p.name().equalsIgnoreCase(text.trim())) {
                    return p;
                }
            }
            return fallback;
        }

        /**
         * Parses a developer override file body: the first non-empty line that does not start with
         * {@code #} is treated as a preset name. Returns {@code fallback} when no valid preset is
         * present (missing file, comments only, unknown name).
         */
        public static Preset parseOverride(String fileBody, Preset fallback) {
            if (fileBody == null) {
                return fallback;
            }
            for (String line : fileBody.split("\\R")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                // Only the first meaningful line counts; an invalid name falls back.
                for (Preset p : values()) {
                    if (p.name().equalsIgnoreCase(trimmed)) {
                        return p;
                    }
                }
                return fallback;
            }
            return fallback;
        }
    }

    public Preset preset = Preset.HIGH;
    // ---- Core resolution / shadows ----
    /** Internal render resolution relative to the back buffer. Dynamic scaling only reduces from here. */
    public float renderScale = 1.0f;
    public boolean shadows = true;
    public int shadowResolution = 1536;
    public int shadowCascades = 4;
    public float shadowDistance = 160f;
    /** Terrain streaming view distance in meters. */
    public float viewDistance = 345f;
    /** Static prop submission distance in meters (models with no instance closer are skipped). */
    public float propDrawDistance = 1000f;
    /** Maximum terrain chunk meshes built per frame (nearest chunks first). */
    public int terrainBuildBudget = 3;
    // ---- Screen-space features ----
    public boolean ssao = true;
    public boolean bloom = true;
    public boolean autoExposure = true;
    public boolean fxaa = true;
    public boolean sunShafts = true;
    public boolean water = true;
    public boolean particles = true;
    public boolean chromaticAberration = true;
    public boolean filmGrain = true;
    public boolean vignette = true;
    public boolean sharpening = false;
    public boolean dynamicShadows = true;
    public int maxPointLights = 24;
    public int maxSpotLights = 12;

    // ---- World density and gameplay FX budgets ----
    /** Grass scatter radius around the camera in meters. */
    public float grassRadius = 38f;
    /** Number of drifting dust motes spawned around the camera. */
    public int ambientParticles = 48;
    /** Multiplier for event-driven FX particle counts (muzzle sparks, explosions, tracers). */
    public float fxScale = 1.0f;

    // ---- Sky / IBL bake cost ----
    /** When true the analytic sky uses cheaper cloud/star/gas-giant paths (single fbm octave chain). */
    public boolean lowCostSky = false;
    /** Cubemap face size for the baked sky (sky + prefiltered specular chain). */
    public int envSkySize = 128;
    /** Number of roughness mips generated in the prefiltered specular cubemap (2..6). */
    public int envPrefilterLevels = 6;
    /** GGX importance samples per prefilter texel (fewer = faster IBL bakes on mobile). */
    public int envPrefilterSamples = 64;
    /** BRDF integration LUT edge size. */
    public int brdfSize = 128;

    // Post look tuning.
    public float bloomIntensity = 0.055f;
    public float bloomThreshold = 1.15f;
    public float bloomKnee = 0.6f;
    public float shaftsIntensity = 0.35f;
    public float saturation = 1.12f;
    public float contrast = 1.09f;
    public float temperature = 0.1f;
    public float tint = 0.0f;
    public float vignetteStrength = 0.32f;
    public float grainStrength = 0.022f;
    public float chromaticAberrationStrength = 0.012f;
    public float sharpenStrength = 0.22f;

    public static QualitySettings preset(Preset preset) {
        QualitySettings q = new QualitySettings();
        q.preset = preset;
        switch (preset) {
            case MOBILE -> {
                // Android default: resolution scaling, 1 short shadow cascade (halves shadow-pass
                // draw calls on mobile), shorter terrain/prop draw distances, no SSAO/shafts,
                // reduced light/grass/FX budgets and a compact low-cost IBL bake.
                q.renderScale = 0.62f;
                q.shadows = true;
                q.shadowResolution = 1024;
                q.shadowCascades = 1;
                q.shadowDistance = 55f;
                q.viewDistance = 200f;
                q.propDrawDistance = 150f;
                q.terrainBuildBudget = 1;
                q.ssao = false;
                q.sunShafts = false;
                q.bloom = true;
                q.autoExposure = true;
                q.fxaa = true;
                q.water = true;
                q.particles = true;
                q.chromaticAberration = false;
                q.filmGrain = false;
                q.vignette = true;
                q.sharpening = true;
                q.maxPointLights = 8;
                q.maxSpotLights = 2;
                q.grassRadius = 22f;
                q.ambientParticles = 10;
                q.fxScale = 0.5f;
                q.lowCostSky = true;
                q.envSkySize = 64;
                q.envPrefilterLevels = 4;
                q.envPrefilterSamples = 32;
                q.brdfSize = 64;
            }
            case LOW -> {
                q.renderScale = 0.7f;
                q.shadows = true;
                q.shadowResolution = 1024;
                q.shadowCascades = 2;
                q.shadowDistance = 90f;
                q.viewDistance = 250f;
                q.propDrawDistance = 200f;
                q.terrainBuildBudget = 1;
                q.ssao = false;
                q.sunShafts = false;
                q.fxaa = true;
                q.bloom = true;
                q.autoExposure = true;
                q.chromaticAberration = false;
                q.filmGrain = false;
                q.sharpening = true;
                q.maxPointLights = 12;
                q.maxSpotLights = 4;
                q.grassRadius = 26f;
                q.ambientParticles = 16;
                q.fxScale = 0.65f;
                q.lowCostSky = true;
                q.envSkySize = 64;
                q.envPrefilterLevels = 4;
                q.envPrefilterSamples = 32;
                q.brdfSize = 64;
            }
            case MEDIUM -> {
                q.renderScale = 0.85f;
                q.shadowResolution = 1024;
                q.shadowCascades = 3;
                q.shadowDistance = 120f;
                q.viewDistance = 300f;
                q.propDrawDistance = 450f;
                q.terrainBuildBudget = 2;
                q.ssao = true;
                q.sunShafts = false;
                q.maxPointLights = 16;
                q.maxSpotLights = 8;
                q.sharpening = true;
                q.grassRadius = 32f;
                q.ambientParticles = 32;
                q.fxScale = 0.85f;
                q.envSkySize = 96;
                q.envPrefilterLevels = 5;
                q.envPrefilterSamples = 48;
                q.brdfSize = 128;
            }
            case HIGH -> {
                q.renderScale = 1.0f;
                q.shadowResolution = 1536;
                q.shadowCascades = 4;
                q.shadowDistance = 160f;
            }
            case ULTRA -> {
                q.renderScale = 1.0f;
                q.shadowResolution = 2048;
                q.shadowCascades = 4;
                q.shadowDistance = 190f;
                q.propDrawDistance = 1200f;
                q.sharpening = true;
                q.grassRadius = 46f;
                q.ambientParticles = 64;
                q.fxScale = 1.25f;
                q.envPrefilterSamples = 96;
            }
            default -> {
            }
        }
        return q;
    }

    public QualitySettings copy() {
        QualitySettings q = new QualitySettings();
        q.preset = preset;
        q.renderScale = renderScale;
        q.shadows = shadows;
        q.shadowResolution = shadowResolution;
        q.shadowCascades = shadowCascades;
        q.shadowDistance = shadowDistance;
        q.viewDistance = viewDistance;
        q.propDrawDistance = propDrawDistance;
        q.terrainBuildBudget = terrainBuildBudget;
        q.ssao = ssao;
        q.bloom = bloom;
        q.autoExposure = autoExposure;
        q.fxaa = fxaa;
        q.sunShafts = sunShafts;
        q.water = water;
        q.particles = particles;
        q.chromaticAberration = chromaticAberration;
        q.filmGrain = filmGrain;
        q.vignette = vignette;
        q.sharpening = sharpening;
        q.dynamicShadows = dynamicShadows;
        q.maxPointLights = maxPointLights;
        q.maxSpotLights = maxSpotLights;
        q.grassRadius = grassRadius;
        q.ambientParticles = ambientParticles;
        q.fxScale = fxScale;
        q.lowCostSky = lowCostSky;
        q.envSkySize = envSkySize;
        q.envPrefilterLevels = envPrefilterLevels;
        q.envPrefilterSamples = envPrefilterSamples;
        q.brdfSize = brdfSize;
        q.bloomIntensity = bloomIntensity;
        q.bloomThreshold = bloomThreshold;
        q.bloomKnee = bloomKnee;
        q.shaftsIntensity = shaftsIntensity;
        q.saturation = saturation;
        q.contrast = contrast;
        q.temperature = temperature;
        q.tint = tint;
        q.vignetteStrength = vignetteStrength;
        q.grainStrength = grainStrength;
        q.chromaticAberrationStrength = chromaticAberrationStrength;
        q.sharpenStrength = sharpenStrength;
        return q;
    }
}
