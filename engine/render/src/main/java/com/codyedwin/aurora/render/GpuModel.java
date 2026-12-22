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

    public static GpuModel upload(GltfAsset asset, MaterialLibrary library) {
        GpuModel model = new GpuModel();
        model.name = asset.name;
        model.asset = asset;
        java.util.List<GpuPrimitive> prims = new java.util.ArrayList<>();
        boolean anySkinned = false;
        for (GltfAsset.Mesh mesh : asset.meshes) {
            for (GltfAsset.Primitive p : mesh.primitives) {
                boolean skin = p.joints != null && p.weights != null && !asset.skins.isEmpty();
                anySkinned |= skin;
                GpuPrimitive gp = new GpuPrimitive();
                gp.skinned = skin;
                gp.material = p.material >= 0 && p.material < asset.materials.size()
                        ? library.forGltf(asset.materials.get(p.material))
                        : library.textured("hull_dark");
                int vc = p.positions.length / 3;
                if (skin) {
                    float[] v = new float[vc * 20];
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
                    gp.mesh = new GpuMesh(SKIN_LAYOUT, v, p.indices, 4);
                } else {
                    float[] v = new float[vc * 12];
                    for (int i = 0; i < vc; i++) {
                        int o = i * 12;
                        System.arraycopy(p.positions, i * 3, v, o, 3);
                        System.arraycopy(p.normals, i * 3, v, o + 3, 3);
                        v[o + 6] = p.uvs[i * 2];
                        v[o + 7] = p.uvs[i * 2 + 1];
                        System.arraycopy(p.tangents, i * 4, v, o + 8, 4);
                    }
                    gp.mesh = new GpuMesh(MESH_LAYOUT, v, p.indices, 4);
                }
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
                model.bounds.expand(new Aabb(p.boundsMin[0], p.boundsMin[1], p.boundsMin[2], p.boundsMax[0], p.boundsMax[1], p.boundsMax[2]));
                prims.add(gp);
            }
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
