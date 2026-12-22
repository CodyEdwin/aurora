package com.codyedwin.aurora.core.ecs;

import java.util.function.Supplier;

/**
 * Typed handle for a component class registered with a {@link World}. Component types are dense,
 * stable integer ids used to key archetypes and component columns.
 *
 * @param <T> component class
 */
public final class ComponentType<T> {
    private final int id;
    private final Class<T> javaType;
    private final Supplier<T> factory;

    ComponentType(int id, Class<T> javaType, Supplier<T> factory) {
        this.id = id;
        this.javaType = javaType;
        this.factory = factory;
    }

    /** Dense id assigned by the owning world (0..n-1). */
    public int id() {
        return id;
    }

    /** The component class. */
    public Class<T> javaType() {
        return javaType;
    }

    /** Allocates a fresh default instance via the registered factory. */
    public T create() {
        return factory.get();
    }

    @Override
    public String toString() {
        return "ComponentType(" + javaType.getSimpleName() + "#" + id + ")";
    }
}
