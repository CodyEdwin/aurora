package com.codyedwin.aurora.sandbox;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * v0.9 Paths &amp; Paychecks character origin chosen at start selection. Each background is a small,
 * meaningful package: starting credits and trade goods, faction standing, a head start on one or two
 * use-based skills and persistent modifiers that change how the player earns a living.
 */
public enum Background {
    BOUNTY_HUNTER("Bounty Hunter",
            "Marked Hunter",
            "Bring them in alive - or at least bring them in.",
            "EX-AUTHORITY MARSHAL: +25% bounty contract rewards, +30% Combat skill XP, +15 Authority standing.",
            250, 15, 5, -5, 0, 60, 0, 0, 0, 0,
            1.25f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 0, 0, 0, 1.0f, 0,
            Item.PULSE_CELL, 2, Item.HULL_PLATE, 1),
    SMUGGLER("Smuggler",
            "False Hull",
            "Everything is legal until the scanner says otherwise.",
            "SHIELD RUNNER: 25% lower contraband detection, +15% fence prices, +30% Smuggling XP, +20 Syndicate standing.",
            400, -10, 0, 20, 0, 0, 0, 60, 0, 0,
            1.0f, 0.75f, 1.0f, 1.0f, 1.15f, 1.0f, 0, 0, 0, 1.0f, 0,
            Item.SPICE, 2, Item.STIMS, 1, Item.ICE, 2),
    EXPLORER("Explorer",
            "Field Cartographer",
            "Every world has a secret worth selling.",
            "SURVEYOR'S EYE: +1 survey data per scan, +10% survey data sales, +30% Survey XP, +10 Trader standing.",
            300, 5, 10, 0, 2, 0, 0, 60, 0, 0,
            1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.10f, 1, 0, 0, 1.0f, 0,
            Item.COOLANT, 1, Item.PULSE_CELL, 1),
    TRADER("Trader",
            "Haggler",
            "Buy low in one port, sell high in the next.",
            "PROFIT MARGIN: -10% buy prices, +10% sell prices, +6 cargo capacity, +30% Trade XP, +15 Trader standing.",
            500, 5, 15, -5, 0, 0, 60, 0, 0, 0,
            1.0f, 1.0f, 0.90f, 1.10f, 1.0f, 1.0f, 0, 6, 0, 1.0f, 0,
            Item.MED_VIALS, 2, Item.COOLANT, 2),
    PIRATE("Pirate",
            "Corsair",
            "Their cargo is your cargo now.",
            "RAIDER'S LEDGER: +1 raid loot per raid, +10% fence prices, +25 Syndicate / -25 Authority standing.",
            200, -25, -10, 25, 0, 30, 0, 0, 30, 0,
            1.0f, 1.0f, 1.0f, 1.0f, 1.10f, 1.0f, 0, 0, 1, 1.0f, 0,
            Item.SPICE, 1, Item.STIMS, 1, Item.PULSE_CELL, 1),
    COLONIST("Colonist",
            "Homesteader",
            "Build something that outlasts the ship.",
            "SETTLER'S CHARTER: +20 outpost storage, +4 cargo, 25% lower crew wages, +30% Engineering XP, +10 Authority/Trader standing.",
            350, 10, 10, -10, 0, 0, 0, 0, 0, 60,
            1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 1.0f, 0, 4, 0, 0.75f, 20,
            Item.HULL_PLATE, 3, Item.CARBON_WEAVE, 2, Item.PULSE_CELL, 1);

    public final String displayName;
    /** Short trait name shown in character selection. */
    public final String traitName;
    public final String tagline;
    /** One-line explanation of every modifier (shown in the background picker). */
    public final String summary;
    public final int startingCredits;
    public final int repAuthority, repTraders, repSyndicate;
    public final int startingSurveyData;
    public final int skillCombatXp, skillTradeXp, skillSurveyXp, skillSmugglingXp, skillEngineeringXp;
    public final float bountyRewardMult;
    /** Multiplier on scanner detection chance for contraband (< 1 = stealthier). */
    public final float contrabandDetectionMult;
    public final float marketBuyMult, marketSellMult, fenceMult, surveySellMult;
    /** Extra survey data per scan. */
    public final int surveyYieldBonus;
    public final int cargoBonus, raidLootBonus;
    public final float wageMult;
    public final int outpostStorageBonus;
    private final Map<Item, Integer> startingItems;

