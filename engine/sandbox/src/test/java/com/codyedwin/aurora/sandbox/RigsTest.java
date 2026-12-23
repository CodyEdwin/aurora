package com.codyedwin.aurora.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** v1.1 per-rig extractor selection: profile cycling, mixed output, routing and snapshots. */
class RigsTest {
    private static SandboxWorld world() {
        SandboxWorld w = new SandboxWorld("Rig Test", 1867L, true);
        w.hostId = 0;
        w.join(0, "Alex");
        w.chooseBackground(0, Background.COLONIST);
        return w;
    }

    private static SandboxWorld.Structure place(SandboxWorld w, StructureType type, float tx, float tz) {
        w.players().get(0).addItem(type.item, 1);
        assertTrue(w.applyCommand(0, String.format(Locale.ROOT, "move:%.2f,6.00,%.2f,0,0", tx, tz + 2.8f)));
        assertTrue(w.applyCommand(0, "place:" + type.item.name()), "place " + type);
        SandboxWorld.Structure best = null;
        for (SandboxWorld.Structure st : w.structures().values()) {
            if (st.type == type && (best == null || st.id > best.id)) {
                best = st;
            }
        }
        assertNotNull(best);
        return best;
    }

    @Test
    void rigDefaultsToPrimaryAndCyclesThePlanetProfile() {
        SandboxWorld w = world();
        Planet planet = w.universe().startPlanet();
        SandboxWorld.Structure rig = place(w, StructureType.EXTRACTOR, 10f, 10f);
        assertEquals(planet.primaryResource(), w.rigResource(rig));
        assertEquals(1f, w.rigRateMultiplier(rig), 1e-5f);
        List<Item> profile = planet.resourceProfile();
        for (int i = 1; i < profile.size(); i++) {
            assertTrue(w.applyCommand(0, "rig:" + rig.id));
            assertEquals(profile.get(i), w.rigResource(rig));
            assertEquals(profile.get(i), rig.rigResource);
            assertTrue(w.rigRateMultiplier(rig) >= 0.4f && w.rigRateMultiplier(rig) <= 1f);
            if (planet.rawWeight(profile.get(i)) < planet.rawWeight(planet.primaryResource())) {
                assertTrue(w.rigRateMultiplier(rig) < 1f, "rarer resources yield slower");
            }
        }
        // Full cycle wraps back to the richest resource.
        assertTrue(w.applyCommand(0, "rig:" + rig.id));
        assertEquals(profile.get(0), w.rigResource(rig));
        // Explicit selection validates against the planet's profile.
        Item second = profile.get(1);
        assertTrue(w.applyCommand(0, "rig:" + rig.id + "," + second.id()));
        assertEquals(second, w.rigResource(rig));
        assertFalse(w.applyCommand(0, "rig:" + rig.id + ",not_an_item"));
        assertFalse(w.applyCommand(0, "rig:" + rig.id + "," + Item.COOLANT.id()), "trade goods are not raw resources");
        assertFalse(w.applyCommand(0, "rig:999"), "unknown rig rejected");
        // Non-extractor structures cannot be selected.
        SandboxWorld.Structure solar = place(w, StructureType.SOLAR_ARRAY, 20f, 10f);
        assertEquals("No extractor rig there", w.rigCycleBlockReason(0, solar.id));
        assertFalse(w.applyCommand(0, "rig:" + solar.id));
    }

    @Test
    void rigSelectionRequiresSurfaceOnTheSameWorld() {
        SandboxWorld w = world();
        SandboxWorld.Structure rig = place(w, StructureType.EXTRACTOR, 10f, 10f);
        w.applyCommand(0, "shipstarter");
        w.applyCommand(0, "orbit:0,10,120,0,0,0,0.3");
        assertEquals("Land at the outpost first", w.rigCycleBlockReason(0, rig.id));
        assertFalse(w.applyCommand(0, "rig:" + rig.id));
        assertTrue(w.applyCommand(0, "orbitdock"));
        // Another planet cannot touch Vesper's rig.
        Planet other = w.universe().startSystem().planet(1);
        w.players().get(0).systemId = 0;
        w.players().get(0).planetId = other.id;
        assertEquals("Rig is not on this world", w.rigCycleBlockReason(0, rig.id));
        assertFalse(w.applyCommand(0, "rig:" + rig.id));
    }

