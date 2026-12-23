package com.codyedwin.aurora.sandbox;

import com.codyedwin.aurora.core.math.Rng;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Deterministic Procedural Frontier universe seed: 3-5 star systems (Helios/Vesper is always the
 * starter), each with 2-5 primary planets (0-2 moons each) and an asteroid belt. Every catalog
 * value derives solely from the world seed so all peers (and the headless harness) see the exact
 * same worlds. Pure data: no GL, no randomness beyond the seeded {@link Rng}.
 */
public final class Universe {
    public static final int MIN_SYSTEMS = 3;
    public static final int MAX_SYSTEMS = 5;
    public static final int MIN_PLANETS = 2;
    public static final int MAX_PLANETS = 5;
    public static final long DEFAULT_SEED = 1867L;
    static final String STARTER_SYSTEM = "Helios";
    static final String STARTER_PLANET = "Vesper";

    private static final String[] SYSTEM_NAMES = {
            "Helios", "Vega", "Orion", "Lyra", "Cygnus", "Draco", "Aquila", "Perseus", "Caelum", "Tarn", "Corvus", "Pyx"
    };
    private static final String[] PLANET_NAMES = {
            "Vesper", "Kestrel", "Thalassa", "Borealis", "Ember", "Nyx", "Solace", "Rime", "Ferro", "Astra",
            "Lumen", "Onyx", "Cinder", "Halcyon", "Marrow", "Sable", "Tide", "Quartz", "Verdant", "Ashfall",
            "Dusk", "Mica", "Pyre", "Ceres", "Talon", "Halo", "Drift", "Strata", "Aurelia", "Orison", "Vale",
            "Cairn", "Echo", "Fathom", "Glimmer", "Harrow", "Iris", "Juno", "Kite", "Loam"
    };
    private static final String[] STAR_CLASSES = {"G-type", "K-type", "F-type", "M-type", "A-type"};

    public final long seed;
    private final List<StarSystem> systems;
    private final Map<String, Planet> byKey = new LinkedHashMap<>();
    private final List<Planet> allBodies = new ArrayList<>();

    private Universe(long seed, List<StarSystem> systems) {
        this.seed = seed;
        this.systems = Collections.unmodifiableList(systems);
        for (StarSystem s : systems) {
            for (Planet p : s.bodies()) {
                byKey.put(p.key(), p);
                allBodies.add(p);
            }
        }
    }

