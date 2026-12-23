package com.codyedwin.aurora.sandbox;

import com.codyedwin.aurora.core.math.Rng;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * One seeded world (planet or moon) in the Procedural Frontier universe. Profiles are pure data:
 * biome/atmosphere/hazard, gravity/temperature, palette (terrain / accent / sky / ocean), raw
 * resource bias and scan/survey copy. {@link #gatherNodes()} deterministically derives the hand
 * gathering nodes placed on the outpost apron of that world (Vesper keeps its authored v0.5 ring).
 */
public final class Planet {
    public enum Kind { PLANET, MOON }

    public enum Biome {
        TEMPERATE("Temperate"), DESERT("Arid"), FROST("Frozen"), VOLCANIC("Volcanic"),
        TOXIC("Toxic"), OCEANIC("Oceanic"), CRYSTAL("Crystalline"), BARREN("Barren");

        public final String label;

        Biome(String label) {
            this.label = label;
        }
    }

    public enum Atmosphere {
        BREATHABLE("Breathable"), THIN("Thin"), CARBON("Carbon dioxide"), NITROGEN("Nitrogen"),
        METHANE("Methane"), CORROSIVE("Corrosive"), NONE("Vacuum");

        public final String label;

        Atmosphere(String label) {
            this.label = label;
        }
    }

    public enum Hazard {
        NONE("No hazard", 0f), RADIATION("Radiation belts", 0.35f), EXTREME_COLD("Extreme cold", 0.30f),
        EXTREME_HEAT("Extreme heat", 0.35f), TOXIC_DUST("Toxic dust", 0.30f), ACID_RAIN("Acid rain", 0.28f),
        ION_STORM("Ion storms", 0.25f);

        public final String label;
        /** Fraction of surface yield lost to environmental hazard (0 for safe worlds). */
        public final float severity;

        Hazard(String label, float severity) {
            this.label = label;
            this.severity = severity;
        }
    }

    /** Raw resources in canonical order used by {@link #rawWeights}. */
    public static final Item[] RAW_ITEMS = {
            Item.COBALT_ORE, Item.CRYSTAL_SHARD, Item.REGOLITH, Item.SALVAGE, Item.ALIEN_FIBER, Item.ICE
    };

    public final int systemId;
    /** Body id unique within its star system (planets first, then moons). */
    public final int id;
    /** Parent planet id for moons, -1 for primaries. */
    public final int parentPlanetId;
    public final Kind kind;
    public final String name;
    public final Biome biome;
    public final Atmosphere atmosphere;
    public final Hazard hazard;
    public final long seed;
    public final float gravity, temperatureC, radiusKm, orbitRadius, orbitAngleDeg;
    /** Terrain, accent (biome growth/emissive), sky/atmosphere and ocean palette RGB. */
    public final float terrainR, terrainG, terrainB;
    public final float accentR, accentG, accentB;
    public final float skyR, skyG, skyB;
    public final float oceanR, oceanG, oceanB;
    /** True when the planet has surface liquid oceans/lakes. */
    public final boolean hasOcean;
    /** Raw resource richness weights (indexed like {@link #RAW_ITEMS}), 0..1. */
    private final float[] rawWeights = new float[RAW_ITEMS.length];
    /** Star-system orbit economy: station present, raider wing size and asteroid density. */
    public final boolean hasStation;
    public final int raiderCount;
    public final float asteroidDensity;
    /** Scan/survey strings shown in the Star Map. */
    public final String scanLine;
    public final String surveyLine;
    private final List<GatherNode> gatherNodes;
    private final List<Item> resourceProfile;

    Planet(int systemId, int id, int parentPlanetId, Kind kind, String name, Biome biome, Atmosphere atmosphere,
           Hazard hazard, long seed, float gravity, float temperatureC, float radiusKm, float orbitRadius,
           float orbitAngleDeg, float[] terrain, float[] accent, float[] sky, float[] ocean, boolean hasOcean,
           float[] weights, boolean hasStation, int raiderCount, float asteroidDensity, String surveyLine,
           List<GatherNode> gatherNodes) {
        this.systemId = systemId;
        this.id = id;
        this.parentPlanetId = parentPlanetId;
        this.kind = kind;
        this.name = name;
        this.biome = biome;
        this.atmosphere = atmosphere;
        this.hazard = hazard;
        this.seed = seed;
        this.gravity = gravity;
        this.temperatureC = temperatureC;
        this.radiusKm = radiusKm;
        this.orbitRadius = orbitRadius;
        this.orbitAngleDeg = orbitAngleDeg;
        this.terrainR = terrain[0];
        this.terrainG = terrain[1];
        this.terrainB = terrain[2];
        this.accentR = accent[0];
        this.accentG = accent[1];
        this.accentB = accent[2];
        this.skyR = sky[0];
        this.skyG = sky[1];
        this.skyB = sky[2];
        this.oceanR = ocean[0];
        this.oceanG = ocean[1];
        this.oceanB = ocean[2];
        this.hasOcean = hasOcean;
        System.arraycopy(weights, 0, rawWeights, 0, Math.min(weights.length, rawWeights.length));
        this.hasStation = hasStation;
        this.raiderCount = raiderCount;
        this.asteroidDensity = asteroidDensity;
        List<Item> profile = new ArrayList<>();
        for (Item raw : RAW_ITEMS) {
            profile.add(raw);
        }
        profile.sort((a, b) -> {
            int c = Float.compare(rawWeight(b), rawWeight(a));
            return c != 0 ? c : a.ordinal() - b.ordinal();
        });
        this.resourceProfile = Collections.unmodifiableList(profile);
        StringBuilder scan = new StringBuilder();
        scan.append(biome.label.toUpperCase(Locale.ROOT)).append(" ").append(kind == Kind.MOON ? "MOON" : "WORLD");
        scan.append(" | ").append(atmosphere.label.toUpperCase(Locale.ROOT)).append(" AIR");
        scan.append(" | ").append(hazard.label.toUpperCase(Locale.ROOT));
        scan.append(String.format(Locale.ROOT, " | %.2fg | %.0fC | %s", gravity, temperatureC,
                primaryResource().displayName.toUpperCase(Locale.ROOT)));
        this.scanLine = scan.toString();
        this.surveyLine = surveyLine != null ? surveyLine : defaultSurvey();
        this.gatherNodes = Collections.unmodifiableList(gatherNodes);
    }

    /** Unique key within the universe: "systemId:bodyId". */
    public String key() {
        return systemId + ":" + id;
    }

    public float rawWeight(Item raw) {
        for (int i = 0; i < RAW_ITEMS.length; i++) {
            if (RAW_ITEMS[i] == raw) {
                return rawWeights[i];
            }
        }
        return 0f;
    }

    /** Raw item this world is richest in (drives extractors and survey copy). */
    public Item primaryResource() {
        return resourceProfile.get(0);
    }

    /** Raw items ordered from richest to scarcest on this world. */
    public List<Item> resourceProfile() {
        return resourceProfile;
    }

    public List<GatherNode> gatherNodes() {
        return gatherNodes;
    }

    /** True for planets and moons (asteroid belts are mined in orbit, not landed on). */
    public boolean landable() {
        return true;
    }

    /** Attractive display label: "Vesper" or "Helios II". */
    public String label() {
        return name;
    }

    private String defaultSurvey() {
        Item second = resourceProfile.size() > 1 ? resourceProfile.get(1) : primaryResource();
        StringBuilder sb = new StringBuilder();
        sb.append("Survey: ").append(biome.label).append(" ").append(kind == Kind.MOON ? "moon" : "world")
                .append(" around a ").append(hasStation ? "charted relay lane" : "quiet star");
        sb.append(". Rich ").append(primaryResource().displayName).append(" and ").append(second.displayName);
        sb.append(". ").append(hazard == Hazard.NONE ? "Safe landing apron." : hazard.label + " - bring shielding.");
        sb.append(" ").append(atmosphere == Atmosphere.BREATHABLE ? "Air is breathable." : "Suit required.");
        return sb.toString();
    }

    /**
     * Deterministically generates the gather nodes for a frontier planet from its seed and raw
     * resource profile. Node positions mirror the Vesper apron rings (plateau y = 6 m) so the
     * same collision, interaction and rendering code works on every world.
     */
    static List<GatherNode> generateNodes(long seed, float[] weights, String[] names) {
        List<GatherNode> nodes = new ArrayList<>();
        Rng r = new Rng(seed ^ 0x9A7E25EEDL);
        // Build a weighted pool that guarantees the primary resource plus at least 5 raw types.
        float[] w = new float[RAW_ITEMS.length];
        float sum = 0f;
        for (int i = 0; i < w.length; i++) {
            w[i] = 0.12f + (weights != null && i < weights.length ? Math.max(0f, weights[i]) : 0.4f);
            sum += w[i];
        }
        Item[] chosen = new Item[21];
        for (int i = 0; i < chosen.length; i++) {
            float roll = r.nextFloat() * sum;
            int pick = 0;
            for (int k = 0; k < w.length; k++) {
                roll -= w[k];
                pick = k;
                if (roll <= 0f) {
                    break;
                }
            }
            chosen[i] = RAW_ITEMS[pick];
        }
        // Guarantee coverage: first six nodes cycle the six raw resources weighted by richness order.
        Integer[] order = {0, 1, 2, 3, 4, 5};
        java.util.Arrays.sort(order, (a, b) -> Float.compare(weights[b], weights[a]));
        for (int i = 0; i < 6; i++) {
            int needIdx = i * 3;
            if (i < 2) {
                chosen[needIdx] = RAW_ITEMS[order[0]];
                chosen[needIdx + 1] = RAW_ITEMS[order[i == 0 ? 1 : 2]];
                chosen[needIdx + 2] = RAW_ITEMS[order[i == 0 ? 2 : 1]];
            } else {
                chosen[needIdx] = RAW_ITEMS[order[i]];
            }
        }
        // Deterministic angular scatter with jitter, split between outer (r 28..36) and inner rings.
        for (int i = 0; i < chosen.length; i++) {
            boolean inner = i >= 13;
            float baseAng = (float) (i * 2.39996323); // golden angle scatter
            float jitter = r.range(-0.08f, 0.08f);
            float ang = baseAng + jitter;
            float radius = inner ? r.range(15f, 21f) : r.range(28f, 36f);
            float x = 0f + (float) Math.cos(ang) * radius;
            float z = 22f + (float) Math.sin(ang) * radius;
            float yaw = r.range(0f, 360f);
            Item item = chosen[i];
            String name = names != null && item.ordinal() < names.length && names[item.ordinal()] != null
                    ? names[item.ordinal()] : item.displayName + " Deposit";
            nodes.add(GatherNode.create(nodes.size(), item, x, z, yaw, name));
        }
        return nodes;
    }

    @Override
    public String toString() {
        return systemId + ":" + id + " " + name;
    }
}
