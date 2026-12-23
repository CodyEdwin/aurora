package com.codyedwin.aurora.render;

import com.badlogic.gdx.math.Vector3;
import com.codyedwin.aurora.core.math.Easing;

/**
 * Lighting/sky/fog/post environment for the renderer. Sun elevation drives the whole palette
 * (night -> golden hour -> noon); derived colors are recomputed every frame in {@link #update}.
 */
public final class Environment {
    /** Sun elevation above the horizon in degrees (negative = below horizon). */
    public float sunElevationDeg = 9f;
    /** Sun azimuth in degrees: 0 = -Z, positive rotates toward +X. */
    public float sunAzimuthDeg = -28f;
    /** Peak sun intensity at midday (multiplier on the sun tint). */
    public float sunIntensity = 7.5f;
    public float envIntensity = 1.0f;
    public float cloudCoverage = 0.52f;
    public float cloudOpacity = 0.85f;
    public float cloudSpeed = 0.35f;
    public float cloudTime = 0f;
    public float fogDensity = 0.0022f;
    public float fogHeightFalloff = 0.05f;
    public float fogBaseHeight = 0.0f;
    public float fogSunScatter = 0.85f;
    public float fogMaxOpacity = 0.93f;
    public float exposureBiasEV = 0f;
    public float exposureKey = 0.16f;
    public float minExposure = 0.05f;
    public float maxExposure = 12f;
    public float adaptRate = 2.2f;
    public boolean autoExposure = true;
    public boolean clouds = true;
    /** Enables the gas giant + moon sky bodies (surface scenes). */
    public boolean skyBodies = true;
    /** When true the sky/fog use the orbit (space) palette; lighting stays driven by sunDir. */
    public boolean space = false;
    /** v0.8 destination atmosphere tint for space scenes (1,1,1 = Vesper default palette). */
    public float spaceTintR = 1f, spaceTintG = 1f, spaceTintB = 1f;
    /** v0.8 surface sky/fog tint for frontier biomes (1,1,1 = Vesper baseline). */
    public float surfaceSkyTintR = 1f, surfaceSkyTintG = 1f, surfaceSkyTintB = 1f;
    public float gasGiantAzimuthDeg = 24f;
    public float gasGiantElevationDeg = 17f;
    public float gasGiantRadius = 0.115f;

    // ---- derived (read by the renderer) ----
    public final Vector3 sunDir = new Vector3(0f, 1f, 0f);
    public final Vector3 sunDiscColor = new Vector3();
    public final Vector3 sunLightColor = new Vector3();
    public final Vector3 zenithColor = new Vector3();
    public final Vector3 horizonColor = new Vector3();
    public final Vector3 groundColor = new Vector3();
    public final Vector3 sunsetColor = new Vector3();
    public final Vector3 cloudLitColor = new Vector3();
    public final Vector3 cloudShadowColor = new Vector3();
    public final Vector3 fogColor = new Vector3();
    public final Vector3 fogSunColor = new Vector3();
    public final Vector3 gasGiantDir = new Vector3();
    public final Vector3 moonDir = new Vector3();
    public float starIntensity = 0f;
    public float dayFactor = 1f;
    public float fixedExposure = 1.0f;

    private final Vector3 tmp = new Vector3();