    @Test
    void mixedRigsProduceTheirSelectedResourcesAndCargoLinkRoutesBoth() {
        SandboxWorld w = world();
        Planet planet = w.universe().startPlanet();
        List<Item> profile = planet.resourceProfile();
        Item primary = profile.get(0);
        Item second = profile.get(1);
        SandboxWorld.Structure rigA = place(w, StructureType.EXTRACTOR, 10f, 10f);
        place(w, StructureType.SOLAR_ARRAY, 20f, 10f);
        // One powered rig switched to the secondary resource -> only that resource accumulates.
        assertTrue(w.applyCommand(0, "rig:" + rigA.id + "," + second.id()));
        assertTrue(w.stepOutposts(120f));
        SandboxWorld.PlanetBase base = w.planetBase(0, 0);
        assertEquals(0, base.buffers.getOrDefault(primary, 0), "primary no longer produced");
        int madeSecondary = base.buffers.getOrDefault(second, 0);
        assertEquals((int) Math.floor((SandboxWorld.EXTRACTOR_RATE * w.rigRateMultiplier(rigA)) * 120f), madeSecondary);
        assertTrue(madeSecondary >= 4, "secondary yield: " + madeSecondary);
        assertEquals(madeSecondary, base.buffer, "legacy total buffer mirrors the per-resource map");
        assertEquals(second, base.bufferItem);
        // A Cargo Link routes the secondary buffer into storage, then production flows straight in.
        place(w, StructureType.CARGO_LINK, 30f, 10f);
        assertTrue(w.stepOutposts(1f));
        assertTrue(base.storage.getOrDefault(second, 0) >= madeSecondary);
        assertEquals(0, base.buffers.getOrDefault(second, 0));
        // Second extractor + second solar array: rig B stays on the primary -> both resources flow.
        SandboxWorld.Structure rigB = place(w, StructureType.EXTRACTOR, 10f, 30f);
        place(w, StructureType.SOLAR_ARRAY, 20f, 30f);
        assertEquals(2, w.outpostPoweredExtractors(0, 0));
        assertEquals(primary, w.rigResource(rigB));
        int secondaryBefore = base.storage.getOrDefault(second, 0);
        assertTrue(w.stepOutposts(240f));
        assertTrue(base.storage.getOrDefault(primary, 0) > 10, "primary rig produces into storage");
        assertTrue(base.storage.getOrDefault(second, 0) > secondaryBefore + 5, "secondary rig keeps producing");
        assertEquals(base.storageTotal() <= w.outpostStorageCapacity(0, 0), true);
        // Collect delivers both resources into the player's crafting inventory.
        SandboxWorld.Player p = w.players().get(0);
        int havePrimary = p.countItem(primary);
        int haveSecond = p.countItem(second);
        int storedPrimary = base.storage.getOrDefault(primary, 0);
        int storedSecond = base.storage.getOrDefault(second, 0);
        assertTrue(w.applyCommand(0, "collect"));
        assertEquals(havePrimary + storedPrimary, p.countItem(primary));
        assertEquals(haveSecond + storedSecond, p.countItem(second));
    }

