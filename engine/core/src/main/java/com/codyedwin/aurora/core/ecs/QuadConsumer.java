package com.codyedwin.aurora.core.ecs;

/** Callback for typed ECS queries: entity plus three components. */
@FunctionalInterface
public interface QuadConsumer<A, B, C> {
    void accept(Entity entity, A a, B b, C c);
}