    /** Builds (deterministically) the universe for a world seed. */
    public static Universe fromSeed(long seed) {
        Rng rng = new Rng(seed ^ 0x5EEDF00DCAFEBABEL);
        int systemCount = MIN_SYSTEMS + Math.floorMod(seed, MAX_SYSTEMS - MIN_SYSTEMS + 1);
        List<String> systemNames = new ArrayList<>(Arrays.asList(SYSTEM_NAMES));
        List<String> planetNames = new ArrayList<>(Arrays.asList(PLANET_NAMES));
        // Shuffle the non-Helios system names deterministically and keep Helios at index 0.
        systemNames.remove(STARTER_SYSTEM);
        shuffle(systemNames, rng);
        planetNames.remove(STARTER_PLANET);
        shuffle(planetNames, rng);
        Set<String> usedNames = new LinkedHashSet<>();
        usedNames.add(STARTER_PLANET);

        List<StarSystem> systems = new ArrayList<>();
        for (int si = 0; si < systemCount; si++) {
            String sysName = si == 0 ? STARTER_SYSTEM : systemNames.get((si - 1) % systemNames.size());
            float mapX = 0f, mapY = 0f;
            if (si > 0) {
                double ang = rng.nextFloat() * Math.PI * 2.0;
                float dist = rng.range(3.5f, 10.5f);
                mapX = (float) Math.cos(ang) * dist;
                mapY = (float) Math.sin(ang) * dist;
            }
            Rng sysRng = rng.fork(1000L + si);
            String[] starNames = {"Helios", "Vega", "Altair", "Rigel", "Sirius", "Antares", "Deneb", "Procyon"};
            String starName = si == 0 ? "Helios" : starNames[1 + (si - 1) % (starNames.length - 1)];
            float sr, sg, sb;
            if (si == 0) {
                sr = 1.0f; sg = 0.88f; sb = 0.62f;
            } else {
                int tint = sysRng.nextInt(4);
                sr = tint == 0 ? 0.72f : tint == 1 ? 1.0f : tint == 2 ? 0.62f : 1.0f;
                sg = tint == 0 ? 0.82f : tint == 1 ? 0.76f : tint == 2 ? 0.72f : 0.58f;
                sb = tint == 0 ? 1.0f : tint == 1 ? 0.62f : tint == 2 ? 1.0f : 0.46f;
            }
            String starClass = si == 0 ? STAR_CLASSES[0] : STAR_CLASSES[1 + sysRng.nextInt(STAR_CLASSES.length - 1)];
            int planetCount = MIN_PLANETS + sysRng.nextInt(MAX_PLANETS - MIN_PLANETS + 1);
            List<Planet> primaries = new ArrayList<>();
            List<Planet> moons = new ArrayList<>();
            int bodyId = 0;
            for (int pi = 0; pi < planetCount; pi++) {
                long pseed = mix(seed ^ 0x9E3779B97F4A7C15L * (si + 1) ^ (pi + 1) * 0xBF58476D1CE4E5B9L);
                Planet planet;
                if (si == 0 && pi == 0) {
                    planet = vesperPlanet(0);
                } else {
                    String name = nextPlanetName(planetNames, usedNames, si == 0 && pi == 1 ? "Helios Prime" : null);
                    planet = randomPlanet(si, bodyId, -1, Planet.Kind.PLANET, name, pseed, sysRng, false,
                            pi, planetCount, 0f);
                }
                primaries.add(planet);
                bodyId++;
            }
            // Moons: 0-2 per primary, guaranteeing at least one moon per system.
            int moonTotal = 0;
            for (Planet parent : primaries) {
                int moonCount = sysRng.nextInt(3);
                if (parent.id == 0 && si == 0) {
                    moonCount = 1; // Vesper keeps a familiar moon in the sky
                }
                for (int mi = 0; mi < moonCount; mi++) {
                    long mseed = mix(parent.seed ^ 0xD1B54A32D192ED03L * (mi + 1));
                    String mname = parent.name + " " + (mi == 0 ? "I" : "II");
                    Planet moon = randomMoon(si, bodyId, parent, mname, mseed, sysRng, mi);
                    moons.add(moon);
                    bodyId++;
                    moonTotal++;
                }
            }
            if (moonTotal == 0 && !primaries.isEmpty()) {
                Planet parent = primaries.get(0);
                long mseed = mix(parent.seed ^ 0xD1B54A32D192ED03L);
                moons.add(randomMoon(si, bodyId, parent, parent.name + " I", mseed, sysRng, 0));
                bodyId++;
            }
            StarSystem.AsteroidBelt belt = buildBelt(sysName, si, seed, sysRng);
            StarSystem sys = new StarSystem(si, sysName, starName, sr, sg, sb, starClass, mapX, mapY, primaries, moons, belt);
            // Validate body ids are contiguous (constructors assigned id in order).
            systems.add(sys);
        }
        return new Universe(seed, systems);
    }

    public static Universe defaultUniverse() {
        return fromSeed(DEFAULT_SEED);
    }

    private static Planet vesperPlanet(int systemId) {
        float[] terrain = {0.52f, 0.42f, 0.32f};
        float[] accent = {0.32f, 0.72f, 0.36f};
        float[] sky = {0.35f, 0.58f, 0.95f};
        float[] ocean = {0.04f, 0.24f, 0.32f};
        float[] weights = new float[Planet.RAW_ITEMS.length];
        weights[0] = 0.92f; // COBALT_ORE
        weights[1] = 0.72f; // CRYSTAL_SHARD
        weights[2] = 0.82f; // REGOLITH
        weights[3] = 0.55f; // SALVAGE
        weights[4] = 0.62f; // ALIEN_FIBER
        weights[5] = 0.52f; // ICE
        return new Planet(systemId, 0, -1, Planet.Kind.PLANET, STARTER_PLANET, Planet.Biome.TEMPERATE,
                Planet.Atmosphere.BREATHABLE, Planet.Hazard.NONE, 1867L, 1.0f, 14f, 3400f, 1.0f, 0f,
                terrain, accent, sky, ocean, true, weights, true, 4, 1.0f,
                "Survey: charted homeworld. Helios Outpost sits on its northern plateau beside the Cobalt Flats; "
                        + "rich cobalt, regolith and crystal around the pad. Safe landing apron, breathable air.",
                GatherNode.NODES);
    }

