package com.codyedwin.aurora.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import org.junit.jupiter.api.Test;

class FrontierWorldTest {
    private static SandboxWorld creativeWorld(long seed) {
        SandboxWorld w = new SandboxWorld("Frontier Test", seed, true);
        w.hostId = 0;
        w.join(0, "Alex");
        return w;
    }

    private static void place(SandboxWorld w, int playerId, StructureType type, float tx, float tz) {
        w.applyCommand(playerId, String.format(Locale.ROOT, "move:%.2f,6.00,%.2f,0,0", tx, tz + 2.8f));
        assertTrue(w.applyCommand(playerId, "craft:" + type.item.id()), "craft " + type.item.id());
        assertTrue(w.applyCommand(playerId, "place:" + type.item.name()), "place " + type.item.id());
    }

    private static void chargeToFull(SandboxWorld w, SandboxWorld.Ship ship) {
        for (int i = 0; i < 80 && ship.gravCharge < 1f; i++) {
            w.stepOrbit(0.25f);
        }
        ship.gravCharge = 1f;
    }

    private static void cooldown(SandboxWorld w) {
        for (int i = 0; i < 12; i++) {
            w.stepOrbit(0.25f);
        }
    }

    /** Auto-layout assembled ship in creative mode: cockpit + engine + 2 reactors (+ optional systems). */
    private static void buildShip(SandboxWorld w, boolean grav, boolean miner, boolean cargo) {
        String[] kits = grav
                ? new String[] {"cockpit_kit", "engine_kit", "reactor_kit", "reactor_kit", "grav_drive_kit"}
                : new String[] {"cockpit_kit", "engine_kit", "reactor_kit"};
        for (String kit : kits) {
            assertTrue(w.applyCommand(0, "craft:" + kit), "craft " + kit);
        }
        String[] modules = grav
                ? new String[] {"COCKPIT", "ENGINE", "POWER", "POWER", "GRAV"}
                : new String[] {"COCKPIT", "ENGINE", "POWER"};
        for (String m : modules) {
            assertTrue(w.applyCommand(0, "install:" + m), "install " + m);
        }
        if (miner) {
            assertTrue(w.applyCommand(0, "craft:miner_kit"));
            assertTrue(w.applyCommand(0, "install:MINER"));
        }
        if (cargo) {
            assertTrue(w.applyCommand(0, "craft:cargo_kit"));
            assertTrue(w.applyCommand(0, "install:CARGO"));
        }
        assertTrue(w.playerShip(0).blueprint.isValid(), "built ship valid: " + w.playerShip(0).blueprint.validate());
    }

