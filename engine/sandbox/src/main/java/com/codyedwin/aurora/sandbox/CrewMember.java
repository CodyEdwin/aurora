package com.codyedwin.aurora.sandbox;

import java.util.Locale;

/**
 * v0.9 hired crew companion. Crew are recruited from deterministic outpost offers and can be
 * assigned to a {@link CrewStation}; their level scales the station bonus while a per-minute wage
 * is charged from the player's credits.
 */
public final class CrewMember {
    public int id;
    public String name = "";
    public CrewStation station = CrewStation.UNASSIGNED;
    public int level = 1;
    /** Credits charged per wage period (60 s of host world time), before background wage modifiers. */
    public int wage;
    /** One-time recruitment cost (only set on board offers, -1 once hired). */
    public int hireCost;

    public CrewMember copy() {
        CrewMember c = new CrewMember();
        c.id = id;
        c.name = name;
        c.station = station;
        c.level = level;
        c.wage = wage;
        c.hireCost = hireCost;
        return c;
    }

    public int rankLabel() {
        return Math.max(1, Math.min(3, level));
    }

    public String stationLine() {
        return station.displayName + " Lv" + rankLabel();
    }

    public String idName() {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
    }
}
