package com.codyedwin.aurora.sandbox;

import com.codyedwin.aurora.core.math.Rng;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Host-authoritative shared sandbox world state: players, physics props, player ships (built from
 * {@link ShipBlueprint}s) and host rules. Pure logic (no GL/Gdx) so the host, tests and the harness
 * run identical code; {@link #save()} / {@link #load(String)} provide deterministic persistence and
 * network snapshots.
 */
public final class SandboxWorld {
    public static final int MAX_PROPS = 256;
    public static final float GRAVITY = 18f;
    /** Only models in this catalog may be spawned (guards clients against unknown asset paths). */
    public static final java.util.Set<String> SPAWN_MODELS = java.util.Set.of(
            "cargo_container", "habitat_dome", "solar_array", "alien_tree", "crystal_cluster", "rock_formation", "monolith_arch");

    @FunctionalInterface
    public interface GroundHeight {
        float height(float x, float z);
    }

    /** Crew seat role aboard a ship (or none while on the surface / unseated). */
    public enum Seat { NONE, PILOT, GUNNER, PASSENGER }

    public static final class Player {
        public int id;
        public String name = "";
        public float x, y, z, yawDeg, pitchDeg;
        /** Ship currently selected as this player's own vessel (0 = first owned ship). */
        public int activeShipId;
        /** Ship currently aboard: >0 = player ship id, <0 = NPC ship id, 0 = none. */
        public int aboardShipId;
        /** v0.8 Procedural Frontier: current star system + body (planet/moon) location. */
        public int systemId, planetId;
        /** True while walking the ship interior instead of sitting at the helm. */
        public boolean interior;
        public float interiorX, interiorZ, interiorYawDeg, interiorPitchDeg;
        public Seat seat = Seat.NONE;
        /** Legacy v0.3-v0.4 shipyard currency; only used by creative/legacy grid commands now. */
        public final Resource.SimplePool resources = new Resource.SimplePool(40, 8, 6, 20);
        /** v0.5 crafting inventory: raw, refined, component, ship-kit and structure items. */
        public final Map<Item, Integer> items = new EnumMap<>(Item.class);
        /** Recipe ids crafted at least once; gates the unlock chain. */
        public final Set<String> crafted = new LinkedHashSet<>();

        public int countItem(Item item) {
            return items.getOrDefault(item, 0);
        }

        public void addItem(Item item, int delta) {
            if (item == null || delta == 0) {
                return;
            }
            int next = Math.max(0, countItem(item) + delta);
            if (next == 0) {
                items.remove(item);
            } else {
                items.put(item, next);
            }
        }

        public boolean removeItem(Item item, int delta) {
            if (item == null || delta <= 0 || countItem(item) < delta) {
                return false;
            }
            addItem(item, -delta);
            return true;
        }
    }

    /** A crafted, placed structure (Field Fabricator, Solar Array, Starbase Core, ...). */
    public static final class Structure {
        public int id;
        public int ownerId;
        public StructureType type;
        public float x, y, z, yawDeg;
        /** v0.8: planet this structure was placed on (legacy default 0:0 = Vesper/Helios). */
        public int systemId, planetId;
    }

    /** v0.8 shared asteroid belt node (positions mirror OrbitSimulation's seed-20261 field). */
    public static final class AsteroidNode {
        public int id;
        public float x, y, z, radius;
        public Item resource;
        /** Remaining mining hits before depletion. */
        public int remaining;
        /** Seconds until an empty node respawns (0 = ready). */
        public float respawnTimer;
        public int systemId;

        public boolean alive() {
            return remaining > 0 && respawnTimer <= 0f;
        }
    }

    /** v0.8 per-planet outpost storage / extractor buffer state (host-authoritative). */
    public static final class PlanetBase {
        /** Collected raw resources waiting in the outpost storage net. */
        public final Map<Item, Integer> storage = new EnumMap<>(Item.class);
        /** Extractor output not yet routed by a Cargo Link. */
        public int buffer;
        public Item bufferItem;
        /** Fractional production carried between ticks. */
        public float carry;
        public float simulatedSeconds;

        public int storageTotal() {
            int n = 0;
            for (int v : storage.values()) {
                n += v;
            }
            return n;
        }
    }

    public static final class Prop {
        public int id;
        public String model = "";
        public float x, y, z, yawDeg;
        public float vx, vy, vz;
        public boolean settled;
        public float scale = 1f;
    }

    public static final class Ship {
        public int id;
        public int ownerId;
        public final ShipBlueprint blueprint = new ShipBlueprint();
        /** When {@link #inOrbit} is true these hold the orbital pose; otherwise the parked/landed pose. */
        public float x, y, z, yawDeg, pitchDeg, rollDeg;
        public float throttle;
        public boolean inOrbit;
        /** Reactor power allocation; null until first use (defaults derive from the blueprint). */
        public ShipPower power;
        /** Host-side cooldown for gunner fire (not persisted). */
        public float gunnerCooldown;
        /** v0.8 Procedural Frontier: current system/planet location and jump state. */
        public int systemId, planetId;
        public float gravCharge;
        public float jumpCooldown;
        public float miningCooldown;
        /** Raw ore hauled in the ship hold since the last outpost unload. */
        public final Map<Item, Integer> cargo = new EnumMap<>(Item.class);

        public int cargoUsed() {
            int n = 0;
            for (int v : cargo.values()) {
                n += v;
            }
            return n;
        }

        /** Power allocation for this ship, lazily initialized from the blueprint. */
        public ShipPower power() {
            if (power == null) {
                power = ShipPower.forBlueprint(blueprint);
            }
            return power;
        }

        /** Re-syncs pip capacity after modules changed while preserving existing pips where legal. */
        public void syncPowerCapacity() {
            ShipPower p = power();
            p.setCapacity(ShipPower.capacityFor(blueprint.stats()));
        }
    }

    /** NPC trader or raider vessel drifting in deterministic orbit around the relay station. */
    public static final class NpcShip {
        public int id;
        public String name = "";
        public boolean trader;
        public float hp, maxHp;
        /** Raider disabled to 0 hull: boardable and commandeerable. */
        public boolean captured;
        /** Player id that commandeered this vessel (-1 = still NPC). */
        public int commandeeredBy = -1;
        public float phase;

        public boolean aliveTarget() {
            return !trader && !captured && commandeeredBy < 0;
        }

        public boolean dockable() {
            return commandeeredBy < 0 && (trader || captured || hp > 0f);
        }

        public boolean canCommandeer() {
            return !trader && captured && commandeeredBy < 0;
        }

        public ShipBlueprint blueprint() {
            return trader ? ShipBlueprint.traderHauler() : ShipBlueprint.raiderSkiff();
        }
    }

    /** Shared co-op raider target orbiting the relay station in Vesper Orbit. */
    public static final class OrbitRaider {
        public int id;
        public float hp, maxHp = 42f;
        public float phase;
        public boolean alive = true;
        public float respawnTimer;
    }

    /** Shared orbit constants (kept in sync with OrbitSimulation's station/planet geometry). */
    public static final float ORBIT_STATION_X = 0f, ORBIT_STATION_Y = 40f, ORBIT_STATION_Z = -420f;
    public static final int ORBIT_RAIDER_COUNT = 4;
    public static final float ORBIT_RAIDER_RESPAWN = 14f;
    public static final float ORBIT_RAIDER_MAX_HIT = 200f;
    /** Proximity needed to dock with another ship or NPC vessel while in orbit (metres). */
    public static final float DOCK_RANGE = 75f;
    /** Shared target ids >= this offset address NPC raiders (100 + npc id). */
    public static final int NPC_TARGET_BASE = 100;
    public static final int NPC_TRADER_COUNT = 2;
    public static final int NPC_RAIDER_COUNT = 2;
    public static final float GUNNER_FIRE_RANGE = 600f;
    public static final float GUNNER_AIM_COS = 0.985f;

    // ---- v0.8 Procedural Frontier constants ----
    /** Base cargo capacity (ore hold) before Cargo Bay modules add +20 each. */
    public static final int BASE_CARGO_CAPACITY = 10;
    /** Mining reach in orbit (metres) for the ship mining laser. */
    public static final float MINE_RANGE = 260f;
    /** Base mining cooldown in seconds (divided by installed mining lasers, clamped >= 0.35 s). */
    public static final float MINE_COOLDOWN = 1.4f;
    public static final int ASTEROID_MAX_HITS = 5;
    public static final float ASTEROID_RESPAWN = 45f;
    /** Travel time for intra-system grav jumps and base for inter-system jumps (seconds). */
    public static final float JUMP_INTRA_SECONDS = 5f;
    public static final float JUMP_INTER_SECONDS = 8f;
    /** Full grav charge needed per jump (0..1) and charge consumed. */
    public static final float JUMP_CHARGE_COST = 1f;
    /** OrbitSimulation seed used by OrbitSession; shared asteroid node positions mirror it. */
    public static final long SHARED_BELT_SEED = 20261L;
    /** Outpost v2: resources produced per powered extractor per second (1 per 12 s). */
    public static final float EXTRACTOR_RATE = 1f / 12f;
    public static final float EXTRACTOR_BUFFER_CAP = 30f;
    public static final int SOLAR_POWER_UNITS = 3;
    public static final int EXTRACTOR_POWER_USE = 2;
    public static final int BASE_STORAGE_CAPACITY = 60;
    public static final int LOCKER_STORAGE_CAPACITY = 40;
    /** Maximum offline outpost catch-up simulated on load (8 hours). */
    public static final float MAX_OFFLINE_CATCHUP_SECONDS = 8f * 3600f;

    public String worldName = "Vesper Yard";
    public long seed = 1867L;
    public boolean creative;
    public boolean locked;
    public int hostId = 1;
    private int nextPlayerId = 1, nextPropId = 1, nextShipId = 1;
    private final Map<Integer, Player> players = new LinkedHashMap<>();
    private final Map<Integer, Prop> props = new LinkedHashMap<>();
    private final Map<Integer, Ship> ships = new LinkedHashMap<>();
    private final Map<Integer, OrbitRaider> orbitRaiders = new LinkedHashMap<>();
    private final Map<Integer, NpcShip> npcShips = new LinkedHashMap<>();
    private final Map<Integer, Structure> structures = new LinkedHashMap<>();
    /** Gather node id -> remaining respawn seconds (absent = ready). Vesper (system 0, body 0). */
    private final Map<Integer, Float> gatherCooldowns = new LinkedHashMap<>();
    /** Frontier world gather cooldowns keyed by "systemId:bodyId" -> node id -> seconds. */
    private final Map<String, Map<Integer, Float>> frontierGatherCooldowns = new LinkedHashMap<>();
    /** v0.8 per-planet outpost state, lazily created (key "systemId:bodyId"). */
    private final Map<String, PlanetBase> planetBases = new LinkedHashMap<>();
    /** v0.8 shared asteroid fields per star system, lazily generated on demand. */
    private final Map<Integer, Map<Integer, AsteroidNode>> asteroidFields = new LinkedHashMap<>();
    private Universe universeCache;
    private int nextStructureId = 1;
    private final List<String> log = new ArrayList<>();
    /** Shared orbital clock (seconds) driving raider patrol positions and respawn timers. */
    public float orbitTime;
    public int orbitKills;

    public SandboxWorld() {
    }

    public SandboxWorld(String worldName, long seed, boolean creative) {
        this.worldName = worldName;
        this.seed = seed;
        this.creative = creative;
    }

    public Map<Integer, Player> players() {
        return players;
    }

    public Map<Integer, Prop> props() {
        return props;
    }

    public Map<Integer, Ship> ships() {
        return ships;
    }

    public List<String> log() {
        return log;
    }

    /** Placed structures in id order. */
    public Map<Integer, Structure> structures() {
        return structures;
    }

    /** True when any structure of this type exists in the world (shared station access). */
    public boolean hasStructure(StructureType type) {
        for (Structure st : structures.values()) {
            if (st.type == type) {
                return true;
            }
        }
        return false;
    }

    /** Number of placed structures of a type (across all planets). */
    public int structureCount(StructureType type) {
        int n = 0;
        for (Structure st : structures.values()) {
            if (st.type == type) {
                n++;
            }
        }
        return n;
    }

    /** v0.8: structures of a type on a specific planet. */
    public int structureCountOnPlanet(StructureType type, int systemId, int planetId) {
        int n = 0;
        for (Structure st : structures.values()) {
            if (st.type == type && st.systemId == systemId && st.planetId == planetId) {
                n++;
            }
        }
        return n;
    }

    public boolean hasStructureOnPlanet(StructureType type, int systemId, int planetId) {
        return structureCountOnPlanet(type, systemId, planetId) > 0;
    }

    // ------------------------------------------------------------------ v0.8 seeded universe

    /** Deterministic star-system catalog for this world's seed (cached per seed). */
    public Universe universe() {
        if (universeCache == null || universeCache.seed != seed) {
            universeCache = Universe.fromSeed(seed);
        }
        return universeCache;
    }

    /** Planet currently under a player (on surface or in orbit above it). */
    public Planet planetOf(int playerId) {
        Player p = players.get(playerId);
        return p == null ? null : universe().planet(p.systemId, p.planetId);
    }

    public Planet planetOf(Player player) {
        return player == null ? null : universe().planet(player.systemId, player.planetId);
    }

    public Planet planetOf(Ship ship) {
        return ship == null ? null : universe().planet(ship.systemId, ship.planetId);
    }

    /** Remaining respawn seconds for a gather node on Vesper (legacy v0.5 API). */
    public float gatherCooldown(int nodeId) {
        return gatherCooldowns.getOrDefault(nodeId, 0f);
    }

    /** v0.8: remaining respawn seconds for a gather node on any body. */
    public float gatherCooldown(int systemId, int planetId, int nodeId) {
        if (systemId == 0 && planetId == 0) {
            return gatherCooldowns.getOrDefault(nodeId, 0f);
        }
        Map<Integer, Float> m = frontierGatherCooldowns.get(planetKey(systemId, planetId));
        return m == null ? 0f : m.getOrDefault(nodeId, 0f);
    }

    public static String planetKey(int systemId, int planetId) {
        return systemId + ":" + planetId;
    }

    // ------------------------------------------------------------------ v0.5 crafting progression

    /** True when every prerequisite recipe has been crafted at least once (always true in creative). */
    public boolean recipeUnlocked(int playerId, Recipe r) {
        if (r == null) {
            return false;
        }
        if (creative) {
            return true;
        }
        Player p = players.get(playerId);
        if (p == null) {
            return false;
        }
        for (String pre : r.prerequisites) {
            if (!p.crafted.contains(pre)) {
                return false;
            }
        }
        return true;
    }

    /** True when the required crafting station exists (Field Fabricator) or the recipe is hand-made. */
    public boolean recipeStationReady(Recipe r) {
        if (r == null) {
            return false;
        }
        return creative || r.station == Recipe.Station.HAND || hasStructure(StructureType.FABRICATOR);
    }

    public boolean canCraft(int playerId, Recipe r) {
        if (!recipeUnlocked(playerId, r) || !recipeStationReady(r)) {
            return false;
        }
        if (creative) {
            return true;
        }
        Player p = players.get(playerId);
        if (p == null) {
            return false;
        }
        for (Map.Entry<Item, Integer> en : r.inputs.entrySet()) {
            if (p.countItem(en.getKey()) < en.getValue()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Human-readable reason a recipe cannot be crafted right now, or null when it is craftable.
     * Used by the crafting UI (plain language: what is missing and what to make first).
     */
    public String recipeBlockReason(int playerId, Recipe r) {
        if (r == null) {
            return "Unknown recipe";
        }
        Player p = players.get(playerId);
        if (p == null) {
            return "Not in world";
        }
        if (!recipeUnlocked(playerId, r)) {
            for (String pre : r.prerequisites) {
                if (!p.crafted.contains(pre)) {
                    Recipe pr = Recipe.byId(pre);
                    return "LOCKED - craft " + (pr != null ? pr.name : pre) + " first";
                }
            }
        }
        if (!recipeStationReady(r)) {
            return "NEEDS A PLACED FIELD FABRICATOR";
        }
        if (!creative) {
            for (Map.Entry<Item, Integer> en : r.inputs.entrySet()) {
                int have = p.countItem(en.getKey());
                if (have < en.getValue()) {
                    return "MISSING " + (en.getValue() - have) + " " + en.getKey().displayName.toUpperCase(java.util.Locale.ROOT);
                }
            }
        }
        return null;
    }

    /** Crafts one recipe for a player; host-authoritative and validated by {@link #canCraft}. */
    public boolean craft(int playerId, Recipe r) {
        if (!canCraft(playerId, r)) {
            return false;
        }
        Player p = players.get(playerId);
        if (!creative) {
            for (Map.Entry<Item, Integer> en : r.inputs.entrySet()) {
                if (!p.removeItem(en.getKey(), en.getValue())) {
                    return false;
                }
            }
        }
        p.addItem(r.output, r.outputCount);
        p.crafted.add(r.id);
        log.add("craft:" + playerId + ":" + r.id);
        return true;
    }

    public boolean craft(int playerId, String recipeId) {
        return craft(playerId, Recipe.byId(recipeId));
    }

    /** Hand-gathers from a node: host checks planet, range, cooldown and node validity, then adds the yield. */
    public boolean gather(int playerId, int nodeId) {
        Player p = players.get(playerId);
        if (p == null) {
            return false;
        }
        Planet planet = planetOf(playerId);
        if (planet == null) {
            return false;
        }
        List<GatherNode> nodes;
        GatherNode node;
        if (p.systemId == 0 && p.planetId == 0) {
            node = GatherNode.get(nodeId);
            nodes = GatherNode.NODES;
        } else {
            nodes = planet.gatherNodes();
            node = nodeId >= 0 && nodeId < nodes.size() ? nodes.get(nodeId) : null;
        }
        if (node == null || !node.item.category.equals(Item.Category.RAW)
                || gatherCooldown(p.systemId, p.planetId, nodeId) > 0f) {
            return false;
        }
        float dx = p.x - node.x, dz = p.z - node.z;
        if (dx * dx + dz * dz > GatherNode.GATHER_RADIUS * GatherNode.GATHER_RADIUS || Math.abs(p.y - node.y) > 4f) {
            return false;
        }
        // Hostile worlds thin the hand-gather yield by their hazard severity (min 1).
        int yield = Math.max(1, Math.round(GatherNode.YIELD * (1f - planet.hazard.severity)));
        p.addItem(node.item, yield);
        if (p.systemId == 0 && p.planetId == 0) {
            gatherCooldowns.put(nodeId, GatherNode.RESPAWN_SECONDS);
        } else {
            frontierGatherCooldowns.computeIfAbsent(planetKey(p.systemId, p.planetId), k -> new LinkedHashMap<>())
                    .put(nodeId, GatherNode.RESPAWN_SECONDS);
        }
        log.add("gather:" + playerId + ":" + planet.key() + ":" + nodeId + ":" + node.item.id());
        return true;
    }

    /**
     * Advances gather-node respawn timers on every world. Returns true when at least one node just
     * became ready again (hosts use this to mark the snapshot dirty).
     */
    public boolean stepGather(float dt) {
        if (dt <= 0f) {
            return false;
        }
        boolean finished = stepGatherMap(gatherCooldowns, dt);
        var outer = frontierGatherCooldowns.entrySet().iterator();
        while (outer.hasNext()) {
            var en = outer.next();
            if (stepGatherMap(en.getValue(), dt)) {
                finished = true;
            }
            if (en.getValue().isEmpty()) {
                outer.remove();
            }
        }
        return finished;
    }

    private static boolean stepGatherMap(Map<Integer, Float> map, float dt) {
        boolean finished = false;
        var it = map.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            float left = en.getValue() - dt;
            if (left <= 0f) {
                it.remove();
                finished = true;
            } else {
                en.setValue(left);
            }
        }
        return finished;
    }

    // ------------------------------------------------------------------ v0.8 outposts v2

    private void forEachBasePlanet(java.util.function.BiConsumer<Integer, Integer> fn) {
        java.util.TreeMap<String, int[]> counts = new java.util.TreeMap<>();
        for (Structure st : structures.values()) {
            String key = planetKey(st.systemId, st.planetId);
            int[] c = counts.computeIfAbsent(key, k -> new int[] {st.systemId, st.planetId});
            c[0] = st.systemId;
            c[1] = st.planetId;
        }
        for (int[] c : counts.values()) {
            fn.accept(c[0], c[1]);
        }
    }

    /** Per-planet outpost state (lazily created; storage/buffer persist in snapshots). */
    public PlanetBase planetBase(int systemId, int planetId) {
        return planetBases.computeIfAbsent(planetKey(systemId, planetId), k -> new PlanetBase());
    }

    public PlanetBase planetBaseOrNull(int systemId, int planetId) {
        return planetBases.get(planetKey(systemId, planetId));
    }

    public int outpostStorageCapacity(int systemId, int planetId) {
        return BASE_STORAGE_CAPACITY + structureCountOnPlanet(StructureType.STORAGE_LOCKER, systemId, planetId)
                * LOCKER_STORAGE_CAPACITY;
    }

    public int outpostSolarPower(int systemId, int planetId) {
        return structureCountOnPlanet(StructureType.SOLAR_ARRAY, systemId, planetId) * SOLAR_POWER_UNITS;
    }

    /** Extractors currently supplied by solar arrays (power is shared across that planet's base). */
    public int outpostPoweredExtractors(int systemId, int planetId) {
        int extractors = structureCountOnPlanet(StructureType.EXTRACTOR, systemId, planetId);
        int solar = outpostSolarPower(systemId, planetId);
        return Math.min(extractors, solar / EXTRACTOR_POWER_USE);
    }

    public float outpostProductionRate(int systemId, int planetId) {
        return outpostPoweredExtractors(systemId, planetId) * EXTRACTOR_RATE;
    }

    /** One-line status for HUD/crafting panels. */
    public String outpostSummary(int systemId, int planetId) {
        Planet planet = universe().planet(systemId, planetId);
        PlanetBase base = planetBase(systemId, planetId);
        return String.format(java.util.Locale.ROOT,
                "EXTRACTORS %d/%d powered  |  BUFFER %d  |  STORAGE %d/%d  |  LINKS %d  |  %s",
                outpostPoweredExtractors(systemId, planetId),
                structureCountOnPlanet(StructureType.EXTRACTOR, systemId, planetId),
                base.buffer, base.storageTotal(), outpostStorageCapacity(systemId, planetId),
                structureCountOnPlanet(StructureType.CARGO_LINK, systemId, planetId),
                planet != null ? planet.primaryResource().displayName : "-");
    }

    /**
     * Host outpost tick: powered extractors accumulate the planet's primary raw resource; a Cargo
     * Link route moves the buffer into the planet's storage (capacity from base + lockers). Deterministic.
     * Returns true when anything was produced or routed.
     */
    public boolean stepOutposts(float dt) {
        if (dt <= 0f || Float.isNaN(dt)) {
            return false;
        }
        boolean[] changed = {false};
        forEachBasePlanet((systemId, planetId) -> {
            int extractors = structureCountOnPlanet(StructureType.EXTRACTOR, systemId, planetId);
            if (extractors <= 0) {
                return;
            }
            Planet planet = universe().planet(systemId, planetId);
            if (planet == null) {
                return;
            }
            Item item = planet.primaryResource();
            PlanetBase base = planetBase(systemId, planetId);
            base.bufferItem = item;
            base.simulatedSeconds += dt;
            int links = structureCountOnPlanet(StructureType.CARGO_LINK, systemId, planetId);
            // Cargo Links route the existing extractor buffer first.
            if (links > 0 && base.buffer > 0) {
                int free = Math.max(0, outpostStorageCapacity(systemId, planetId) - base.storageTotal());
                int moved = Math.min(base.buffer, free);
                if (moved > 0) {
                    base.storage.merge(item, moved, Integer::sum);
                    base.buffer -= moved;
                    changed[0] = true;
                }
            }
            int powered = outpostPoweredExtractors(systemId, planetId);
            if (powered > 0) {
                base.carry += powered * EXTRACTOR_RATE * dt;
                int made = (int) Math.floor(base.carry);
                if (made > 0) {
                    base.carry -= made;
                    // Powered output flows straight into storage when a Cargo Link is online.
                    if (links > 0) {
                        int free = Math.max(0, outpostStorageCapacity(systemId, planetId) - base.storageTotal());
                        int direct = Math.min(made, free);
                        if (direct > 0) {
                            base.storage.merge(item, direct, Integer::sum);
                            made -= direct;
                            changed[0] = true;
                        }
                    }
                    if (made > 0) {
                        int room = Math.max(0, (int) EXTRACTOR_BUFFER_CAP - base.buffer);
                        int stored = Math.min(room, made);
                        if (stored > 0) {
                            base.buffer += stored;
                            changed[0] = true;
                        }
                    }
                }
            }
        });
        return changed[0];
    }

    /** Offline catch-up for outposts (capped at {@link #MAX_OFFLINE_CATCHUP_SECONDS}). */
    public boolean catchUpOutposts(float offlineSeconds) {
        if (offlineSeconds <= 0f || Float.isNaN(offlineSeconds)) {
            return false;
        }
        return stepOutposts(Math.min(offlineSeconds, MAX_OFFLINE_CATCHUP_SECONDS));
    }

    /** Collects a planet's stored outpost resources into the player's crafting inventory (surface only). */
    public boolean collectBase(int playerId) {
        Player p = players.get(playerId);
        if (p == null) {
            return false;
        }
        Ship ship = playerShip(playerId);
        if (ship != null && ship.inOrbit) {
            return false;
        }
        PlanetBase base = planetBases.get(planetKey(p.systemId, p.planetId));
        if (base == null || base.storageTotal() <= 0) {
            return false;
        }
        int moved = 0;
        for (Map.Entry<Item, Integer> en : new ArrayList<>(base.storage.entrySet())) {
            if (en.getValue() != null && en.getValue() > 0) {
                p.addItem(en.getKey(), en.getValue());
                moved += en.getValue();
            }
        }
        base.storage.clear();
        log.add("collect:" + playerId + ":" + planetKey(p.systemId, p.planetId) + ":" + moved);
        return moved > 0;
    }

    // ------------------------------------------------------------------ v0.8 grav jumps & travel

    public float jumpRange(Ship ship) {
        return ship == null ? 0f : ShipBlueprint.jumpRangeLy(ship.blueprint.stats(), ship.power());
    }

    /** Plain-language reason a jump cannot start, or null when the route is valid. */
    public String jumpBlockReason(int playerId, int systemId, int planetId) {
        Player p = players.get(playerId);
        if (p == null) {
            return "Not in world";
        }
        Ship ship = playerShip(playerId);
        if (ship == null || !ship.inOrbit) {
            return "Launch to orbit first";
        }
        if (p.seat != Seat.PILOT || p.interior) {
            return "Take the pilot seat to jump";
        }
        if (p.aboardShipId != 0 && p.aboardShipId != ship.id) {
            return "Only the ship's helm can jump";
        }
        Planet dest = universe().planet(systemId, planetId);
        if (dest == null) {
            return "Unknown destination";
        }
        if (ship.systemId == systemId && ship.planetId == planetId) {
            return "Already at destination";
        }
        if (ship.blueprint.count(ShipModule.GRAV) <= 0) {
            return "GRAV DRIVE required - install a Grav Drive Kit";
        }
        ShipPower power = ship.power();
        if (power.pips(ShipPower.Channel.GRAV) <= 0) {
            return "ROUTE GRAV POWER (0 pips)";
        }
        float range = jumpRange(ship);
        if (ship.systemId != systemId) {
            float dist = universe().distanceLy(ship.systemId, systemId);
            if (dist > range + 1e-3f) {
                return String.format(java.util.Locale.ROOT, "OUT OF RANGE - %.1f ly > %.1f ly", dist, range);
            }
        }
        if (ship.jumpCooldown > 0f) {
            return String.format(java.util.Locale.ROOT, "JUMP DRIVE COOLDOWN %.1fs", ship.jumpCooldown);
        }
        if (ship.gravCharge < JUMP_CHARGE_COST - 1e-3f) {
            return "GRAV CHARGE " + Math.round(Math.max(0f, Math.min(1f, ship.gravCharge)) * 100f) + "%";
        }
        return null;
    }

    public boolean canJump(int playerId, int systemId, int planetId) {
        return jumpBlockReason(playerId, systemId, planetId) == null;
    }

    public static float jumpTravelSeconds(Universe universe, int fromSystem, int toSystem) {
        if (universe == null || fromSystem == toSystem) {
            return JUMP_INTRA_SECONDS;
        }
        float d = universe.distanceLy(fromSystem, toSystem);
        if (!Float.isFinite(d)) {
            return JUMP_INTER_SECONDS;
        }
        return JUMP_INTER_SECONDS + d * 0.5f;
    }

    /** Host-authoritative grav jump: validates drive/GRAV power/range/charge, consumes charge and travels. */
    public boolean jumpTo(int playerId, int systemId, int planetId) {
        String reason = jumpBlockReason(playerId, systemId, planetId);
        if (reason != null) {
            return false;
        }
        Player p = players.get(playerId);
        Ship ship = playerShip(playerId);
        if (p == null || ship == null) {
            return false;
        }
        float time = jumpTravelSeconds(universe(), ship.systemId, systemId);
        ship.gravCharge = 0f;
        ship.jumpCooldown = time;
        ship.miningCooldown = 0f;
        ship.systemId = systemId;
        ship.planetId = planetId;
        ship.x = 0f;
        ship.y = 10f;
        ship.z = 120f;
        ship.yawDeg = 0f;
        ship.pitchDeg = 0f;
        ship.rollDeg = 0f;
        ship.throttle = 0.35f;
        for (Player q : players.values()) {
            if (q.id == ship.ownerId || q.aboardShipId == ship.id) {
                q.systemId = systemId;
                q.planetId = planetId;
                q.interior = false;
                if (q.id == playerId) {
                    q.seat = Seat.PILOT;
                }
            }
        }
        log.add("jump:" + playerId + ":" + systemId + ":" + planetId + ":" + time);
        return true;
    }

    // ------------------------------------------------------------------ v0.8 asteroid belt mining

    public int cargoCapacity(Ship ship) {
        return BASE_CARGO_CAPACITY + (ship == null ? 0 : ship.blueprint.stats().cargo);
    }

    public int cargoUsed(Ship ship) {
        return ship == null ? 0 : ship.cargoUsed();
    }

    /**
     * Deterministic shared asteroid belt for a star system. Positions/radii mirror
     * OrbitSimulation's seed-20261 field (same xoshiro stream) so mining targets line up with the
     * rocks rendered by OrbitScene while resource yields follow the planet/system profile.
     */
    public Map<Integer, AsteroidNode> systemAsteroids(int systemId) {
        Map<Integer, AsteroidNode> field = asteroidFields.get(systemId);
        if (field != null) {
            return field;
        }
        field = new LinkedHashMap<>();
        StarSystem system = universe().system(systemId);
        Planet profile = system != null ? system.primary() : universe().startPlanet();
        Rng fieldRng = new Rng(SHARED_BELT_SEED ^ 0x51A7BEEFL);
        Rng yieldRng = new Rng(seed ^ (0xAB1D5EEDL + systemId * 0x9E3779B97F4A7C15L));
        float[] weights = new float[Planet.RAW_ITEMS.length];
        float sum = 0f;
        for (int i = 0; i < weights.length; i++) {
            weights[i] = 0.15f + profile.rawWeight(Planet.RAW_ITEMS[i]);
            sum += weights[i];
        }
        for (int i = 0; i < 34; i++) {
            AsteroidNode a = new AsteroidNode();
            a.id = i;
            a.systemId = systemId;
            float ang = fieldRng.range(0f, (float) Math.PI * 2f);
            float rad = fieldRng.range(120f, 760f);
            float y = fieldRng.range(-90f, 130f);
            a.x = (float) Math.cos(ang) * rad;
            a.z = -160f + (float) Math.sin(ang) * rad;
            a.y = y;
            // Keep the launch corridor and station clear (same rule as OrbitSimulation.buildField).
            float dDock = dist3(a.x, a.y, a.z, 0f, 20f, 150f);
            float dStation = dist3(a.x, a.y, a.z, ORBIT_STATION_X, ORBIT_STATION_Y, ORBIT_STATION_Z);
            if (dDock < 95f || dStation < 140f) {
                a.y += 60f;
                a.z -= 120f;
            }
            a.radius = fieldRng.range(5f, 18f);
            fieldRng.range(0f, 360f); // yaw (matches buildField's rng consumption)
            float roll = yieldRng.nextFloat() * sum;
            int pick = 0;
            for (int k = 0; k < weights.length; k++) {
                roll -= weights[k];
                pick = k;
                if (roll <= 0f) {
                    break;
                }
            }
            a.resource = Planet.RAW_ITEMS[pick];
            a.remaining = ASTEROID_MAX_HITS;
            a.respawnTimer = 0f;
            field.put(a.id, a);
        }
        asteroidFields.put(systemId, field);
        return field;
    }

    public String miningBlockReason(int playerId, int asteroidId) {
        Player p = players.get(playerId);
        if (p == null) {
            return "Not in world";
        }
        Ship ship = playerShip(playerId);
        if (ship == null || !ship.inOrbit) {
            return "Launch to orbit first";
        }
        if (p.seat != Seat.PILOT || p.interior) {
            return "Take the pilot seat to mine";
        }
        if (p.aboardShipId != 0 && p.aboardShipId != ship.id) {
            return "Only the ship's helm can mine";
        }
        if (ship.blueprint.count(ShipModule.MINER) <= 0) {
            return "MINING LASER required - install a Miner Kit";
        }
        if (!ship.power().weaponsOnline()) {
            return "WPN POWER offline - route reactor power to weapons";
        }
        if (ship.miningCooldown > 0f) {
            return String.format(java.util.Locale.ROOT, "MINING LASER cooling %.1fs", ship.miningCooldown);
        }
        if (ship.cargoUsed() >= cargoCapacity(ship)) {
            return "CARGO HOLD FULL (" + ship.cargoUsed() + "/" + cargoCapacity(ship) + ")";
        }
        AsteroidNode node = systemAsteroids(ship.systemId).get(asteroidId);
        if (node == null || !node.alive()) {
            return "Asteroid depleted";
        }
        float d = dist3(ship.x, ship.y, ship.z, node.x, node.y, node.z);
        if (d > MINE_RANGE) {
            return String.format(java.util.Locale.ROOT, "OUT OF MINING RANGE (%.0f m > %.0f m)", d, MINE_RANGE);
        }
        return null;
    }

    /**
     * Host-authoritative mining laser shot: validates MINER module, WPN power, cooldown, asteroid
     * range/depletion and ship cargo capacity, then feeds raw ore into the ship hold and the
     * player's crafting inventory.
     */
    public boolean mineAsteroid(int playerId, int asteroidId) {
        String reason = miningBlockReason(playerId, asteroidId);
        if (reason != null) {
            return false;
        }
        Player p = players.get(playerId);
        Ship ship = playerShip(playerId);
        if (p == null || ship == null) {
            return false;
        }
        AsteroidNode node = systemAsteroids(ship.systemId).get(asteroidId);
        Item item = node.resource;
        int amount = 1 + ((node.id + node.remaining) & 1);
        int room = Math.max(0, cargoCapacity(ship) - ship.cargoUsed());
        amount = Math.min(amount, room);
        if (amount <= 0) {
            return false;
        }
        ship.cargo.merge(item, amount, Integer::sum);
        p.addItem(item, amount);
        node.remaining = Math.max(0, node.remaining - 1);
        if (node.remaining <= 0) {
            node.respawnTimer = ASTEROID_RESPAWN;
        }
        int miners = Math.max(1, ship.blueprint.count(ShipModule.MINER));
        ship.miningCooldown = Math.max(0.35f, MINE_COOLDOWN / miners);
        log.add("mine:" + playerId + ":" + asteroidId + ":" + item.id() + ":" + amount);
        return true;
    }

    /** Maximum installable count for each ship module in the simple assembly layout. */
    public static int maxInstallable(ShipModule module) {
        return switch (module) {
            case COCKPIT, ENGINE, THRUSTER, SHIELD, CANNON, CARGO, MINER -> 1;
            case POWER, GRAV -> 2; // extra reactor powers a grav drive; a second grav drive extends range
            case HULL -> 0;  // hull plating is part of the frame; no separate hull kit
        };
    }

    /** Fixed grid cell (x,y,z) for the n-th installed copy of a module in the simple assembly layout. */
    public static int[] installCell(ShipModule module, int index) {
        return switch (module) {
            case COCKPIT -> new int[] {0, 0, 0};
            case ENGINE -> new int[] {0, 0, -1};
            case THRUSTER -> new int[] {0, 0, 1};
            case POWER -> index == 0 ? new int[] {1, 0, 0} : new int[] {-1, 0, 0};
            case SHIELD -> new int[] {0, 1, 0};
            case CANNON -> new int[] {1, 0, -1};
            case CARGO -> new int[] {0, -1, 0};
            case MINER -> new int[] {2, 0, 0};
            case GRAV -> index == 0 ? new int[] {0, 0, -2} : new int[] {0, 0, -3};
            case HULL -> new int[] {0, 1, 1};
        };
    }

    public int installedCount(int playerId, ShipModule module) {
        Ship ship = playerShip(playerId);
        return ship == null ? 0 : ship.blueprint.count(module);
    }

    /**
     * True when the player's ship can be improved with the matching kit right now (not counting
     * the kit itself): Starbase Core placed (or creative), below the slot cap, and a free cell.
     */
    public boolean canInstall(int playerId, ShipModule module) {
        Player p = players.get(playerId);
        Item kit = module != null ? Item.kitForModule(module) : null;
        if (p == null || kit == null) {
            return false;
        }
        if (!creative && !hasStructure(StructureType.STARBASE_CORE)) {
            return false;
        }
        int have = installedCount(playerId, module);
        if (have >= maxInstallable(module)) {
            return false;
        }
        return true;
    }

    /**
     * Installs a ship system from its crafted kit into the auto-laid-out blueprint. Survival
     * consumes one kit item; creative worlds still need the kit (crafting is free there). Requires
     * a placed Starbase Core outside creative mode. OrbitSimulation/OrbitScene read the resulting
     * {@link ShipBlueprint} unchanged.
     */
    public boolean installModule(int playerId, ShipModule module) {
        Player p = players.get(playerId);
        if (p == null || module == null || !canInstall(playerId, module)) {
            return false;
        }
        Item kit = Item.kitForModule(module);
        if (kit == null || p.countItem(kit) < 1) {
            return false;
        }
        int index = installedCount(playerId, module);
        int[] cell = installCell(module, index);
        Ship ship = getOrCreateShip(playerId);
        if (ship.blueprint.at(cell[0], cell[1], cell[2]) != null) {
            return false;
        }
        String baseName = ship.blueprint.name == null || ship.blueprint.name.isBlank() || ship.blueprint.name.endsWith(" Ship")
                ? p.name + "'s Ship" : ship.blueprint.name;
        ship.blueprint.name = baseName;
        if (!ship.blueprint.place(cell[0], cell[1], cell[2], module, null, true)) {
            return false;
        }
        ship.syncPowerCapacity();
        p.removeItem(kit, 1);
        log.add("install:" + playerId + ":" + module);
        return true;
    }

    /**
     * Places a crafted structure kit ~2.8 m in front of the player. Consumes one item (crafting is
     * free in creative worlds so the item is still required, keeping one code path). Rejects items
     * that are not structures, missing items, or spots too close to another structure.
     */
    public boolean placeStructure(int playerId, Item item) {
        Player p = players.get(playerId);
        StructureType type = StructureType.fromItem(item);
        if (p == null || type == null || p.countItem(item) < 1) {
            return false;
        }
        float yawRad = (float) Math.toRadians(p.yawDeg);
        float x = p.x + (float) Math.sin(yawRad) * 2.8f;
        float z = p.z - (float) Math.cos(yawRad) * 2.8f;
        for (Structure st : structures.values()) {
            if (st.systemId != p.systemId || st.planetId != p.planetId) {
                continue;
            }
            float dx = st.x - x, dz = st.z - z;
            float min = type == StructureType.STARBASE_CORE ? 4.0f : 2.6f;
            if (dx * dx + dz * dz < min * min) {
                return false;
            }
        }
        if (!p.removeItem(item, 1)) {
            return false;
        }
        Structure st = new Structure();
        st.id = nextStructureId++;
        st.ownerId = playerId;
        st.type = type;
        st.x = x;
        st.y = p.y;
        st.z = z;
        st.yawDeg = p.yawDeg;
        st.systemId = p.systemId;
        st.planetId = p.planetId;
        structures.put(st.id, st);
        log.add("place:" + playerId + ":" + type.name() + ":" + st.id + ":" + planetKey(st.systemId, st.planetId));
        return true;
    }

    /** True when the player has a valid, flight-ready ship (cockpit, engine, power, connectivity). */
    public boolean isFlightReady(int playerId) {
        Ship ship = playerShip(playerId);
        return ship != null && ship.blueprint.isValid();
    }

    /** Plain-language list of what still blocks launch for the ship assembly screen. */
    public List<String> flightReadinessIssues(int playerId) {
        Ship ship = playerShip(playerId);
        if (ship == null) {
            ship = new Ship();
            ship.x = 0;
            ship.y = 0;
            ship.z = 0;
            ship.inOrbit = false;
        }
        // An empty ship reports the blueprint's own validation messages ("Missing cockpit/engine"...).
        return ship.blueprint.validate();
    }

    /** Shared orbital raiders; lazily creates the deterministic starting wing if absent. */
    public Map<Integer, OrbitRaider> orbitRaiders() {
        ensureOrbitRaiders();
        return orbitRaiders;
    }

    private void ensureOrbitRaiders() {
        if (!orbitRaiders.isEmpty()) {
            return;
        }
        for (int i = 0; i < ORBIT_RAIDER_COUNT; i++) {
            OrbitRaider r = new OrbitRaider();
            r.id = i + 1;
            r.hp = r.maxHp;
            r.phase = (float) (i * 1.5707963) + 0.4f;
            r.alive = true;
            orbitRaiders.put(r.id, r);
        }
    }

    /**
     * Deterministic patrol position of a shared raider at orbital time {@code t}: a slightly
     * inclined circle around the relay station scaled by raider id, with the nose along the tangent.
     */
    public static void orbitRaiderPose(OrbitRaider r, float t, float[] out) {
        float ang = t * 0.16f + r.phase;
        float radius = 150f + r.id * 28f;
        float x = ORBIT_STATION_X + (float) Math.cos(ang) * radius;
        float y = ORBIT_STATION_Y + (float) Math.sin(t * 0.37f + r.phase) * (26f + r.id * 4f);
        float z = ORBIT_STATION_Z + (float) Math.sin(ang) * radius;
        // Tangent heading in the same yaw convention as flight (yaw 0 = -Z, positive = +X).
        float tx = -(float) Math.sin(ang), tz = (float) Math.cos(ang);
        float yaw = (float) Math.toDegrees(Math.atan2(tx, -tz));
        out[0] = x;
        out[1] = y;
        out[2] = z;
        out[3] = yaw;
    }

    // ------------------------------------------------------------------ NPC vessels & interiors

    /** Deterministic NPC trader/raider vessels; lazily creates the standard pair of each. */
    public Map<Integer, NpcShip> npcShips() {
        ensureNpcShips();
        return npcShips;
    }

    private void ensureNpcShips() {
        if (!npcShips.isEmpty()) {
            return;
        }
        String[] traders = {"Vesper Trader 'Mule'", "Helios Freighter 'Atlas'"};
        String[] raiders = {"Corsair Raider", "Marauder"};
        for (int i = 0; i < NPC_TRADER_COUNT; i++) {
            NpcShip n = new NpcShip();
            n.id = i + 1;
            n.name = traders[i];
            n.trader = true;
            n.maxHp = n.hp = 120f;
            n.phase = 0.7f + i * 1.9f;
            npcShips.put(n.id, n);
        }
        for (int i = 0; i < NPC_RAIDER_COUNT; i++) {
            NpcShip n = new NpcShip();
            n.id = NPC_TRADER_COUNT + i + 1;
            n.name = raiders[i];
            n.trader = false;
            n.maxHp = 90f + i * 30f;
            n.hp = n.maxHp;
            n.phase = 1.4f + i * 2.3f;
            npcShips.put(n.id, n);
        }
    }

    /** Deterministic orbit patrol pose (x, y, z, yawDeg) of an NPC vessel at orbital time t. */
    public static void orbitNpcPose(NpcShip n, float t, float[] out) {
        float ang = t * 0.085f + n.phase;
        float radius = 210f + n.id * 62f;
        float x = ORBIT_STATION_X + (float) Math.cos(ang) * radius;
        float y = ORBIT_STATION_Y + 18f + (float) Math.sin(t * 0.29f + n.phase) * (18f + n.id * 3f);
        float z = ORBIT_STATION_Z + (float) Math.sin(ang) * radius;
        float tx = -(float) Math.sin(ang), tz = (float) Math.cos(ang);
        float yaw = (float) Math.toDegrees(Math.atan2(tx, -tz));
        out[0] = x;
        out[1] = y;
        out[2] = z;
        out[3] = yaw;
    }

    /** Pose of an NPC vessel at the current shared orbital time. */
    public float[] npcPose(int npcId) {
        NpcShip n = npcShips().get(npcId);
        float[] pose = new float[4];
        if (n != null) {
            orbitNpcPose(n, orbitTime, pose);
        }
        return pose;
    }

    /** Blueprint of the ship/NPC a player is currently aboard, or null. */
    public ShipBlueprint blueprintAboard(Player p) {
        if (p == null || p.aboardShipId == 0) {
            return null;
        }
        if (p.aboardShipId > 0) {
            Ship s = ships.get(p.aboardShipId);
            return s == null ? null : s.blueprint;
        }
        NpcShip n = npcShips().get(-p.aboardShipId);
        return n == null ? null : n.blueprint();
    }

    /** Interior layout of the ship/NPC a player is aboard, or null. */
    public ShipInteriorLayout layoutAboard(Player p) {
        ShipBlueprint bp = blueprintAboard(p);
        return bp == null ? null : ShipInteriorLayout.fromBlueprint(bp);
    }

    /** Players currently aboard the given ship id (owner or NPC id, same encoding as aboardShipId). */
    public List<Player> playersAboard(int aboardId) {
        List<Player> out = new ArrayList<>();
        for (Player p : players.values()) {
            if (p.aboardShipId == aboardId) {
                out.add(p);
            }
        }
        return out;
    }

    /** True when the player is seated at the helm of their own orbiting ship. */
    public boolean isPilotingOwnShip(int playerId) {
        Player p = players.get(playerId);
        Ship own = playerShip(playerId);
        return p != null && own != null && own.inOrbit && p.seat == Seat.PILOT
                && (p.aboardShipId == own.id || p.aboardShipId == 0) && !p.interior;
    }

    /**
     * Prepares a snapshot loaded by the local host for continued play (CONTINUE SANDBOX or the host
     * lobby load key): the host owns player 0, every ship is back at the outpost pad (no live orbit
     * session survives a save) and any missing host player entry is recreated.
     */
    public SandboxWorld prepareForHost(String hostName) {
        hostId = 0;
        localPlayerIdCheck();
        if (!players.containsKey(0)) {
            join(0, hostName == null || hostName.isBlank() ? "Pathfinder" : hostName);
        }
        for (Ship ship : ships.values()) {
            ship.inOrbit = false;
            ship.throttle = 0f;
            ship.gunnerCooldown = 0f;
        }
        for (Player p : players.values()) {
            p.aboardShipId = 0;
            p.interior = false;
            p.seat = Seat.NONE;
        }
        for (int id : structures.keySet()) {
            nextStructureId = Math.max(nextStructureId, id + 1);
        }
        return this;
    }

    private void localPlayerIdCheck() {
        // World invariants only; kept as a named hook so snapshot import stays explicit.
        if (nextPlayerId <= 0) {
            nextPlayerId = 1;
        }
        for (int id : players.keySet()) {
            nextPlayerId = Math.max(nextPlayerId, id + 1);
        }
    }

    private static Item itemById(String id) {
        for (Item it : Item.values()) {
            if (it.id().equalsIgnoreCase(id)) {
                return it;
            }
        }
        return null;
    }

    /** Host tick for shared orbit: advances patrol clock, gunner cooldowns and raider respawns. */
    public void stepOrbit(float dt) {
        dt = Math.min(Math.max(dt, 0f), 0.25f);
        ensureOrbitRaiders();
        ensureNpcShips();
        orbitTime += dt;
        for (Ship ship : ships.values()) {
            if (ship.gunnerCooldown > 0f) {
                ship.gunnerCooldown = Math.max(0f, ship.gunnerCooldown - dt);
            }
            if (ship.jumpCooldown > 0f) {
                ship.jumpCooldown = Math.max(0f, ship.jumpCooldown - dt);
            }
            if (ship.miningCooldown > 0f) {
                ship.miningCooldown = Math.max(0f, ship.miningCooldown - dt);
            }
            if (ship.inOrbit && ship.gravCharge < 1f && ship.blueprint.count(ShipModule.GRAV) > 0) {
                float rate = ship.power().gravRatePerSec();
                if (rate > 0f) {
                    ship.gravCharge = Math.min(1f, ship.gravCharge + rate * dt);
                }
            }
        }
        for (Map<Integer, AsteroidNode> field : asteroidFields.values()) {
            for (AsteroidNode a : field.values()) {
                if (a.respawnTimer > 0f) {
                    a.respawnTimer = Math.max(0f, a.respawnTimer - dt);
                    if (a.respawnTimer <= 0f) {
                        a.remaining = ASTEROID_MAX_HITS;
                    }
                }
            }
        }
        for (OrbitRaider r : orbitRaiders.values()) {
            if (r.alive) {
                continue;
            }
            r.respawnTimer -= dt;
            if (r.respawnTimer <= 0f) {
                r.alive = true;
                r.hp = r.maxHp;
                r.respawnTimer = 0f;
            }
        }
    }

    /**
     * Host applies damage to a shared target: raider ids 1..4 hit the fighter wing; ids
     * {@code >= NPC_TARGET_BASE} hit NPC raiders (100 + npcId) and capture them at 0 hull.
     */
    public boolean applyOrbitHit(int playerId, int raiderId, float damage) {
        if (damage <= 0f || Float.isNaN(damage) || !players.containsKey(playerId)) {
            return false;
        }
        ensureOrbitRaiders();
        ensureNpcShips();
        if (raiderId >= NPC_TARGET_BASE) {
            NpcShip n = npcShips.get(raiderId - NPC_TARGET_BASE);
            if (n == null || n.trader || !n.aliveTarget()) {
                return false;
            }
            float dmg = Math.min(damage, ORBIT_RAIDER_MAX_HIT);
            n.hp = Math.max(0f, n.hp - dmg);
            if (n.hp <= 0f) {
                n.captured = true;
                log.add("orbitcapture:" + n.id + ":" + playerId);
            }
            return true;
        }
        OrbitRaider r = orbitRaiders.get(raiderId);
        if (r == null || !r.alive) {
            return false;
        }
        float dmg = Math.min(damage, ORBIT_RAIDER_MAX_HIT);
        r.hp -= dmg;
        if (r.hp <= 0f) {
            r.hp = 0f;
            r.alive = false;
            r.respawnTimer = ORBIT_RAIDER_RESPAWN;
            orbitKills++;
            log.add("orbitkill:" + raiderId + ":" + playerId);
        }
        return true;
    }

    public Player join(int id, String name) {
        Player existed = players.get(id);
        if (existed != null) {
            existed.name = name;
            return existed;
        }
        Player p = new Player();
        p.id = id;
        p.name = name == null || name.isBlank() ? "Pathfinder-" + id : name;
        p.x = 2.6f;
        p.y = 6f;
        p.z = 24.5f;
        players.put(id, p);
        if (players.size() == 1 && !players.containsKey(hostId)) {
            hostId = id;
        }
        nextPlayerId = Math.max(nextPlayerId, id + 1);
        log.add("join:" + id + ":" + p.name);
        return p;
    }

    public void removePlayer(int id) {
        Player removed = players.remove(id);
        if (removed == null) {
            return;
        }
        // Land the departing player's ships and release anyone aboard them (or aboard someone else's).
        for (Ship s : ships.values()) {
            if (s.ownerId != id) {
                continue;
            }
            s.inOrbit = false;
            s.throttle = 0f;
            for (Player q : players.values()) {
                if (q.aboardShipId != s.id) {
                    continue;
                }
                q.interior = false;
                Ship own = playerShip(q.id);
                if (own != null && own.id != s.id && own.inOrbit) {
                    q.aboardShipId = own.id;
                    q.seat = Seat.PILOT;
                } else {
                    q.aboardShipId = 0;
                    q.seat = Seat.NONE;
                }
            }
        }
        if (removed.aboardShipId != 0) {
            Ship aboard = ships.get(Math.abs(removed.aboardShipId));
            if (aboard != null && aboard.ownerId == id) {
                aboard.inOrbit = false;
            }
        }
        log.add("leave:" + id);
    }

    public void movePlayer(int id, float x, float y, float z, float yawDeg, float pitchDeg) {
        Player p = players.get(id);
        if (p == null) {
            return;
        }
        p.x = x;
        p.y = y;
        p.z = z;
        p.yawDeg = yawDeg;
        p.pitchDeg = pitchDeg;
    }

    /** Host and (when unlocked) everyone can spawn/build; locking restricts edits to the host. */
    public boolean canBuild(int playerId) {
        return !locked || playerId == hostId;
    }

    /** The player's active vessel (falls back to the first owned ship for legacy single-ship saves). */
    public Ship playerShip(int playerId) {
        Player p = players.get(playerId);
        if (p != null && p.activeShipId != 0) {
            Ship active = ships.get(p.activeShipId);
            if (active != null && active.ownerId == playerId) {
                return active;
            }
        }
        for (Ship s : ships.values()) {
            if (s.ownerId == playerId) {
                return s;
            }
        }
        return null;
    }

    /** Applies a host command string (also used by the net command channel). Returns true if accepted. */
    public boolean applyCommand(int playerId, String cmd) {
        if (cmd == null) {
            return false;
        }
        if (cmd.startsWith("move:")) {
            String[] p = cmd.substring(5).split(",");
            if (p.length >= 5 && players.containsKey(playerId)) {
                try {
                    movePlayer(playerId, f(p[0]), f(p[1]), f(p[2]), f(p[3]), f(p[4]));
                    return true;
                } catch (NumberFormatException e) {
                    return false;
                }
            }
            return false;
        }
        if (cmd.startsWith("spawn:")) {
            if (!canBuild(playerId)) {
                return false;
            }
            String[] p = cmd.substring(6).split(",");
            if (p.length < 4) {
                return false;
            }
            try {
                return spawnProp(playerId, p[0], f(p[1]), f(p[2]), f(p[3]), p.length > 4 ? f(p[4]) : 0f) != null;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.startsWith("remove:")) {
            if (!canBuild(playerId)) {
                return false;
            }
            try {
                Prop removed = props.remove(Integer.parseInt(cmd.substring(7).trim()));
                if (removed != null) {
                    log.add("remove:" + removed.id);
                    return true;
                }
            } catch (NumberFormatException ignored) {
            }
            return false;
        }
        if (cmd.startsWith("explode:")) {
            if (!canBuild(playerId)) {
                return false;
            }
            String[] p = cmd.substring(8).split(",");
            if (p.length < 4) {
                return false;
            }
            try {
                return explode(f(p[0]), f(p[1]), f(p[2]), f(p[3]));
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.startsWith("build:")) {
            // Legacy grid-builder command is creative-only since v0.5 (survival uses craft/install).
            if (!canBuild(playerId) || !creative) {
                return false;
            }
            String[] p = cmd.substring(6).split(",");
            if (p.length < 4) {
                return false;
            }
            try {
                return build(playerId, Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()),
                        Integer.parseInt(p[2].trim()), ShipModule.valueOf(p[3].trim().toUpperCase()));
            } catch (IllegalArgumentException e) {
                return false;
            }
        }
        if (cmd.equals("shipstarter")) {
            // Creative-only convenience: resets the player's ship to the classic Aurora-7. Survival
            // players must craft kits and install them at STARBASE SHIPWORKS.
            if (!creative || !canBuild(playerId)) {
                return false;
            }
            Player p = players.get(playerId);
            if (p == null) {
                return false;
            }
            Ship existing = playerShip(playerId);
            if (existing != null) {
                for (String cell : existing.blueprint.cells().keySet()) {
                    String[] xyz = cell.split(",");
                    existing.blueprint.remove(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]), null, true);
                }
                existing.blueprint.name = "Aurora-7";
            } else {
                existing = getOrCreateShip(playerId);
            }
            ShipBlueprint starter = ShipBlueprint.starterShip();
            for (java.util.Map.Entry<String, ShipModule> en : starter.cells().entrySet()) {
                String[] xyz = en.getKey().split(",");
                existing.blueprint.place(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]), en.getValue(), null, true);
            }
            existing.power = null;
            existing.syncPowerCapacity();
            if (p.activeShipId == 0) {
                p.activeShipId = existing.id;
            }
            log.add("shipstarter:" + playerId);
            return true;
        }
        if (cmd.startsWith("gather:")) {
            try {
                return gather(playerId, Integer.parseInt(cmd.substring(7).trim()));
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.startsWith("craft:")) {
            if (!canBuild(playerId)) {
                return false;
            }
            return craft(playerId, cmd.substring(6).trim());
        }
        if (cmd.startsWith("install:")) {
            if (!canBuild(playerId)) {
                return false;
            }
            try {
                return installModule(playerId, ShipModule.valueOf(cmd.substring(8).trim().toUpperCase(java.util.Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                return false;
            }
        }
        if (cmd.startsWith("place:")) {
            if (!canBuild(playerId)) {
                return false;
            }
            try {
                return placeStructure(playerId, Item.valueOf(cmd.substring(6).trim().toUpperCase(java.util.Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                return false;
            }
        }
        if (cmd.startsWith("orbit:")) {
            // Player ship orbital pose: orbit:x,y,z,yaw,pitch,roll,throttle
            Player p = players.get(playerId);
            Ship ship = playerShip(playerId);
            if (p == null) {
                return false;
            }
            if (ship == null || !ship.blueprint.isValid()) {
                // No free starter ship in v0.5: launch only a flight-ready assembled hull.
                return false;
            }
            // A passenger's pose uploads must never steer their own coasting ship.
            if (p.aboardShipId != 0 && p.aboardShipId != ship.id) {
                return false;
            }
            String[] q = cmd.substring(6).split(",");
            if (q.length < 7) {
                return false;
            }
            try {
                ship.x = f(q[0]);
                ship.y = f(q[1]);
                ship.z = f(q[2]);
                ship.yawDeg = f(q[3]);
                ship.pitchDeg = f(q[4]);
                ship.rollDeg = f(q[5]);
                ship.throttle = Math.max(0f, Math.min(1f, f(q[6])));
                ship.inOrbit = true;
                ship.systemId = p.systemId;
                ship.planetId = p.planetId;
                p.activeShipId = ship.id;
                p.aboardShipId = ship.id;
                p.seat = Seat.PILOT;
                p.interior = false;
                return true;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.equals("orbitdock")) {
            Ship ship = playerShip(playerId);
            if (ship == null) {
                return false;
            }
            ship.inOrbit = false;
            ship.throttle = 0f;
            ship.gunnerCooldown = 0f;
            // Everyone aboard this vessel is released: the pilot lands, passengers return to their own ships.
            List<Player> aboard = playersAboard(ship.id);
            for (Player q : aboard) {
                q.interior = false;
                q.systemId = ship.systemId;
                q.planetId = ship.planetId;
                if (q.id == playerId) {
                    q.aboardShipId = 0;
                    q.seat = Seat.NONE;
                    continue;
                }
                Ship own = playerShip(q.id);
                if (own != null && own.id != ship.id && own.inOrbit) {
                    q.aboardShipId = own.id;
                    q.seat = Seat.PILOT;
                } else {
                    q.aboardShipId = 0;
                    q.seat = Seat.NONE;
                }
            }
            // Ore in the ship hold is unloaded into the outpost inventory on landing.
            if (!ship.cargo.isEmpty()) {
                ship.cargo.clear();
            }
            return true;
        }
        if (cmd.startsWith("interior:")) {
            return applyInteriorCommand(playerId, cmd.substring(9));
        }
        if (cmd.equals("pilot")) {
            Player p = players.get(playerId);
            Ship ship = playerShip(playerId);
            if (p == null || ship == null || !ship.inOrbit || p.aboardShipId != ship.id) {
                return false;
            }
            p.interior = false;
            p.seat = Seat.PILOT;
            return true;
        }
        if (cmd.startsWith("board:")) {
            String[] q = cmd.substring(6).split(",");
            if (q.length < 2) {
                return false;
            }
            try {
                int targetId = Integer.parseInt(q[1].trim());
                if (q[0].trim().equalsIgnoreCase("ship")) {
                    return boardPlayerShip(playerId, targetId);
                }
                if (q[0].trim().equalsIgnoreCase("npc")) {
                    return boardNpcShip(playerId, targetId);
                }
            } catch (NumberFormatException e) {
                return false;
            }
            return false;
        }
        if (cmd.startsWith("comeaboard:")) {
            try {
                return inviteAboard(playerId, Integer.parseInt(cmd.substring(11).trim()));
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.equals("leaveaboard")) {
            return leaveAboard(playerId);
        }
        if (cmd.startsWith("gunner:")) {
            try {
                return toggleGunner(playerId, Integer.parseInt(cmd.substring(7).trim()));
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.equals("sitgunner")) {
            return toggleSelfGunner(playerId);
        }
        if (cmd.startsWith("gunnerfire:")) {
            return gunnerFire(playerId, cmd.substring(11));
        }
        if (cmd.startsWith("power:")) {
            return applyPowerCommand(playerId, cmd.substring(6));
        }
        if (cmd.startsWith("trade:")) {
            String[] q = cmd.substring(6).split(",");
            if (q.length < 2) {
                return false;
            }
            try {
                return tradeWithNpc(playerId, Integer.parseInt(q[0].trim()), q[1].trim());
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.startsWith("commandeer:")) {
            try {
                return commandeerNpc(playerId, Integer.parseInt(cmd.substring(11).trim()));
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.startsWith("jump:")) {
            String[] q = cmd.substring(5).split(",");
            if (q.length < 2) {
                return false;
            }
            try {
                return jumpTo(playerId, Integer.parseInt(q[0].trim()), Integer.parseInt(q[1].trim()));
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.startsWith("mine:")) {
            try {
                return mineAsteroid(playerId, Integer.parseInt(cmd.substring(5).trim()));
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.equals("collect")) {
            return collectBase(playerId);
        }
        if (cmd.startsWith("orbithit:")) {
            String[] q = cmd.substring(9).split(",");
            if (q.length < 2) {
                return false;
            }
            try {
                return applyOrbitHit(playerId, Integer.parseInt(q[0].trim()), f(q[1]));
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (cmd.startsWith("unbuild:")) {
            if (!canBuild(playerId) || !creative) {
                return false;
            }
            String[] p = cmd.substring(8).split(",");
            if (p.length < 3) {
                return false;
            }
            try {
                return unbuild(playerId, Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim()));
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ v0.7 interior / docking / crew helpers

    private static float dist3(float ax, float ay, float az, float bx, float by, float bz) {
        float dx = ax - bx, dy = ay - by, dz = az - bz;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static boolean finite(float v) {
        return !Float.isNaN(v) && !Float.isInfinite(v);
    }

    /** Clamps a player's interior pose to the walkable deck of the ship they are aboard. */
    private boolean applyInteriorCommand(int playerId, String args) {
        Player p = players.get(playerId);
        if (p == null) {
            return false;
        }
        String[] q = args.split(",");
        if (q.length < 4) {
            return false;
        }
        float x, z, yaw, pitch;
        try {
            x = f(q[0]);
            z = f(q[1]);
            yaw = f(q[2]);
            pitch = f(q[3]);
        } catch (NumberFormatException e) {
            return false;
        }
        if (!finite(x) || !finite(z) || !finite(yaw) || !finite(pitch)) {
            return false;
        }
        if (p.aboardShipId == 0) {
            Ship own = playerShip(playerId);
            if (own == null || !own.inOrbit || !own.blueprint.isValid()) {
                return false;
            }
            p.aboardShipId = own.id;
            p.seat = Seat.PILOT;
            ShipInteriorLayout l = ShipInteriorLayout.fromBlueprint(own.blueprint);
            p.interiorX = l.standX;
            p.interiorZ = l.standZ;
            p.interiorYawDeg = l.standYawDeg;
            p.interiorPitchDeg = 0f;
        }
        ShipBlueprint bp = blueprintAboard(p);
        if (bp == null) {
            return false;
        }
        ShipInteriorLayout layout = ShipInteriorLayout.fromBlueprint(bp);
        float[] c = layout.clamp(x, z);
        p.interiorX = c[0];
        p.interiorZ = c[1];
        p.interiorYawDeg = yaw;
        p.interiorPitchDeg = Math.max(-InteriorWalker.MAX_PITCH, Math.min(InteriorWalker.MAX_PITCH, pitch));
        p.interior = true;
        if (p.seat == Seat.NONE) {
            Ship own = playerShip(playerId);
            p.seat = (own != null && p.aboardShipId == own.id) ? Seat.PILOT : Seat.PASSENGER;
        }
        return true;
    }

    private void placeInteriorAtStand(Player p, ShipBlueprint bp) {
        ShipInteriorLayout l = ShipInteriorLayout.fromBlueprint(bp);
        p.interiorX = l.standX;
        p.interiorZ = l.standZ;
        p.interiorYawDeg = l.standYawDeg;
        p.interiorPitchDeg = 0f;
        p.interior = true;
    }

    /** Host validation for boarding another player's orbiting ship as a passenger. */
    private boolean boardPlayerShip(int playerId, int targetOwnerId) {
        Player p = players.get(playerId);
        Ship own = playerShip(playerId);
        if (p == null || own == null || !own.inOrbit || p.seat != Seat.PILOT || p.interior) {
            return false;
        }
        if (p.aboardShipId != 0 && p.aboardShipId != own.id) {
            return false;
        }
        if (targetOwnerId == playerId) {
            return false;
        }
        Ship target = playerShip(targetOwnerId);
        if (target == null || !target.inOrbit || target.id == own.id) {
            return false;
        }
        if (dist3(own.x, own.y, own.z, target.x, target.y, target.z) > DOCK_RANGE) {
            return false;
        }
        p.aboardShipId = target.id;
        p.seat = Seat.PASSENGER;
        placeInteriorAtStand(p, target.blueprint);
        log.add("board:" + playerId + ":" + target.id);
        return true;
    }

    /** Host validation for boarding an NPC trader/raider as a visitor. */
    private boolean boardNpcShip(int playerId, int npcId) {
        Player p = players.get(playerId);
        Ship own = playerShip(playerId);
        if (p == null || own == null || !own.inOrbit || p.seat != Seat.PILOT || p.interior) {
            return false;
        }
        if (p.aboardShipId != 0 && p.aboardShipId != own.id) {
            return false;
        }
        NpcShip npc = npcShips().get(npcId);
        if (npc == null || !npc.dockable()) {
            return false;
        }
        float[] pose = npcPose(npcId);
        if (dist3(own.x, own.y, own.z, pose[0], pose[1], pose[2]) > DOCK_RANGE) {
            return false;
        }
        p.aboardShipId = -npc.id;
        p.seat = Seat.PASSENGER;
        placeInteriorAtStand(p, npc.blueprint());
        log.add("board:" + playerId + ":npc" + npc.id);
        return true;
    }

    /** Owner invites a nearby docked player to come aboard as a passenger. */
    private boolean inviteAboard(int ownerId, int guestId) {
        Player owner = players.get(ownerId);
        Ship own = playerShip(ownerId);
        if (owner == null || own == null || !own.inOrbit || owner.seat != Seat.PILOT || owner.interior) {
            return false;
        }
        if (owner.aboardShipId != 0 && owner.aboardShipId != own.id) {
            return false;
        }
        if (guestId == ownerId) {
            return false;
        }
        Player guest = players.get(guestId);
        Ship guestShip = playerShip(guestId);
        if (guest == null || guestShip == null || !guestShip.inOrbit || guest.seat != Seat.PILOT || guest.interior) {
            return false;
        }
        if (guest.aboardShipId != 0 && guest.aboardShipId != guestShip.id) {
            return false;
        }
        if (dist3(own.x, own.y, own.z, guestShip.x, guestShip.y, guestShip.z) > DOCK_RANGE) {
            return false;
        }
        guest.aboardShipId = own.id;
        guest.seat = Seat.PASSENGER;
        placeInteriorAtStand(guest, own.blueprint);
        log.add("comeaboard:" + guestId + ":" + own.id);
        return true;
    }

    /** Returns a passenger to their own helm (or unseats them when their ship is no longer in orbit). */
    private boolean leaveAboard(int playerId) {
        Player p = players.get(playerId);
        if (p == null || p.aboardShipId == 0) {
            return false;
        }
        Ship own = playerShip(playerId);
        if (own != null && p.aboardShipId == own.id) {
            return false;
        }
        p.interior = false;
        if (own != null && own.inOrbit) {
            p.aboardShipId = own.id;
            p.seat = Seat.PILOT;
            ShipInteriorLayout l = ShipInteriorLayout.fromBlueprint(own.blueprint);
            p.interiorX = l.standX;
            p.interiorZ = l.standZ;
            p.interiorYawDeg = l.standYawDeg;
            p.interiorPitchDeg = 0f;
        } else {
            p.aboardShipId = 0;
            p.seat = Seat.NONE;
        }
        log.add("leaveaboard:" + playerId);
        return true;
    }

    /** Owner promotes/demotes a passenger aboard their ship between PASSENGER and GUNNER. */
    private boolean toggleGunner(int ownerId, int crewId) {
        Player owner = players.get(ownerId);
        Ship own = playerShip(ownerId);
        if (owner == null || own == null || !own.inOrbit || owner.seat != Seat.PILOT) {
            return false;
        }
        if (owner.aboardShipId != 0 && owner.aboardShipId != own.id) {
            return false;
        }
        if (crewId == ownerId) {
            return false;
        }
        Player crew = players.get(crewId);
        if (crew == null || crew.aboardShipId != own.id) {
            return false;
        }
        if (crew.seat == Seat.GUNNER) {
            crew.seat = Seat.PASSENGER;
        } else if (crew.seat == Seat.PASSENGER) {
            crew.seat = Seat.GUNNER;
        } else {
            return false;
        }
        log.add("gunner:" + crewId + ":" + (crew.seat == Seat.GUNNER ? 1 : 0));
        return true;
    }

    /** A passenger aboard someone else's piloted ship takes or leaves the gunner seat. */
    private boolean toggleSelfGunner(int playerId) {
        Player p = players.get(playerId);
        if (p == null || p.aboardShipId <= 0) {
            return false;
        }
        Ship ship = ships.get(p.aboardShipId);
        Ship own = playerShip(playerId);
        if (ship == null || !ship.inOrbit || (own != null && own.id == ship.id)) {
            return false;
        }
        Player owner = players.get(ship.ownerId);
        if (owner == null || owner.seat != Seat.PILOT || owner.interior) {
            return false;
        }
        if (p.seat == Seat.GUNNER) {
            p.seat = Seat.PASSENGER;
        } else if (p.seat == Seat.PASSENGER) {
            p.seat = Seat.GUNNER;
        } else {
            return false;
        }
        log.add("sitgunner:" + playerId + ":" + (p.seat == Seat.GUNNER ? 1 : 0));
        return true;
    }

    /** Host-validated gunner volley: direction + target id, range/cone/cooldown checked, damage derived. */
    private boolean gunnerFire(int gunnerId, String args) {
        Player gunner = players.get(gunnerId);
        if (gunner == null || gunner.seat != Seat.GUNNER || gunner.aboardShipId <= 0) {
            return false;
        }
        Ship ship = ships.get(gunner.aboardShipId);
        if (ship == null || !ship.inOrbit) {
            return false;
        }
        Player owner = players.get(ship.ownerId);
        if (owner == null || owner.seat != Seat.PILOT || owner.interior) {
            return false;
        }
        if (owner.aboardShipId != 0 && owner.aboardShipId != ship.id) {
            return false;
        }
        ShipBlueprint.Stats st = ship.blueprint.stats();
        if (st.cannons <= 0) {
            return false;
        }
        ShipPower power = ship.power();
        if (!power.weaponsOnline() || ship.gunnerCooldown > 0f) {
            return false;
        }
        String[] q = args.split(",");
        if (q.length < 4) {
            return false;
        }
        float dx, dy, dz, tx, ty, tz;
        int targetId;
        try {
            dx = f(q[0]);
            dy = f(q[1]);
            dz = f(q[2]);
            targetId = Integer.parseInt(q[3].trim());
        } catch (NumberFormatException e) {
            return false;
        }
        if (!finite(dx) || !finite(dy) || !finite(dz)) {
            return false;
        }
        float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dl < 1e-4f) {
            return false;
        }
        dx /= dl;
        dy /= dl;
        dz /= dl;
        if (targetId >= NPC_TARGET_BASE) {
            NpcShip npc = npcShips().get(targetId - NPC_TARGET_BASE);
            if (npc == null || !npc.aliveTarget()) {
                return false;
            }
            float[] pose = npcPose(npc.id);
            tx = pose[0];
            ty = pose[1];
            tz = pose[2];
        } else {
            ensureOrbitRaiders();
            OrbitRaider rd = orbitRaiders.get(targetId);
            if (rd == null || !rd.alive) {
                return false;
            }
            float[] pose = new float[4];
            orbitRaiderPose(rd, orbitTime, pose);
            tx = pose[0];
            ty = pose[1];
            tz = pose[2];
        }
        float vx = tx - ship.x, vy = ty - ship.y, vz = tz - ship.z;
        float dist = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (dist < 1e-3f || dist > GUNNER_FIRE_RANGE) {
            return false;
        }
        float dot = (vx * dx + vy * dy + vz * dz) / dist;
        if (dot < GUNNER_AIM_COS) {
            return false;
        }
        float damage = st.weaponDamage * power.damageMult() / Math.max(1, st.cannons);
        float baseCooldown = st.weaponRate > 0f ? Math.max(0.07f, 1f / st.weaponRate) : 0f;
        float rate = power.fireRateMult();
        if (rate <= 0f) {
            return false;
        }
        ship.gunnerCooldown = baseCooldown / rate;
        boolean hit = applyOrbitHit(ship.ownerId, targetId, damage);
        if (hit) {
            log.add("gunnerfire:" + ship.id + ":" + targetId);
        }
        return hit;
    }

    /** Validates and applies a reactor allocation command ("eng,wpn,shd,grav"). */
    private boolean applyPowerCommand(int playerId, String args) {
        Player p = players.get(playerId);
        Ship ship = playerShip(playerId);
        if (p == null || ship == null) {
            return false;
        }
        String[] q = args.split(",");
        if (q.length < 4) {
            return false;
        }
        int e, w, s, g;
        try {
            e = Integer.parseInt(q[0].trim());
            w = Integer.parseInt(q[1].trim());
            s = Integer.parseInt(q[2].trim());
            g = Integer.parseInt(q[3].trim());
        } catch (NumberFormatException ex) {
            return false;
        }
        if (e < 0 || w < 0 || s < 0 || g < 0
                || e > ShipPower.MAX_PER_CHANNEL || w > ShipPower.MAX_PER_CHANNEL
                || s > ShipPower.MAX_PER_CHANNEL || g > ShipPower.MAX_PER_CHANNEL) {
            return false;
        }
        ShipPower power = ship.power();
        if (e + w + s + g > power.capacity()) {
            return false;
        }
        if (power.applyRaw(e, w, s, g)) {
            log.add("power:" + playerId + ":" + power.serialize());
        }
        return true;
    }

    /** Host-validated barter with an NPC trader in docking range. */
    private boolean tradeWithNpc(int playerId, int npcId, String offerId) {
        Player p = players.get(playerId);
        Ship own = playerShip(playerId);
        if (p == null || own == null || !own.inOrbit || p.seat != Seat.PILOT || p.interior) {
            return false;
        }
        if (p.aboardShipId != 0 && p.aboardShipId != own.id) {
            return false;
        }
        NpcShip npc = npcShips().get(npcId);
        if (npc == null || !npc.trader || npc.commandeeredBy >= 0) {
            return false;
        }
        float[] pose = npcPose(npcId);
        if (dist3(own.x, own.y, own.z, pose[0], pose[1], pose[2]) > DOCK_RANGE) {
            return false;
        }
        TradeOffer offer = TradeOffer.byId(offerId);
        if (offer == null || !offer.apply(p)) {
            return false;
        }
        log.add("trade:" + playerId + ":" + npcId + ":" + offer.id());
        return true;
    }

    /** Claims a captured NPC raider as a new active player ship at the raider's pose. */
    private boolean commandeerNpc(int playerId, int npcId) {
        Player p = players.get(playerId);
        Ship own = playerShip(playerId);
        if (p == null || own == null || !own.inOrbit || p.seat != Seat.PILOT || p.interior) {
            return false;
        }
        if (p.aboardShipId != 0 && p.aboardShipId != own.id) {
            return false;
        }
        NpcShip npc = npcShips().get(npcId);
        if (npc == null || !npc.canCommandeer()) {
            return false;
        }
        float[] pose = npcPose(npcId);
        if (dist3(own.x, own.y, own.z, pose[0], pose[1], pose[2]) > DOCK_RANGE) {
            return false;
        }
        Ship captured = new Ship();
        captured.id = nextShipId++;
        captured.ownerId = playerId;
        captured.blueprint.copyFrom(ShipBlueprint.raiderSkiff());
        captured.x = pose[0];
        captured.y = pose[1];
        captured.z = pose[2];
        captured.yawDeg = pose[3];
        captured.pitchDeg = 0f;
        captured.rollDeg = 0f;
        captured.throttle = 0.25f;
        captured.inOrbit = true;
        captured.systemId = own.systemId;
        captured.planetId = own.planetId;
        captured.power = ShipPower.forBlueprint(captured.blueprint);
        ships.put(captured.id, captured);
        npc.commandeeredBy = playerId;
        p.activeShipId = captured.id;
        p.aboardShipId = captured.id;
        p.seat = Seat.PILOT;
        p.interior = false;
        log.add("commandeer:" + playerId + ":" + npcId + ":" + captured.id);
        return true;
    }

    private static float f(String s) {
        return Float.parseFloat(s.trim());
    }

    public Prop spawnProp(int playerId, String model, float x, float y, float z, float yawDeg) {
        if (props.size() >= MAX_PROPS || model == null || !SPAWN_MODELS.contains(model)) {
            return null;
        }
        Prop p = new Prop();
        p.id = nextPropId++;
        p.model = model;
        p.x = x;
        p.y = y;
        p.z = z;
        p.yawDeg = yawDeg;
        props.put(p.id, p);
        log.add("spawn:" + p.id + ":" + model);
        return p;
    }

    /** Radial explosion impulse: pushes nearby props away and wakes them up. */
    public boolean explode(float x, float y, float z, float radius) {
        if (radius <= 0f) {
            return false;
        }
        int affected = 0;
        for (Prop p : props.values()) {
            float dx = p.x - x, dy = p.y - y, dz = p.z - z;
            float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > radius) {
                continue;
            }
            float falloff = 1f - d / radius;
            float inv = 1f / Math.max(0.2f, d);
            float kick = 26f * falloff;
            p.vx += dx * inv * kick;
            p.vy += (dy * inv + 0.6f) * kick;
            p.vz += dz * inv * kick;
            p.settled = false;
            affected++;
        }
        log.add("explode:" + affected);
        return affected > 0;
    }

    private Ship getOrCreateShip(int playerId) {
        Ship s = playerShip(playerId);
        if (s == null) {
            s = new Ship();
            s.id = nextShipId++;
            s.ownerId = playerId;
            Player owner = players.get(playerId);
            s.blueprint.name = (owner != null ? owner.name : "Player") + " Ship";
            if (owner != null) {
                s.systemId = owner.systemId;
                s.planetId = owner.planetId;
            }
            ships.put(s.id, s);
            if (owner != null && (owner.activeShipId == 0 || !ships.containsKey(owner.activeShipId))) {
                owner.activeShipId = s.id;
            }
        }
        return s;
    }

    public boolean build(int playerId, int x, int y, int z, ShipModule module) {
        Player p = players.get(playerId);
        if (p == null) {
            return false;
        }
        Ship ship = getOrCreateShip(playerId);
        if (!ship.blueprint.place(x, y, z, module, p.resources, creative)) {
            return false;
        }
        ship.syncPowerCapacity();
        log.add("build:" + playerId + ":" + x + "," + y + "," + z + ":" + module);
        return true;
    }

    public boolean unbuild(int playerId, int x, int y, int z) {
        Player p = players.get(playerId);
        Ship ship = playerShip(playerId);
        if (p == null || ship == null) {
            return false;
        }
        ShipModule m = ship.blueprint.remove(x, y, z, p.resources, creative);
        if (m == null) {
            return false;
        }
        ship.syncPowerCapacity();
        log.add("unbuild:" + playerId + ":" + x + "," + y + "," + z + ":" + m);
        return true;
    }

    /** Advances prop physics (gravity, ground bounce, settling). */
    public void step(float dt, GroundHeight ground) {
        dt = Math.min(Math.max(dt, 0f), 0.05f);
        for (Prop p : props.values()) {
            if (p.settled) {
                continue;
            }
            p.vy -= GRAVITY * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.z += p.vz * dt;
            // Prop origins sit at their base (models are authored with y=0 on the ground plane).
            float restY = ground != null ? ground.height(p.x, p.z) : 0f;
            if (p.y <= restY) {
                p.y = restY;
                if (p.vy < -4f) {
                    p.vy = -p.vy * 0.32f;
                } else {
                    p.vy = 0f;
                }
                p.vx *= 0.62f;
                p.vz *= 0.62f;
                if (Math.abs(p.vy) < 0.8f && p.vx * p.vx + p.vz * p.vz < 0.05f) {
                    p.vy = 0f;
                    p.vx = 0f;
                    p.vz = 0f;
                    p.settled = true;
                }
            }
        }
    }

    /** Deterministic text snapshot (persistence + lobby snapshot payload). */
    public String save() {
        StringBuilder sb = new StringBuilder();
        sb.append("SANDBOX1\n");
        sb.append("name=").append(worldName.replace("\n", " ").replace("|", "/")).append('\n');
        sb.append("seed=").append(seed).append('\n');
        sb.append("creative=").append(creative ? 1 : 0).append('\n');
        sb.append("locked=").append(locked ? 1 : 0).append('\n');
        sb.append("host=").append(hostId).append('\n');
        sb.append("next=").append(nextPlayerId).append(',').append(nextPropId).append(',').append(nextShipId).append(',')
                .append(nextStructureId).append('\n');
        sb.append("U|1|").append(seed).append('\n');
        ensureOrbitRaiders();
        sb.append("orbit=").append(orbitTime).append(',').append(orbitKills).append('\n');
        ensureNpcShips();
        for (NpcShip n : npcShips.values()) {
            sb.append("N|").append(n.id).append('|').append(n.hp).append('|').append(n.maxHp).append('|')
                    .append(n.captured ? 1 : 0).append('|').append(n.commandeeredBy).append('|').append(n.phase).append('\n');
        }
        for (OrbitRaider r : orbitRaiders.values()) {
            sb.append("O|").append(r.id).append('|').append(r.hp).append('|').append(r.maxHp).append('|')
                    .append(r.phase).append('|').append(r.alive ? 1 : 0).append('|').append(r.respawnTimer).append('\n');
        }
        for (Player p : players.values()) {
            sb.append("P|").append(p.id).append('|').append(p.name.replace("|", "/")).append('|')
                    .append(p.x).append('|').append(p.y).append('|').append(p.z).append('|')
                    .append(p.yawDeg).append('|').append(p.pitchDeg).append('|');
            int[] r = p.resources.raw();
            sb.append(r[0]).append(',').append(r[1]).append(',').append(r[2]).append(',').append(r[3])
                    .append('|').append(p.systemId).append('|').append(p.planetId).append('\n');
            sb.append("A|").append(p.id).append('|').append(p.activeShipId).append('|').append(p.aboardShipId).append('|')
                    .append(p.interior ? 1 : 0).append('|').append(p.seat.name()).append('|')
                    .append(p.interiorX).append('|').append(p.interiorZ).append('|')
                    .append(p.interiorYawDeg).append('|').append(p.interiorPitchDeg).append('\n');
            StringBuilder inv = new StringBuilder();
            for (Map.Entry<Item, Integer> en : p.items.entrySet()) {
                if (en.getValue() != null && en.getValue() > 0) {
                    if (inv.length() > 0) {
                        inv.append(',');
                    }
                    inv.append(en.getKey().id()).append(':').append(en.getValue());
                }
            }
            sb.append("I|").append(p.id).append('|').append(inv).append('\n');
            if (!p.crafted.isEmpty()) {
                sb.append("C|").append(p.id).append('|').append(String.join(",", p.crafted)).append('\n');
            }
        }
        for (Structure st : structures.values()) {
            sb.append("T|").append(st.id).append('|').append(st.ownerId).append('|').append(st.type.name()).append('|')
                    .append(st.x).append('|').append(st.y).append('|').append(st.z).append('|').append(st.yawDeg)
                    .append('|').append(st.systemId).append('|').append(st.planetId).append('\n');
        }
        for (Map.Entry<Integer, Float> en : gatherCooldowns.entrySet()) {
            if (en.getValue() != null && en.getValue() > 0f) {
                sb.append("G|").append(en.getKey()).append('|').append(en.getValue()).append('\n');
            }
        }
        for (Map.Entry<String, Map<Integer, Float>> world : frontierGatherCooldowns.entrySet()) {
            String[] sp = world.getKey().split(":");
            int sys = Integer.parseInt(sp[0]), body = Integer.parseInt(sp[1]);
            for (Map.Entry<Integer, Float> en : world.getValue().entrySet()) {
                if (en.getValue() != null && en.getValue() > 0f) {
                    sb.append("G|").append(en.getKey()).append('|').append(en.getValue()).append('|')
                            .append(sys).append('|').append(body).append('\n');
                }
            }
        }
        for (Map.Entry<String, PlanetBase> world : new java.util.TreeMap<>(planetBases).entrySet()) {
            PlanetBase base = world.getValue();
            if (base == null || (base.buffer == 0 && base.storageTotal() == 0 && base.carry == 0f
                    && base.simulatedSeconds == 0f && base.bufferItem == null)) {
                continue;
            }
            String[] sp = world.getKey().split(":");
            StringBuilder inv = new StringBuilder();
            for (Map.Entry<Item, Integer> en : base.storage.entrySet()) {
                if (en.getValue() != null && en.getValue() > 0) {
                    if (inv.length() > 0) {
                        inv.append(',');
                    }
                    inv.append(en.getKey().id()).append(':').append(en.getValue());
                }
            }
            sb.append("B|").append(sp[0]).append('|').append(sp[1]).append('|')
                    .append(base.bufferItem == null ? "-" : base.bufferItem.id()).append('|')
                    .append(base.buffer).append('|').append(base.carry).append('|')
                    .append(base.simulatedSeconds).append('|').append(inv).append('\n');
        }
        for (Map.Entry<Integer, Map<Integer, AsteroidNode>> fieldEn : new java.util.TreeMap<>(asteroidFields).entrySet()) {
            for (AsteroidNode a : new java.util.TreeMap<>(fieldEn.getValue()).values()) {
                sb.append("D|").append(fieldEn.getKey()).append('|').append(a.id).append('|')
                        .append(a.resource == null ? "-" : a.resource.id()).append('|')
                        .append(a.remaining).append('|').append(a.respawnTimer).append('\n');
            }
        }
        for (Prop p : props.values()) {
            sb.append("R|").append(p.id).append('|').append(p.model.replace("|", "/")).append('|')
                    .append(p.x).append('|').append(p.y).append('|').append(p.z).append('|').append(p.yawDeg).append('|')
                    .append(p.vx).append('|').append(p.vy).append('|').append(p.vz).append('|').append(p.settled ? 1 : 0)
                    .append('|').append(p.scale).append('\n');
        }
        for (Ship s : ships.values()) {
            String b64 = Base64.getEncoder().encodeToString(s.blueprint.serialize().getBytes(StandardCharsets.UTF_8));
            sb.append("S|").append(s.id).append('|').append(s.ownerId).append('|')
                    .append(s.x).append('|').append(s.y).append('|').append(s.z).append('|')
                    .append(s.yawDeg).append('|').append(s.pitchDeg).append('|').append(s.rollDeg).append('|')
                    .append(s.inOrbit ? 1 : 0).append('|').append(s.throttle).append('|').append(b64)
                    .append('|').append(s.systemId).append('|').append(s.planetId).append('|')
                    .append(s.gravCharge).append('|').append(s.jumpCooldown).append('|').append(s.miningCooldown).append('\n');
            ShipPower power = s.power();
            sb.append("W|").append(s.id).append('|').append(power.serialize()).append('\n');
            if (!s.cargo.isEmpty()) {
                StringBuilder c = new StringBuilder();
                for (Map.Entry<Item, Integer> en : s.cargo.entrySet()) {
                    if (en.getValue() != null && en.getValue() > 0) {
                        if (c.length() > 0) {
                            c.append(',');
                        }
                        c.append(en.getKey().id()).append(':').append(en.getValue());
                    }
                }
                if (c.length() > 0) {
                    sb.append("K|").append(s.id).append('|').append(c).append('\n');
                }
            }
        }
        return sb.toString();
    }

    public static SandboxWorld load(String text) {
        SandboxWorld w = new SandboxWorld();
        if (text == null || text.isBlank()) {
            return w;
        }
        boolean header = false;
        for (String line : text.split("\n")) {
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (!header) {
                if (!line.equals("SANDBOX1")) {
                    return w;
                }
                header = true;
                continue;
            }
            try {
                if (line.startsWith("name=")) {
                    w.worldName = line.substring(5);
                } else if (line.startsWith("seed=")) {
                    w.seed = Long.parseLong(line.substring(5));
                } else if (line.startsWith("creative=")) {
                    w.creative = line.substring(9).equals("1");
                } else if (line.startsWith("locked=")) {
                    w.locked = line.substring(7).equals("1");
                } else if (line.startsWith("host=")) {
                    w.hostId = Integer.parseInt(line.substring(5));
                } else if (line.startsWith("next=")) {
                    String[] p = line.substring(5).split(",");
                    w.nextPlayerId = Integer.parseInt(p[0]);
                    w.nextPropId = Integer.parseInt(p[1]);
                    w.nextShipId = Integer.parseInt(p[2]);
                    if (p.length > 3) {
                        w.nextStructureId = Integer.parseInt(p[3]);
                    }
                } else if (line.startsWith("N|")) {
                    String[] p = line.split("\\|", 8);
                    int id = Integer.parseInt(p[1]);
                    NpcShip n = w.npcShips().get(id);
                    if (n == null && p.length >= 7) {
                        n = new NpcShip();
                        n.id = id;
                        n.trader = id <= NPC_TRADER_COUNT;
                        n.name = n.trader ? "Trader " + id : "Raider " + id;
                        n.phase = id * 1.3f;
                        w.npcShips.put(id, n);
                    }
                    if (n != null && p.length >= 7) {
                        n.hp = Float.parseFloat(p[2]);
                        n.maxHp = Float.parseFloat(p[3]);
                        n.captured = p[4].equals("1");
                        n.commandeeredBy = Integer.parseInt(p[5]);
                        n.phase = Float.parseFloat(p[6]);
                    }
                } else if (line.startsWith("A|")) {
                    String[] p = line.split("\\|", 11);
                    Player pl = w.players.get(Integer.parseInt(p[1]));
                    if (pl != null && p.length >= 10) {
                        pl.activeShipId = Integer.parseInt(p[2]);
                        pl.aboardShipId = Integer.parseInt(p[3]);
                        pl.interior = p[4].equals("1");
                        try {
                            pl.seat = Seat.valueOf(p[5]);
                        } catch (IllegalArgumentException ignored) {
                            pl.seat = Seat.NONE;
                        }
                        pl.interiorX = Float.parseFloat(p[6]);
                        pl.interiorZ = Float.parseFloat(p[7]);
                        pl.interiorYawDeg = Float.parseFloat(p[8]);
                        pl.interiorPitchDeg = Float.parseFloat(p[9]);
                    }
                } else if (line.startsWith("W|")) {
                    String[] p = line.split("\\|", 4);
                    Ship s = w.ships.get(Integer.parseInt(p[1]));
                    if (s != null && p.length >= 3) {
                        int cap = ShipPower.capacityFor(s.blueprint.stats());
                        s.power = ShipPower.parse(p[2], cap);
                    }
                } else if (line.startsWith("I|")) {
                    String[] p = line.split("\\|", 3);
                    Player pl = w.players.get(Integer.parseInt(p[1]));
                    if (pl != null && p.length > 2 && !p[2].isEmpty()) {
                        for (String token : p[2].split(",")) {
                            String[] kv = token.split(":", 2);
                            if (kv.length != 2) {
                                continue;
                            }
                            Item item = itemById(kv[0]);
                            if (item != null) {
                                pl.addItem(item, Integer.parseInt(kv[1]));
                            }
                        }
                    }
                } else if (line.startsWith("C|")) {
                    String[] p = line.split("\\|", 3);
                    Player pl = w.players.get(Integer.parseInt(p[1]));
                    if (pl != null && p.length > 2 && !p[2].isEmpty()) {
                        for (String id : p[2].split(",")) {
                            if (Recipe.byId(id) != null) {
                                pl.crafted.add(id);
                            }
                        }
                    }
                } else if (line.startsWith("T|")) {
                    String[] p = line.split("\\|");
                    StructureType type = StructureType.parse(p[3]);
                    if (type != null) {
                        Structure st = new Structure();
                        st.id = Integer.parseInt(p[1]);
                        st.ownerId = Integer.parseInt(p[2]);
                        st.type = type;
                        st.x = Float.parseFloat(p[4]);
                        st.y = Float.parseFloat(p[5]);
                        st.z = Float.parseFloat(p[6]);
                        st.yawDeg = Float.parseFloat(p[7]);
                        if (p.length >= 10) {
                            st.systemId = Integer.parseInt(p[8].trim());
                            st.planetId = Integer.parseInt(p[9].trim());
                        }
                        w.structures.put(st.id, st);
                        w.nextStructureId = Math.max(w.nextStructureId, st.id + 1);
                    }
                } else if (line.startsWith("G|")) {
                    String[] p = line.split("\\|");
                    if (p.length >= 3) {
                        int nodeId = Integer.parseInt(p[1]);
                        float left = Float.parseFloat(p[2]);
                        if (p.length >= 5) {
                            int sys = Integer.parseInt(p[3].trim()), body = Integer.parseInt(p[4].trim());
                            if (left > 0f) {
                                w.frontierGatherCooldowns
                                        .computeIfAbsent(planetKey(sys, body), k -> new LinkedHashMap<>())
                                        .put(nodeId, left);
                            }
                        } else if (GatherNode.get(nodeId) != null && left > 0f) {
                            w.gatherCooldowns.put(nodeId, left);
                        }
                    }
                } else if (line.startsWith("B|")) {
                    String[] p = line.split("\\|", 8);
                    if (p.length >= 7) {
                        int sys = Integer.parseInt(p[1].trim()), body = Integer.parseInt(p[2].trim());
                        PlanetBase base = w.planetBase(sys, body);
                        base.bufferItem = "-".equals(p[3]) ? null : itemById(p[3]);
                        base.buffer = Integer.parseInt(p[4].trim());
                        base.carry = Float.parseFloat(p[5]);
                        base.simulatedSeconds = Float.parseFloat(p[6]);
                        if (p.length >= 8 && !p[7].isEmpty()) {
                            for (String token : p[7].split(",")) {
                                String[] kv = token.split(":", 2);
                                if (kv.length == 2) {
                                    Item it = itemById(kv[0]);
                                    if (it != null) {
                                        base.storage.put(it, Integer.parseInt(kv[1]));
                                    }
                                }
                            }
                        }
                    }
                } else if (line.startsWith("D|")) {
                    String[] p = line.split("\\|");
                    if (p.length >= 6) {
                        int sys = Integer.parseInt(p[1].trim());
                        int nodeId = Integer.parseInt(p[2].trim());
                        AsteroidNode node = w.systemAsteroids(sys).get(nodeId);
                        if (node != null) {
                            Item it = "-".equals(p[3]) ? null : itemById(p[3]);
                            if (it != null) {
                                node.resource = it;
                            }
                            node.remaining = Integer.parseInt(p[4].trim());
                            node.respawnTimer = Float.parseFloat(p[5]);
                        }
                    }
                } else if (line.startsWith("orbit=")) {
                    String[] p = line.substring(6).split(",");
                    w.orbitTime = Float.parseFloat(p[0]);
                    if (p.length > 1) {
                        w.orbitKills = Integer.parseInt(p[1]);
                    }
                } else if (line.startsWith("O|")) {
                    String[] p = line.split("\\|", 7);
                    OrbitRaider r = new OrbitRaider();
                    r.id = Integer.parseInt(p[1]);
                    r.hp = Float.parseFloat(p[2]);
                    r.maxHp = Float.parseFloat(p[3]);
                    r.phase = Float.parseFloat(p[4]);
                    r.alive = p[5].equals("1");
                    r.respawnTimer = Float.parseFloat(p[6]);
                    w.orbitRaiders.put(r.id, r);
                } else if (line.startsWith("P|")) {
                    String[] p = line.split("\\|");
                    Player pl = new Player();
                    pl.id = Integer.parseInt(p[1]);
                    pl.name = p[2];
                    pl.x = Float.parseFloat(p[3]);
                    pl.y = Float.parseFloat(p[4]);
                    pl.z = Float.parseFloat(p[5]);
                    pl.yawDeg = Float.parseFloat(p[6]);
                    pl.pitchDeg = Float.parseFloat(p[7]);
                    String[] r = p[8].split(",");
                    for (int i = 0; i < 4 && i < r.length; i++) {
                        int cur = pl.resources.count(Resource.values()[i]);
                        pl.resources.add(Resource.values()[i], Integer.parseInt(r[i]) - cur);
                    }
                    if (p.length >= 11) {
                        pl.systemId = Integer.parseInt(p[9].trim());
                        pl.planetId = Integer.parseInt(p[10].trim());
                    }
                    w.players.put(pl.id, pl);
                } else if (line.startsWith("R|")) {
                    String[] p = line.split("\\|", 12);
                    Prop pr = new Prop();
                    pr.id = Integer.parseInt(p[1]);
                    pr.model = p[2];
                    pr.x = Float.parseFloat(p[3]);
                    pr.y = Float.parseFloat(p[4]);
                    pr.z = Float.parseFloat(p[5]);
                    pr.yawDeg = Float.parseFloat(p[6]);
                    pr.vx = Float.parseFloat(p[7]);
                    pr.vy = Float.parseFloat(p[8]);
                    pr.vz = Float.parseFloat(p[9]);
                    pr.settled = p[10].equals("1");
                    pr.scale = Float.parseFloat(p[11]);
                    w.props.put(pr.id, pr);
                } else if (line.startsWith("S|")) {
                    String[] p = line.split("\\|");
                    Ship s = new Ship();
                    s.id = Integer.parseInt(p[1]);
                    s.ownerId = Integer.parseInt(p[2]);
                    s.x = Float.parseFloat(p[3]);
                    s.y = Float.parseFloat(p[4]);
                    s.z = Float.parseFloat(p[5]);
                    s.yawDeg = Float.parseFloat(p[6]);
                    s.pitchDeg = Float.parseFloat(p[7]);
                    s.rollDeg = Float.parseFloat(p[8]);
                    s.inOrbit = p[9].equals("1");
                    int b64Index = 11;
                    if (p.length <= 11) {
                        b64Index = 10; // v0.3.0 snapshots stored the blueprint at column 10
                    } else {
                        s.throttle = Float.parseFloat(p[10]);
                    }
                    if (p.length > b64Index + 1) {
                        s.systemId = Integer.parseInt(p[b64Index + 1].trim());
                        s.planetId = Integer.parseInt(p[b64Index + 2].trim());
                        s.gravCharge = Float.parseFloat(p[b64Index + 3]);
                        s.jumpCooldown = Float.parseFloat(p[b64Index + 4]);
                        s.miningCooldown = Float.parseFloat(p[b64Index + 5]);
                    }
                    String blueprintText = new String(Base64.getDecoder().decode(p[b64Index]), StandardCharsets.UTF_8);
                    ShipBlueprint bp = ShipBlueprint.deserialize(blueprintText);
                    s.blueprint.name = bp.name;
                    for (Map.Entry<String, ShipModule> en : bp.cells().entrySet()) {
                        String[] xyz = en.getKey().split(",");
                        s.blueprint.place(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]),
                                en.getValue(), null, true);
                    }
                    w.ships.put(s.id, s);
                } else if (line.startsWith("K|")) {
                    String[] p = line.split("\\|", 3);
                    Ship s = w.ships.get(Integer.parseInt(p[1]));
                    if (s != null && p.length > 2 && !p[2].isEmpty()) {
                        for (String token : p[2].split(",")) {
                            String[] kv = token.split(":", 2);
                            if (kv.length == 2) {
                                Item it = itemById(kv[0]);
                                if (it != null) {
                                    s.cargo.put(it, Integer.parseInt(kv[1]));
                                }
                            }
                        }
                    }
                } else if (line.startsWith("U|")) {
                    // v0.8 universe marker row (seed is already persisted above); accepted for forward compatibility.
                }
            } catch (RuntimeException ignored) {
                // Skip malformed lines rather than losing the whole world snapshot.
            }
        }
        // Defensive id counters for hand-edited or legacy snapshots (never collide with loaded data).
        for (int id : w.players.keySet()) {
            w.nextPlayerId = Math.max(w.nextPlayerId, id + 1);
        }
        for (int id : w.props.keySet()) {
            w.nextPropId = Math.max(w.nextPropId, id + 1);
        }
        for (int id : w.ships.keySet()) {
            w.nextShipId = Math.max(w.nextShipId, id + 1);
        }
        for (int id : w.structures.keySet()) {
            w.nextStructureId = Math.max(w.nextStructureId, id + 1);
        }
        // Normalize v0.7 crew/ship references against loaded data (legacy snapshots have no A|/W| rows).
        for (Player p : w.players.values()) {
            if (p.activeShipId != 0) {
                Ship s = w.ships.get(p.activeShipId);
                if (s == null || s.ownerId != p.id) {
                    p.activeShipId = 0;
                }
            }
            if (p.activeShipId == 0) {
                for (Ship s : w.ships.values()) {
                    if (s.ownerId == p.id) {
                        p.activeShipId = s.id;
                        break;
                    }
                }
            }
        }
        for (Ship s : w.ships.values()) {
            if (s.power == null) {
                s.power = ShipPower.forBlueprint(s.blueprint);
            } else {
                s.power.setCapacity(ShipPower.capacityFor(s.blueprint.stats()));
            }
            s.gunnerCooldown = 0f;
        }
        return w;
    }
}
