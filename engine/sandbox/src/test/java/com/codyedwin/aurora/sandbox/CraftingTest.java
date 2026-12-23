package com.codyedwin.aurora.sandbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CraftingTest {
    @Test
    void catalogIsCompleteAcyclicAndEveryBuildableItemIsCrafted() {
        assertEquals(32, Recipe.ALL.size(), "32 recipes in v0.9 (27 v0.8 + Shielded Cargo Hold + 4 trade goods)");
        Set<String> ids = new HashSet<>();
        Set<Item> outputs = EnumSet.noneOf(Item.class);
        Map<String, Integer> order = new HashMap<>();
        for (int i = 0; i < Recipe.ALL.size(); i++) {
            Recipe r = Recipe.ALL.get(i);
            assertTrue(ids.add(r.id), "duplicate recipe id " + r.id);
            assertTrue(outputs.add(r.output), "item crafted twice " + r.output);
            assertEquals(r.output.id(), r.id);
            assertEquals(r.output.displayName, r.name);
            assertTrue(r.outputCount >= 1);
            assertFalse(r.flavour.isBlank());
            assertFalse(r.inputs.isEmpty());
            assertTrue(r.inputs.containsKey(r.output) ? false : true, "recipe cannot consume its own output: " + r.id);
            for (Map.Entry<Item, Integer> en : r.inputs.entrySet()) {
                assertTrue(en.getValue() > 0);
                assertNull(en.getKey().shipModule(), "kits are installed, never recipe inputs");
                assertNull(en.getKey().structure(), "structures are placed, never recipe inputs");
            }
            for (String pre : r.prerequisites) {
                Recipe pr = Recipe.byId(pre);
                assertNotNull(pr, r.id + " has unknown prerequisite " + pre);
                assertTrue(order.containsKey(pre), r.id + " prerequisite " + pre + " must be declared earlier");
            }
            if (r.station == Recipe.Station.HAND) {
                assertEquals(Recipe.Tab.SURVIVAL, r.tab);
                assertTrue(r.prerequisites.isEmpty() || r.prerequisites.stream().noneMatch(p -> Recipe.byId(p).station != Recipe.Station.HAND),
                        "hand recipes never require the fabricator station");
            } else {
                assertTrue(r.prerequisites.contains("fabricator") || Recipe.byId(r.prerequisites.get(0)).station == Recipe.Station.FABRICATOR,
                        "fabricator recipes chain from the Fabricator");
            }
            order.put(r.id, i);
        }
        // Every non-raw item is produced by exactly one recipe; raw items are gathered from nodes.
        Set<Item> gatherable = EnumSet.noneOf(Item.class);
        Set<Integer> nodeModels = new HashSet<>();
        for (GatherNode n : GatherNode.NODES) {
            gatherable.add(n.item);
            assertEquals(Item.Category.RAW, n.item.category, "only raw resources come from gather nodes");
            assertFalse(n.name.isBlank());
            assertTrue(nodeModels.add(n.id));
            float d = (float) Math.sqrt(n.x * n.x + (n.z - 22f) * (n.z - 22f));
            assertTrue(d <= 46f, "node " + n.id + " should sit on the outpost plateau apron, d=" + d);
            assertTrue(d >= 10f, "node " + n.id + " should not overlap the landing pad, d=" + d);
        }
        for (Item raw : Item.values()) {
            if (raw.category == Item.Category.RAW) {
                assertNull(Recipe.forOutput(raw), "raw items are not crafted: " + raw);
                assertTrue(gatherable.contains(raw), "raw item needs a gather node: " + raw);
            } else {
                assertNotNull(Recipe.forOutput(raw), "every non-raw item needs a recipe: " + raw);
            }
            if (raw.category == Item.Category.SHIP_KIT) {
                assertNotNull(raw.shipModule(), "ship kit maps to a module: " + raw);
            } else {
                assertNull(raw.shipModule());
            }
            if (raw.category == Item.Category.STRUCTURE) {
                assertNotNull(raw.structure(), "structure kit maps to a StructureType: " + raw);
            } else {
                assertNull(raw.structure());
            }
        }
        for (Recipe r : Recipe.ALL) {
            for (Item in : r.inputs.keySet()) {
                assertTrue(in.category == Item.Category.RAW || Recipe.forOutput(in) != null, r.id + " input not obtainable: " + in);
            }
        }
        // Tabs are complete and disjoint.
        int total = 0;
        for (Recipe.Tab tab : Recipe.Tab.values()) {
            total += Recipe.inTab(tab).size();
            assertFalse(Recipe.inTab(tab).isEmpty(), "tab " + tab + " should not be empty");
        }
        assertEquals(Recipe.ALL.size(), total);
        assertEquals(6, Recipe.inTab(Recipe.Tab.SURVIVAL).size());
        assertEquals(6, Recipe.inTab(Recipe.Tab.COMPONENTS).size());
        assertEquals(10, Recipe.inTab(Recipe.Tab.SHIP_KITS).size());
        assertEquals(4, Recipe.inTab(Recipe.Tab.GOODS).size());
        assertEquals(6, Recipe.inTab(Recipe.Tab.STRUCTURES).size());
        // Every installable ship system (all but hull plating) has exactly one kit recipe.
        for (ShipModule m : ShipModule.values()) {
            if (SandboxWorld.maxInstallable(m) > 0) {
                Item kit = Item.kitForModule(m);
                assertNotNull(kit, "missing kit for " + m);
                Recipe r = Recipe.forOutput(kit);
                assertNotNull(r);
                assertEquals(Recipe.Station.FABRICATOR, r.station);
                assertEquals(m, r.shipModule());
            }
        }
        // Starbase Core unlocks assembly; the Fabricator is hand-crafted and its station recipes depend on it.
        Recipe core = Recipe.forOutput(Item.STARBASE_CORE);
        assertEquals(Recipe.Station.FABRICATOR, core.station);
        assertEquals(Recipe.Station.HAND, Recipe.forOutput(Item.FABRICATOR).station);
        assertTrue(Recipe.forOutput(Item.STARBASE_CORE).prerequisites.contains("power_coupler"));
    }

    @Test
    void gatheringUsesNodesRangeCooldownAndRespawns() {
        SandboxWorld w = new SandboxWorld("Gather", 11L, false);
        w.join(1, "Pathfinder");
        SandboxWorld.Player p = w.players().get(1);
        GatherNode node = GatherNode.NODES.get(0);
        // Spawn is too far from the outer ring: the command must be rejected.
        assertFalse(w.applyCommand(1, "gather:" + node.id));
        assertEquals(0, p.countItem(node.item));
        // Move next to the node and gather; the host adds the yield and starts the cooldown.
        assertTrue(w.applyCommand(1, String.format(java.util.Locale.ROOT, "move:%.2f,6.0,%.2f,0,0", node.x + 1f, node.z + 1f)));
        assertTrue(w.applyCommand(1, "gather:" + node.id));
        assertEquals(GatherNode.YIELD, p.countItem(node.item));
        assertEquals(GatherNode.RESPAWN_SECONDS, w.gatherCooldown(node.id), 1e-4f);
        assertFalse(w.applyCommand(1, "gather:" + node.id), "node is depleted during respawn");
        assertEquals(GatherNode.YIELD, p.countItem(node.item));
        assertFalse(w.applyCommand(1, "gather:999"), "unknown node rejected");
        assertFalse(w.applyCommand(99, "gather:" + node.id), "unknown player rejected");
        // Respawn timer steps down and reports the transition exactly once.
        assertFalse(w.stepGather(10f));
        assertEquals(10f, w.gatherCooldown(node.id), 1e-4f);
        assertTrue(w.stepGather(10.5f));
        assertEquals(0f, w.gatherCooldown(node.id), 1e-4f);
        assertFalse(w.stepGather(0.5f));
        assertTrue(w.applyCommand(1, "gather:" + node.id), "node respawned");
        // A node of each raw type exists; the fourth cobalt node keeps supply comfortable.
        int cobaltNodes = 0;
        for (GatherNode n : GatherNode.NODES) {
            if (n.item == Item.COBALT_ORE) {
                cobaltNodes++;
            }
        }
        assertEquals(5, cobaltNodes);
        // Every raw resource needed for the opening chain is represented around the outpost.
        for (Item raw : new Item[] {Item.COBALT_ORE, Item.CRYSTAL_SHARD, Item.REGOLITH, Item.SALVAGE, Item.ALIEN_FIBER, Item.ICE}) {
            int n = 0;
            for (GatherNode g : GatherNode.NODES) {
                if (g.item == raw) {
                    n++;
                }
            }
            assertTrue(n >= 2, raw + " should have at least two gather nodes, had " + n);
        }
    }

    @Test
    void survivalProgressionChainsUnlocksStationsAndPersists() {
        SandboxWorld w = new SandboxWorld("From Scratch", 77L, false);
        w.join(1, "Alex");
        SandboxWorld.Player p = w.players().get(1);
        // Survival starts from nothing: no ship, no free flight, no initial inventory.
        assertNull(w.playerShip(1));
        assertFalse(w.isFlightReady(1));
        assertEquals(0, p.items.size());
        assertFalse(w.applyCommand(1, "orbit:0,10,0,0,0,0,0"), "cannot launch without a ship");
        Recipe ingot = Recipe.byId("cobalt_ingot");
        Recipe crystal = Recipe.byId("crystal_core");
        Recipe plate = Recipe.byId("hull_plate");
        Recipe weave = Recipe.byId("carbon_weave");
        Recipe cell = Recipe.byId("pulse_cell");
        Recipe fab = Recipe.byId("fabricator");
        Recipe circuit = Recipe.byId("control_circuit");
        Recipe coupler = Recipe.byId("power_coupler");
        // Initial state: Cobalt Ingot is unlocked but missing materials; everything else is locked.
        assertTrue(w.recipeUnlocked(1, ingot));
        assertFalse(w.recipeUnlocked(1, plate));
        assertEquals("MISSING 2 COBALT ORE", w.recipeBlockReason(1, ingot));
        assertEquals("LOCKED - craft Cobalt Ingot first", w.recipeBlockReason(1, plate));
        assertFalse(w.craft(1, ingot));
        assertFalse(w.applyCommand(1, "craft:no_such_recipe"));
        // Gather and craft the first ingot.
        p.addItem(Item.COBALT_ORE, 2);
        assertTrue(w.applyCommand(1, "craft:cobalt_ingot"));
        assertEquals(1, p.countItem(Item.COBALT_INGOT));
        assertEquals(0, p.countItem(Item.COBALT_ORE));
        assertTrue(p.crafted.contains("cobalt_ingot"));
        assertEquals("MISSING 1 COBALT ORE", w.recipeBlockReason(1, plate));
        // Hull Plate needs regolith + ore, then unlocks Carbon Weave; Crystal Core unlocks Pulse Cell.
        p.addItem(Item.REGOLITH, 8);
        p.addItem(Item.COBALT_ORE, 20);
        p.addItem(Item.CRYSTAL_SHARD, 6);
        p.addItem(Item.ICE, 3);
        p.addItem(Item.SALVAGE, 10);
        p.addItem(Item.ALIEN_FIBER, 6);
        assertNull(w.recipeBlockReason(1, plate));
        assertFalse(w.canCraft(1, weave), "Carbon Weave is locked behind Hull Plate");
        assertTrue(w.craft(1, plate));
        assertTrue(w.canCraft(1, weave));
        assertTrue(w.craft(1, crystal));
        assertTrue(w.canCraft(1, cell));
        assertFalse(w.recipeUnlocked(1, fab), "Fabricator waits on Pulse Cell and Hull Plate");
        assertTrue(w.craft(1, weave));
        assertTrue(w.craft(1, cell));
        // Fabricator needs the pulse chain; before it is placed, station recipes are blocked.
        assertTrue(w.recipeUnlocked(1, fab));
        p.addItem(Item.HULL_PLATE, 6);
        p.addItem(Item.PULSE_CELL, 3);
        p.addItem(Item.COBALT_INGOT, 4);
        assertTrue(w.craft(1, fab), "Field Fabricator is hand-crafted");
        assertEquals(1, p.countItem(Item.FABRICATOR));
        assertTrue(w.recipeUnlocked(1, circuit), "crafting the Fabricator unlocks components");
        assertEquals("NEEDS A PLACED FIELD FABRICATOR", w.recipeBlockReason(1, circuit));
        assertFalse(w.craft(1, circuit), "must place a Field Fabricator first");
        assertFalse(w.applyCommand(1, "place:COCKPIT_KIT"), "ship kits are not placeable");
        assertTrue(w.applyCommand(1, "place:FABRICATOR"));
        assertEquals(0, p.countItem(Item.FABRICATOR));
        assertEquals(1, w.structureCount(StructureType.FABRICATOR));
        assertTrue(w.recipeStationReady(circuit));
        // Placing too close to an existing structure is rejected; craft & place another further away.
        p.addItem(Item.FABRICATOR, 1);
        assertFalse(w.applyCommand(1, "place:FABRICATOR"), "cannot stack structures on top of each other");
        assertEquals(1, p.countItem(Item.FABRICATOR));
        assertTrue(w.applyCommand(1, "move:10,6,30,90,0"));
        assertTrue(w.applyCommand(1, "place:FABRICATOR"));
        assertEquals(2, w.structureCount(StructureType.FABRICATOR));
        // Components unlock one after another.
        p.addItem(Item.CRYSTAL_CORE, 20);
        p.addItem(Item.PULSE_CELL, 20);
        p.addItem(Item.CARBON_WEAVE, 20);
        p.addItem(Item.SALVAGE, 20);
        p.addItem(Item.HULL_PLATE, 30);
        p.addItem(Item.COBALT_INGOT, 30);
        assertTrue(w.applyCommand(1, "craft:control_circuit"));
        assertFalse(w.craft(1, Recipe.byId("cannon_assembly")), "still needs its own components");
        assertTrue(w.canCraft(1, coupler));
        assertTrue(w.applyCommand(1, "craft:power_coupler"));
        // Save/load mid-progression preserves inventory, crafted history, structures and cooldowns.
        GatherNode n = GatherNode.NODES.get(1);
        w.applyCommand(1, String.format(java.util.Locale.ROOT, "move:%.2f,6.0,%.2f,0,0", n.x, n.z));
        assertTrue(w.applyCommand(1, "gather:" + n.id));
        String mid = w.save();
        SandboxWorld loaded = SandboxWorld.load(mid);
        SandboxWorld.Player lp = loaded.players().get(1);
        assertEquals(p.countItem(Item.HULL_PLATE), lp.countItem(Item.HULL_PLATE));
        assertEquals(p.countItem(Item.POWER_COUPLER), lp.countItem(Item.POWER_COUPLER));
        assertEquals(p.crafted, lp.crafted);
        assertEquals(2, loaded.structureCount(StructureType.FABRICATOR));
        assertEquals(w.structureCount(StructureType.FABRICATOR), loaded.structureCount(StructureType.FABRICATOR));
        assertEquals(GatherNode.RESPAWN_SECONDS, loaded.gatherCooldown(n.id), 1e-4f);
        assertEquals(mid, loaded.save(), "v0.5 snapshot round-trip is deterministic");
        // Build the Starbase Core and verify ship assembly gating.
        p.addItem(Item.POWER_COUPLER, 10);
        p.addItem(Item.CONTROL_CIRCUIT, 10);
        p.addItem(Item.PULSE_CELL, 10);
        p.addItem(Item.CARBON_WEAVE, 10);
        p.addItem(Item.HULL_PLATE, 30);
        p.addItem(Item.THRUSTER_NOZZLE, 5);
        assertTrue(w.applyCommand(1, "craft:starbase_core"));
        assertTrue(w.craft(1, Recipe.byId("thruster_nozzle")), "Thruster Nozzle unlocks the engine/thruster kits");
        assertTrue(w.craft(1, Recipe.byId("cockpit_kit")));
        assertFalse(w.applyCommand(1, "install:COCKPIT"), "assembly needs a placed Starbase Core");
        assertTrue(w.applyCommand(1, "place:STARBASE_CORE"));
        assertTrue(w.hasStructure(StructureType.STARBASE_CORE));
        assertEquals(0, p.countItem(Item.STARBASE_CORE));
        assertTrue(w.applyCommand(1, "install:COCKPIT"));
        assertEquals(1, w.installedCount(1, ShipModule.COCKPIT));
        assertEquals(0, p.countItem(Item.COCKPIT_KIT));
        assertFalse(w.applyCommand(1, "install:COCKPIT"), "cockpit max 1");
        assertFalse(w.applyCommand(1, "install:ENGINE"), "engine kit missing");
        assertFalse(w.isFlightReady(1), "cockpit alone cannot fly");
        assertTrue(w.craft(1, Recipe.byId("engine_kit")));
        assertTrue(w.applyCommand(1, "install:ENGINE"));
        assertFalse(w.isFlightReady(1), "needs power too");
        assertTrue(w.craft(1, Recipe.byId("reactor_kit")));
        assertTrue(w.craft(1, Recipe.byId("reactor_kit")));
        assertTrue(w.applyCommand(1, "install:POWER"));
        assertTrue(w.isFlightReady(1), "cockpit + engine + reactor is flight-ready: " + w.flightReadinessIssues(1));
        assertTrue(w.applyCommand(1, "install:POWER"), "second reactor fits the second slot");
        assertFalse(w.applyCommand(1, "install:POWER"), "max two reactors");
        // Test raw save/load restore + backward compatibility with a v0.4 snapshot lacking v0.5 sections.
        w.applyCommand(1, "move:0,6,20,0,0");
        assertTrue(w.applyCommand(1, "orbit:0,10,60,0,0,0,0.5"));
        SandboxWorld reloaded = SandboxWorld.load(w.save()).prepareForHost("Pathfinder");
        assertTrue(reloaded.isFlightReady(1));
        assertFalse(reloaded.playerShip(1).inOrbit, "prepareForHost lands ships at the pad");
        assertTrue(reloaded.players().get(1).crafted.contains("starbase_core"));
        assertEquals(1, reloaded.structureCount(StructureType.STARBASE_CORE));
        StringBuilder legacy = new StringBuilder();
        for (String line : mid.split("\n")) {
            if (line.startsWith("I|") || line.startsWith("C|") || line.startsWith("T|") || line.startsWith("G|")) {
                continue;
            }
            if (line.startsWith("next=")) {
                String[] parts = line.substring(5).split(",");
                legacy.append("next=").append(parts[0]).append(',').append(parts[1]).append(',').append(parts[2]).append('\n');
            } else {
                legacy.append(line).append('\n');
            }
        }
        SandboxWorld old = SandboxWorld.load(legacy.toString());
        assertEquals(0, old.players().get(1).items.size(), "v0.4 snapshot has no inventory");
        assertEquals(0, old.structureCount(StructureType.FABRICATOR));
        assertEquals(0f, old.gatherCooldown(1), 1e-4f);
    }

    @Test
    void creativeCraftingIsFreeButStillProducesItemsAndAssemblyNeedsKits() {
        SandboxWorld w = new SandboxWorld("Creative", 5L, true);
        w.join(1, "Builder");
        SandboxWorld.Player p = w.players().get(1);
        Recipe core = Recipe.byId("starbase_core");
        assertTrue(w.recipeUnlocked(1, core));
        assertTrue(w.recipeStationReady(core));
        assertTrue(w.craft(1, core));
        assertEquals(1, p.countItem(Item.STARBASE_CORE));
        assertEquals(0, p.countItem(Item.HULL_PLATE), "creative crafting consumes no inputs");
        assertTrue(p.crafted.contains("starbase_core"));
        assertTrue(w.applyCommand(1, "craft:cockpit_kit"));
        assertTrue(w.applyCommand(1, "install:COCKPIT"), "creative installs need the kit but no placed Starbase Core");
        assertEquals(1, w.installedCount(1, ShipModule.COCKPIT));
        assertFalse(w.applyCommand(1, "install:COCKPIT"), "slot cap still applies in creative");
        assertFalse(w.applyCommand(1, "install:POWER"), "reactor kit must be crafted first");
        assertTrue(w.applyCommand(1, "craft:reactor_kit"));
        assertTrue(w.applyCommand(1, "install:POWER"));
        assertTrue(w.applyCommand(1, "craft:reactor_kit"));
        assertTrue(w.applyCommand(1, "install:POWER"));
        assertFalse(w.applyCommand(1, "install:POWER"), "max two reactors");
        assertFalse(w.applyCommand(1, "install:ENGINE"), "engine kit missing");
        assertTrue(w.applyCommand(1, "craft:engine_kit"));
        assertTrue(w.applyCommand(1, "install:ENGINE"));
        assertTrue(w.isFlightReady(1), "creative ship with cockpit, engine and reactor flies");
    }

    @Test
    void flightReadinessReportsPlainLanguageIssuesForAnEmptyHangar() {
        SandboxWorld w = new SandboxWorld("Hangar", 9L, false);
        w.join(1, "Alex");
        var issues = w.flightReadinessIssues(1);
        assertFalse(issues.isEmpty());
        assertFalse(w.isFlightReady(1));
        // Installing parts out of order works, then everything together produces a valid hull.
        w.creative = true;
        w.join(2, "Builder");
        assertTrue(w.applyCommand(2, "craft:cockpit_kit"));
        assertTrue(w.applyCommand(2, "craft:engine_kit"));
        assertTrue(w.applyCommand(2, "craft:reactor_kit"));
        assertTrue(w.applyCommand(2, "craft:thruster_kit"));
        assertTrue(w.applyCommand(2, "craft:shield_kit"));
        assertTrue(w.applyCommand(2, "craft:cannon_kit"));
        assertTrue(w.applyCommand(2, "craft:cargo_kit"));
        assertTrue(w.applyCommand(2, "craft:miner_kit"));
        assertTrue(w.applyCommand(2, "craft:reactor_kit"));
        String[] order = {"COCKPIT", "ENGINE", "POWER", "POWER", "THRUSTER", "SHIELD", "CANNON", "CARGO", "MINER"};
        for (String m : order) {
            assertTrue(w.applyCommand(2, "install:" + m), "install " + m);
        }
        assertTrue(w.isFlightReady(2), "fully assembled ship valid: " + w.flightReadinessIssues(2));
        assertTrue(w.playerShip(2).blueprint.isValid());
        ShipBlueprint.Stats st = w.playerShip(2).blueprint.stats();
        assertTrue(st.maxSpeed > 80f, "flyable speed");
        assertTrue(st.powerProduced >= st.powerUsed, "two reactors carry all systems");
        assertEquals(2, w.playerShip(2).blueprint.count(ShipModule.POWER));
        assertEquals(9, w.playerShip(2).blueprint.moduleCount(), "cockpit + engine + 2 reactors + 5 systems");
    }
}
