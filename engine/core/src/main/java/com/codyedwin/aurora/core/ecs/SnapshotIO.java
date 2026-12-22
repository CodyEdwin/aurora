package com.codyedwin.aurora.core.ecs;

import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.JsonWriter;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Generic ECS snapshot serialization built on LibGDX's reflection JSON serializer.
 *
 * <p>Used for save games, world templates and tests. Components are stored by their fully qualified
 * class name. Entity-to-entity references inside components are not rewritten automatically; the
 * caller is responsible for remapping them using the returned old-to-new entity map.
 */
public final class SnapshotIO {
    private SnapshotIO() {
    }

    public static final class ComponentData {
        public String type;
        public String json;

        public ComponentData() {
        }

        public ComponentData(String type, String json) {
            this.type = type;
            this.json = json;
        }
    }

    public static final class EntityData {
        public int id;
        public int generation;
        public ArrayList<ComponentData> components = new ArrayList<>();
    }

    public static final class WorldData {
        public int version = 1;
        public ArrayList<EntityData> entities = new ArrayList<>();
    }

    private static Json newJson() {
        Json json = new Json(JsonWriter.OutputType.json);
        json.setUsePrototypes(false);
        json.setIgnoreUnknownFields(false);
        return json;
    }

    /** Captures all entities that own at least one of the given component types. */
    public static WorldData capture(World world, ComponentType<?>... types) {
        ComponentType<?>[] selected = types.length == 0
                ? world.registeredTypes().toArray(new ComponentType<?>[0])
                : types;
        Json json = newJson();
        WorldData data = new WorldData();
        world.forEachEntity(entity -> {
            EntityData ed = null;
            for (ComponentType<?> type : selected) {
                Object value = world.get(entity, type);
                if (value == null) {
                    continue;
                }
                if (ed == null) {
                    ed = new EntityData();
                    ed.id = entity.id;
                    ed.generation = entity.generation;
                    data.entities.add(ed);
                }
                ed.components.add(new ComponentData(type.javaType().getName(), json.toJson(value, type.javaType())));
            }
        });
        return data;
    }

    /** Serializes a capture to a JSON string. */
    public static String toJson(WorldData data) {
        return newJson().toJson(data, WorldData.class);
    }

    /** Parses a capture from a JSON string. */
    public static WorldData fromJson(String text) {
        return newJson().fromJson(WorldData.class, new StringReader(text));
    }

    /**
     * Recreates the captured entities and components in {@code world}. Component types must already be
     * registered in the target world (looked up by class name).
     *
     * @return map from the original entity handles (as captured) to the newly created entities
     */
    public static Map<Entity, Entity> restore(World world, WorldData data) {
        Map<String, ComponentType<?>> byClassName = new HashMap<>();
        for (ComponentType<?> type : world.registeredTypes()) {
            byClassName.put(type.javaType().getName(), type);
        }
        Json json = newJson();
        Map<Entity, Entity> remap = new HashMap<>();
        for (EntityData ed : data.entities) {
            Entity created = world.create();
            remap.put(new Entity(ed.id, ed.generation), created);
            for (ComponentData cd : ed.components) {
                ComponentType<?> type = byClassName.get(cd.type);
                if (type == null) {
                    throw new IllegalStateException("Snapshot references unregistered component type " + cd.type);
                }
                Object value = json.fromJson(type.javaType(), new StringReader(cd.json));
                setRaw(world, created, type, value);
            }
        }
        return remap;
    }

    @SuppressWarnings("unchecked")
    private static <T> void setRaw(World world, Entity entity, ComponentType<?> type, Object value) {
        world.set(entity, (ComponentType<T>) type, (T) value);
    }

    /** Convenience: list of captured entities (unmodifiable view is not required). */
    public static List<EntityData> entities(WorldData data) {
        return data.entities;
    }
}
