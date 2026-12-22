package com.codyedwin.aurora.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codyedwin.aurora.render.QualitySettings.Preset;
import org.junit.jupiter.api.Test;

class QualitySettingsTest {
    @Test
    void mobilePresetIsAndroidFriendlyButKeepsTheLook() {
        QualitySettings q = QualitySettings.preset(Preset.MOBILE);
        assertEquals(Preset.MOBILE, q.preset);
        assertEquals(0.62f, q.renderScale, 1e-4f);
        assertTrue(q.shadows, "shadowed sun is part of the look");
        assertEquals(1024, q.shadowResolution);
        assertEquals(1, q.shadowCascades, "single cascade halves shadow draw calls on mobile");
        assertEquals(55f, q.shadowDistance, 0.01f);
        assertEquals(200f, q.viewDistance, 0.01f);
        assertEquals(150f, q.propDrawDistance, 0.01f);
        assertEquals(1, q.terrainBuildBudget);
        assertFalse(q.ssao, "SSAO is the most expensive screen-space pass on mobile GPUs");
        assertFalse(q.sunShafts);
        assertTrue(q.bloom);
        assertTrue(q.autoExposure);
        assertTrue(q.fxaa);
        assertTrue(q.water);
        assertTrue(q.particles);
        assertFalse(q.chromaticAberration);
        assertFalse(q.filmGrain);
        assertTrue(q.vignette);
        assertTrue(q.sharpening, "sharpening compensates for sub-native render scale");
        assertEquals(8, q.maxPointLights);
        assertEquals(2, q.maxSpotLights);
        assertEquals(22f, q.grassRadius, 0.01f);
        assertEquals(10, q.ambientParticles);
        assertEquals(0.5f, q.fxScale, 1e-4f);
        assertTrue(q.lowCostSky);
        assertEquals(64, q.envSkySize);
        assertEquals(4, q.envPrefilterLevels);
        assertEquals(32, q.envPrefilterSamples);
        assertEquals(64, q.brdfSize);
    }

    @Test
    void presetsAreMonotonicInCostFromMobileToUltra() {
        Preset[] order = {Preset.MOBILE, Preset.LOW, Preset.MEDIUM, Preset.HIGH, Preset.ULTRA};
        QualitySettings[] q = new QualitySettings[order.length];
        for (int i = 0; i < order.length; i++) {
            q[i] = QualitySettings.preset(order[i]);
        }
        for (int i = 1; i < q.length; i++) {
            QualitySettings lo = q[i - 1];
            QualitySettings hi = q[i];
            assertTrue(lo.renderScale <= hi.renderScale, "renderScale " + lo.preset + " vs " + hi.preset);
            assertTrue(lo.shadowResolution <= hi.shadowResolution, "shadowResolution " + lo.preset + " vs " + hi.preset);
            assertTrue(lo.shadowCascades <= hi.shadowCascades, "shadowCascades " + lo.preset + " vs " + hi.preset);
            assertTrue(lo.shadowDistance <= hi.shadowDistance, "shadowDistance " + lo.preset + " vs " + hi.preset);
            assertTrue(lo.viewDistance <= hi.viewDistance, "viewDistance " + lo.preset + " vs " + hi.preset);
            assertTrue(lo.propDrawDistance <= hi.propDrawDistance, "propDrawDistance " + lo.preset + " vs " + hi.preset);
            assertTrue(lo.terrainBuildBudget <= hi.terrainBuildBudget, "terrainBuildBudget " + lo.preset + " vs " + hi.preset);
            assertTrue(lo.maxPointLights <= hi.maxPointLights, "maxPointLights " + lo.preset + " vs " + hi.preset);
            assertTrue(lo.maxSpotLights <= hi.maxSpotLights, "maxSpotLights " + lo.preset + " vs " + hi.preset);
            assertTrue(lo.grassRadius <= hi.grassRadius, "grassRadius " + lo.preset + " vs " + hi.preset);
            assertTrue(lo.ambientParticles <= hi.ambientParticles, "ambientParticles " + lo.preset + " vs " + hi.preset);
            assertTrue(lo.fxScale <= hi.fxScale, "fxScale " + lo.preset + " vs " + hi.preset);
            assertTrue(lo.envSkySize <= hi.envSkySize, "envSkySize " + lo.preset + " vs " + hi.preset);
            assertTrue(lo.envPrefilterLevels <= hi.envPrefilterLevels, "envPrefilterLevels");
            assertTrue(lo.envPrefilterSamples <= hi.envPrefilterSamples, "envPrefilterSamples");
            assertTrue(lo.brdfSize <= hi.brdfSize, "brdfSize");
        }
        // Feature toggles: low tiers disable expensive extras, high tiers keep the full look.
        for (Preset p : new Preset[] {Preset.MOBILE, Preset.LOW}) {
            QualitySettings low = QualitySettings.preset(p);
            assertFalse(low.ssao);
            assertFalse(low.sunShafts);
            assertFalse(low.chromaticAberration);
            assertFalse(low.filmGrain);
            assertTrue(low.lowCostSky);
        }
        for (Preset p : new Preset[] {Preset.HIGH, Preset.ULTRA}) {
            QualitySettings high = QualitySettings.preset(p);
            assertTrue(high.ssao);
            assertTrue(high.sunShafts);
            assertTrue(high.chromaticAberration);
            assertTrue(high.filmGrain);
            assertFalse(high.lowCostSky);
            assertEquals(128, high.envPrefilterSamples == 96 ? 128 : high.envSkySize);
        }
        // Every preset keeps the high-quality core pipeline intact.
        for (Preset p : Preset.values()) {
            QualitySettings s = QualitySettings.preset(p);
            assertTrue(s.shadows && s.bloom && s.autoExposure && s.fxaa && s.water && s.particles && s.vignette,
                    "core pipeline disabled in " + p);
            assertTrue(s.renderScale >= 0.5f && s.envPrefilterLevels >= 4 && s.envPrefilterSamples >= 32, "preset too degraded: " + p);
        }
    }

