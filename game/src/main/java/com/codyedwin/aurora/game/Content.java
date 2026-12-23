package com.codyedwin.aurora.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.utils.Disposable;
import com.codyedwin.aurora.assets.gltf.GltfAsset;
import com.codyedwin.aurora.assets.gltf.GltfLoader;
import com.codyedwin.aurora.render.GpuModel;
import com.codyedwin.aurora.render.MaterialLibrary;
import com.codyedwin.aurora.render.RenderScene;
import com.codyedwin.aurora.render.gl.GpuMesh;
import com.codyedwin.aurora.render.gl.GpuTexture;
import com.codyedwin.aurora.render.gl.VertexLayout;
import java.util.HashMap;
import java.util.Map;

/**
 * Game-side asset cache: GLB models uploaded to the GPU on demand plus shared meshes and texture
 * handles used by world rendering and gameplay.
 */
public final class Content implements Disposable {
    public static final VertexLayout CARD_LAYOUT = VertexLayout.builder().add(0, 3).add(1, 2).build();
    public static final VertexLayout UI_LAYOUT = VertexLayout.builder().add(0, 2).add(1, 2).add(2, 4).build();

    private final MaterialLibrary materials;
    private final Map<String, GpuModel> models = new HashMap<>();
    private final Map<String, GpuTexture> uiTextures = new HashMap<>();
    public final GpuMesh grassQuad;
    public final RenderScene.GpuTextureRef grassAtlasRef;

    public Content(MaterialLibrary materials) {
        this.materials = materials;
        // Foliage card quad: x in [-0.5, 0.5], y in [0, 1], uv 0..1.
        grassQuad = new GpuMesh(CARD_LAYOUT,
                new float[] {-0.5f, 0f, 0f, 0f, 1f, 0.5f, 0f, 0f, 1f, 1f, 0.5f, 1f, 0f, 1f, 0f, -0.5f, 1f, 0f, 0f, 0f},
                new int[] {0, 1, 2, 0, 2, 3}, 4);
        grassQuad.setInstances(VertexLayout.builder().add(4, 4).add(5, 4).add(6, 4).build(), new float[256 * 12], 256);
        grassAtlasRef = new RenderScene.GpuTextureRef(materials.grassAtlas().handle());
    }

    /** Loads (or returns the cached) GPU model for a generated GLB name. */
    public GpuModel model(String name) {
        GpuModel existing = models.get(name);
        if (existing != null) {
            return existing;
        }
        String path = "generated/models/" + name + ".glb";
        byte[] bytes = Gdx.files.internal(path).readBytes();
        GltfAsset asset = GltfLoader.load(bytes);
        GpuModel model = GpuModel.upload(asset, materials);
        models.put(name, model);
        return model;
    }

    public MaterialLibrary materials() {
        return materials;
    }

    /**
     * Loads (and caches) a generated UI art PNG from {@code generated/ui/<name>.png} as a clamped,
     * mipmapped texture for HUD overlays (e.g. the first-person cockpit frame).
     */
    public GpuTexture uiTexture(String name) {
        GpuTexture existing = uiTextures.get(name);
        if (existing != null) {
            return existing;
        }
        byte[] bytes = Gdx.files.internal("generated/ui/" + name + ".png").readBytes();
        Pixmap pixmap = new Pixmap(bytes, 0, bytes.length);
        try {
            GpuTexture tex = GpuTexture.fromPixmap(pixmap, true, false);
            uiTextures.put(name, tex);
            return tex;
        } finally {
            pixmap.dispose();
        }
    }

    @Override
    public void dispose() {
        for (GpuModel m : models.values()) {
            m.dispose();
        }
        models.clear();
        grassQuad.dispose();
        for (GpuTexture t : uiTextures.values()) {
            t.dispose();
        }
        uiTextures.clear();
    }
}