    private static Planet randomPlanet(int systemId, int bodyId, int parentId, Planet.Kind kind, String name, long seed,
                                       Rng rng, boolean moon, int orbitIndex, int planetCount, float parentOrbit) {
        Planet.Biome[] biomes = Planet.Biome.values();
        Planet.Biome biome = biomes[rng.nextInt(biomes.length)];
        // Avoid cloning the temperate starter too often.
        if (biome == Planet.Biome.TEMPERATE && rng.chance(0.45f)) {
            biome = Planet.Biome.DESERT;
        }
        Planet.Atmosphere atmosphere = atmosphereFor(biome, rng);
        Planet.Hazard hazard = hazardFor(biome, rng);
        float gravity = biome == Planet.Biome.BARREN ? rng.range(0.35f, 0.85f) : rng.range(0.55f, 1.75f);
        float temp = tempFor(biome) + rng.range(-18f, 18f);
        float radius = rng.range(1600f, 7200f);
        float orbitRadius = 0.72f + orbitIndex * (1.15f / Math.max(1, planetCount)) + rng.range(0f, 0.08f);
        float orbitAngle = orbitIndex * 137.508f + rng.range(-12f, 12f);
        float[] terrain, accent, sky, ocean;
        boolean hasOcean = biome == Planet.Biome.OCEANIC || biome == Planet.Biome.TEMPERATE
                || (biome == Planet.Biome.FROST && rng.chance(0.5f));
        switch (biome) {
            case TEMPERATE -> {
                terrain = new float[] {0.42f + rng.range(-0.05f, 0.05f), 0.46f, 0.30f};
                accent = new float[] {0.34f, 0.78f, 0.42f};
                sky = new float[] {0.36f, 0.60f, 0.96f};
                ocean = new float[] {0.05f, 0.28f, 0.38f};
            }
            case DESERT -> {
                terrain = new float[] {0.66f + rng.range(-0.06f, 0.06f), 0.44f, 0.24f};
                accent = new float[] {0.78f, 0.56f, 0.28f};
                sky = new float[] {0.78f, 0.58f, 0.36f};
                ocean = new float[] {0.35f, 0.24f, 0.12f};
            }
            case FROST -> {
                terrain = new float[] {0.62f, 0.74f, 0.86f};
                accent = new float[] {0.55f, 0.84f, 1.0f};
                sky = new float[] {0.52f, 0.72f, 0.92f};
                ocean = new float[] {0.10f, 0.28f, 0.44f};
            }
            case VOLCANIC -> {
                terrain = new float[] {0.24f, 0.18f, 0.17f};
                accent = new float[] {1.0f, 0.38f, 0.12f};
                sky = new float[] {0.42f, 0.16f, 0.10f};
                ocean = new float[] {0.85f, 0.24f, 0.06f};
            }
            case TOXIC -> {
                terrain = new float[] {0.32f, 0.38f, 0.18f};
                accent = new float[] {0.68f, 0.92f, 0.24f};
                sky = new float[] {0.42f, 0.52f, 0.22f};
                ocean = new float[] {0.20f, 0.34f, 0.10f};
            }
            case OCEANIC -> {
                terrain = new float[] {0.22f, 0.40f, 0.46f};
                accent = new float[] {0.28f, 0.82f, 0.86f};
                sky = new float[] {0.20f, 0.52f, 0.74f};
                ocean = new float[] {0.03f, 0.20f, 0.42f};
            }
            case CRYSTAL -> {
                terrain = new float[] {0.36f, 0.30f, 0.52f};
                accent = new float[] {0.62f, 0.46f, 1.0f};
                sky = new float[] {0.32f, 0.26f, 0.58f};
                ocean = new float[] {0.16f, 0.12f, 0.36f};
            }
            default -> { // BARREN
                terrain = new float[] {0.44f, 0.42f, 0.40f};
                accent = new float[] {0.66f, 0.64f, 0.60f};
                sky = new float[] {0.16f, 0.16f, 0.20f};
                ocean = new float[] {0.08f, 0.08f, 0.10f};
            }
        }
        float[] weights = rawWeightsFor(biome, rng);
        boolean station = systemId == 0 && orbitIndex > 0 ? rng.chance(0.34f) : rng.chance(0.22f);
        int raiders = station ? 2 + rng.nextInt(3) : rng.nextInt(3);
        float density = rng.range(0.55f, 1.45f);
        List<GatherNode> nodes = Planet.generateNodes(seed, weights, nodeNamesFor(biome));
        String survey = null;
        if (rng.chance(0.35f)) {
            String[] anomalies = {"A crashed survey drone glints near the equator.",
                    "Orbital scans show a rich vein under the northern ridge.",
                    "Ionized dust storms sweep the plains at dusk.",
                    "An abandoned mining camp waits in the lowlands.",
                    "Crystal spires sing in the upper atmosphere."};
            survey = "Survey: " + biome.label + " " + (moon ? "moon" : "world") + ". " + anomalies[rng.nextInt(anomalies.length)]
                    + " Rich " + Planet.RAW_ITEMS[primaryIndex(weights)].displayName + ".";
        }
        return new Planet(systemId, bodyId, parentId, kind, name, biome, atmosphere, hazard, seed, gravity, temp, radius,
                orbitRadius, orbitAngle, terrain, accent, sky, ocean, hasOcean, weights, station, raiders, density,
                survey, nodes);
    }

