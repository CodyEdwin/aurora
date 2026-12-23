package com.codyedwin.aurora.sandbox;

/**
 * Placeable structures crafted from kits in v0.5. Each maps to an existing procedural GLB model so
 * placed structures render in-world and in the shared snapshot with no new assets required.
 */
public enum StructureType {
    FABRICATOR(Item.FABRICATOR, "Field Fabricator", "terminal", 2.1f,
            "Unlocks component, ship kit and base crafting.",
            0.35f, 0.95f, 1.0f, 1.6f, 16f),
    STORAGE_LOCKER(Item.STORAGE_LOCKER, "Storage Locker", "cargo_container", 0.6f,
            "Stashes surplus ore and parts at base.",
            1.0f, 0.72f, 0.35f, 0.7f, 10f),
    SOLAR_ARRAY(Item.SOLAR_ARRAY, "Solar Array", "solar_array", 1.0f,
            "Powers a growing starbase.",
            0.85f, 0.9f, 0.45f, 0.8f, 12f),
    HABITAT_POD(Item.HABITAT_POD, "Habitat Pod", "habitat_dome", 0.45f,
            "A pressurised shelter with a warm airlock glow.",
            1.0f, 0.62f, 0.32f, 1.2f, 14f),
    STARBASE_CORE(Item.STARBASE_CORE, "Starbase Core", "comms_tower", 0.85f,
            "Command spire that unlocks STARBASE SHIPWORKS ship assembly.",
            0.4f, 0.95f, 1.0f, 2.0f, 24f);

    public final Item item;
    public final String displayName;
    /** Procedural GLB model name (see tools/assetgen ModelGen). */
    public final String model;
    public final float modelScale;
    public final String flavour;
    public final float glowR, glowG, glowB, glowIntensity, glowRange;

    StructureType(Item item, String displayName, String model, float modelScale, String flavour,
                  float glowR, float glowG, float glowB, float glowIntensity, float glowRange) {
        this.item = item;
        this.displayName = displayName;
        this.model = model;
        this.modelScale = modelScale;
        this.flavour = flavour;
        this.glowR = glowR;
        this.glowG = glowG;
        this.glowB = glowB;
        this.glowIntensity = glowIntensity;
        this.glowRange = glowRange;
    }

    public static StructureType fromItem(Item item) {
        for (StructureType t : values()) {
            if (t.item == item) {
                return t;
            }
        }
        return null;
    }

    public static StructureType parse(String name) {
        for (StructureType t : values()) {
            if (t.name().equalsIgnoreCase(name)) {
                return t;
            }
        }
        return null;
    }
}
