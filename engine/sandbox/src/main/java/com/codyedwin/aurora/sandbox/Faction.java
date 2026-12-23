package com.codyedwin.aurora.sandbox;

import java.util.Locale;

/**
 * v0.9 factions of the Helios Reach. Every player tracks reputation -100..100 with each faction;
 * standing changes market prices, gates contract boards when hostile and unlocks simple questline
 * outcomes (one-time credit rewards + recorded story beats) at reputation milestones.
 */
public enum Faction {
    HELIOS_AUTHORITY("Helios Authority", "AUTHORITY", "Keepers of law and order across settled space.",
            "Deputized", "The Authority grants you a marshal's stipend and outpost priority.", 180,
            "Trusted Warden", "Helios Command opens its armory and trusts you with frontier patrols.", 400),
    FREE_TRADERS("Free Traders Union", "TRADERS", "Guild of haulers, surveyors and outpost homesteaders.",
            "Guild Factor", "The Union lists you as a preferred factor at every outpost exchange.", 160,
            "Charter Partner", "The Union offers you a seat on its trade charter and a share of the dues.", 360),
    BLACKWAKE("Blackwake Syndicate", "SYNDICATE", "Smugglers, fences and corsairs of the outer lanes.",
            "Trusted Runner", "Blackwake fences open their back rooms and better prices to you.", 170,
            "Corsair Captain", "The Syndicate names you captain and shares its raid cache with you.", 380);

    public static final int MIN_REP = -100;
    public static final int MAX_REP = 100;
    /** Reputation needed for the two questline outcomes (index 0 and 1). */
    public static final int[] MILESTONES = {30, 70};

    public enum Tier {
        HOSTILE("HOSTILE", -100), WARY("WARY", -24), NEUTRAL("NEUTRAL", 0),
        RESPECTED("RESPECTED", 25), ALLIED("ALLIED", 60);

        public final String label;
        public final int min;

        Tier(String label, int min) {
            this.label = label;
            this.min = min;
        }
    }

    public final String displayName;
    public final String shortName;
    public final String flavour;
    public final String[] milestoneTitles;
    public final String[] milestoneOutcomes;
    public final int[] milestoneRewards;

    Faction(String displayName, String shortName, String flavour, String title0, String outcome0, int reward0,
            String title1, String outcome1, int reward1) {
        this.displayName = displayName;
        this.shortName = shortName;
        this.flavour = flavour;
        this.milestoneTitles = new String[] {title0, title1};
        this.milestoneOutcomes = new String[] {outcome0, outcome1};
        this.milestoneRewards = new int[] {reward0, reward1};
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static int clamp(int rep) {
        return Math.max(MIN_REP, Math.min(MAX_REP, rep));
    }

    public static Tier tier(int rep) {
        if (rep >= Tier.ALLIED.min) {
            return Tier.ALLIED;
        }
        if (rep >= Tier.RESPECTED.min) {
            return Tier.RESPECTED;
        }
        if (rep >= Tier.NEUTRAL.min) {
            return Tier.NEUTRAL;
        }
        if (rep >= Tier.WARY.min) {
            return Tier.WARY;
        }
        return Tier.HOSTILE;
    }

    /** Favour multiplier for market prices: 0.90 (hostile) .. 1.10 (allied). */
    public static float standingMult(int rep) {
        return Math.max(0.90f, Math.min(1.10f, 1f + clamp(rep) * 0.001f));
    }

    /** True when the faction refuses to post its contracts for this standing. */
    public static boolean blocksContracts(int rep) {
        return tier(rep) == Tier.HOSTILE;
    }

    public String outcomeKey(int index) {
        return name() + "#" + index;
    }

    public static Faction parse(String id) {
        if (id == null) {
            return null;
        }
        String norm = id.trim().toUpperCase(Locale.ROOT);
        for (Faction f : values()) {
            if (f.name().equals(norm) || f.shortName.equals(norm)) {
                return f;
            }
        }
        return null;
    }
}
