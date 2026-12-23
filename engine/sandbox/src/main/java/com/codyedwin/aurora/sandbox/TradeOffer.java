package com.codyedwin.aurora.sandbox;

import java.util.Locale;

/**
 * Deterministic barter offers NPC traders accept while docked in orbit. v0.7 has no credits yet
 * (economy arrives in v0.9), so traders exchange raw/salvaged goods for refined components. Host
 * validation checks affordability before applying; every trade is idempotent per request.
 */
public enum TradeOffer {
    HULL_PLATE("Hull Plate x1", new Item[] {Item.COBALT_ORE}, new int[] {3}, Item.HULL_PLATE, 1),
    PULSE_CELL("Pulse Cell x1", new Item[] {Item.ICE, Item.SALVAGE}, new int[] {2, 2}, Item.PULSE_CELL, 1),
    CONTROL_CIRCUIT("Control Circuit x1", new Item[] {Item.CRYSTAL_SHARD, Item.ALIEN_FIBER}, new int[] {2, 2},
            Item.CONTROL_CIRCUIT, 1),
    COBALT_INGOT("Cobalt Ingot x1", new Item[] {Item.COBALT_ORE, Item.REGOLITH}, new int[] {2, 2}, Item.COBALT_INGOT, 1),
    REACTOR_KIT("Reactor Kit x1", new Item[] {Item.COBALT_INGOT, Item.CRYSTAL_CORE}, new int[] {3, 1},
            Item.REACTOR_KIT, 1);

    public final String label;
    public final Item[] costItems;
    public final int[] costCounts;
    public final Item reward;
    public final int rewardCount;

    TradeOffer(String label, Item[] costItems, int[] costCounts, Item reward, int rewardCount) {
        this.label = label;
        this.costItems = costItems;
        this.costCounts = costCounts;
        this.reward = reward;
        this.rewardCount = rewardCount;
    }

    /** Lower-case id used on the wire ("hull_plate"). */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static TradeOffer byId(String id) {
        if (id == null) {
            return null;
        }
        for (TradeOffer o : values()) {
            if (o.id().equalsIgnoreCase(id.trim())) {
                return o;
            }
        }
        return null;
    }

    public boolean canAfford(SandboxWorld.Player player) {
        if (player == null) {
            return false;
        }
        for (int i = 0; i < costItems.length; i++) {
            if (player.countItem(costItems[i]) < costCounts[i]) {
                return false;
            }
        }
        return true;
    }

    /** Applies the exchange when affordable; all-or-nothing. */
    public boolean apply(SandboxWorld.Player player) {
        if (!canAfford(player)) {
            return false;
        }
        for (int i = 0; i < costItems.length; i++) {
            player.removeItem(costItems[i], costCounts[i]);
        }
        player.addItem(reward, rewardCount);
        return true;
    }
}
