package com.codyedwin.aurora.sandbox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Recipe catalog for the v0.5 survival progression. Each recipe has one output item (its id is the
 * output's lower-case name), explicit input items, an optional station requirement (Field
 * Fabricator) and recipe prerequisites that must have been crafted at least once before it unlocks.
 * The chain is intentionally linear per branch ("one thing after another"): raw gathering feeds
 * hand-smelting, refined materials unlock the Fabricator, the Fabricator builds components, kits,
 * structures and finally the Starbase Core that unlocks ship assembly.
 */
public final class Recipe {
    public enum Station { HAND, FABRICATOR }

    /** Tabs of the Field Fabricator / crafting screen. */
    public enum Tab {
        SURVIVAL("SURVIVAL"), COMPONENTS("COMPONENTS"), SHIP_KITS("SHIP KITS"), GOODS("GOODS"), STRUCTURES("STRUCTURES");

        public final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    public final String id;
    public final String name;
    public final String flavour;
    public final Item output;
    public final int outputCount;
    /** Inputs in insertion order (EnumMap keeps declaration order). */
    public final Map<Item, Integer> inputs;
    public final Station station;
    /** Recipe ids that must already be in the player's crafted history for this recipe to unlock. */
    public final List<String> prerequisites;
    public final Tab tab;

    private Recipe(Item output, int outputCount, String flavour, Map<Item, Integer> inputs, Station station,
                   List<String> prerequisites) {
        this.id = output.id();
        this.name = output.displayName;
        this.flavour = flavour != null ? flavour : output.flavour;
        this.output = output;
        this.outputCount = outputCount;
        this.inputs = Collections.unmodifiableMap(inputs);
        this.station = station;
        this.prerequisites = Collections.unmodifiableList(prerequisites);
        if (station == Station.HAND) {
            this.tab = Tab.SURVIVAL;
        } else {
            this.tab = switch (output.category) {
                case COMPONENT -> Tab.COMPONENTS;
                case SHIP_KIT -> Tab.SHIP_KITS;
                case GOODS, CONTRABAND -> Tab.GOODS;
                case STRUCTURE -> Tab.STRUCTURES;
                default -> Tab.COMPONENTS;
            };
        }
    }

    public ShipModule shipModule() {
        return output.shipModule();
    }

    public StructureType structure() {
        return output.structure();
    }

    public boolean isPlaceable() {
        return output.category == Item.Category.STRUCTURE;
    }

    /** Raw input accessor (never null; empty for raw items which have no recipe). */
    public int input(Item item) {
        return inputs.getOrDefault(item, 0);
    }

    public static final List<Recipe> ALL;
    private static final Map<String, Recipe> BY_ID;
    private static final Map<Item, Recipe> BY_OUTPUT;

    private static Map<Item, Integer> cost(Object... pairs) {
        Map<Item, Integer> m = new EnumMap<>(Item.class);
        for (int i = 0; i < pairs.length; i += 2) {
            m.put((Item) pairs[i], (Integer) pairs[i + 1]);
        }
        return m;
    }

    private static Recipe recipe(Item output, int outputCount, String flavour, Station station, Map<Item, Integer> inputs,
                                 String... prereqs) {
        List<String> pre = new ArrayList<>();
        for (String p : prereqs) {
            pre.add(p);
        }
        return new Recipe(output, outputCount, flavour, inputs, station, pre);
    }

