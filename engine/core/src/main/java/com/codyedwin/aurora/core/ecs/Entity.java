package com.codyedwin.aurora.core.ecs;

/**
 * Lightweight entity handle (slot index + generation). Handles become stale when an entity is
 * destroyed; the generation counter prevents ABA reuse of a recycled slot.
 */
public final class Entity {
    public final int id;
    public final int generation;

    public Entity(int id, int generation) {
        this.id = id;
        this.generation = generation;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Entity other)) {
            return false;
        }
        return id == other.id && generation == other.generation;
    }

    @Override
    public int hashCode() {
        return id * 31 + generation;
    }

    @Override
    public String toString() {
        return "Entity[" + id + ":" + generation + "]";
    }
}