    @Test
    void solarPowerPowersRigsInIdOrder() {
        SandboxWorld w = world();
        Planet planet = w.universe().startPlanet();
        Item second = planet.resourceProfile().get(1);
        SandboxWorld.Structure rigA = place(w, StructureType.EXTRACTOR, 10f, 10f);
        SandboxWorld.Structure rigB = place(w, StructureType.EXTRACTOR, 10f, 30f);
        place(w, StructureType.SOLAR_ARRAY, 20f, 10f);
        assertTrue(rigA.id < rigB.id);
        assertTrue(w.applyCommand(0, "rig:" + rigA.id + "," + second.id()));
        assertTrue(w.applyCommand(0, "rig:" + rigB.id + "," + second.id()));
        // Only the first rig gets the single solar array's power (sorted by id).
        assertEquals(1, w.outpostPoweredExtractors(0, 0));
        assertTrue(w.stepOutposts(24f));
        SandboxWorld.PlanetBase base = w.planetBase(0, 0);
        int oneRigOutput = (int) Math.floor((SandboxWorld.EXTRACTOR_RATE * w.rigRateMultiplier(rigA)) * 24f);
        assertEquals(oneRigOutput, base.buffers.getOrDefault(second, 0));
        // Second solar array powers both rigs: output doubles.
        place(w, StructureType.SOLAR_ARRAY, 20f, 30f);
        assertEquals(2, w.outpostPoweredExtractors(0, 0));
        assertTrue(w.stepOutposts(36f));
        int both = base.buffers.getOrDefault(second, 0);
        assertTrue(both > oneRigOutput * 2, "both rigs produce after the second array: " + both);
    }

    @Test
    void rigSelectionAndMixedBuffersRoundTripDeterministically() {
        SandboxWorld w = world();
        Planet planet = w.universe().startPlanet();
        Item primary = planet.primaryResource();
        Item second = planet.resourceProfile().get(1);
        SandboxWorld.Structure rig = place(w, StructureType.EXTRACTOR, 10f, 10f);
        place(w, StructureType.EXTRACTOR, 10f, 30f);
        place(w, StructureType.SOLAR_ARRAY, 20f, 10f);
        place(w, StructureType.SOLAR_ARRAY, 20f, 30f);
        assertTrue(w.applyCommand(0, "rig:" + rig.id + "," + second.id()));
        assertTrue(w.stepOutposts(130f));
        SandboxWorld.PlanetBase base = w.planetBase(0, 0);
        assertTrue(base.buffers.getOrDefault(primary, 0) > 0);
        assertTrue(base.buffers.getOrDefault(second, 0) > 0);
        String saved = w.save();
        assertTrue(saved.contains("|" + second.id()), "rig selection persists in the T| row");
        SandboxWorld loaded = SandboxWorld.load(saved);
        SandboxWorld.Structure loadedRig = loaded.structures().get(rig.id);
        assertEquals(second, loaded.rigResource(loadedRig));
        assertEquals(primary, loaded.rigResource(loaded.structures().get(rig.id + 1)));
        SandboxWorld.PlanetBase lb = loaded.planetBase(0, 0);
        assertEquals(base.buffers.getOrDefault(primary, 0), lb.buffers.getOrDefault(primary, 0));
        assertEquals(base.buffers.getOrDefault(second, 0), lb.buffers.getOrDefault(second, 0));
        assertEquals(base.buffer, lb.buffer);
        assertEquals(base.bufferItem, lb.bufferItem);
        assertEquals(saved, loaded.save(), "v1.1 mixed-rig snapshot round-trip is deterministic");
        // A legacy B| row (without the v1.1 buffer/carry columns) still loads into the primary buffer.
        StringBuilder legacy = new StringBuilder();
        for (String line : saved.split("\n")) {
            if (line.startsWith("B|")) {
                String[] c = line.split("\\|");
                legacy.append(String.join("|", java.util.Arrays.copyOfRange(c, 0, 10))).append('\n');
            } else if (line.startsWith("T|")) {
                String[] c = line.split("\\|");
                legacy.append(String.join("|", java.util.Arrays.copyOfRange(c, 0, 10))).append('\n');
            } else {
                legacy.append(line).append('\n');
            }
        }
        SandboxWorld old = SandboxWorld.load(legacy.toString());
        assertEquals(primary, old.rigResource(old.structures().get(rig.id)), "legacy rigs default to primary");
        assertTrue(old.planetBase(0, 0).buffers.getOrDefault(old.planetBase(0, 0).bufferItem, 0) > 0);
    }
}
