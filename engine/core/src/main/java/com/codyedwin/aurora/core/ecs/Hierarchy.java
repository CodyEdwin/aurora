package com.codyedwin.aurora.core.ecs;

import java.util.ArrayList;
import java.util.List;

/** Parent/child relationship components for scene hierarchies. */
public final class Hierarchy {
    private Hierarchy() {
    }

    /** Component referencing the parent entity. */
    public static final class Parent {
        public Entity entity;

        public Parent() {
        }

        public Parent(Entity entity) {
            this.entity = entity;
        }
    }

    /** Component holding child entities. */
    public static final class Children {
        public final List<Entity> entities = new ArrayList<>();

        public Children() {
        }

        public Children add(Entity child) {
            entities.add(child);
            return this;
        }
    }
}
