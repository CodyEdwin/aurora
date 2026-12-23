package com.codyedwin.aurora.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** v1.0 interior loot: deterministic containers, host-validated search, snapshots and legacy saves. */
class LootTest {
    private static SandboxWorld loadingWorld(boolean cargo) {
        SandboxWorld w = new SandboxWorld("Loot Test", 1867L, true);
        w.hostId = 0;
        w.join(0, "Alex");
        assertTrue(w.applyCommand(0, "shipstarter"));
        if (cargo) {
            assertTrue(w.applyCommand(0, "craft:cargo_kit"));
            assertTrue(w.applyCommand(0, "install:CARGO"));
        }
        assertTrue(w.applyCommand(0, String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,0.3", 0f, 10f, 120f)));
        return w;
    }

    private static void walkToInterior(SandboxWorld w, float x, float z) {
        assertTrue(w.applyCommand(0, String.format(Locale.ROOT, "interior:%.2f,%.2f,0,0", x, z)));
    }

    private static List<String> names(List<ShipLoot.LootItem> items) {
        List<String> out = new ArrayList<>();
        for (ShipLoot.LootItem li : items) {
            out.add(li.item.name() + "x" + li.count);
        }
        return out;
    }

    @Test
    void containersFollowRoomsAndEverySpotIsWalkable() {
        ShipBlueprint starter = ShipBlueprint.starterShip();
        ShipInteriorLayout base = ShipInteriorLayout.fromBlueprint(starter);
        List<ShipLoot.ContainerKind> baseList = ShipLoot.containers(base);
        assertTrue(baseList.contains(ShipLoot.ContainerKind.PILOT_CASE));
        assertTrue(baseList.contains(ShipLoot.ContainerKind.CREW_LOCKER), "starter hull has a crew cabin");
        assertTrue(baseList.contains(ShipLoot.ContainerKind.TOOLBOX), "engine + reactor add engineering");
        assertFalse(baseList.contains(ShipLoot.ContainerKind.CARGO_CRATE), "no cargo bay in the starter hull");

        // Adding a cargo bay adds its crate; every container sits in its own room and is reachable.
        ShipBlueprint withCargo = ShipBlueprint.starterShip();
        assertTrue(withCargo.place(2, 0, 0, ShipModule.CARGO, null, true));
        ShipInteriorLayout cargo = ShipInteriorLayout.fromBlueprint(withCargo);
        List<ShipLoot.ContainerKind> all = ShipLoot.containers(cargo);
        assertEquals(4, all.size());
        assertTrue(all.contains(ShipLoot.ContainerKind.CARGO_CRATE));
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (ShipLoot.ContainerKind k : all) {
            assertTrue(ids.add(k.id), "container ids are unique");
            assertFalse(k.label.isBlank());
            assertEquals(k.room, cargo.roomAt(k.x, k.z), k.id + " sits inside its room");
            assertTrue(cargo.canStand(k.x, k.z), k.id + " spot is walkable");
            assertTrue(ShipLoot.distanceTo(k, k.x, k.z) < 0.01f);
            assertNotNull(ShipLoot.find(cargo, k.id));
            assertEquals(k, ShipLoot.nearest(cargo, k.x + 0.5f, k.z, ShipLoot.REACH));
        }
        assertNull(ShipLoot.find(base, "cargo_crate"), "a missing room hides its container");
        assertNull(ShipLoot.find(base, "nope"));
        assertNull(ShipLoot.find(base, null));
        assertNull(ShipLoot.find(null, "pilot_case"));
        assertTrue(ShipLoot.containers(null).isEmpty());
        assertNull(ShipLoot.nearest(null, 0f, 0f, 3f));
        assertTrue(ShipLoot.distanceTo(null, 0f, 0f) == Float.MAX_VALUE);
    }

    @Test
    void lootIsDeterministicPerShipBlueprintAndKind() {
        ShipBlueprint starter = ShipBlueprint.starterShip();
        for (ShipLoot.ContainerKind kind : ShipLoot.ContainerKind.values()) {
            List<ShipLoot.LootItem> a = ShipLoot.items(starter, 7, kind);
            List<ShipLoot.LootItem> b = ShipLoot.items(starter, 7, kind);
            assertEquals(names(a), names(b), "same ship + kind yields identical loot: " + kind);
            assertTrue(a.size() >= 2 && a.size() <= 3, kind + " stacks: " + a.size());
            for (ShipLoot.LootItem li : a) {
                assertNotNull(li.item);
                assertTrue(li.count >= 1 && li.count <= 8, kind + " count " + li.count);
            }
            assertFalse(ShipLoot.summary(a).isBlank());
            // No duplicate item entries (stacks are merged).
            java.util.Set<Item> seen = new java.util.HashSet<>();
            for (ShipLoot.LootItem li : a) {
                assertTrue(seen.add(li.item), "merged stacks for " + kind);
            }
            switch (kind) {
                case PILOT_CASE -> {
                    for (ShipLoot.LootItem li : a) {
                        assertTrue(li.item == Item.PULSE_CELL || li.item == Item.COOLANT || li.item == Item.CRYSTAL_SHARD);
                    }
                }
                case CREW_LOCKER -> {
                    for (ShipLoot.LootItem li : a) {
                        assertTrue(li.item == Item.MED_VIALS || li.item == Item.COOLANT || li.item == Item.PULSE_CELL);
                    }
                }
                case CARGO_CRATE -> {
                    int raws = 0;
                    for (ShipLoot.LootItem li : a) {
                        if (li.item.category == Item.Category.RAW) {
                            raws++;
                        } else {
                            assertTrue(li.item == Item.HULL_PLATE || li.item == Item.CARBON_WEAVE);
                        }
                    }
                    assertTrue(raws >= 2, "cargo crate always holds raw stock");
                }
                case TOOLBOX -> {
                    for (ShipLoot.LootItem li : a) {
                        assertTrue(li.item.category == Item.Category.COMPONENT, "toolbox holds components: " + li.item);
                    }
                }
            }
        }
        // Different hull ids (or names) reroll the contents for at least one container.
        boolean differs = false;
        for (ShipLoot.ContainerKind kind : ShipLoot.ContainerKind.values()) {
            if (!names(ShipLoot.items(starter, 7, kind)).equals(names(ShipLoot.items(starter, 8, kind)))) {
                differs = true;
            }
        }
        assertTrue(differs, "ship id seeds the loot");
        ShipBlueprint renamed = ShipBlueprint.starterShip();
        renamed.name = "Nomad";
        boolean nameDiffers = false;
        for (ShipLoot.ContainerKind kind : ShipLoot.ContainerKind.values()) {
            if (!names(ShipLoot.items(starter, 1, kind)).equals(names(ShipLoot.items(renamed, 1, kind)))) {
                nameDiffers = true;
            }
        }
        assertTrue(nameDiffers, "blueprint name seeds the loot");
        // Null-safety.
        assertTrue(ShipLoot.items(null, 1, null).isEmpty());
        assertEquals("empty", ShipLoot.summary(List.of()));
        assertTrue(ShipLoot.items(starter, 1, ShipLoot.ContainerKind.PILOT_CASE).size() >= 2);
    }

    @Test
    void lootCommandIsHostValidatedSingleUseAndPersists() {
        SandboxWorld w = loadingWorld(true);
        SandboxWorld.Player p = w.players().get(0);
        SandboxWorld.Ship ship = w.playerShip(0);
        // Must be inside a ship first.
        assertFalse(w.applyCommand(0, "loot:pilot_case"));
        assertEquals("Step inside the ship to search containers", w.lootBlockReason(0, "pilot_case"));
        assertFalse(w.lootContainer(0, "pilot_case"));
        // Enter the interior at the pilot's case.
        ShipLoot.ContainerKind pilotCase = ShipLoot.ContainerKind.PILOT_CASE;
        walkToInterior(w, pilotCase.x, pilotCase.z);
        assertTrue(p.interior);
        assertNull(w.lootBlockReason(0, "pilot_case"));
        List<ShipLoot.LootItem> expected = ShipLoot.items(ship.blueprint, ship.id, pilotCase);
        assertTrue(w.applyCommand(0, "loot:pilot_case"));
        for (ShipLoot.LootItem li : expected) {
            assertTrue(p.countItem(li.item) >= li.count, "received " + li.item + " x" + li.count);
        }
        // Single use: a second search is rejected and grants nothing.
        int pulseBefore = p.countItem(Item.PULSE_CELL);
        assertEquals("Already emptied", w.lootBlockReason(0, "pilot_case"));
        assertFalse(w.applyCommand(0, "loot:pilot_case"));
        assertEquals(pulseBefore, p.countItem(Item.PULSE_CELL));
        // Unknown / missing containers are rejected.
        assertFalse(w.applyCommand(0, "loot:nope"));
        assertFalse(w.applyCommand(0, "loot:"));
        assertFalse(w.lootContainer(0, "cargo_crate"), "cargo crate missing before cargo bay");
        // Out of reach: standing in the corridor cannot open the crew locker.
        walkToInterior(w, 0f, 4.8f);
        assertEquals("Move closer to the crew locker", w.lootBlockReason(0, "crew_locker"));
        assertFalse(w.applyCommand(0, "loot:crew_locker"));
        // Walk to the crew locker and the cargo crate and open both.
        ShipLoot.ContainerKind locker = ShipLoot.ContainerKind.CREW_LOCKER;
        walkToInterior(w, locker.x, locker.z);
        assertTrue(w.applyCommand(0, "loot:crew_locker"));
        ShipLoot.ContainerKind crate = ShipLoot.ContainerKind.CARGO_CRATE;
        walkToInterior(w, crate.x, crate.z);
        assertTrue(w.applyCommand(0, "loot:cargo_crate"));
        // Back at the pilot seat, interiors close and no more looting is possible.
        assertTrue(w.applyCommand(0, "pilot"));
        assertFalse(p.interior);
        assertFalse(w.applyCommand(0, "loot:toolbox"));

        // Snapshot carries the looted ids in the optional L| row and restores them exactly.
        String saved = w.save();
        assertTrue(saved.contains("L|" + ship.id + "|pilot_case,crew_locker,cargo_crate"), "looted row written");
        SandboxWorld loaded = SandboxWorld.load(saved);
        SandboxWorld.Ship ls = loaded.playerShip(0);
        assertEquals(3, ls.looted.size());
        assertTrue(ls.looted.contains("pilot_case") && ls.looted.contains("crew_locker") && ls.looted.contains("cargo_crate"));
        assertEquals(saved, loaded.save());
        // Loaded looted state still blocks re-opening after walking back in.
        assertTrue(loaded.applyCommand(0, "interior:" + crate.x + "," + crate.z + ",0,0"));
        assertEquals("Already emptied", loaded.lootBlockReason(0, "cargo_crate"));
        assertFalse(loaded.applyCommand(0, "loot:cargo_crate"));
        // Legacy snapshot without L| rows loads with unopened containers and works again.
        StringBuilder legacy = new StringBuilder();
        for (String line : saved.split("\n")) {
            if (!line.startsWith("L|")) {
                legacy.append(line).append('\n');
            }
        }
        SandboxWorld old = SandboxWorld.load(legacy.toString());
        assertTrue(old.playerShip(0).looted.isEmpty(), "legacy saves default to unopened containers");
        assertTrue(old.applyCommand(0, "interior:" + pilotCase.x + "," + pilotCase.z + ",0,0"));
        assertNull(old.lootBlockReason(0, "pilot_case"));
        assertTrue(old.applyCommand(0, "loot:pilot_case"));
    }

    @Test
    void lootOnlyWorksAboardPlayerShipsAndSeesOtherHullsAsSeparateContainers() {
        SandboxWorld w = loadingWorld(true);
        SandboxWorld.Player p = w.players().get(0);
        // Board an NPC trader: its containers are not player hulls and cannot be looted.
        float[] tp = w.npcPose(1);
        w.applyCommand(0, String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,0.3", tp[0] + 20f, tp[1], tp[2]));
        assertTrue(w.applyCommand(0, "board:npc,1"));
        assertTrue(p.interior);
        assertTrue(p.aboardShipId < 0);
        assertEquals("Board a ship first", w.lootBlockReason(0, "pilot_case"));
        assertFalse(w.applyCommand(0, "loot:pilot_case"));
        assertTrue(w.applyCommand(0, "leaveaboard"));
        // A second player launches their own hull nearby; player 0 boards it and loots its pilot's case.
        int myShip = w.playerShip(0).id;
        assertTrue(w.applyCommand(0, "pilot"));
        w.join(1, "Blake");
        assertTrue(w.applyCommand(1, "shipstarter"));
        assertTrue(w.applyCommand(1, String.format(Locale.ROOT, "orbit:%.2f,%.2f,%.2f,0,0,0,0.2",
                tp[0] + 60f, tp[1], tp[2])));
        SandboxWorld.Ship guestShip = w.playerShip(1);
        ShipLoot.ContainerKind k = ShipLoot.ContainerKind.PILOT_CASE;
        assertTrue(w.applyCommand(0, "board:ship,1"), "board the other player's ship");
        assertTrue(p.interior);
        assertTrue(w.applyCommand(0, "interior:" + k.x + "," + k.z + ",0,0"));
        assertNull(w.lootBlockReason(0, "pilot_case"));
        assertTrue(w.applyCommand(0, "loot:pilot_case"));
        assertTrue(guestShip.looted.contains("pilot_case"), "the searched hull records its own loot");
        assertTrue(w.ships().get(myShip).looted.isEmpty(), "loot state is per ship");
        assertTrue(w.applyCommand(0, "leaveaboard"));
        // Back on our own hull its containers are still unopened and searchable.
        assertTrue(w.applyCommand(0, "pilot"));
        assertTrue(w.applyCommand(0, "interior:" + k.x + "," + k.z + ",0,0"));
        assertNull(w.lootBlockReason(0, "pilot_case"));
        assertTrue(w.applyCommand(0, "loot:pilot_case"));
        assertTrue(w.ships().get(myShip).looted.contains("pilot_case"));
    }
}