    @Test
    void gravDriveStatsAndPowerGatesRangeAndCharge() {
        ShipBlueprint plain = ShipBlueprint.starterShip();
        assertEquals(0f, plain.stats().jumpRangeLy, 1e-4f);
        assertEquals(0f, ShipBlueprint.jumpRangeLy(plain.stats(), ShipPower.forBlueprint(plain)), 1e-4f);
        assertEquals(2, SandboxWorld.maxInstallable(ShipModule.GRAV));
        assertNotNull(Item.kitForModule(ShipModule.GRAV));
        assertEquals(ShipModule.GRAV, Item.GRAV_DRIVE_KIT.shipModule());
        assertEquals(Recipe.Station.FABRICATOR, Recipe.forOutput(Item.GRAV_DRIVE_KIT).station);
        // Add grav drive + second reactor to the starter hull: now a valid jump-capable ship.
        ShipBlueprint bp = ShipBlueprint.starterShip();
        assertTrue(bp.place(0, 0, -2, ShipModule.GRAV, null, true));
        assertFalse(bp.isValid(), "one reactor cannot power grav drive plus all systems");
        assertTrue(bp.place(2, 0, 0, ShipModule.POWER, null, true));
        assertTrue(bp.isValid(), "second reactor powers the grav drive: " + bp.validate());
        ShipBlueprint.Stats st = bp.stats();
        assertEquals(1, st.gravDrives);
        assertEquals(12f, st.jumpRangeLy, 1e-4f);
        ShipPower power = ShipPower.forBlueprint(bp);
        assertTrue(power.capacity() >= 9);
        // Balanced 2 GRAV pips = range identity (12 ly), 4 pips = +15%, 0 pips = offline.
        power = new ShipPower(power.capacity(), 2, 2, 2, 2);
        assertEquals(1.0f, power.gravRangeMult(), 1e-6f);
        assertEquals(12f, ShipBlueprint.jumpRangeLy(st, power), 1e-4f);
        ShipPower high = new ShipPower(power.capacity(), 1, 2, 2, 4);
        assertEquals(1.15f, high.gravRangeMult(), 1e-6f);
        assertEquals(13.8f, ShipBlueprint.jumpRangeLy(st, high), 1e-4f);
        assertTrue(high.gravRatePerSec() > power.gravRatePerSec());
        ShipPower off = new ShipPower(power.capacity(), 4, 2, 2, 0);
        assertEquals(0f, off.gravRangeMult(), 1e-6f);
        assertEquals(0f, ShipBlueprint.jumpRangeLy(st, off), 1e-4f);
        assertEquals(0f, off.gravRatePerSec(), 1e-6f);
        // Second grav drive extends base range by +4 ly and still validates with power.
        assertTrue(bp.place(0, 0, -3, ShipModule.GRAV, null, true));
        assertTrue(bp.isValid(), "second grav drive fits: " + bp.validate());
        assertEquals(16f, bp.stats().jumpRangeLy, 1e-4f);
        // Starter ship stays untouched (identity balance preserved for v0.6/v0.7 tests).
        assertEquals(0, ShipBlueprint.starterShip().stats().gravDrives);
        assertTrue(ShipBlueprint.starterShip().isValid());
    }