    private static Planet randomMoon(int systemId, int bodyId, Planet parent, String name, long seed, Rng rng, int index) {
        float[] weights = new float[Planet.RAW_ITEMS.length];
        for (int i = 0; i < weights.length; i++) {
            weights[i] = Math.max(0.08f, parent.rawWeight(Planet.RAW_ITEMS[i]) + rng.range(-0.28f, 0.28f));
        }
        if (index == 0) {
            // Moons favor ice and crystal.
            weights[5] = Math.min(1f, weights[5] + 0.28f);
            weights[1] = Math.min(1f, weights[1] + 0.18f);
        }
        Planet.Biome biome = parent.biome == Planet.Biome.VOLCANIC ? Planet.Biome.BARREN
                : (rng.chance(0.55f) ? Planet.Biome.FROST : parent.biome);
        Planet.Atmosphere atm = biome == Planet.Biome.BARREN ? Planet.Atmosphere.NONE : Planet.Atmosphere.THIN;
        Planet.Hazard hz = rng.chance(0.6f) ? Planet.Hazard.NONE : (rng.chance(0.5f) ? Planet.Hazard.EXTREME_COLD : Planet.Hazard.RADIATION);
        float[] terrain = {parent.terrainR * 0.86f, parent.terrainG * 0.86f, parent.terrainB * 0.9f};
        if (biome == Planet.Biome.FROST) {
            terrain = new float[] {0.58f, 0.68f, 0.78f};
        }
        float[] accent = {parent.accentR, parent.accentG, parent.accentB};
        float[] sky = {parent.skyR * 0.7f, parent.skyG * 0.7f, parent.skyB * 0.7f};
        float[] ocean = {parent.oceanR, parent.oceanG, parent.oceanB};
        float radius = Math.max(320f, parent.radiusKm * rng.range(0.18f, 0.32f));
        float gravity = Math.max(0.12f, parent.gravity * rng.range(0.18f, 0.4f));
        float temp = parent.temperatureC + rng.range(-70f, 20f);
        List<GatherNode> nodes = Planet.generateNodes(seed, weights, nodeNamesFor(biome));
        return new Planet(systemId, bodyId, parent.id, Planet.Kind.MOON, name, biome, atm, hz, seed, gravity, temp,
                radius, parent.orbitRadius + 0.08f + index * 0.05f, parent.orbitAngleDeg + 40f + index * 170f,
                terrain, accent, sky, ocean, false, weights, false, 0, 0.35f, null, nodes);
    }

    private static StarSystem.AsteroidBelt buildBelt(String sysName, int si, long seed, Rng rng) {
        int count = 22 + rng.nextInt(26);
        float density = rng.range(0.6f, 1.5f);
        float[] weights = new float[Planet.RAW_ITEMS.length];
        for (int i = 0; i < weights.length; i++) {
            weights[i] = rng.range(0.2f, 1.0f);
        }
        if (si == 0) {
            weights[0] = 0.95f; // Cobalt-rich shoal around Vesper
        }
        Integer[] order = {0, 1, 2, 3, 4, 5};
        Arrays.sort(order, (a, b) -> Float.compare(weights[b], weights[a]));
        List<Item> res = new ArrayList<>();
        for (int idx : order) {
            res.add(Planet.RAW_ITEMS[idx]);
        }
        String beltName = si == 0 ? "Vesper Shoal" : sysName + " Belt";
        String flavour = "Dense " + res.get(0).shortName.toLowerCase(Locale.ROOT) + "-bearing belt; "
                + count + " major asteroids charted.";
        return new StarSystem.AsteroidBelt(beltName, count, density, flavour, res);
    }

