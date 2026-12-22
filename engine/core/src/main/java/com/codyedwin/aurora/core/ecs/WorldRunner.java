package com.codyedwin.aurora.core.ecs;

import java.util.ArrayList;
import java.util.List;

/**
 * Ordered pipeline of {@link GameSystem}s operating on one {@link World}. Systems run in insertion
 * order; queued entity destructions are flushed automatically after each system.
 */
public final class WorldRunner {
    private final World world;
    private final List<GameSystem> systems = new ArrayList<>();

    public WorldRunner(World world) {
        this.world = world;
    }

    public World world() {
        return world;
    }

    public WorldRunner add(GameSystem system) {
        systems.add(system);
        return this;
    }

    public void add(int index, GameSystem system) {
        systems.add(index, system);
    }

    public List<GameSystem> systems() {
        return systems;
    }

    /** Runs one simulation step. */
    public void update(float dt) {
        for (int i = 0; i < systems.size(); i++) {
            systems.get(i).update(world, dt);
            world.flush();
        }
    }

    /** Runs {@code steps} fixed-size steps (used by deterministic simulation and tests). */
    public void updateFixed(float dt, int steps) {
        for (int i = 0; i < steps; i++) {
            update(dt);
        }
    }
}