    @Test
    void jumpRequiresChargeRangeAndTravelsHostAuthoritatively() {
        long seed = 1867L;
        Universe u = Universe.fromSeed(seed);
        SandboxWorld w = creativeWorld(seed);
        buildShip(w, true, false, false);
        SandboxWorld.Ship ship = w.playerShip(0);
        assertFalse(w.applyCommand(0, "jump:1,0"), "cannot jump from the surface");
        assertTrue(w.applyCommand(0, "orbit:0,10,120,0,0,0,0.4"));
        Planet heliosOther = u.startSystem().planet(1);
        assertFalse(w.applyCommand(0, "jump:0," + heliosOther.id), "needs full grav charge");
        assertTrue(w.jumpBlockReason(0, 0, heliosOther.id).contains("GRAV CHARGE"));
        assertTrue(w.jumpBlockReason(0, 0, 0).contains("Already"));
        assertTrue(w.jumpBlockReason(0, 99, 0).contains("Unknown"));
        // Host recharge advances in stepOrbit at the reactor GRAV rate.
        int steps = 0;
        while (ship.gravCharge < 1f && steps < 200) {
            w.stepOrbit(0.25f);
            steps++;
        }
        assertEquals(1f, ship.gravCharge, 1e-3f);
        assertTrue(steps >= 50 && steps <= 52, "balanced 8 pips = 0.08/s -> ~12.5 s, steps=" + steps);
        // Intra-system jump: consumes charge, sets cooldown/travel time and destination.
        assertTrue(w.jumpBlockReason(0, 0, heliosOther.id) == null, w.jumpBlockReason(0, 0, heliosOther.id));
        assertTrue(w.applyCommand(0, "jump:0," + heliosOther.id));
        assertEquals(0, ship.systemId);
        assertEquals(heliosOther.id, ship.planetId);
        assertEquals(heliosOther.id, w.players().get(0).planetId);
        assertEquals(0f, ship.gravCharge, 1e-4f);
        assertEquals(SandboxWorld.JUMP_INTRA_SECONDS, ship.jumpCooldown, 1e-3f);
        assertEquals(0f, ship.x, 1e-3f);
        assertTrue(w.jumpBlockReason(0, 0, 0).contains("COOLDOWN") || w.jumpBlockReason(0, 0, 0).contains("CHARGE"));
        // Inter-system jump to the nearest other system (reachable with 12 ly base range).
        int targetSys = 1;
        float dist = u.distanceLy(0, targetSys);
        assertTrue(dist <= 12f, "Helios route reachable with one grav drive, dist=" + dist);
        // Let cooldown expire and recharge while the ship sits in orbit.
        for (int i = 0; i < 120; i++) {
            w.stepOrbit(0.25f);
        }
        assertEquals(0f, ship.jumpCooldown, 1e-4f);
        assertEquals(1f, ship.gravCharge, 1e-3f);
        assertTrue(w.applyCommand(0, "jump:" + targetSys + ",0"), w.jumpBlockReason(0, targetSys, 0));
        assertEquals(targetSys, ship.systemId);
        assertEquals(targetSys, w.players().get(0).systemId);
        float travel = SandboxWorld.jumpTravelSeconds(u, 0, targetSys);
        assertEquals(travel, ship.jumpCooldown, 1e-3f);
        assertTrue(travel > SandboxWorld.JUMP_INTRA_SECONDS, "inter-system travel takes longer");
        // Persistence round-trip preserves location, cooldown, charge.
        ship.gravCharge = 0.42f;
        String saved = w.save();
        SandboxWorld loaded = SandboxWorld.load(saved);
        SandboxWorld.Ship ls = loaded.playerShip(0);
        assertEquals(ship.systemId, ls.systemId);
        assertEquals(ship.planetId, ls.planetId);
        assertEquals(ship.gravCharge, ls.gravCharge, 1e-4f);
        assertEquals(ship.jumpCooldown, ls.jumpCooldown, 1e-4f);
        assertEquals(ship.miningCooldown, ls.miningCooldown, 1e-4f);
        assertEquals(targetSys, loaded.players().get(0).systemId);
        assertEquals(saved, loaded.save(), "v0.8 snapshot round-trip is deterministic");
        // No GRAV power pips => route range 0 / blocked.
        SandboxWorld noPower = creativeWorld(seed);
        buildShip(noPower, true, false, false);
        noPower.applyCommand(0, "orbit:0,10,120,0,0,0,0.4");
        noPower.playerShip(0).gravCharge = 1f;
        assertTrue(noPower.applyCommand(0, "power:3,2,0,0") || noPower.applyCommand(0, "power:2,2,1,0"),
                "allocating zero GRAV pips is accepted");
        assertEquals(0, noPower.playerShip(0).power().pips(ShipPower.Channel.GRAV));
        assertTrue(noPower.jumpBlockReason(0, 1, 0).contains("GRAV POWER"));
        // Ship with no grav drive is rejected.
        SandboxWorld noDrive = creativeWorld(seed);
        noDrive.applyCommand(0, "shipstarter");
        noDrive.applyCommand(0, "orbit:0,10,120,0,0,0,0.4");
        noDrive.playerShip(0).gravCharge = 1f;
        assertTrue(noDrive.jumpBlockReason(0, 1, 0).contains("GRAV DRIVE"));
    }

    @Test
    void outOfRangeJumpsAreRejectedByHost() {
        long seed = -1;
        Universe chosen = null;
        int from = -1, to = -1;
        for (long s = 0; s < 64; s++) {
            Universe u = Universe.fromSeed(s);
            for (int a = 0; a < u.systems().size() && chosen == null; a++) {
                for (int b = 0; b < u.systems().size(); b++) {
                    if (a != b && u.distanceLy(a, b) > 12.6f) {
                        seed = s;
                        chosen = u;
                        from = a;
                        to = b;
                        break;
                    }
                }
            }
            if (chosen != null) {
                break;
            }
        }
        assertNotNull(chosen, "some seed has a route beyond a single grav drive's 12.6 ly range");
        SandboxWorld w = creativeWorld(seed);
        buildShip(w, true, false, false);
        w.applyCommand(0, "orbit:0,10,120,0,0,0,0.4");
        SandboxWorld.Ship ship = w.playerShip(0);
        ship.systemId = from;
        ship.x = 0;
        ship.y = 10;
        ship.z = 120;
        ship.gravCharge = 1f;
        String reason = w.jumpBlockReason(0, to, 0);
        assertNotNull(reason);
        assertTrue(reason.contains("OUT OF RANGE"), reason);
        assertFalse(w.applyCommand(0, "jump:" + to + ",0"));
        assertEquals(from, ship.systemId);
    }

