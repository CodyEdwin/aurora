package com.codyedwin.aurora.assetgen;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal glTF 2.0 binary (.glb) writer: meshes with multiple material primitives, PBR materials,
 * node hierarchy, skins (with inverse bind matrices) and keyframe animations. All numeric data is
 * written as little-endian floats / uint16 joints / uint32 indices.
 */
final class GlbWriter {
    static final class Prim {
        float[] positions;
        float[] normals;
        float[] tangents;
        float[] uvs;
        float[] weights;
        int[] joints;
        int[] indices;
        int material = -1;
    }

    static final class Material {
        String name;
        float[] baseColor = {1f, 1f, 1f, 1f};
        float metallic = 0f;
        float roughness = 0.6f;
        float[] emissive = {0f, 0f, 0f};
        float emissiveStrength = 1f;
        int alphaMode = 0;
        float alphaCutoff = 0.5f;
        boolean doubleSided = false;
    }

    static final class AnimSampler {
        float[] times;
        float[] values;
        int components;
        int interpolation; // 0 linear, 1 step, 2 cubic

        AnimSampler(float[] times, float[] values, int components, int interpolation) {
            this.times = times;
            this.values = values;
            this.components = components;
            this.interpolation = interpolation;
        }
    }

    static final class AnimChannel {
        int node;
        int path; // 0 translation, 1 rotation, 2 scale
        int sampler;

        AnimChannel(int node, int path, int sampler) {
            this.node = node;
            this.path = path;
            this.sampler = sampler;
        }
    }

    static final class Animation {
        String name;
        final List<AnimSampler> samplers = new ArrayList<>();
        final List<AnimChannel> channels = new ArrayList<>();
    }

    static final class Node {
        String name;
        int mesh = -1;
        int skin = -1;
        float[] translation;
        float[] rotation;
        float[] scale;
        final List<Integer> children = new ArrayList<>();
    }

    static final class Skin {
        String name;
        int[] joints;
        float[] inverseBindMatrices;
        int skeleton = -1;
    }

    private static final class Mesh {
        String name;
        final List<Prim> prims = new ArrayList<>();
    }

    final List<Material> materials = new ArrayList<>();
    final List<Mesh> meshes = new ArrayList<>();
    final List<Node> nodes = new ArrayList<>();
    final List<Skin> skins = new ArrayList<>();
    final List<Animation> animations = new ArrayList<>();
    final List<Integer> sceneRoots = new ArrayList<>();

    int addMaterial(Material m) {
        materials.add(m);
        return materials.size() - 1;
    }

    int addMesh(String name, List<Prim> prims) {
        Mesh mesh = new Mesh();
        mesh.name = name;
        mesh.prims.addAll(prims);
        meshes.add(mesh);
        return meshes.size() - 1;
    }

    int addNode(Node n) {
        nodes.add(n);
        return nodes.size() - 1;
    }

    int addAnimation(String name) {
        Animation a = new Animation();
        a.name = name;
        animations.add(a);
        return animations.size() - 1;
    }

    int addSkin(Skin s) {
        skins.add(s);
        return skins.size() - 1;
    }

    private static final class Bin {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final List<int[]> views = new ArrayList<>(); // {offset, length}

        int add(byte[] bytes) {
            while (out.size() % 4 != 0) {
                out.write(0);
            }
            int offset = out.size();
            out.write(bytes, 0, bytes.length);
            views.add(new int[] {offset, bytes.length});
            return views.size() - 1;
        }
    }

