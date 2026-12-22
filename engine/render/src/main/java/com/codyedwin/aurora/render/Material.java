package com.codyedwin.aurora.render;

import com.codyedwin.aurora.render.gl.GpuTexture;

/** Runtime PBR material (metallic-roughness): GPU textures + scalar factors + shader feature flags. */
public final class Material {
    public static final int FLAG_TEXTURED = 1;
    public static final int FLAG_ALPHA_MASK = 2;
    public static final int FLAG_EMISSIVE_MAP = 4;
    public static final int FLAG_MACRO = 8;
    public static final int FLAG_DOUBLE_SIDED = 16;

    public String name = "";
    public GpuTexture albedo;
    public GpuTexture normalMap;
    public GpuTexture maskMap;
    public GpuTexture emissiveMap;
    public float[] baseColor = {1f, 1f, 1f, 1f};
    public float metallic = 0f;
    public float roughness = 0.6f;
    public float[] emissiveColor = {0f, 0f, 0f};
    public float emissiveStrength = 1f;
    public float normalScale = 1f;
    public float uvScale = 1f;
    public float alphaCutoff = 0.5f;
    public int flags = 0;
    public float tileMeters = 2f;

    public boolean hasFlag(int flag) {
        return (flags & flag) != 0;
    }
}
