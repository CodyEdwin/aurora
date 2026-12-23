package com.codyedwin.aurora.sandbox;

import java.util.Locale;

/**
 * Everything a Pathfinder can gather, refine, build or install in the v0.5 crafting progression.
 * Items only enter the world through gathering nodes (raw), recipes (refined/components/kits/
 * structures) or the ship assembly screen (kits are consumed to install a ship system); nothing is
 * granted for free in survival mode.
 */
public enum Item {
    // ---- raw resources (gathered by hand from Vesper's gather nodes) ----
    COBALT_ORE("Cobalt Ore", "Cobalt", "Raw blue-grey crystal ore chipped from Vesper's outcrops.", Category.RAW),
    CRYSTAL_SHARD("Crystal Shard", "Shard", "Resonant crystal splinters that hum near the old monoliths.", Category.RAW),
    REGOLITH("Regolith", "Regolith", "Compacted alien dust and grit, rich in ceramics.", Category.RAW),
    SALVAGE("Salvage", "Salvage", "Bent panels and wiring stripped from the wrecked colony.", Category.RAW),
    ALIEN_FIBER("Alien Fiber", "Fiber", "Tough luminous fronds from Vesper's spore shrubs.", Category.RAW),
    ICE("Ice", "Ice", "Ancient comet ice scraped from shaded vents on the plateau.", Category.RAW),

    // ---- refined materials (hand recipes) ----
    COBALT_INGOT("Cobalt Ingot", "Ingot", "Smelted cobalt for structural frames and couplers.", Category.REFINED),
    CRYSTAL_CORE("Crystal Core", "Core", "Lattice-cut crystal that stores and releases charge cleanly.", Category.REFINED),
    HULL_PLATE("Hull Plate", "Plate", "Sintered regolith-cobalt composite plating. The backbone of every build.", Category.REFINED),
    CARBON_WEAVE("Carbon Weave", "Weave", "Light, flexible fibre mesh woven from alien fronds.", Category.REFINED),
    PULSE_CELL("Pulse Cell", "Cell", "A charged cell that powers hand tools and ship systems.", Category.REFINED),

    // ---- components (Field Fabricator) ----
    CONTROL_CIRCUIT("Control Circuit", "Circuit", "Salvaged logic board calibrated for Starbase hardware.", Category.COMPONENT),
    POWER_COUPLER("Power Coupler", "Coupler", "Routes reactor output safely between ship systems.", Category.COMPONENT),
    THRUSTER_NOZZLE("Thruster Nozzle", "Nozzle", "Ablative thrust bell machined for orbital burns.", Category.COMPONENT),
    SHIELD_EMITTER("Shield Emitter", "Emitter", "Projects a stable deflector bubble around a hull.", Category.COMPONENT),
    CANNON_ASSEMBLY("Cannon Assembly", "Cannon", "Pulse cannon focusing coils and feed assembly.", Category.COMPONENT),
    MINING_LASER_HEAD("Mining Laser Head", "Laser", "Focused beam head for cracking asteroids and ore.", Category.COMPONENT),

    // ---- ship kits (Field Fabricator; installed at STARBASE SHIPWORKS) ----
    COCKPIT_KIT("Cockpit Frame Kit", "Cockpit", "Flight deck with controls, life support and the nav core.", Category.SHIP_KIT),
    ENGINE_KIT("Ion Engine Kit", "Engine", "Main drive assembly that gives a ship its top speed.", Category.SHIP_KIT),
    THRUSTER_KIT("Maneuver Thruster Kit", "Thruster", "Vectoring thrusters that sharpen turns and boost.", Category.SHIP_KIT),
    REACTOR_KIT("Fusion Reactor Kit", "Reactor", "Compact fusion core producing 26 units of ship power.", Category.SHIP_KIT),
    SHIELD_KIT("Deflector Shield Kit", "Shield", "Hull-mounted shield projector with slow regeneration.", Category.SHIP_KIT),
    CANNON_KIT("Pulse Cannon Kit", "Cannon", "Forward pulse cannon for fighting relay raiders.", Category.SHIP_KIT),
    CARGO_KIT("Cargo Bay Kit", "Cargo", "Pressurised cargo hold for long-haul hauls.", Category.SHIP_KIT),
    MINER_KIT("Mining Laser Kit", "Miner", "Ship-scale laser for cutting asteroid ore.", Category.SHIP_KIT),
    GRAV_DRIVE_KIT("Grav Drive Kit", "Grav", "Fold-space coils that let a ship jump between planets and stars.", Category.SHIP_KIT),
    SHIELD_CARGO_KIT("Shielded Cargo Hold Kit", "ShieldHold", "Signal-baffled hold that hides contraband from outpost scanners.", Category.SHIP_KIT),

