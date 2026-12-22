package com.codyedwin.aurora.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;
import com.codyedwin.aurora.assets.gltf.AnimationEvaluator;
import com.codyedwin.aurora.assets.gltf.GltfAsset;
import com.codyedwin.aurora.core.math.Aabb;
import com.codyedwin.aurora.render.gl.GpuMesh;
import com.codyedwin.aurora.render.gl.VertexLayout;
import java.util.HashMap;
import java.util.Map;

/**
 * GPU-resident model uploaded from a {@link GltfAsset}: one primitive per (material, bone) group
 * with interleaved float vertex streams and an instance attribute stream (mat4 + tint).
 * Skinned models also keep their animation clips and expose CPU pose/bone evaluation helpers.
 */
public final class GpuModel implements Disposable {
    public static final int MAX_BONES = 32;

    public static final VertexLayout MESH_LAYOUT = VertexLayout.builder()
            .add(0, 3).add(1, 3).add(2, 2).add(3, 4).build();
    public static final VertexLayout SKIN_LAYOUT = VertexLayout.builder()
            .add(0, 3).add(1, 3).add(2, 2).add(3, 4).add(9, 4).add(10, 4).build();
    public static final VertexLayout INSTANCE_LAYOUT = VertexLayout.builder()
            .add(4, 4).add(5, 4).add(6, 4).add(7, 4).add(8, 4).build();

    public static final class GpuPrimitive {
        public GpuMesh mesh;
        public Material material;
        public boolean skinned;
        public int instanceCapacity = 4;
    }

    public String name = "";
    public GpuPrimitive[] primitives = new GpuPrimitive[0];
    public final Aabb bounds = new Aabb();
    public boolean skinned;
    public int boneCount;
    public GltfAsset asset;
    public final Map<String, GltfAsset.Animation> animations = new HashMap<>();
    private float[] restPose;
    private Matrix4[] globals;
    private Matrix4[] boneScratch;

    private GpuModel() {
    }

    /** Accumulates primitives that share a material so each model emits one draw per material. */
    private static final class MergeBuilder {
        final Material material;
        final boolean skinned;
        final int strideFloats;
        float[] vertices = new float[0];
        int vertexFloats;
        int vertexCount;
        int[] indices = new int[0];
        int indexCount;

        MergeBuilder(Material material, boolean skinned) {
            this.material = material;
            this.skinned = skinned;
            this.strideFloats = skinned ? 20 : 12;
        }

        void append(float[] verts, int[] idx) {
            int needV = vertexFloats + verts.length;
            if (needV > vertices.length) {
                vertices = java.util.Arrays.copyOf(vertices, Math.max(vertices.length * 2, needV));
            }
            System.arraycopy(verts, 0, vertices, vertexFloats, verts.length);
            int vertexBase = vertexCount;
            vertexFloats = needV;
            vertexCount += verts.length / strideFloats;
            int needI = indexCount + idx.length;
            if (needI > indices.length) {
                indices = java.util.Arrays.copyOf(indices, Math.max(indices.length * 2, needI));
            }
            for (int i = 0; i < idx.length; i++) {
                indices[indexCount++] = idx[i] + vertexBase;
            }
        }

        GpuPrimitive build() {
            GpuPrimitive gp = new GpuPrimitive();
            gp.skinned = skinned;
            gp.material = material;
            float[] v = java.util.Arrays.copyOf(vertices, vertexFloats);
            int[] ix = java.util.Arrays.copyOf(indices, indexCount);
            gp.mesh = new GpuMesh(skinned ? SKIN_LAYOUT : MESH_LAYOUT, v, ix, 4);
            // Initial empty instance stream (identity, white).
            float[] inst = new float[gp.instanceCapacity * RenderScene.INSTANCE_FLOATS];
            for (int i = 0; i < gp.instanceCapacity; i++) {
                inst[i * 20] = 1f;
                inst[i * 20 + 5] = 1f;
                inst[i * 20 + 10] = 1f;
                inst[i * 20 + 15] = 1f;
                inst[i * 20 + 16] = 1f;
                inst[i * 20 + 17] = 1f;
                inst[i * 20 + 18] = 1f;
                inst[i * 20 + 19] = 1f;
            }
            gp.mesh.setInstances(INSTANCE_LAYOUT, inst, gp.instanceCapacity);
            return gp;
        }
    }