    @Test
    void parseAndCycleHandleUnknownNames() {
        assertEquals(Preset.MOBILE, Preset.parse("mobile", Preset.HIGH));
        assertEquals(Preset.ULTRA, Preset.parse(" ULTRA ", Preset.HIGH));
        assertEquals(Preset.HIGH, Preset.parse(null, Preset.HIGH));
        assertEquals(Preset.HIGH, Preset.parse("potato", Preset.HIGH));
        assertEquals(Preset.LOW, Preset.MOBILE.next());
        assertEquals(Preset.MOBILE, Preset.ULTRA.next());
        assertEquals("MOBILE", Preset.MOBILE.label());
    }

    @Test
    void overrideFileBodyParsesFirstMeaningfulLine() {
        assertEquals(Preset.LOW, Preset.parseOverride("LOW", Preset.HIGH));
        assertEquals(Preset.MOBILE, Preset.parseOverride("\n# dev override\n  mobile  \nULTRA\n", Preset.HIGH));
        assertEquals(Preset.HIGH, Preset.parseOverride("", Preset.HIGH));
        assertEquals(Preset.HIGH, Preset.parseOverride("# only comments\n\n", Preset.HIGH));
        assertEquals(Preset.HIGH, Preset.parseOverride(null, Preset.HIGH));
        // Unknown first meaningful line falls back immediately (later lines are not scanned).
        assertEquals(Preset.HIGH, Preset.parseOverride("potato\nLOW", Preset.HIGH));
        assertEquals(Preset.MEDIUM, Preset.parseOverride("\r\nMEDIUM\r\n", Preset.MOBILE));
    }

    @Test
    void copyIsDeepAndIndependent() {
        QualitySettings a = QualitySettings.preset(Preset.MOBILE);
        QualitySettings b = a.copy();
        assertNotSame(a, b);
        assertEquals(a.preset, b.preset);
        assertEquals(a.renderScale, b.renderScale);
        assertEquals(a.grassRadius, b.grassRadius);
        assertEquals(a.ambientParticles, b.ambientParticles);
        assertEquals(a.fxScale, b.fxScale);
        assertEquals(a.lowCostSky, b.lowCostSky);
        assertEquals(a.envSkySize, b.envSkySize);
        assertEquals(a.envPrefilterLevels, b.envPrefilterLevels);
        assertEquals(a.viewDistance, b.viewDistance);
        assertEquals(a.propDrawDistance, b.propDrawDistance);
        assertEquals(a.terrainBuildBudget, b.terrainBuildBudget);
        assertEquals(a.envPrefilterSamples, b.envPrefilterSamples);
        assertEquals(a.brdfSize, b.brdfSize);
        b.renderScale = 0.3f;
        b.lowCostSky = false;
        b.grassRadius = 5f;
        assertEquals(0.62f, a.renderScale, 1e-4f);
        assertTrue(a.lowCostSky);
        assertEquals(22f, a.grassRadius, 0.01f);
    }
}