    // ---- trade goods (v0.9 market; bought low and sold high between outposts) ----
    COOLANT("Reactor Coolant", "Coolant", "Cryo-stabilised coolant gel traded at every outpost exchange.", Category.GOODS),
    MED_VIALS("Med Vials", "Med Vials", "Sealed frontier medicine, always in demand on hard worlds.", Category.GOODS),

    // ---- contraband (v0.9 smuggling; crafted quietly, illegal past checkpoints) ----
    SPICE("Glow Spice", "Spice", "Illicit euphoric resin distilled from alien fiber. Banned by the Authority.", Category.CONTRABAND),
    STIMS("Uncut Stims", "Stims", "Illegal combat stimulants. A fortune at a Blackwake fence, a fine at a checkpoint.", Category.CONTRABAND),

    // ---- placeable structure kits ----
    FABRICATOR("Field Fabricator", "Fabricator", "A rugged workbench that unlocks component, kit and base crafting.", Category.STRUCTURE),
    STORAGE_LOCKER("Storage Locker", "Locker", "A weatherproof crate for stashing supplies at base.", Category.STRUCTURE),
    SOLAR_ARRAY("Solar Array", "Solar", "Folding collector that keeps a growing starbase lit.", Category.STRUCTURE),
    HABITAT_POD("Habitat Pod", "Habitat", "Pressurised shelter with a warm airlock glow.", Category.STRUCTURE),
    STARBASE_CORE("Starbase Core", "Starbase", "Command spire that unlocks STARBASE SHIPWORKS ship assembly.", Category.STRUCTURE),
    EXTRACTOR("Ore Extractor", "Extractor", "Automated mining rig that produces raw ore while you are away.", Category.STRUCTURE),
    CARGO_LINK("Cargo Link", "Cargo Link", "Routes extractor output into the outpost storage net.", Category.STRUCTURE);

    /** Broad item family; drives UI colours and inventory summaries. */
    public enum Category { RAW, REFINED, COMPONENT, SHIP_KIT, GOODS, CONTRABAND, STRUCTURE }

    public final String displayName;
    /** Compact HUD label (4-9 characters). */
    public final String shortName;
    public final String flavour;
    public final Category category;

    Item(String displayName, String shortName, String flavour, Category category) {
        this.displayName = displayName;
        this.shortName = shortName;
        this.flavour = flavour;
        this.category = category;
    }

    /** Lower-case id used in recipes and snapshot keys. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Ship module installed by the matching kit item, or null for non-ship-kit items. */
    public ShipModule shipModule() {
        return switch (this) {
            case COCKPIT_KIT -> ShipModule.COCKPIT;
            case ENGINE_KIT -> ShipModule.ENGINE;
            case THRUSTER_KIT -> ShipModule.THRUSTER;
            case REACTOR_KIT -> ShipModule.POWER;
            case SHIELD_KIT -> ShipModule.SHIELD;
            case CANNON_KIT -> ShipModule.CANNON;
            case CARGO_KIT -> ShipModule.CARGO;
            case MINER_KIT -> ShipModule.MINER;
            case GRAV_DRIVE_KIT -> ShipModule.GRAV;
            case SHIELD_CARGO_KIT -> ShipModule.SHIELD_CARGO;
            default -> null;
        };
    }

    /** Ship kit item that installs the given module, or null when no kit exists (e.g. hull plates). */
    public static Item kitForModule(ShipModule module) {
        for (Item it : values()) {
            if (it.shipModule() == module) {
                return it;
            }
        }
        return null;
    }

    /** Structure built by this item, or null for non-structure items. */
    public StructureType structure() {
        return StructureType.fromItem(this);
    }
}