    static {
        List<Recipe> list = new ArrayList<>();

        // ---- SURVIVAL: hand-refined materials and the first Field Fabricator ----
        list.add(recipe(Item.COBALT_INGOT, 1,
                "Roast cobalt ore in a hand crucible. Every build starts with an ingot.", Station.HAND,
                cost(Item.COBALT_ORE, 2)));
        list.add(recipe(Item.CRYSTAL_CORE, 1,
                "Cut crystal shards around an ice-cooled core so the lattice holds a charge.", Station.HAND,
                cost(Item.CRYSTAL_SHARD, 2, Item.ICE, 1), "cobalt_ingot"));
        list.add(recipe(Item.HULL_PLATE, 1,
                "Press regolith and cobalt grit into a load-bearing ceramic plate.", Station.HAND,
                cost(Item.REGOLITH, 2, Item.COBALT_ORE, 1), "cobalt_ingot"));
        list.add(recipe(Item.CARBON_WEAVE, 1,
                "Weave alien fronds with salvaged wire into a light, flexible mesh.", Station.HAND,
                cost(Item.ALIEN_FIBER, 2, Item.SALVAGE, 1), "hull_plate"));
        list.add(recipe(Item.PULSE_CELL, 1,
                "Seat a crystal core in a cobalt-and-salvage cell casing. It hums when charged.", Station.HAND,
                cost(Item.CRYSTAL_CORE, 1, Item.COBALT_INGOT, 1, Item.SALVAGE, 1), "crystal_core"));
        list.add(recipe(Item.FABRICATOR, 1,
                "A rugged field workbench. Place it at base to unlock every advanced recipe.", Station.HAND,
                cost(Item.HULL_PLATE, 3, Item.PULSE_CELL, 1, Item.COBALT_INGOT, 2), "pulse_cell", "hull_plate"));

        // ---- COMPONENTS: crafted at a placed Field Fabricator ----
        list.add(recipe(Item.CONTROL_CIRCUIT, 1,
                "Wire a logic board by hand from salvaged parts and stabilised crystal.", Station.FABRICATOR,
                cost(Item.CRYSTAL_CORE, 1, Item.PULSE_CELL, 1, Item.CARBON_WEAVE, 1, Item.SALVAGE, 1), "fabricator"));
        list.add(recipe(Item.POWER_COUPLER, 1,
                "A regulated junction that lets a reactor feed hungry ship systems safely.", Station.FABRICATOR,
                cost(Item.COBALT_INGOT, 2, Item.PULSE_CELL, 1, Item.HULL_PLATE, 1, Item.CONTROL_CIRCUIT, 1), "control_circuit"));
        list.add(recipe(Item.THRUSTER_NOZZLE, 1,
                "Machine a heat-resistant bell that turns raw plasma into controlled push.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 2, Item.COBALT_INGOT, 1, Item.CONTROL_CIRCUIT, 1), "power_coupler"));
        list.add(recipe(Item.SHIELD_EMITTER, 1,
                "Wind an emitter coil around a crystal core. It bends incoming fire around the hull.", Station.FABRICATOR,
                cost(Item.CRYSTAL_CORE, 1, Item.CONTROL_CIRCUIT, 1, Item.CARBON_WEAVE, 1), "control_circuit"));
        list.add(recipe(Item.CANNON_ASSEMBLY, 1,
                "Align pulse coils and a feed rail. The beating heart of every gunship.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 2, Item.POWER_COUPLER, 1, Item.PULSE_CELL, 1), "power_coupler"));
        list.add(recipe(Item.MINING_LASER_HEAD, 1,
                "Focus a crystal core through a coupler. Cuts asteroid rock like warm butter.", Station.FABRICATOR,
                cost(Item.CRYSTAL_CORE, 1, Item.CONTROL_CIRCUIT, 1, Item.POWER_COUPLER, 1), "power_coupler"));

        // ---- SHIP KITS: crafted at the Fabricator, installed at STARBASE SHIPWORKS ----
        list.add(recipe(Item.COCKPIT_KIT, 1,
                "The flight deck: controls, life support, nav core and the seat you'll live in.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 2, Item.CONTROL_CIRCUIT, 1, Item.CARBON_WEAVE, 1), "power_coupler"));
        list.add(recipe(Item.ENGINE_KIT, 1,
                "Main ion drive. No ship leaves the pad without one.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 2, Item.THRUSTER_NOZZLE, 1, Item.POWER_COUPLER, 1), "thruster_nozzle"));
        list.add(recipe(Item.THRUSTER_KIT, 1,
                "Vectoring thruster pack for sharper turns and stronger boosts.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 1, Item.THRUSTER_NOZZLE, 1, Item.CONTROL_CIRCUIT, 1), "thruster_nozzle"));
        list.add(recipe(Item.REACTOR_KIT, 1,
                "Compact fusion core. Produces 26 ship power; most ships want two.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 2, Item.PULSE_CELL, 2, Item.POWER_COUPLER, 1), "power_coupler"));
        list.add(recipe(Item.SHIELD_KIT, 1,
                "Deflector dish and emitter mount. Absorbs hits before they reach the hull.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 1, Item.SHIELD_EMITTER, 1, Item.CONTROL_CIRCUIT, 1), "shield_emitter"));
        list.add(recipe(Item.CANNON_KIT, 1,
                "Forward pulse cannon with a hardened mount. Trades nicely with relay raiders.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 1, Item.CANNON_ASSEMBLY, 1, Item.CONTROL_CIRCUIT, 1), "cannon_assembly"));
        list.add(recipe(Item.CARGO_KIT, 1,
                "Pressurised cargo hold for hauls that don't fit in your pockets.", Station.FABRICATOR,
                cost(Item.CARBON_WEAVE, 2, Item.HULL_PLATE, 1), "control_circuit"));
        list.add(recipe(Item.MINER_KIT, 1,
                "Ship-scale mining laser for cracking asteroid ore in orbit.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 1, Item.MINING_LASER_HEAD, 1, Item.CONTROL_CIRCUIT, 1), "mining_laser_head"));
        list.add(recipe(Item.GRAV_DRIVE_KIT, 1,
                "Fold-space coils that let a ship jump between planets and star systems.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 2, Item.CONTROL_CIRCUIT, 2, Item.CRYSTAL_CORE, 1, Item.POWER_COUPLER, 1),
                "power_coupler"));
        list.add(recipe(Item.SHIELD_CARGO_KIT, 1,
                "A signal-baffled hold with its own emitter cage. Smugglers swear by it at checkpoints.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 2, Item.SHIELD_EMITTER, 1, Item.CONTROL_CIRCUIT, 1, Item.CARBON_WEAVE, 1),
                "shield_emitter"));

        // ---- TRADE GOODS: legal freight and Blackwake contraband for the v0.9 market ----
        list.add(recipe(Item.COOLANT, 1,
                "Cryo-stabilised coolant gel. Every outpost with a reactor needs it.", Station.FABRICATOR,
                cost(Item.ICE, 2, Item.REGOLITH, 1), "fabricator"));
        list.add(recipe(Item.MED_VIALS, 1,
                "Sealed frontier medicine rendered from alien fiber and glacial ice.", Station.FABRICATOR,
                cost(Item.ALIEN_FIBER, 2, Item.ICE, 1), "fabricator"));
        list.add(recipe(Item.SPICE, 1,
                "Glow Spice resin. Legal nowhere the Helios Authority patrols.", Station.FABRICATOR,
                cost(Item.ALIEN_FIBER, 2, Item.PULSE_CELL, 1), "fabricator"));
        list.add(recipe(Item.STIMS, 1,
                "Uncut combat stimulants. Worth a fortune at a Blackwake fence.", Station.FABRICATOR,
                cost(Item.ICE, 2, Item.PULSE_CELL, 1), "fabricator"));

        // ---- STRUCTURES: starbase pieces (placed with P from the crafting screen) ----
        list.add(recipe(Item.STORAGE_LOCKER, 1,
                "A weatherproof crate to stash surplus supplies at base.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 2, Item.CARBON_WEAVE, 2), "fabricator"));
        list.add(recipe(Item.SOLAR_ARRAY, 1,
                "Folding collector that keeps a growing starbase lit through the long dusk.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 3, Item.COBALT_INGOT, 2, Item.CONTROL_CIRCUIT, 1), "control_circuit"));
        list.add(recipe(Item.HABITAT_POD, 1,
                "Pressurised shelter with a warm airlock glow. Feels like home on a hostile world.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 4, Item.CARBON_WEAVE, 2, Item.PULSE_CELL, 1, Item.CONTROL_CIRCUIT, 1), "solar_array"));
        list.add(recipe(Item.STARBASE_CORE, 1,
                "Command spire of a real starbase. Unlocks STARBASE SHIPWORKS ship assembly.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 4, Item.POWER_COUPLER, 2, Item.CONTROL_CIRCUIT, 2, Item.PULSE_CELL, 1, Item.CARBON_WEAVE, 1),
                "power_coupler"));
        list.add(recipe(Item.EXTRACTOR, 1,
                "Automated ore rig. Produces raw resources while you are away, gated by solar power.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 3, Item.POWER_COUPLER, 1, Item.CONTROL_CIRCUIT, 1, Item.MINING_LASER_HEAD, 1),
                "mining_laser_head"));
        list.add(recipe(Item.CARGO_LINK, 1,
                "Beacon that routes extractor output into the outpost storage net.", Station.FABRICATOR,
                cost(Item.HULL_PLATE, 2, Item.CONTROL_CIRCUIT, 2, Item.PULSE_CELL, 1), "control_circuit"));

        ALL = Collections.unmodifiableList(list);
        Map<String, Recipe> byId = new LinkedHashMap<>();
        Map<Item, Recipe> byOutput = new EnumMap<>(Item.class);
        for (Recipe r : ALL) {
            byId.put(r.id, r);
            byOutput.put(r.output, r);
        }
        BY_ID = Collections.unmodifiableMap(byId);
        BY_OUTPUT = Collections.unmodifiableMap(byOutput);
    }

    private Recipe() {
        throw new AssertionError();
    }

    public static Recipe byId(String id) {
        return id == null ? null : BY_ID.get(id.trim().toLowerCase(java.util.Locale.ROOT));
    }

    public static Recipe forOutput(Item item) {
        return item == null ? null : BY_OUTPUT.get(item);
    }

    /** Recipes belonging to a tab, in catalog order. */
    public static List<Recipe> inTab(Tab tab) {
        List<Recipe> out = new ArrayList<>();
        for (Recipe r : ALL) {
            if (r.tab == tab) {
                out.add(r);
            }
        }
        return out;
    }
}
