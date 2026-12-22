package com.codyedwin.aurora.core.ecs;

import com.badlogic.gdx.math.Matrix4;

/**
 * Refreshes local and world matrices for every entity with a {@link Transform}. Entities with a
 * {@link Hierarchy.Parent} inherit the parent's world transform (including non-uniform scale);
 * entities whose parent is missing or dead are treated as roots.
 */
public final class TransformSystem implements GameSystem {
    private final ComponentType<Transform> transformType;
    private final ComponentType<Hierarchy.Parent> parentType;
    private boolean[] visited = new boolean[64];

    public TransformSystem(World world) {
        this.transformType = world.type(Transform.class);
        this.parentType = world.type(Hierarchy.Parent.class);
    }

    @Override
    public void update(World world, float dt) {
        world.forEach(transformType, (e, t) -> t.computeLocal(t.local));
        if (world.entityCount() > visited.length) {
            visited = new boolean[Math.max(world.entityCount() * 2, 64)];
        }
        java.util.Arrays.fill(visited, 0, visited.length, false);
        // Resolve every transform; computeWorld walks up to the root first (memoised by `visited`).
        world.forEach(transformType, (e, t) -> computeWorld(world, e, t, 0));
    }

    private boolean hasAliveParent(World world, Entity e) {
        Hierarchy.Parent p = world.get(e, parentType);
        return p != null && world.isAlive(p.entity);
    }

    private void computeWorld(World world, Entity e, Transform t, int depth) {
        if (depth > 64) {
            throw new IllegalStateException("Transform hierarchy cycle or excessive depth at " + e);
        }
        if (e.id < visited.length && visited[e.id]) {
            return;
        }
        if (e.id < visited.length) {
            visited[e.id] = true;
        }
        Hierarchy.Parent parent = world.get(e, parentType);
        if (parent != null && world.isAlive(parent.entity)) {
            Transform pt = world.get(parent.entity, transformType);
            if (pt != null) {
                computeWorld(world, parent.entity, pt, depth + 1);
                t.world.set(pt.world).mul(t.local);
                return;
            }
        }
        t.world.set(t.local);
    }

    /** Builds the world matrix for a standalone (non-ECS) transform, useful for render-only nodes. */
    public static Matrix4 compose(Matrix4 out, com.badlogic.gdx.math.Vector3 pos, com.badlogic.gdx.math.Quaternion rot,
                                  com.badlogic.gdx.math.Vector3 scale) {
        return out.set(pos, rot, scale);
    }
}