    private static byte[] floats(float[] data) {
        ByteBuffer bb = ByteBuffer.allocate(data.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (float f : data) bb.putFloat(f);
        return bb.array();
    }

    private static byte[] shorts(int[] data) {
        ByteBuffer bb = ByteBuffer.allocate(data.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        for (int v : data) bb.putShort((short) v);
        return bb.array();
    }

    private static byte[] ints(int[] data) {
        ByteBuffer bb = ByteBuffer.allocate(data.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (int v : data) bb.putInt(v);
        return bb.array();
    }

    byte[] build() {
        Bin bin = new Bin();
        StringBuilder json = new StringBuilder(1 << 16);
        json.append("{\"asset\":{\"version\":\"2.0\",\"generator\":\"Aurora assetgen (GlbWriter)\"},");
        // ---- accessors / bufferViews ----
        List<String> accessorJson = new ArrayList<>();
        List<String> viewJson = new ArrayList<>();

        // Helper result carriers.
        final int[][] dummy = new int[1][];

        // Materials.
        json.append("\"materials\":[");
        for (int i = 0; i < materials.size(); i++) {
            Material m = materials.get(i);
            if (i > 0) json.append(',');
            json.append("{\"name\":\"").append(m.name).append("\",\"pbrMetallicRoughness\":{")
                    .append("\"baseColorFactor\":[").append(m.baseColor[0]).append(',').append(m.baseColor[1]).append(',').append(m.baseColor[2]).append(',').append(m.baseColor[3]).append("],")
                    .append("\"metallicFactor\":").append(m.metallic).append(",\"roughnessFactor\":").append(m.roughness).append("},")
                    .append("\"emissiveFactor\":[").append(m.emissive[0]).append(',').append(m.emissive[1]).append(',').append(m.emissive[2]).append("]");
            if (m.emissiveStrength != 1f) {
                json.append(",\"extensions\":{\"KHR_materials_emissive_strength\":{\"emissiveStrength\":").append(m.emissiveStrength).append("}}");
            }
            if (m.alphaMode == 1) {
                json.append(",\"alphaMode\":\"MASK\",\"alphaCutoff\":").append(m.alphaCutoff);
            } else if (m.alphaMode == 2) {
                json.append(",\"alphaMode\":\"BLEND\"");
            }
            if (m.doubleSided) json.append(",\"doubleSided\":true");
            json.append('}');
        }
        json.append("],");

        // Meshes.
        json.append("\"meshes\":[");
        for (int mi = 0; mi < meshes.size(); mi++) {
            Mesh mesh = meshes.get(mi);
            if (mi > 0) json.append(',');
            json.append("{\"name\":\"").append(mesh.name).append("\",\"primitives\":[");
            for (int pi = 0; pi < mesh.prims.size(); pi++) {
                Prim p = mesh.prims.get(pi);
                if (pi > 0) json.append(',');
                int posAcc = addAccessor(bin, accessorJson, viewJson, floats(p.positions), 5126, "VEC3", p.positions.length / 3, true, p.positions);
                int nrmAcc = addAccessor(bin, accessorJson, viewJson, floats(p.normals), 5126, "VEC3", p.positions.length / 3, false, null);
                int tanAcc = addAccessor(bin, accessorJson, viewJson, floats(p.tangents), 5126, "VEC4", p.positions.length / 3, false, null);
                int uvAcc = addAccessor(bin, accessorJson, viewJson, floats(p.uvs), 5126, "VEC2", p.positions.length / 3, false, null);
                int idxAcc = addAccessor(bin, accessorJson, viewJson, ints(p.indices), 5125, "SCALAR", p.indices.length, false, null);
                json.append("{\"attributes\":{\"POSITION\":").append(posAcc).append(",\"NORMAL\":").append(nrmAcc)
                        .append(",\"TANGENT\":").append(tanAcc).append(",\"TEXCOORD_0\":").append(uvAcc);
                if (p.joints != null && p.weights != null) {
                    int jAcc = addAccessor(bin, accessorJson, viewJson, shorts(p.joints), 5123, "VEC4", p.positions.length / 3, false, null);
                    int wAcc = addAccessor(bin, accessorJson, viewJson, floats(p.weights), 5126, "VEC4", p.positions.length / 3, false, null);
                    json.append(",\"JOINTS_0\":").append(jAcc).append(",\"WEIGHTS_0\":").append(wAcc);
                }
                json.append("},\"indices\":").append(idxAcc);
                if (p.material >= 0) json.append(",\"material\":").append(p.material);
                json.append(",\"mode\":4}");
            }
            json.append("]}");
        }
        json.append("],");

        // Skins.
        if (!skins.isEmpty()) {
            json.append("\"skins\":[");
            for (int si = 0; si < skins.size(); si++) {
                Skin s = skins.get(si);
                if (si > 0) json.append(',');
                int ibmAcc = addAccessor(bin, accessorJson, viewJson, floats(s.inverseBindMatrices), 5126, "MAT4", s.joints.length, false, null);
                json.append("{\"name\":\"").append(s.name).append("\",\"joints\":[");
                for (int j = 0; j < s.joints.length; j++) {
                    if (j > 0) json.append(',');
                    json.append(s.joints[j]);
                }
                json.append("],\"inverseBindMatrices\":").append(ibmAcc);
                if (s.skeleton >= 0) json.append(",\"skeleton\":").append(s.skeleton);
                json.append('}');
            }
            json.append("],");
        }

        // Nodes.
        json.append("\"nodes\":[");
        for (int ni = 0; ni < nodes.size(); ni++) {
            Node n = nodes.get(ni);
            if (ni > 0) json.append(',');
            json.append("{\"name\":\"").append(n.name).append('"');
            if (n.mesh >= 0) json.append(",\"mesh\":").append(n.mesh);
            if (n.skin >= 0) json.append(",\"skin\":").append(n.skin);
            if (n.translation != null) json.append(",\"translation\":[").append(n.translation[0]).append(',').append(n.translation[1]).append(',').append(n.translation[2]).append(']');
            if (n.rotation != null) json.append(",\"rotation\":[").append(n.rotation[0]).append(',').append(n.rotation[1]).append(',').append(n.rotation[2]).append(',').append(n.rotation[3]).append(']');
            if (n.scale != null) json.append(",\"scale\":[").append(n.scale[0]).append(',').append(n.scale[1]).append(',').append(n.scale[2]).append(']');
            if (!n.children.isEmpty()) {
                json.append(",\"children\":[");
                for (int c = 0; c < n.children.size(); c++) {
                    if (c > 0) json.append(',');
                    json.append(n.children.get(c));
                }
                json.append(']');
            }
            json.append('}');
        }
        json.append("],");

        // Animations.
        if (!animations.isEmpty()) {
            json.append("\"animations\":[");
            for (int ai = 0; ai < animations.size(); ai++) {
                Animation a = animations.get(ai);
                if (ai > 0) json.append(',');
                json.append("{\"name\":\"").append(a.name).append("\",\"samplers\":[");
                for (int s = 0; s < a.samplers.size(); s++) {
                    AnimSampler smp = a.samplers.get(s);
                    if (s > 0) json.append(',');
                    int inAcc = addAccessor(bin, accessorJson, viewJson, floats(smp.times), 5126, "SCALAR", smp.times.length, false, null);
                    String type = smp.components == 4 ? "VEC4" : smp.components == 3 ? "VEC3" : "SCALAR";
                    int count = smp.values.length / smp.components;
                    int outAcc = addAccessor(bin, accessorJson, viewJson, floats(smp.values), 5126, type, count, false, null);
                    json.append("{\"input\":").append(inAcc).append(",\"output\":").append(outAcc).append(",\"interpolation\":\"")
                            .append(smp.interpolation == 1 ? "STEP" : smp.interpolation == 2 ? "CUBICSPLINE" : "LINEAR").append("\"}");
                }
                json.append("],\"channels\":[");
                for (int c = 0; c < a.channels.size(); c++) {
                    AnimChannel ch = a.channels.get(c);
                    if (c > 0) json.append(',');
                    json.append("{\"sampler\":").append(ch.sampler).append(",\"target\":{\"node\":").append(ch.node).append(",\"path\":\"")
                            .append(ch.path == 0 ? "translation" : ch.path == 1 ? "rotation" : "scale").append("\"}}");
                }
                json.append("]}");
            }
            json.append("],");
        }

        // Scene.
        json.append("\"scenes\":[{\"name\":\"scene\",\"nodes\":[");
        boolean[] isChild = new boolean[nodes.size()];
        for (Node n : nodes) {
            for (int c : n.children) isChild[c] = true;
        }
        boolean first = true;
        List<Integer> roots = sceneRoots.isEmpty() ? null : sceneRoots;
        if (roots == null) {
            roots = new ArrayList<>();
            for (int i = 0; i < nodes.size(); i++) {
                if (!isChild[i]) roots.add(i);
            }
        }
        for (int r : roots) {
            if (!first) json.append(',');
            json.append(r);
            first = false;
        }
        json.append("]}],\"scene\":0,");
        json.append("\"accessors\":[").append(String.join(",", accessorJson)).append("],");
        json.append("\"bufferViews\":[").append(String.join(",", viewJson)).append("],");
        while (bin.out.size() % 4 != 0) bin.out.write(0);
        json.append("\"buffers\":[{\"byteLength\":").append(bin.out.size()).append("}]}");
        byte[] jsonBytes = json.toString().getBytes(StandardCharsets.UTF_8);
        int jsonPad = (4 - (jsonBytes.length % 4)) % 4;
        int jsonLen = jsonBytes.length + jsonPad;
        byte[] binBytes = bin.out.toByteArray();
        int binPad = (4 - (binBytes.length % 4)) % 4;
        int binLen = binBytes.length + binPad;
        int total = 12 + 8 + jsonLen + 8 + binLen;
        ByteBuffer glb = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
        glb.putInt(0x46546C67).putInt(2).putInt(total);
        glb.putInt(jsonLen).putInt(0x4E4F534A).put(jsonBytes);
        for (int i = 0; i < jsonPad; i++) glb.put((byte) ' ');
        glb.putInt(binLen).putInt(0x004E4942).put(binBytes);
        for (int i = 0; i < binPad; i++) glb.put((byte) 0);
        return glb.array();
    }

    private static int addAccessor(Bin bin, List<String> accessors, List<String> views, byte[] data, int componentType, String type, int count, boolean withBounds, float[] boundsData) {
        int view = bin.add(data);
        views.add("{\"buffer\":0,\"byteOffset\":" + bin.views.get(view)[0] + ",\"byteLength\":" + bin.views.get(view)[1] + "}");
        StringBuilder sb = new StringBuilder();
        sb.append("{\"bufferView\":").append(view).append(",\"componentType\":").append(componentType)
                .append(",\"count\":").append(count).append(",\"type\":\"").append(type).append('"');
        if (withBounds && boundsData != null) {
            int comps = type.equals("VEC3") ? 3 : type.equals("VEC2") ? 2 : 1;
            float min0 = Float.MAX_VALUE, min1 = Float.MAX_VALUE, min2 = Float.MAX_VALUE;
            float max0 = -Float.MAX_VALUE, max1 = -Float.MAX_VALUE, max2 = -Float.MAX_VALUE;
            for (int i = 0; i < count; i++) {
                float a = boundsData[i * comps];
                float b = comps > 1 ? boundsData[i * comps + 1] : 0f;
                float c = comps > 2 ? boundsData[i * comps + 2] : 0f;
                min0 = Math.min(min0, a); max0 = Math.max(max0, a);
                min1 = Math.min(min1, b); max1 = Math.max(max1, b);
                min2 = Math.min(min2, c); max2 = Math.max(max2, c);
            }
            sb.append(",\"min\":[").append(min0).append(',').append(min1).append(',').append(min2).append("],\"max\":[").append(max0).append(',').append(max1).append(',').append(max2).append(']');
        }
        sb.append('}');
        accessors.add(sb.toString());
        return accessors.size() - 1;
    }
}