    private static Planet.Atmosphere atmosphereFor(Planet.Biome biome, Rng rng) {
        return switch (biome) {
            case TEMPERATE -> rng.chance(0.7f) ? Planet.Atmosphere.BREATHABLE : Planet.Atmosphere.NITROGEN;
            case DESERT -> rng.chance(0.6f) ? Planet.Atmosphere.THIN : Planet.Atmosphere.CARBON;
            case FROST -> rng.chance(0.5f) ? Planet.Atmosphere.THIN : Planet.Atmosphere.NITROGEN;
            case VOLCANIC -> rng.chance(0.6f) ? Planet.Atmosphere.CORROSIVE : Planet.Atmosphere.CARBON;
            case TOXIC -> rng.chance(0.6f) ? Planet.Atmosphere.METHANE : Planet.Atmosphere.CORROSIVE;
            case OCEANIC -> rng.chance(0.5f) ? Planet.Atmosphere.BREATHABLE : Planet.Atmosphere.NITROGEN;
            case CRYSTAL -> rng.chance(0.5f) ? Planet.Atmosphere.THIN : Planet.Atmosphere.CARBON;
            default -> rng.chance(0.7f) ? Planet.Atmosphere.NONE : Planet.Atmosphere.THIN;
        };
    }

    private static Planet.Hazard hazardFor(Planet.Biome biome, Rng rng) {
        if (rng.chance(0.42f)) {
            return Planet.Hazard.NONE;
        }
        return switch (biome) {
            case DESERT -> rng.chance(0.5f) ? Planet.Hazard.EXTREME_HEAT : Planet.Hazard.TOXIC_DUST;
            case FROST -> rng.chance(0.7f) ? Planet.Hazard.EXTREME_COLD : Planet.Hazard.ION_STORM;
            case VOLCANIC -> rng.chance(0.65f) ? Planet.Hazard.EXTREME_HEAT : Planet.Hazard.TOXIC_DUST;
            case TOXIC -> rng.chance(0.6f) ? Planet.Hazard.ACID_RAIN : Planet.Hazard.TOXIC_DUST;
            case OCEANIC -> rng.chance(0.5f) ? Planet.Hazard.ION_STORM : Planet.Hazard.RADIATION;
            case CRYSTAL -> rng.chance(0.55f) ? Planet.Hazard.RADIATION : Planet.Hazard.ION_STORM;
            case BARREN -> rng.chance(0.5f) ? Planet.Hazard.RADIATION : Planet.Hazard.EXTREME_COLD;
            default -> Planet.Hazard.NONE;
        };
    }

    private static float tempFor(Planet.Biome biome) {
        return switch (biome) {
            case TEMPERATE -> 15f;
            case DESERT -> 48f;
            case FROST -> -62f;
            case VOLCANIC -> 190f;
            case TOXIC -> 38f;
            case OCEANIC -> 21f;
            case CRYSTAL -> -12f;
            case BARREN -> -25f;
        };
    }

    private static float[] rawWeightsFor(Planet.Biome biome, Rng rng) {
        float[] w = new float[Planet.RAW_ITEMS.length];
        float bias;
        switch (biome) {
            case TEMPERATE -> { bias = 0.20f; w[2] = 0.9f; w[4] = 0.85f; w[5] = 0.6f; w[0] = 0.6f; w[1] = 0.55f; w[3] = 0.45f; }
            case DESERT -> { bias = 0.15f; w[2] = 0.95f; w[0] = 0.8f; w[1] = 0.35f; w[3] = 0.3f; w[4] = 0.25f; w[5] = 0.2f; }
            case FROST -> { bias = 0.15f; w[5] = 1.0f; w[1] = 0.8f; w[3] = 0.5f; w[2] = 0.35f; w[0] = 0.3f; w[4] = 0.2f; }
            case VOLCANIC -> { bias = 0.15f; w[0] = 1.0f; w[2] = 0.85f; w[3] = 0.45f; w[1] = 0.4f; w[4] = 0.15f; w[5] = 0.15f; }
            case TOXIC -> { bias = 0.15f; w[4] = 1.0f; w[1] = 0.75f; w[3] = 0.65f; w[5] = 0.45f; w[0] = 0.3f; w[2] = 0.3f; }
            case OCEANIC -> { bias = 0.15f; w[5] = 0.95f; w[4] = 0.8f; w[1] = 0.6f; w[2] = 0.5f; w[0] = 0.4f; w[3] = 0.35f; }
            case CRYSTAL -> { bias = 0.15f; w[1] = 1.0f; w[0] = 0.75f; w[3] = 0.5f; w[5] = 0.45f; w[4] = 0.25f; w[2] = 0.25f; }
            default -> { bias = 0.15f; w[2] = 0.9f; w[3] = 0.8f; w[0] = 0.65f; w[1] = 0.45f; w[5] = 0.35f; w[4] = 0.2f; }
        }
        for (int i = 0; i < w.length; i++) {
            w[i] = Math.max(0.08f, Math.min(1f, w[i] + rng.range(-bias, bias)));
        }
        return w;
    }