    Background(String displayName, String traitName, String tagline, String summary, int startingCredits,
               int repAuthority, int repTraders, int repSyndicate, int startingSurveyData,
               int skillCombatXp, int skillTradeXp, int skillSurveyXp, int skillSmugglingXp, int skillEngineeringXp,
               float bountyRewardMult, float contrabandDetectionMult, float marketBuyMult, float marketSellMult,
               float fenceMult, float surveySellMult, int surveyYieldBonus, int cargoBonus, int raidLootBonus,
               float wageMult, int outpostStorageBonus, Object... itemSpec) {
        this.displayName = displayName;
        this.traitName = traitName;
        this.tagline = tagline;
        this.summary = summary;
        this.startingCredits = startingCredits;
        this.repAuthority = repAuthority;
        this.repTraders = repTraders;
        this.repSyndicate = repSyndicate;
        this.startingSurveyData = startingSurveyData;
        this.skillCombatXp = skillCombatXp;
        this.skillTradeXp = skillTradeXp;
        this.skillSurveyXp = skillSurveyXp;
        this.skillSmugglingXp = skillSmugglingXp;
        this.skillEngineeringXp = skillEngineeringXp;
        this.bountyRewardMult = bountyRewardMult;
        this.contrabandDetectionMult = contrabandDetectionMult;
        this.marketBuyMult = marketBuyMult;
        this.marketSellMult = marketSellMult;
        this.fenceMult = fenceMult;
        this.surveySellMult = surveySellMult;
        this.surveyYieldBonus = surveyYieldBonus;
        this.cargoBonus = cargoBonus;
        this.raidLootBonus = raidLootBonus;
        this.wageMult = wageMult;
        this.outpostStorageBonus = outpostStorageBonus;
        Map<Item, Integer> map = new EnumMap<>(Item.class);
        for (int i = 0; i + 1 < itemSpec.length; i += 2) {
            Item it = (Item) itemSpec[i];
            int count = (Integer) itemSpec[i + 1];
            map.merge(it, count, Integer::sum);
        }
        this.startingItems = Collections.unmodifiableMap(map);
    }

    /** Items granted with the background package. */
    public Map<Item, Integer> startingItems() {
        return startingItems;
    }

    public int startingRep(Faction faction) {
        return switch (faction) {
            case HELIOS_AUTHORITY -> repAuthority;
            case FREE_TRADERS -> repTraders;
            case BLACKWAKE -> repSyndicate;
        };
    }

    public int startingSkillXp(Skill skill) {
        return switch (skill) {
            case COMBAT -> skillCombatXp;
            case TRADE -> skillTradeXp;
            case SURVEY -> skillSurveyXp;
            case SMUGGLING -> skillSmugglingXp;
            case ENGINEERING -> skillEngineeringXp;
            case PILOTING -> 0;
        };
    }

    /** Multiplier applied to skill XP for the given skill (background specialisation). */
    public float xpMult(Skill skill) {
        return switch (skill) {
            case COMBAT -> bountyRewardMult > 1.2f ? 1.3f : 1.0f;
            case TRADE -> marketSellMult > 1.05f ? 1.3f : 1.0f;
            case SURVEY -> surveySellMult > 1.05f ? 1.3f : 1.0f;
            case SMUGGLING -> contrabandDetectionMult < 1f ? 1.3f : 1.0f;
            case ENGINEERING -> outpostStorageBonus > 0 ? 1.3f : 1.0f;
            case PILOTING -> 1.0f;
        };
    }

    public static Background parse(String id) {
        if (id == null) {
            return null;
        }
        String norm = id.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        for (Background b : values()) {
            if (b.name().equals(norm) || b.displayName.toUpperCase(Locale.ROOT).replace(' ', '_').equals(norm)) {
                return b;
            }
        }
        return null;
    }
}
