package com.codyedwin.aurora.gameplay.rpg;

import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.JsonWriter;

/** JSON serialisation for {@link SaveData} (pure LibGDX Json, works on desktop, Android and plain JVM tests). */
public final class SaveCodec {
    private SaveCodec() {
    }

    private static Json newJson() {
        Json json = new Json(JsonWriter.OutputType.json);
        json.setUsePrototypes(false);
        json.setIgnoreUnknownFields(true);
        return json;
    }

    public static String toJson(SaveData data) {
        return newJson().toJson(data, SaveData.class);
    }

    public static SaveData fromJson(String text) {
        SaveData data = newJson().fromJson(SaveData.class, text);
        if (data == null) {
            throw new IllegalArgumentException("Empty save data");
        }
        if (data.items == null) {
            data.items = new int[ItemType.values().length];
        }
        return data;
    }
}
