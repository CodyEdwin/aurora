package com.codyedwin.aurora.sandbox;

import java.util.Locale;

/**
 * v0.9 use-based skills. Actions in the world grant XP (modified by background specialisation);
 * enough XP raises the rank (0-4) and each rank grants a small passive bonus. Ranks are never
 * spent - they grow from what you actually do.
 */
public enum Skill {
    COMBAT("Combat", "Bounties, raids and raider kills", "+5% gun damage per rank"),
    TRADE("Trade", "Buying and selling goods", "-4% buy / +4% sell prices per rank"),
    SURVEY("Survey", "Scanning worlds", "+8% survey data sale per rank"),
    SMUGGLING("Smuggling", "Fencing contraband, running checkpoints", "-10% scan risk, +5% fence prices per rank"),
    ENGINEERING("Engineering", "Building outposts, craft and crew", "+5% outpost output, +3 storage per rank"),
    PILOTING("Piloting", "Grav jumps and long hauls", "+3% jump range per rank");

    public static final int MAX_RANK = 4;
    /** Cumulative XP needed for ranks 0..4. */
    public static final int[] RANK_XP = {0, 40, 110, 220, 400};
    public static final int MAX_XP = RANK_XP[MAX_RANK];

    public final String displayName;
    public final String useHint;
    public final String rankBonus;

    Skill(String displayName, String useHint, String rankBonus) {
        this.displayName = displayName;
        this.useHint = useHint;
        this.rankBonus = rankBonus;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Rank 0..4 for an XP total. */
    public static int rankForXp(int xp) {
        int rank = 0;
        for (int i = 1; i <= MAX_RANK; i++) {
            if (xp >= RANK_XP[i]) {
                rank = i;
            }
        }
        return rank;
    }

    /** XP needed for the next rank, or -1 at max rank. */
    public int nextRankXp(int rank) {
        return rank >= MAX_RANK ? -1 : RANK_XP[rank + 1];
    }
}
