package com.codyedwin.aurora.assets.gltf;

import com.badlogic.gdx.math.Matrix4;

/**
 * CPU-side skeletal/general node animation sampling for {@link GltfAsset}. Computes per-node TRS at
 * a given time (LINEAR and STEP interpolation, CUBICSPLINE sampled at its value keys), global
 * matrices through the node hierarchy and skinning matrices ({@code globalJoint * inverseBind}).
 */
public final class AnimationEvaluator {
    private AnimationEvaluator() {
    }

    /** Number of floats per node in a pose buffer: translation(3) + rotation(4) + scale(3). */
    public static final int FLOATS_PER_NODE = 10;

    /** Allocates a pose buffer for the asset. */
    public static float[] newPose(GltfAsset asset) {
        return new float[asset.nodes.size() * FLOATS_PER_NODE];
    }

    /** Fills the pose buffer with the rest transforms of all nodes. */
    public static void resetToRest(GltfAsset asset, float[] pose) {
        for (int i = 0; i < asset.nodes.size(); i++) {
            GltfAsset.Node n = asset.nodes.get(i);
            int o = i * FLOATS_PER_NODE;
            System.arraycopy(n.translation, 0, pose, o, 3);
            System.arraycopy(n.rotation, 0, pose, o + 3, 4);
            System.arraycopy(n.scale, 0, pose, o + 7, 3);
        }
    }

    /** Samples the animation at {@code time} seconds on top of the rest pose. */
    public static void sample(GltfAsset asset, GltfAsset.Animation anim, float time, float[] pose) {
        resetToRest(asset, pose);
        if (anim == null) {
            return;
        }
        for (GltfAsset.Animation.Channel ch : anim.channels) {
            if (ch.node < 0 || ch.node >= asset.nodes.size() || ch.sampler < 0 || ch.sampler >= anim.samplers.size()) {
                continue;
            }
            GltfAsset.Animation.Sampler s = anim.samplers.get(ch.sampler);
            if (s.times == null || s.times.length == 0 || s.values == null) {
                continue;
            }
            int comps = s.components;
            int o = ch.node * FLOATS_PER_NODE + (ch.path == 0 ? 0 : ch.path == 1 ? 3 : 7);
            if (comps != (ch.path == 1 ? 4 : 3)) {
                continue;
            }
            sampleInto(s, time, pose, o);
        }
    }

    private static void sampleInto(GltfAsset.Animation.Sampler s, float time, float[] pose, int outOffset) {
        int keyCount = s.times.length;
        int comps = s.components;
        int stride = s.interpolation == 2 ? comps * 3 : comps; // cubic spline: in-tangent, value, out-tangent
        int valueOffset = s.interpolation == 2 ? comps : 0;
        if (time <= s.times[0]) {
            System.arraycopy(s.values, valueOffset, pose, outOffset, comps);
            return;
        }
        if (time >= s.times[keyCount - 1]) {
            int last = (keyCount - 1) * stride + valueOffset;
            System.arraycopy(s.values, last, pose, outOffset, comps);
            return;
        }
        int lo = 0;
        int hi = keyCount - 1;
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (s.times[mid] <= time) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        float t0 = s.times[lo];
        float t1 = s.times[hi];
        if (s.interpolation == 1 || t1 <= t0) {
            System.arraycopy(s.values, lo * stride + valueOffset, pose, outOffset, comps);
            return;
        }
        float alpha = (time - t0) / (t1 - t0);
        int a = lo * stride + valueOffset;
        int b = hi * stride + valueOffset;
        if (comps == 4) {
            // Rotation: normalised shortest-path slerp.
            float ax = s.values[a];
            float ay = s.values[a + 1];
            float az = s.values[a + 2];
            float aw = s.values[a + 3];
            float bx = s.values[b];
            float by = s.values[b + 1];
            float bz = s.values[b + 2];
            float bw = s.values[b + 3];
            float dot = ax * bx + ay * by + az * bz + aw * bw;
            if (dot < 0f) {
                dot = -dot;
                bx = -bx;
                by = -by;
                bz = -bz;
                bw = -bw;
            }
            if (dot > 0.9995f) {
                pose[outOffset] = ax + (bx - ax) * alpha;
                pose[outOffset + 1] = ay + (by - ay) * alpha;
                pose[outOffset + 2] = az + (bz - az) * alpha;
                pose[outOffset + 3] = aw + (bw - aw) * alpha;
            } else {
                float theta0 = (float) Math.acos(Math.min(1f, Math.max(-1f, dot)));
                float theta = theta0 * alpha;
                float sinTheta = (float) Math.sin(theta);
                float sinTheta0 = (float) Math.sin(theta0);
                float w0 = (float) Math.cos(theta) - dot * sinTheta / sinTheta0;
                float w1 = sinTheta / sinTheta0;
                pose[outOffset] = ax * w0 + bx * w1;
                pose[outOffset + 1] = ay * w0 + by * w1;
                pose[outOffset + 2] = az * w0 + bz * w1;
                pose[outOffset + 3] = aw * w0 + bw * w1;
            }
            float len = (float) Math.sqrt(pose[outOffset] * pose[outOffset] + pose[outOffset + 1] * pose[outOffset + 1]
                    + pose[outOffset + 2] * pose[outOffset + 2] + pose[outOffset + 3] * pose[outOffset + 3]);
            if (len > 1e-8f) {
                pose[outOffset] /= len;
                pose[outOffset + 1] /= len;
                pose[outOffset + 2] /= len;
                pose[outOffset + 3] /= len;
            }
        } else {
            for (int c = 0; c < comps; c++) {
                pose[outOffset + c] = s.values[a + c] + (s.values[b + c] - s.values[a + c]) * alpha;
            }
        }
    }