    /** Recomputes the sun direction and all palette colors; advances cloud time. */
    public void update(float dt) {
        if (!space) {
            cloudTime += dt * cloudSpeed;
        }
        double elev = Math.toRadians(sunElevationDeg);
        double azim = Math.toRadians(sunAzimuthDeg);
        sunDir.set((float) (Math.cos(elev) * Math.sin(azim)), (float) Math.sin(elev), (float) (-Math.cos(elev) * Math.cos(azim))).nor();
        gasGiantDir.set((float) (Math.cos(Math.toRadians(gasGiantElevationDeg)) * Math.sin(Math.toRadians(gasGiantAzimuthDeg))),
                (float) Math.sin(Math.toRadians(gasGiantElevationDeg)),
                (float) (-Math.cos(Math.toRadians(gasGiantElevationDeg)) * Math.cos(Math.toRadians(gasGiantAzimuthDeg)))).nor();
        moonDir.set(-0.62f, 0.42f, -0.66f).nor();
        if (space) {
            updateSpace();
            return;
        }
        float e = sunElevationDeg;
        dayFactor = Easing.smoothstep(-6f, 12f, e);
        float noon = Easing.smoothstep(4f, 32f, e);
        float dusk = Easing.clamp01(1f - Math.abs(e - 4f) / 13f);
        float night = 1f - Easing.smoothstep(-8f, 0.5f, e);
        // Base palette endpoints.
        float[] zenDay = {0.085f, 0.235f, 0.62f};
        float[] zenLow = {0.055f, 0.115f, 0.36f};
        float[] zenNight = {0.006f, 0.009f, 0.028f};
        float[] horDay = {0.56f, 0.72f, 0.93f};
        float[] horLow = {0.98f, 0.46f, 0.2f};
        float[] horNight = {0.022f, 0.032f, 0.07f};
        float[] sunNoon = {1.0f, 0.96f, 0.9f};
        float[] sunLow = {1.0f, 0.52f, 0.24f};
        float[] sunNight = {0.5f, 0.62f, 1.0f};
        for (int i = 0; i < 3; i++) {
            float zen = lerp3(lerp3(zenLow[i], zenDay[i], noon), zenNight[i], night);
            set(zenithColor, i, zen);
            set(horizonColor, i, lerp3(lerp3(horLow[i], horDay[i], noon), horNight[i], night));
            set(groundColor, i, get(horizonColor, i) * 0.22f + 0.012f * (1f - night));
            float tint = lerp3(lerp3(sunLow[i], sunNoon[i], noon), sunNight[i], night);
            set(sunDiscColor, i, tint * (sunIntensity * (1f - night * 0.93f) + 0.18f * night));
            set(sunLightColor, i, tint * (sunIntensity * (1f - night * 0.95f) + 0.35f * night));
            float duskCol = i == 0 ? 1.0f : i == 1 ? 0.36f : 0.11f;
            set(sunsetColor, i, duskCol * dusk * 1.15f);
            float litDay = i == 0 ? 1.0f : i == 1 ? 0.97f : 0.93f;
            float litLow = i == 0 ? 1.0f : i == 1 ? 0.68f : 0.5f;
            float lit = lerp3(litLow, litDay, noon) * (0.65f + 0.55f * noon + 0.25f * dusk);
            set(cloudLitColor, i, lerp3(lit * 0.78f, 0.02f, night));
            float shadeDay = i == 0 ? 0.4f : i == 1 ? 0.47f : 0.58f;
            float shadeLow = i == 0 ? 0.24f : i == 1 ? 0.22f : 0.3f;
            set(cloudShadowColor, i, lerp3(lerp3(shadeLow, shadeDay, noon), 0.006f, night));
        }
        fogColor.set(horizonColor).scl(0.72f).lerp(zenithColor, 0.25f);
        fogSunColor.set(sunDiscColor).lerp(sunsetColor, 0.45f).scl(0.55f);
        if (surfaceSkyTintR != 1f || surfaceSkyTintG != 1f || surfaceSkyTintB != 1f) {
            zenithColor.scl(surfaceSkyTintR, surfaceSkyTintG, surfaceSkyTintB);
            horizonColor.scl(surfaceSkyTintR, surfaceSkyTintG, surfaceSkyTintB);
            groundColor.scl(surfaceSkyTintR, surfaceSkyTintG, surfaceSkyTintB);
            fogColor.scl(surfaceSkyTintR, surfaceSkyTintG, surfaceSkyTintB);
            fogSunColor.scl(surfaceSkyTintR, surfaceSkyTintG, surfaceSkyTintB);
            sunLightColor.scl(0.85f + 0.15f * surfaceSkyTintR, 0.85f + 0.15f * surfaceSkyTintG, 0.85f + 0.15f * surfaceSkyTintB);
        }
        starIntensity = Easing.clamp01((0.6f - e) / 10f) * 1.3f;
        // Fixed exposure used when auto exposure is disabled: calibrated around golden hour.
        fixedExposure = (float) Math.pow(2.0, exposureBiasEV) * 0.62f;
    }

    private void updateSpace() {
        // Deep-space palette: near-black zenith, faint nebula haze, bright star field.
        zenithColor.set(0.005f, 0.008f, 0.018f);
        horizonColor.set(0.016f, 0.024f, 0.046f);
        // Faint galactic glow below the horizon so the lower sky is deep navy rather than pure black.
        groundColor.set(0.005f, 0.008f, 0.016f);
        sunsetColor.set(0f, 0f, 0f);
        cloudLitColor.set(0f, 0f, 0f);
        cloudShadowColor.set(0f, 0f, 0f);
        fogColor.set(0.01f, 0.014f, 0.028f);
        fogSunColor.set(0.02f, 0.03f, 0.05f);
        if (spaceTintR != 1f || spaceTintG != 1f || spaceTintB != 1f) {
            zenithColor.scl(spaceTintR, spaceTintG, spaceTintB);
            horizonColor.scl(spaceTintR, spaceTintG, spaceTintB);
            groundColor.scl(spaceTintR, spaceTintG, spaceTintB);
            fogColor.scl(spaceTintR, spaceTintG, spaceTintB);
            fogSunColor.scl(spaceTintR, spaceTintG, spaceTintB);
        }
        starIntensity = 1.6f;
        dayFactor = 1f;
        sunDiscColor.set(1.0f, 0.94f, 0.86f).scl(sunIntensity);
        sunLightColor.set(1.0f, 0.95f, 0.88f).scl(sunIntensity);
        fixedExposure = (float) Math.pow(2.0, exposureBiasEV) * 1.0f;
    }

    private static float lerp3(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static void set(Vector3 v, int i, float value) {
        if (i == 0) v.x = value; else if (i == 1) v.y = value; else v.z = value;
    }

    private static float get(Vector3 v, int i) {
        return i == 0 ? v.x : i == 1 ? v.y : v.z;
    }
}
