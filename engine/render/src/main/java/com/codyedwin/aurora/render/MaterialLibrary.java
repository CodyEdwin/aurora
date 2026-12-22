package com.codyedwin.aurora.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.codyedwin.aurora.assets.gltf.GltfAsset;
import com.codyedwin.aurora.render.gl.GpuTexture;
import java.util.HashMap;
import java.util.Map;

/**
 * Resolves material definitions to GPU materials. GLB materials whose names match a generated PBR
 * texture set (see materials.json) receive albedo/normal/mask/emissive maps; all other names become
 * flat PBR materials driven by their glTF factors (emissive parts such as engine glows, visors...).
 */
public final class MaterialLibrary implements Disposable {
    private static final class Info {
        float tileMeters = 2f;
        float normalStrength = 4f;
        float emissiveStrength = 0f;
    }

    private final Map<String, Info> infos = new HashMap<>();
    private final Map<String, Material> materials = new HashMap<>();
    private final Map<String, GpuTexture> textures = new HashMap<>();

    public MaterialLibrary() {
        FileHandle manifest = Gdx.files.internal("generated/materials/materials.json");
        if (manifest.exists()) {
            JsonValue root = new JsonReader().parse(manifest);
            JsonValue arr = root.get("materials");
            for (int i = 0; arr != null && i < arr.size; i++) {
                JsonValue m = arr.get(i);
                Info info = new Info();
                info.tileMeters = m.getFloat("tileMeters", 2f);
                info.normalStrength = m.getFloat("normalStrength", 4f);
                info.emissiveStrength = m.getFloat("emissiveStrength", 0f);
                infos.put(m.getString("name"), info);
            }
        }
    }

    public boolean hasTexturedSet(String name) {
        return infos.containsKey(name) && Gdx.files.internal("generated/textures/" + name + "_albedo.png").exists();
    }

    /** Returns (creating on first use) the runtime material for a glTF material definition. */
    public Material forGltf(GltfAsset.Material gm) {
        Material cached = materials.get(gm.name);
        if (cached != null) {
            return cached;
        }
        Material m;
        if (hasTexturedSet(gm.name)) {
            m = buildTextured(gm.name);
        } else {
            m = buildFlat(gm);
        }
        materials.put(gm.name, m);
        return m;
    }

    private Material buildTextured(String name) {
        Info info = infos.get(name);
        Material m = new Material();
        m.name = name;
        m.albedo = texture(name + "_albedo", true, true);
        m.normalMap = texture(name + "_normal", true, true);
        m.maskMap = texture(name + "_mask", true, true);
        m.tileMeters = info.tileMeters;
        m.flags = Material.FLAG_TEXTURED | Material.FLAG_MACRO;
        m.metallic = 1f;
        m.roughness = 1f;
        m.baseColor = new float[] {1f, 1f, 1f, 1f};
        // GLB UVs are authored at 2 m per tile (uvScale 0.5 per metre); rescale to the material's tile size.
        m.uvScale = 2f / info.tileMeters;
        m.normalScale = Math.max(0.35f, info.normalStrength * 0.26f);
        if (info.emissiveStrength > 0f && Gdx.files.internal("generated/textures/" + name + "_emissive.png").exists()) {
            m.emissiveMap = texture(name + "_emissive", true, true);
            m.emissiveColor = new float[] {1f, 1f, 1f};
            m.emissiveStrength = info.emissiveStrength * 4.0f;
            m.flags |= Material.FLAG_EMISSIVE_MAP;
        }
        if (name.equals("monolith") || name.equals("crystal")) {
            m.flags |= Material.FLAG_DOUBLE_SIDED;
        }
        return m;
    }

    private static Material buildFlat(GltfAsset.Material gm) {
        Material m = new Material();
        m.name = gm.name;
        m.baseColor = gm.baseColor.clone();
        m.metallic = gm.metallic;
        m.roughness = gm.roughness;
        m.emissiveColor = gm.emissive.clone();
        m.emissiveStrength = gm.emissiveStrength;
        m.flags = gm.doubleSided ? Material.FLAG_DOUBLE_SIDED : 0;
        m.uvScale = 1f;
        m.tileMeters = 2f;
        return m;
    }

    /** Loads (and caches) a PNG from assets/generated/textures. */
    public GpuTexture texture(String baseName, boolean mipmaps, boolean repeat) {
        String key = baseName + ":" + mipmaps + ":" + repeat;
        GpuTexture existing = textures.get(key);
        if (existing != null) {
            return existing;
        }
        FileHandle file = Gdx.files.internal("generated/textures/" + baseName + ".png");
        if (!file.exists()) {
            throw new IllegalStateException("Missing texture: " + file.path());
        }
        byte[] bytes = file.readBytes();
        Pixmap pixmap = new Pixmap(bytes, 0, bytes.length);
        try {
            GpuTexture tex = GpuTexture.fromPixmap(pixmap, mipmaps, repeat);
            tex.bind(0);
            Gdx.gl.glGenerateMipmap(Gdx.gl.GL_TEXTURE_2D);
            textures.put(key, tex);
            return tex;
        } finally {
            pixmap.dispose();
        }
    }

    /** Material for a generated material name, ignoring GLB factors (used by terrain and world code). */
    public Material textured(String name) {
        return materials.computeIfAbsent("gen:" + name, k -> buildTextured(name));
    }

    public GpuTexture grassAtlas() {
        return texture("grass_blades", false, false);
    }

    @Override
    public void dispose() {
        for (GpuTexture t : textures.values()) {
            t.dispose();
        }
        textures.clear();
        materials.clear();
    }
}
