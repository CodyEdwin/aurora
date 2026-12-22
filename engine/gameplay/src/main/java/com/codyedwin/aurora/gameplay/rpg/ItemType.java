package com.codyedwin.aurora.gameplay.rpg;

/** Collectible items carried in the player's inventory (display colours are owned by the UI theme). */
public enum ItemType {
    COBALT("Cobalt Crystal", "Raw cobalt ore. Used for fabrication and trade."),
    CRYSTAL_CORE("Crystal Core", "A resonant core recovered from crystal formations."),
    CELL("Pulse Cell", "Field cell that restores 6 rounds to the VK-7 reserve."),
    MEDGEL("Medgel", "Emergency medgel. Restores 45 health."),
    PLATING("Hull Plating", "Salvaged alloy plating from fallen Sentinel frames.");

    public final String displayName;
    public final String description;

    ItemType(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