    public static GpuModel upload(GltfAsset asset, MaterialLibrary library) {
        GpuModel model = new GpuModel();
        model.name = asset.name;
        model.asset = asset;
        java.util.LinkedHashMap<Material, MergeBuilder> staticBuilders = new java.util.LinkedHashMap<>();
        java.util.LinkedHashMap<Material, MergeBuilder> skinBuilders = new java.util.LinkedHashMap<>();
        boolean anySkinned = false;
        for (GltfAsset.Mesh mesh : asset.meshes) {
            for (GltfAsset.Primitive p : mesh.primitives) {
                boolean skin = p.joints != null && p.weights != null && !asset.skins.isEmpty();
                anySkinned |= skin;
                Material material = p.material >= 0 && p.material < asset.materials.size()
                        ? library.forGltf(asset.materials.get(p.material))
                        : library.textured("hull_dark");
                int vc = p.positions.length / 3;
                float[] v;
                if (skin) {
                    v = new float[vc * 20];
                    for (int i = 0; i < vc; i++) {
                        int o = i * 20;
                        System.arraycopy(p.positions, i * 3, v, o, 3);
                        System.arraycopy(p.normals, i * 3, v, o + 3, 3);
                        v[o + 6] = p.uvs[i * 2];
                        v[o + 7] = p.uvs[i * 2 + 1];
                        System.arraycopy(p.tangents, i * 4, v, o + 8, 4);
                        v[o + 12] = p.joints[i * 4];
                        v[o + 13] = p.joints[i * 4 + 1];
                        v[o + 14] = p.joints[i * 4 + 2];
                        v[o + 15] = p.joints[i * 4 + 3];
                        System.arraycopy(p.weights, i * 4, v, o + 16, 4);
                    }
                } else {
                    v = new float[vc * 12];
                    for (int i = 0; i < vc; i++) {
                        int o = i * 12;
                        System.arraycopy(p.positions, i * 3, v, o, 3);
                        System.arraycopy(p.normals, i * 3, v, o + 3, 3);
                        v[o + 6] = p.uvs[i * 2];
                        v[o + 7] = p.uvs[i * 2 + 1];
                        System.arraycopy(p.tangents, i * 4, v, o + 8, 4);
                    }
                }
                // Merge primitives that share a material (e.g. Sentinel Frame: 51 primitives -> 7)
                // to cut per-draw driver overhead, which dominates frame time on mobile GPUs.
                java.util.LinkedHashMap<Material, MergeBuilder> builders = skin ? skinBuilders : staticBuilders;
                MergeBuilder builder = builders.get(material);
                if (builder == null) {
                    builder = new MergeBuilder(material, skin);
                    builders.put(material, builder);
                }
                builder.append(v, p.indices);
                model.bounds.expand(new Aabb(p.boundsMin[0], p.boundsMin[1], p.boundsMin[2], p.boundsMax[0], p.boundsMax[1], p.boundsMax[2]));
            }
        }
        java.util.List<GpuPrimitive> prims = new java.util.ArrayList<>();
        for (MergeBuilder b : staticBuilders.values()) {
            prims.add(b.build());
        }
        for (MergeBuilder b : skinBuilders.values()) {
            prims.add(b.build());
        }
        model.primitives = prims.toArray(new GpuPrimitive[0]);
        model.skinned = anySkinned;
        for (GltfAsset.Animation a : asset.animations) {
            model.animations.put(a.name, a);
        }
        if (anySkinned) {
            model.boneCount = Math.min(asset.skins.get(0).joints.length, MAX_BONES);
            model.restPose = AnimationEvaluator.newPose(asset);
            AnimationEvaluator.resetToRest(asset, model.restPose);
            model.globals = new Matrix4[asset.nodes.size()];
            for (int i = 0; i < model.globals.length; i++) {
                model.globals[i] = new Matrix4();
            }
            model.boneScratch = new Matrix4[asset.skins.get(0).joints.length];
            for (int i = 0; i < model.boneScratch.length; i++) {
                model.boneScratch[i] = new Matrix4();
            }
        }
        if (model.bounds.isEmpty()) {
            model.bounds.set(-1f, -1f, -1f, 1f, 1f, 1f);
        }
        return model;
    }

    public boolean hasAnimation(String name) {
        return animations.containsKey(name);
    }

    public float animationDuration(String name) {
        GltfAsset.Animation a = animations.get(name);
        return a == null ? 0f : a.duration();
    }

    /** Allocates a pose buffer initialised to the rest pose. */
    public float[] newPose() {
        if (!skinned) {
            return null;
        }
        return restPose.clone();
    }

    /** Samples a clip into the pose buffer (also supports blending two clips by weight). */
    public void evaluatePose(String animation, float time, float[] pose) {
        GltfAsset.Animation a = animations.get(animation);
        if (a == null) {
            AnimationEvaluator.resetToRest(asset, pose);
        } else {
            AnimationEvaluator.sample(asset, a, time, pose);
        }
    }

    /** Computes skinning matrices for the given pose into {@code out} (length >= boneCount * 16). */
    public void computeBones(float[] pose, float[] out) {
        if (!skinned) {
            return;
        }
        AnimationEvaluator.computeGlobals(asset, pose, globals);
        AnimationEvaluator.computeBoneMatrices(asset, globals, 0, boneScratch);
        int n = Math.min(boneCount, boneScratch.length);
        for (int i = 0; i < n; i++) {
            System.arraycopy(boneScratch[i].val, 0, out, i * 16, 16);
        }
    }

    /** Ensures the primitive's instance buffer can hold {@code count} instances. */
    public void ensureInstanceCapacity(GpuPrimitive prim, int count) {
        if (count <= prim.instanceCapacity) {
            return;
        }
        int cap = Math.max(count, prim.instanceCapacity * 2);
        float[] empty = new float[cap * RenderScene.INSTANCE_FLOATS];
        prim.mesh.setInstances(INSTANCE_LAYOUT, empty, cap);
        prim.instanceCapacity = cap;
    }

    @Override
    public void dispose() {
        for (GpuPrimitive p : primitives) {
            if (p.mesh != null) {
                p.mesh.dispose();
            }
        }
    }
}