    /** Computes world-space global matrices for every node from the pose and hierarchy. */
    public static void computeGlobals(GltfAsset asset, float[] pose, Matrix4[] outGlobal) {
        int n = asset.nodes.size();
        boolean[] hasParent = new boolean[n];
        for (GltfAsset.Node node : asset.nodes) {
            for (int c : node.children) {
                if (c >= 0 && c < n) {
                    hasParent[c] = true;
                }
            }
        }
        boolean[] done = new boolean[n];
        for (int i = 0; i < n; i++) {
            computeGlobal(asset, pose, i, outGlobal, done, hasParent, 0);
        }
    }

    private static void computeGlobal(GltfAsset asset, float[] pose, int index, Matrix4[] out, boolean[] done, boolean[] hasParent, int depth) {
        if (index < 0 || index >= asset.nodes.size() || done[index]) {
            return;
        }
        if (depth > 128) {
            throw new IllegalStateException("glTF node hierarchy cycle at node " + index);
        }
        done[index] = true;
        int o = index * FLOATS_PER_NODE;
        Matrix4 local = out[index];
        local.setToTranslation(pose[o], pose[o + 1], pose[o + 2]);
        local.rotate(pose[o + 3], pose[o + 4], pose[o + 5], pose[o + 6]);
        local.scale(pose[o + 7], pose[o + 8], pose[o + 9]);
        // Apply parents (depth-first upward) before this node.
        for (int p = 0; p < asset.nodes.size(); p++) {
            if (p != index && asset.nodes.get(p).children.contains(index)) {
                Matrix4 parent = out[p];
                computeGlobal(asset, pose, p, out, done, hasParent, depth + 1);
                // Recompute local into temp because `out[index]` was overwritten? No: parent's computation only touches out[p].
                local.setToTranslation(pose[o], pose[o + 1], pose[o + 2]);
                local.rotate(pose[o + 3], pose[o + 4], pose[o + 5], pose[o + 6]);
                local.scale(pose[o + 7], pose[o + 8], pose[o + 9]);
                local.mulLeft(parent);
                return;
            }
        }
    }

    /**
     * Computes skinning matrices for a skin: {@code bone[k] = global[joint[k]] * inverseBind[k]}.
     * The output array must have at least {@code skin.joints.length} entries (each one a Matrix4).
     */
    public static void computeBoneMatrices(GltfAsset asset, Matrix4[] globals, int skinIndex, Matrix4[] outBones) {
        GltfAsset.Skin skin = asset.skins.get(skinIndex);
        for (int k = 0; k < skin.joints.length; k++) {
            int joint = skin.joints[k];
            Matrix4 bone = outBones[k];
            if (joint >= 0 && joint < globals.length) {
                bone.set(globals[joint]);
            } else {
                bone.idt();
            }
            Matrix4 ibm = new Matrix4();
            System.arraycopy(skin.inverseBindMatrices, k * 16, ibm.val, 0, 16);
            bone.mul(ibm);
        }
    }
}