    @Test
    void asteroidMiningUsesMinerModuleWpnCooldownCargoAndPersists() {
        SandboxWorld w = creativeWorld(1867L);
        buildShip(w, false, false, false);
        assertTrue(w.applyCommand(0, "orbit:0,10,120,0,0,0,0.4"));
        SandboxWorld.Ship ship = w.playerShip(0);
        java.util.Map<Integer, SandboxWorld.AsteroidNode> belt = w.systemAsteroids(0);
        assertEquals(34, belt.size());
        SandboxWorld.AsteroidNode node = belt.get(0);
        assertNotNull(node);
        assertNotNull(node.resource);
        assertTrue(node.alive());
        // Pilot must be near the rock (place ship next to it).
        assertTrue(w.applyCommand(0, String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,0.4",
                node.x + 20f, node.y, node.z)));
        assertTrue(w.miningBlockReason(0, 0).contains("MINING LASER"), w.miningBlockReason(0, 0));
        // Out of range rejected.
        assertFalse(w.applyCommand(0, "mine:0"), "miner module required");
        // Install miner (auto layout keeps existing systems valid).
        assertTrue(w.applyCommand(0, "craft:miner_kit"));
        assertTrue(w.applyCommand(0, "install:MINER"));
        // Out of range rejected.
        int farId = -1;
        for (SandboxWorld.AsteroidNode a : belt.values()) {
            float dx = a.x - ship.x, dy = a.y - ship.y, dz = a.z - ship.z;
            if (Math.sqrt(dx * dx + dy * dy + dz * dz) > SandboxWorld.MINE_RANGE + 50f) {
                farId = a.id;
                break;
            }
        }
        assertTrue(farId >= 0);
        assertTrue(w.miningBlockReason(0, farId).contains("OUT OF MINING RANGE"));
        assertFalse(w.applyCommand(0, "mine:" + farId));
        // Valid mine: adds raw ore to crafting inventory and ship hold, starts cooldown.
        SandboxWorld.Player p = w.players().get(0);
        int before = p.countItem(node.resource);
        assertTrue(w.applyCommand(0, "mine:0"), w.miningBlockReason(0, 0));
        int gained = p.countItem(node.resource) - before;
        assertTrue(gained >= 1 && gained <= 2, "yield " + gained);
        assertEquals(gained, ship.cargoUsed());
        assertEquals(SandboxWorld.ASTEROID_MAX_HITS - 1, node.remaining);
        assertTrue(ship.miningCooldown > 0f);
        assertTrue(w.miningBlockReason(0, 0).contains("cooling"));
        assertFalse(w.applyCommand(0, "mine:0"), "cooldown enforced on host");
        // WPN power offline blocks mining.
        cooldown(w);
        assertTrue(ship.miningCooldown == 0f);
        assertTrue(w.applyCommand(0, "power:2,0,2,4") || w.applyCommand(0, "power:0,0,4,4"));
        assertFalse(w.playerShip(0).power().weaponsOnline());
        assertTrue(w.miningBlockReason(0, 0).contains("WPN POWER"));
        // Restore power and deplete the asteroid (loop until remaining 0, keeping cargo room).
        cooldown(w);
        assertTrue(w.applyCommand(0, "power:2,2,2,2"));
        while (node.alive()) {
            if (ship.cargoUsed() >= w.cargoCapacity(ship)) {
                // Expand hold with a cargo bay module.
                assertTrue(w.applyCommand(0, "craft:cargo_kit"));
                assertTrue(w.applyCommand(0, "install:CARGO"));
            }
            cooldown(w);
            assertTrue(w.applyCommand(0, "mine:0"), w.miningBlockReason(0, 0));
        }
        assertEquals(0, node.remaining);
        assertEquals(SandboxWorld.ASTEROID_RESPAWN, node.respawnTimer, 1e-3f);
        cooldown(w);
        assertTrue(w.miningBlockReason(0, 0).contains("depleted"), w.miningBlockReason(0, 0));
        assertEquals(SandboxWorld.BASE_CARGO_CAPACITY, w.cargoCapacity(ship));
        // Persistence preserves cargo, remaining/depleted asteroid state and cooldown.
        String saved = w.save();
        SandboxWorld loaded = SandboxWorld.load(saved);
        SandboxWorld.Ship ls = loaded.playerShip(0);
        assertEquals(ship.cargoUsed(), ls.cargoUsed());
        assertEquals(ship.cargo.keySet(), ls.cargo.keySet());
        loaded.systemAsteroids(0);
        assertEquals(0, loaded.systemAsteroids(0).get(0).remaining);
        assertEquals(SandboxWorld.ASTEROID_RESPAWN - 3f, loaded.systemAsteroids(0).get(0).respawnTimer, 1e-3f);
        assertEquals(saved, loaded.save());
        // Respawns after the 45 s timer.
        for (int i = 0; i < 190; i++) {
            loaded.stepOrbit(0.25f);
        }
        assertTrue(loaded.systemAsteroids(0).get(0).alive());
        assertEquals(SandboxWorld.ASTEROID_MAX_HITS, loaded.systemAsteroids(0).get(0).remaining);
        // Landing unloads the hold counter back at the outpost.
        assertTrue(loaded.applyCommand(0, "orbitdock"));
        assertEquals(0, ls.cargoUsed());
        // Full-hold gating (no free capacity; cargo full via direct fill).
        loaded.applyCommand(0, "orbit:0,10,120,0,0,0,0.4");
        ls.cargo.put(Item.REGOLITH, loaded.cargoCapacity(ls));
        for (int i = 0; i < 20; i++) {
            loaded.stepOrbit(0.25f);
        }
        SandboxWorld.AsteroidNode near = null;
        for (SandboxWorld.AsteroidNode a : loaded.systemAsteroids(0).values()) {
            if (a.alive()) {
                near = a;
                break;
            }
        }
        assertNotNull(near);
        loaded.applyCommand(0, String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,0.4",
                near.x + 15f, near.y, near.z));
        assertTrue(loaded.miningBlockReason(0, near.id).contains("CARGO HOLD FULL"),
                loaded.miningBlockReason(0, near.id));
    }

    @Test
    void outpostsV2ProduceWithSolarPowerRouteViaCargoLinksAndCatchUp() {
        SandboxWorld w = creativeWorld(1867L);
        Planet vesper = w.universe().startPlanet();
        Item ore = vesper.primaryResource();
        // Extractor alone has no power => zero production.
        place(w, 0, StructureType.EXTRACTOR, 10f, 10f);
        assertEquals(0, w.outpostPoweredExtractors(0, 0));
        assertFalse(w.stepOutposts(120f));
        assertEquals(0, w.planetBase(0, 0).storageTotal());
        assertEquals(0, w.planetBase(0, 0).buffer);
        assertTrue(w.outpostSummary(0, 0).contains("EXTRACTORS 0/1"));
        // Solar array powers one extractor: output fills the buffer (no cargo link yet).
        place(w, 0, StructureType.SOLAR_ARRAY, 20f, 10f);
        assertEquals(1, w.outpostPoweredExtractors(0, 0));
        assertTrue(w.stepOutposts(120f));
        assertEquals(10, w.planetBase(0, 0).buffer, "1 extractor at 1/12 per second for 120 s");
        assertEquals(0, w.planetBase(0, 0).storageTotal());
        // Cargo link routes buffer into base storage.
        place(w, 0, StructureType.CARGO_LINK, 30f, 10f);
        assertTrue(w.stepOutposts(1f));
        // 121 s total -> 10 items produced (floor 10.083), all routed; buffer holds fractional carry only.
        assertEquals(10, w.planetBase(0, 0).storageTotal());
        assertEquals(10, w.planetBase(0, 0).storage.getOrDefault(ore, 0));
        assertEquals(0, w.planetBase(0, 0).buffer);
        // Storage locker adds +40 capacity.
        assertEquals(SandboxWorld.BASE_STORAGE_CAPACITY, w.outpostStorageCapacity(0, 0));
        place(w, 0, StructureType.STORAGE_LOCKER, 40f, 10f);
        assertEquals(SandboxWorld.BASE_STORAGE_CAPACITY + SandboxWorld.LOCKER_STORAGE_CAPACITY,
                w.outpostStorageCapacity(0, 0));
        // Two extractors with one solar: only one is powered; second solar powers both.
        place(w, 0, StructureType.EXTRACTOR, 10f, 30f);
        assertEquals(1, w.outpostPoweredExtractors(0, 0));
        place(w, 0, StructureType.SOLAR_ARRAY, 20f, 30f);
        assertEquals(2, w.outpostPoweredExtractors(0, 0));
        // Offline catch-up is capped at 8 hours and respects storage + buffer caps.
        float beforeCatchUp = w.planetBase(0, 0).simulatedSeconds;
        assertTrue(w.catchUpOutposts(999_999f));
        assertEquals(beforeCatchUp + SandboxWorld.MAX_OFFLINE_CATCHUP_SECONDS,
                w.planetBase(0, 0).simulatedSeconds, 0.01f);
        assertEquals(w.outpostStorageCapacity(0, 0), w.planetBase(0, 0).storageTotal(), "storage caps out");
        assertEquals((int) SandboxWorld.EXTRACTOR_BUFFER_CAP, w.planetBase(0, 0).buffer, "buffer caps out");
        // Collect into the player's crafting inventory on the surface.
        int before = w.players().get(0).countItem(ore);
        int stored = w.planetBase(0, 0).storageTotal();
        assertTrue(w.applyCommand(0, "collect"));
        assertEquals(before + stored, w.players().get(0).countItem(ore));
        assertEquals(0, w.planetBase(0, 0).storageTotal());
        assertFalse(w.applyCommand(0, "collect"), "empty storage rejects");
        // Base state is scoped per planet.
        Planet other = w.universe().startSystem().planet(1);
        w.players().get(0).planetId = other.id;
        place(w, 0, StructureType.EXTRACTOR, 10f, 10f);
        place(w, 0, StructureType.SOLAR_ARRAY, 20f, 10f);
        place(w, 0, StructureType.CARGO_LINK, 30f, 10f);
        assertTrue(w.stepOutposts(120f));
        assertTrue(w.planetBase(0, other.id).storageTotal() > 0);
        assertEquals(other.primaryResource(), other.primaryResource());
        // Save/load persists per-planet structures, storage, buffer and clock.
        String saved = w.save();
        SandboxWorld loaded = SandboxWorld.load(saved);
        assertEquals(w.planetBase(0, other.id).storageTotal(), loaded.planetBase(0, other.id).storageTotal());
        assertEquals(w.planetBase(0, other.id).simulatedSeconds, loaded.planetBase(0, other.id).simulatedSeconds, 1e-3f);
        assertEquals(w.planetBase(0, other.id).buffer, loaded.planetBase(0, other.id).buffer);
        int sys = 0, body = other.id;
        assertEquals(w.outpostPoweredExtractors(sys, body), loaded.outpostPoweredExtractors(sys, body));
        assertEquals(w.structureCountOnPlanet(StructureType.CARGO_LINK, sys, body),
                loaded.structureCountOnPlanet(StructureType.CARGO_LINK, sys, body));
        assertEquals(saved, loaded.save(), "outpost v2 snapshot round-trip deterministic");
    }

    @Test
    void frontierPlanetStructuresAndLegacySnapshotsStayCompatible() {
        SandboxWorld w = creativeWorld(777L);
        Planet dest = w.universe().startSystem().planet(1);
        assertFalse(w.applyCommand(0, "collect"));
        // Place a fabricator on another planet; it does not block placement on Vesper (different surface).
        w.players().get(0).planetId = dest.id;
        w.applyCommand(0, "move:10,6,12.8,0,0");
        w.applyCommand(0, "craft:fabricator");
        assertTrue(w.applyCommand(0, "place:FABRICATOR"));
        SandboxWorld.Structure st = w.structures().values().iterator().next();
        assertEquals(dest.id, st.planetId);
        assertEquals(0, st.systemId);
        // Same coordinates on Vesper are allowed (different planet scope).
        w.players().get(0).planetId = 0;
        w.applyCommand(0, "move:10,6,12.8,0,0");
        w.applyCommand(0, "craft:fabricator");
        assertTrue(w.applyCommand(0, "place:FABRICATOR"));
        assertEquals(2, w.structureCount(StructureType.FABRICATOR));
        assertEquals(1, w.structureCountOnPlanet(StructureType.FABRICATOR, 0, dest.id));
        // Gather nodes on frontier worlds use that planet's seeded resource mix and yield (hazard-thinned).
        SandboxWorld.Player p = w.players().get(0);
        p.planetId = dest.id;
        GatherNode node = dest.gatherNodes().get(0);
        p.x = node.x;
        p.y = node.y;
        p.z = node.z;
        int before = p.countItem(node.item);
        assertTrue(w.applyCommand(0, "gather:0"), "gatherable on frontier surface");
        int expectYield = Math.max(1, Math.round(GatherNode.YIELD * (1f - dest.hazard.severity)));
        assertEquals(before + expectYield, p.countItem(node.item));
        assertTrue(w.gatherCooldown(0, dest.id, 0) > 0f);
        assertEquals(0f, w.gatherCooldown(0), "Vesper cooldown untouched");
        // Strip every v0.8 addition to build a v0.7-style snapshot and confirm legacy defaults.
        StringBuilder legacy = new StringBuilder();
        for (String line : w.save().split("\n")) {
            if (line.startsWith("U|") || line.startsWith("B|") || line.startsWith("D|") || line.startsWith("K|")) {
                continue;
            }
            if (line.startsWith("P|")) {
                String[] c = line.split("\\|");
                legacy.append(String.join("|", java.util.Arrays.copyOfRange(c, 0, 9))).append('\n');
            } else if (line.startsWith("T|")) {
                String[] c = line.split("\\|");
                legacy.append(String.join("|", java.util.Arrays.copyOfRange(c, 0, 8))).append('\n');
            } else if (line.startsWith("S|")) {
                String[] c = line.split("\\|");
                legacy.append(String.join("|", java.util.Arrays.copyOfRange(c, 0, 12))).append('\n');
            } else if (line.startsWith("G|") && line.split("\\|").length > 3) {
                continue;
            } else {
                legacy.append(line).append('\n');
            }
        }
        SandboxWorld old = SandboxWorld.load(legacy.toString());
        assertTrue(old.players().containsKey(0));
        assertEquals(0, old.players().get(0).planetId);
        assertEquals(0, old.players().get(0).systemId);
        assertEquals(0, old.structures().values().iterator().next().planetId);
        assertNotNull(old.universe());
        assertEquals("Vesper", old.universe().startPlanet().name);
        // Legacy ship has no location extras, grav charge or cargo.
        SandboxWorld w2 = creativeWorld(1867L);
        w2.applyCommand(0, "shipstarter");
        w2.applyCommand(0, "orbit:0,10,120,0,0,0,0.4");
        StringBuilder legacy2 = new StringBuilder();
        for (String line : w2.save().split("\n")) {
            if (line.startsWith("U|")) {
                continue;
            }
            if (line.startsWith("S|")) {
                String[] c = line.split("\\|");
                legacy2.append(String.join("|", java.util.Arrays.copyOfRange(c, 0, 12))).append('\n');
            } else {
                legacy2.append(line).append('\n');
            }
        }
        SandboxWorld old2 = SandboxWorld.load(legacy2.toString());
        SandboxWorld.Ship ls = old2.playerShip(0);
        assertEquals(0, ls.systemId);
        assertEquals(0, ls.planetId);
        assertEquals(0f, ls.gravCharge, 1e-4f);
        assertEquals(0f, ls.jumpCooldown, 1e-4f);
        assertEquals(0, ls.cargoUsed());
    }

    @Test
    void moonsAreLandableJumpTargetsWithSeededSurfacesOutpostsAndGatherRings() {
        SandboxWorld w = creativeWorld(1867L);
        buildShip(w, true, false, false);
        assertTrue(w.applyCommand(0, "orbit:0,10,120,0,0,0,0.4"));
        SandboxWorld.Ship ship = w.playerShip(0);
        SandboxWorld.Player p = w.players().get(0);
        Planet moon = w.universe().startSystem().moons().get(0);
        assertEquals(Planet.Kind.MOON, moon.kind);
        assertTrue(moon.parentPlanetId >= 0);
        assertFalse(moon.gatherNodes().isEmpty(), "moons carry their own seeded gather ring");
        // Host jump validation accepts a moon body id once charged.
        ship.gravCharge = 1f;
        assertNull(w.jumpBlockReason(0, 0, moon.id), "moon jump ready: " + w.jumpBlockReason(0, 0, moon.id));
        assertTrue(w.applyCommand(0, "jump:0," + moon.id));
        assertEquals(moon.id, ship.planetId);
        assertEquals(moon.id, p.planetId);
        assertEquals(moon, w.planetOf(0));
        assertEquals(0f, ship.gravCharge, 1e-4f);
        assertEquals(SandboxWorld.JUMP_INTRA_SECONDS, ship.jumpCooldown, 1e-3f);
        // The moon is a real surface: gather from its ring with hazard-thinned yield.
        GatherNode node = moon.gatherNodes().get(0);
        p.x = node.x;
        p.y = node.y;
        p.z = node.z;
        int before = p.countItem(node.item);
        assertTrue(w.applyCommand(0, "gather:0"), "gatherable on the moon");
        int expectYield = Math.max(1, Math.round(GatherNode.YIELD * (1f - moon.hazard.severity)));
        assertEquals(before + expectYield, p.countItem(node.item));
        assertTrue(w.gatherCooldown(0, moon.id, 0) > 0f);
        assertEquals(0f, w.gatherCooldown(0), "Vesper cooldown untouched");
        // Outposts placed on the moon are scoped to the moon, not to Vesper or the parent planet.
        p.planetId = moon.id;
        assertTrue(w.applyCommand(0, "move:10,6,12.8,0,0"));
        assertTrue(w.applyCommand(0, "craft:fabricator"));
        assertTrue(w.applyCommand(0, "place:FABRICATOR"));
        assertEquals(1, w.structureCountOnPlanet(StructureType.FABRICATOR, 0, moon.id));
        assertEquals(0, w.structureCountOnPlanet(StructureType.FABRICATOR, 0, moon.parentPlanetId));
        assertEquals(0, w.structureCountOnPlanet(StructureType.FABRICATOR, 0, 0));
        assertEquals(0, w.planetBase(moon.systemId, moon.id).ownerId);
        // Snapshot round-trip preserves the moon landing and its outpost.
        SandboxWorld loaded = SandboxWorld.load(w.save());
        assertEquals(moon.id, loaded.players().get(0).planetId);
        assertEquals(moon.key(), loaded.planetOf(0).key(), "reloaded universe resolves the same moon");
        assertEquals(moon.name, loaded.planetOf(0).name);
        assertEquals(1, loaded.structureCountOnPlanet(StructureType.FABRICATOR, 0, moon.id));
        // Returning to the parent planet is another valid intra-system jump.
        loaded.playerShip(0).gravCharge = 1f;
        loaded.playerShip(0).jumpCooldown = 0f;
        assertNull(loaded.jumpBlockReason(0, 0, moon.parentPlanetId));
        assertTrue(loaded.applyCommand(0, "jump:0," + moon.parentPlanetId));
        assertEquals(moon.parentPlanetId, loaded.players().get(0).planetId);
        // Every system's moons are distinct, named bodies on their parent's surface profile.
        for (StarSystem sys : w.universe().systems()) {
            for (Planet m : sys.moons()) {
                assertEquals(Planet.Kind.MOON, m.kind);
                assertEquals(sys.id, m.systemId);
                assertNotNull(sys.body(m.parentPlanetId), "moon parent exists");
                assertFalse(m.name.isBlank());
                assertFalse(m.scanLine.isBlank());
            }
        }
    }
}
