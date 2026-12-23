package com.codyedwin.aurora.sandbox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * One seeded star system: 2-5 primary planets (each optionally with 0-2 moons), an asteroid belt
 * and a star. All positions/dossiers are deterministic from the universe seed.
 */
public final class StarSystem {
    /** Seeded asteroid belt in orbit around the system's star. */
    public static final class AsteroidBelt {
        public final String name;
        public final int asteroidCount;
        public final float density;
        public final String flavour;
        /** Raw resource bias of belt asteroids, ordered richest first. */
        public final List<Item> resources;

        AsteroidBelt(String name, int asteroidCount, float density, String flavour, List<Item> resources) {
            this.name = name;
            this.asteroidCount = asteroidCount;
            this.density = density;
            this.flavour = flavour;
            this.resources = Collections.unmodifiableList(resources);
        }
    }

    public final int id;
    public final String name;
    public final String starName;
    public final float starR, starG, starB;
    public final String starClass;
    /** Jump-graph coordinates relative to Helios (0,0), in light-years. */
    public final float mapX, mapY;
    private final List<Planet> planets = new ArrayList<>();
    private final List<Planet> moons = new ArrayList<>();
    private final List<Planet> bodies = new ArrayList<>();
    public final AsteroidBelt belt;

    StarSystem(int id, String name, String starName, float starR, float starG, float starB, String starClass,
               float mapX, float mapY, List<Planet> primaries, List<Planet> systemMoons, AsteroidBelt belt) {
        this.id = id;
        this.name = name;
        this.starName = starName;
        this.starR = starR;
        this.starG = starG;
        this.starB = starB;
        this.starClass = starClass;
        this.mapX = mapX;
        this.mapY = mapY;
        this.planets.addAll(primaries);
        this.moons.addAll(systemMoons);
        this.bodies.addAll(primaries);
        this.bodies.addAll(systemMoons);
        this.belt = belt;
    }

    /** Primary planets in orbital order (2-5). */
    public List<Planet> planets() {
        return Collections.unmodifiableList(planets);
    }

    /** Moons across all planets of this system. */
    public List<Planet> moons() {
        return Collections.unmodifiableList(moons);
    }

    /** Primaries followed by moons; body ids index into this list. */
    public List<Planet> bodies() {
        return Collections.unmodifiableList(bodies);
    }

    /** Looks up a planet or moon by its system-local body id. */
    public Planet body(int bodyId) {
        if (bodyId >= 0 && bodyId < bodies.size()) {
            return bodies.get(bodyId);
        }
        return null;
    }

    /** Looks up a primary planet by its system-local id (0..planets-1). */
    public Planet planet(int planetId) {
        if (planetId >= 0 && planetId < planets.size()) {
            return planets.get(planetId);
        }
        return null;
    }

    /** First planet of the system (starter Vesper for Helios). */
    public Planet primary() {
        return planets.get(0);
    }

    /** Moons of a given primary planet id. */
    public List<Planet> moonsOf(int planetId) {
        List<Planet> out = new ArrayList<>();
        for (Planet m : moons) {
            if (m.parentPlanetId == planetId) {
                out.add(m);
            }
        }
        return out;
    }

    public String scanSummary() {
        StringBuilder sb = new StringBuilder();
        sb.append(name.toUpperCase(Locale.ROOT)).append(" SYSTEM | ").append(starClass).append(" star ").append(starName);
        sb.append(" | ").append(planets.size()).append(" worlds, ").append(moons.size()).append(" moons, belt ")
                .append(belt.name);
        return sb.toString();
    }
}