    private static String[] nodeNamesFor(Planet.Biome biome) {
        String[] names = {"Cobalt Outcrop", "Crystal Cluster", "Regolith Mound", "Crash Salvage", "Fiber Shrub", "Ice Vent"};
        switch (biome) {
            case FROST -> { names[2] = "Frozen Loam"; names[5] = "Glacier Vent"; }
            case VOLCANIC -> { names[2] = "Ash Mound"; names[0] = "Magma Outcrop"; }
            case DESERT -> { names[2] = "Dune Drift"; names[0] = "Sandstone Outcrop"; }
            case TOXIC -> { names[4] = "Spore Bloom"; names[3] = "Wreck Debris"; }
            case CRYSTAL -> { names[1] = "Crystal Spire"; names[0] = "Ore Geode"; }
            case OCEANIC -> { names[4] = "Kelp Mat"; names[5] = "Tidal Vent"; }
            default -> { }
        }
        return names;
    }

    private static int primaryIndex(float[] weights) {
        int best = 0;
        for (int i = 1; i < weights.length; i++) {
            if (weights[i] > weights[best]) {
                best = i;
            }
        }
        return best;
    }

    private static String nextPlanetName(List<String> pool, Set<String> used, String reserved) {
        if (reserved != null && used.add(reserved)) {
            return reserved;
        }
        for (int i = 0; i < pool.size(); i++) {
            String n = pool.get(i);
            if (used.add(n)) {
                return n;
            }
        }
        int k = used.size() + 1;
        while (!used.add("World " + k)) {
            k++;
        }
        return "World " + k;
    }

    private static void shuffle(List<String> list, Rng rng) {
        for (int i = list.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            String tmp = list.get(i);
            list.set(i, list.get(j));
            list.set(j, tmp);
        }
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    // ------------------------------------------------------------------ lookups

    public List<StarSystem> systems() {
        return systems;
    }

    public StarSystem system(int id) {
        return id >= 0 && id < systems.size() ? systems.get(id) : null;
    }

    public StarSystem startSystem() {
        return systems.get(0);
    }

    public Planet startPlanet() {
        return systems.get(0).planet(0);
    }

    /** Looks up a body (planet or moon) by system id + body id. */
    public Planet planet(int systemId, int bodyId) {
        StarSystem s = system(systemId);
        return s == null ? null : s.body(bodyId);
    }

    /** Looks up a body by its "systemId:bodyId" key. */
    public Planet byKey(String key) {
        return key == null ? null : byKey.get(key.trim());
    }

    public List<Planet> allBodies() {
        return Collections.unmodifiableList(allBodies);
    }

    /** All primary planets across the universe. */
    public List<Planet> allPlanets() {
        List<Planet> out = new ArrayList<>();
        for (StarSystem s : systems) {
            out.addAll(s.planets());
        }
        return out;
    }

    /** Euclidean jump distance in light-years between two star systems (0 for the same system). */
    public float distanceLy(int fromSystem, int toSystem) {
        if (fromSystem == toSystem) {
            return 0f;
        }
        StarSystem a = system(fromSystem), b = system(toSystem);
        if (a == null || b == null) {
            return Float.POSITIVE_INFINITY;
        }
        float dx = a.mapX - b.mapX, dy = a.mapY - b.mapY;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    public String routeSummary(int fromSystem, int toSystem) {
        if (fromSystem == toSystem) {
            return "intra-system";
        }
        return String.format(Locale.ROOT, "%.1f ly", distanceLy(fromSystem, toSystem));
    }
}
