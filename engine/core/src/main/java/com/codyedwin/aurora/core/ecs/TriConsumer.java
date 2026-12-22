package com.codyedwin.aurora.core.ecs;

/** Callback for typed ECS queries: entity plus two components. */
@FunctionalInterface
public interface TriConsumer<A, B> {
    void accept(Entity entity, A a, B b);
}
