package com.codyedwin.aurora.sandbox;

import java.util.Locale;

/**
 * v0.9 contract archetypes posted on outpost/station boards. Each archetype belongs to a faction,
 * listens to one world progress key and pays credits, reputation and a small item reward.
 */
public enum ContractType {
    BOUNTY("Bounty", Faction.HELIOS_AUTHORITY, "bounty_kills", 140,
            "Destroy raiders in orbit, hunt surface bounties or board and capture raider captains."),
    SMUGGLE("Smuggle", Faction.BLACKWAKE, "smuggling_units", 170,
            "Craft contraband, slip past outpost scanners and fence the goods on the black market."),
    SURVEY("Survey", Faction.FREE_TRADERS, "survey", 130,
            "Scan worlds with your survey suite and log the survey data."),
    TRADE("Trade", Faction.FREE_TRADERS, "trade_units", 150,
            "Buy low at one outpost and sell legal goods at another for a profit."),
    RAID("Raid", Faction.BLACKWAKE, "raid", 190,
            "Raid NPC trader haulers in orbit and fence the cargo."),
    COLONY("Colony", Faction.HELIOS_AUTHORITY, "colony", 160,
            "Place structures, upgrade an outpost or hire crew to grow a settlement.");

    public final String displayName;
    public final Faction faction;
    /** World progress event key this contract listens to. */
    public final String targetKey;
    public final int baseReward;
    public final String description;

    ContractType(String displayName, Faction faction, String targetKey, int baseReward, String description) {
        this.displayName = displayName;
        this.faction = faction;
        this.targetKey = targetKey;
        this.baseReward = baseReward;
        this.description = description;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ContractType parse(String id) {
        if (id == null) {
            return null;
        }
        String norm = id.trim().toUpperCase(Locale.ROOT);
        for (ContractType t : values()) {
            if (t.name().equals(norm)) {
                return t;
            }
        }
        return null;
    }
}
