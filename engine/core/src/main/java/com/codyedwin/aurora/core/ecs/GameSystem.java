package com.codyedwin.aurora.core.ecs;

/** A unit of per-frame simulation logic operating on an ECS {@link World}. */
@FunctionalInterface
public interface GameSystem {
    void update(World world, float dt);
}
