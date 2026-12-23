package com.codyedwin.aurora.sandbox;

import java.util.Locale;

/** v0.9 crew stations. Each hired companion can be assigned to one station; bonuses stack per level. */
public enum CrewStation {
    UNASSIGNED("Reserve", "No station bonus", "Assign to a station to activate their bonus."),
    GUNNER("Gunner", "+8% gun damage / level", "Runs the ship's guns and calls targets."),
    ENGINEER("Engineer", "+6% outpost output / level", "Keeps extractors, reactor and shields in tune."),
    QUARTERMASTER("Quartermaster", "+2 cargo, +4% sell prices / level", "Finds room in the hold and better buyers."),
    SURVEYOR("Surveyor", "+6% survey data sale / level, +1 scan at Lv2+", "Sweeps worlds for anomalies and data.");

    public final String displayName;
    public final String bonusLine;
    public final String flavour;

    CrewStation(String displayName, String bonusLine, String flavour) {
        this.displayName = displayName;
        this.bonusLine = bonusLine;
        this.flavour = flavour;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static CrewStation parse(String id) {
        if (id == null) {
            return null;
        }
        String norm = id.trim().toUpperCase(Locale.ROOT);
        for (CrewStation s : values()) {
            if (s.name().equals(norm)) {
                return s;
            }
        }
        return null;
    }
}
