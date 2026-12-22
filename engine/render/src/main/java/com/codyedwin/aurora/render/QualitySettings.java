package com.codyedwin.aurora.render;

/** Quality presets and per-feature toggles for the renderer. */
public final class QualitySettings {
    public enum Preset {
        LOW, MEDIUM, HIGH, ULTRA
    }

    public Preset preset = Preset.HIGH;
    /** Internal render resolution relative to the back buffer. */
    public float renderScale = 1.0f;
    public boolean shadows = true;
    public int shadowResolution = 1536;
    public int shadowCascades = 4;
    public float shadowDistance = 160f;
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
            case LOW -> {
                q.renderScale = 0.7f;
                q.shadows = true;
                q.shadowResolution = 1024;
                q.shadowCascades = 2;
                q.shadowDistance = 90f;
                q.ssao = false;
                q.sunShafts = false;
                q.fxaa = true;
                q.bloom = true;
                q.autoExposure = true;
                q.maxPointLights = 12;
                q.maxSpotLights = 4;
                q.sharpening = true;
            }
            case MEDIUM -> {
                q.renderScale = 0.85f;
                q.shadowResolution = 1024;
                q.shadowCascades = 3;
                q.shadowDistance = 120f;
                q.ssao = true;
                q.sunShafts = false;
                q.maxPointLights = 16;
                q.maxSpotLights = 8;
                q.sharpening = true;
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
                q.sharpening = true;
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
