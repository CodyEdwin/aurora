package com.codyedwin.aurora.assets.gltf;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.function.Function;

/**
 * glTF 2.0 loader supporting both .glb (binary container) and .gltf JSON, embedded/external/data-URI
 * buffers, all standard accessor component types and strides, node hierarchy, PBR metallic-roughness
 * materials, textures/images/samplers, skins and keyframe animations. Sparse accessors, morph targets
 * and non-triangle primitive modes are not supported and raise a clear {@link GltfException}.
 */
public final class GltfLoader {
    private static final int GLB_MAGIC = 0x46546C67;
    private static final int CHUNK_JSON = 0x4E4F534A;
    private static final int CHUNK_BIN = 0x004E4942;

    public static final class GltfException extends RuntimeException {
        public GltfException(String message) {
            super(message);
        }
    }

    private GltfLoader() {
    }

    public static GltfAsset load(byte[] data) {
        return load(data, null);
    }

    /**
     * @param data             .glb or .gltf bytes
     * @param externalResolver resolves external buffer/image URIs (relative to the asset); may be null when none are referenced
     */
    public static GltfAsset load(byte[] data, Function<String, byte[]> externalResolver) {
        byte[] jsonBytes;
        byte[] binChunk = null;
        if (data.length >= 12 && leInt(data, 0) == GLB_MAGIC) {
            int version = leInt(data, 4);
            if (version != 2) {
                throw new GltfException("Unsupported GLB version " + version);
            }
            int offset = 12;
            jsonBytes = null;
            while (offset + 8 <= data.length) {
                int chunkLength = leInt(data, offset);
                int chunkType = leInt(data, offset + 4);
                int chunkStart = offset + 8;
                if (chunkStart + chunkLength > data.length) {
                    throw new GltfException("Truncated GLB chunk");
                }
                if (chunkType == CHUNK_JSON && jsonBytes == null) {
                    jsonBytes = new byte[chunkLength];
                    System.arraycopy(data, chunkStart, jsonBytes, 0, chunkLength);
                } else if (chunkType == CHUNK_BIN && binChunk == null) {
                    binChunk = new byte[chunkLength];
                    System.arraycopy(data, chunkStart, binChunk, 0, chunkLength);
                }
                offset = chunkStart + chunkLength;
                offset = (offset + 3) & ~3;
            }
            if (jsonBytes == null) {
                throw new GltfException("GLB has no JSON chunk");
            }
        } else {
            jsonBytes = data;
        }
        JsonValue root = new JsonReader().parse(new String(jsonBytes, StandardCharsets.UTF_8));
        if (root == null) {
            throw new GltfException("Empty glTF document");
        }
        return new Builder(root, binChunk, externalResolver).build();
    }

    private static int leInt(byte[] d, int o) {
        return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8) | ((d[o + 2] & 0xFF) << 16) | ((d[o + 3] & 0xFF) << 24);
    }

    private static final class BufferView {
        int buffer;
        int byteOffset;
        int byteLength;
        int byteStride;
    }

    private static final class Accessor {
        int bufferView = -1;
        int byteOffset;
        int componentType;
        boolean normalized;
        int count;
        String type;
        int components;
    }

    private static final class Builder {
        final JsonValue root;
        final byte[] binChunk;
        final Function<String, byte[]> resolver;
        final List<byte[]> buffers = new ArrayList<>();
        final List<BufferView> bufferViews = new ArrayList<>();
        final List<Accessor> accessors = new ArrayList<>();

        Builder(JsonValue root, byte[] binChunk, Function<String, byte[]> resolver) {
            this.root = root;
            this.binChunk = binChunk;
            this.resolver = resolver;
        }

        GltfAsset build() {
            GltfAsset asset = new GltfAsset();
            asset.name = root.getString("name", "");
            if (root.has("extensionsRequired")) {
                for (JsonValue ext : root.get("extensionsRequired")) {
                    String name = ext.asString();
                    if (!name.equals("KHR_materials_emissive_strength")) {
                        throw new GltfException("Required glTF extension not supported: " + name);
                    }
                }
            }
            readBuffers(asset);
            readBufferViews();
            readAccessors();
            readImages(asset);
            readSamplers(asset);
            readTextures(asset);
            readMaterials(asset);
            readMeshes(asset);
            readNodes(asset);
            readSkins(asset);
            readAnimations(asset);
            readScene(asset);
            return asset;
        }

        private JsonValue arr(String name) {
            return root.has(name) ? root.get(name) : null;
        }

        private void readBuffers(GltfAsset asset) {
            JsonValue jb = arr("buffers");
            if (jb == null) {
                return;
            }
            for (int i = 0; i < jb.size; i++) {
                JsonValue b = jb.get(i);
                String uri = b.getString("uri", null);
                int declared = b.getInt("byteLength", 0);
                byte[] bytes;
                if (uri == null) {
                    if (binChunk == null) {
                        throw new GltfException("Buffer " + i + " has no uri and the file has no GLB BIN chunk");
                    }
                    bytes = binChunk;
                } else if (uri.startsWith("data:")) {
                    int comma = uri.indexOf(',');
                    bytes = Base64.getDecoder().decode(uri.substring(comma + 1));
                } else {
                    if (resolver == null) {
                        throw new GltfException("External buffer '" + uri + "' requires a resolver");
                    }
                    bytes = resolver.apply(uri);
                    if (bytes == null) {
                        throw new GltfException("External buffer not found: " + uri);
                    }
                }
                if (bytes.length < declared) {
                    throw new GltfException("Buffer " + i + " shorter than declared byteLength");
                }
                buffers.add(bytes);
            }
        }

        private void readBufferViews() {
            JsonValue jv = arr("bufferViews");
            if (jv == null) {
                return;
            }
            for (int i = 0; i < jv.size; i++) {
                JsonValue v = jv.get(i);
                BufferView bv = new BufferView();
                bv.buffer = v.getInt("buffer", 0);
                bv.byteOffset = v.getInt("byteOffset", 0);
                bv.byteLength = v.getInt("byteLength", 0);
                bv.byteStride = v.getInt("byteStride", 0);
                bufferViews.add(bv);
            }
        }

        private static int componentSize(int componentType) {
            switch (componentType) {
                case 5120:
                case 5121:
                    return 1;
                case 5122:
                case 5123:
                    return 2;
                case 5125:
                case 5126:
                    return 4;
                default:
                    throw new GltfException("Unknown accessor componentType " + componentType);
            }
        }

        private static int componentCount(String type) {
            switch (type) {
                case "SCALAR":
                    return 1;
                case "VEC2":
                    return 2;
                case "VEC3":
                    return 3;
                case "VEC4":
                case "MAT2":
                    return 4;
                case "MAT3":
                    return 9;
                case "MAT4":
                    return 16;
                default:
                    throw new GltfException("Unknown accessor type " + type);
            }
        }

        private void readAccessors() {
            JsonValue ja = arr("accessors");
            if (ja == null) {
                return;
            }
            for (int i = 0; i < ja.size; i++) {
                JsonValue a = ja.get(i);
                if (a.has("sparse")) {
                    throw new GltfException("Sparse accessors are not supported");
                }
                Accessor acc = new Accessor();
                acc.bufferView = a.getInt("bufferView", -1);
                acc.byteOffset = a.getInt("byteOffset", 0);
                acc.componentType = a.getInt("componentType", 5126);
                acc.normalized = a.getBoolean("normalized", false);
                acc.count = a.getInt("count", 0);
                acc.type = a.getString("type", "SCALAR");
                acc.components = componentCount(acc.type);
                accessors.add(acc);
            }
        }

        private ByteBuffer viewBuffer(int accessorIndex) {
            Accessor acc = accessors.get(accessorIndex);
            if (acc.bufferView < 0) {
                return null;
            }
            BufferView bv = bufferViews.get(acc.bufferView);
            byte[] buf = buffers.get(bv.buffer);
            int start = bv.byteOffset + acc.byteOffset;
            return ByteBuffer.wrap(buf, start, bv.byteLength - acc.byteOffset).slice().order(ByteOrder.LITTLE_ENDIAN);
        }

        private int strideOf(int accessorIndex) {
            Accessor acc = accessors.get(accessorIndex);
            BufferView bv = bufferViews.get(acc.bufferView);
            int packed = componentSize(acc.componentType) * acc.components;
            return bv.byteStride > 0 ? bv.byteStride : packed;
        }

        float[] readFloats(int accessorIndex) {
            if (accessorIndex < 0) {
                return null;
            }
            Accessor acc = accessors.get(accessorIndex);
            float[] out = new float[acc.count * acc.components];
            ByteBuffer buf = viewBuffer(accessorIndex);
            if (buf == null) {
                return out;
            }
            int stride = strideOf(accessorIndex);
            int csize = componentSize(acc.componentType);
            for (int i = 0; i < acc.count; i++) {
                int base = i * stride;
                for (int c = 0; c < acc.components; c++) {
                    int o = base + c * csize;
                    float value;
                    switch (acc.componentType) {
                        case 5126:
                            value = buf.getFloat(o);
                            break;
                        case 5123: {
                            int v = buf.getShort(o) & 0xFFFF;
                            value = acc.normalized ? v / 65535f : v;
                            break;
                        }
                        case 5121: {
                            int v = buf.get(o) & 0xFF;
                            value = acc.normalized ? v / 255f : v;
                            break;
                        }
                        case 5122: {
                            int v = buf.getShort(o);
                            value = acc.normalized ? Math.max(v / 32767f, -1f) : v;
                            break;
                        }
                        case 5120: {
                            int v = buf.get(o);
                            value = acc.normalized ? Math.max(v / 127f, -1f) : v;
                            break;
                        }
                        case 5125: {
                            long v = buf.getInt(o) & 0xFFFFFFFFL;
                            value = (float) v;
                            break;
                        }
                        default:
                            throw new GltfException("Unknown componentType " + acc.componentType);
                    }
                    out[i * acc.components + c] = value;
                }
            }
            return out;
        }

        int[] readInts(int accessorIndex) {
            if (accessorIndex < 0) {
                return null;
            }
            Accessor acc = accessors.get(accessorIndex);
            int[] out = new int[acc.count * acc.components];
            ByteBuffer buf = viewBuffer(accessorIndex);
            if (buf == null) {
                return out;
            }
            int stride = strideOf(accessorIndex);
            int csize = componentSize(acc.componentType);
            for (int i = 0; i < acc.count; i++) {
                for (int c = 0; c < acc.components; c++) {
                    int o = i * stride + c * csize;
                    int value;
                    switch (acc.componentType) {
                        case 5125:
                            value = buf.getInt(o);
                            break;
                        case 5126:
                            value = (int) buf.getFloat(o);
                            break;
                        case 5123:
                            value = buf.getShort(o) & 0xFFFF;
                            break;
                        case 5121:
                            value = buf.get(o) & 0xFF;
                            break;
                        case 5122:
                            value = buf.getShort(o);
                            break;
                        case 5120:
                            value = buf.get(o);
                            break;
                        default:
                            throw new GltfException("Unknown componentType " + acc.componentType);
                    }
                    out[i * acc.components + c] = value;
                }
            }
            return out;
        }

        private void readImages(GltfAsset asset) {
            JsonValue ji = arr("images");
            if (ji == null) {
                return;
            }
            for (int i = 0; i < ji.size; i++) {
                JsonValue j = ji.get(i);
                GltfAsset.Image img = new GltfAsset.Image();
                img.name = j.getString("name", "");
                img.mimeType = j.getString("mimeType", "");
                img.uri = j.getString("uri", "");
                if (j.has("bufferView")) {
                    BufferView bv = bufferViews.get(j.getInt("bufferView"));
                    byte[] src = buffers.get(bv.buffer);
                    img.data = new byte[bv.byteLength];
                    System.arraycopy(src, bv.byteOffset, img.data, 0, bv.byteLength);
                } else if (img.uri.startsWith("data:")) {
                    int comma = img.uri.indexOf(',');
                    img.data = Base64.getDecoder().decode(img.uri.substring(comma + 1));
                    img.mimeType = img.uri.substring(5, img.uri.indexOf(';'));
                } else if (!img.uri.isEmpty() && resolver != null) {
                    img.data = resolver.apply(img.uri);
                }
                asset.images.add(img);
            }
        }

        private void readSamplers(GltfAsset asset) {
            JsonValue js = arr("samplers");
            if (js == null) {
                return;
            }
            for (int i = 0; i < js.size; i++) {
                JsonValue j = js.get(i);
                GltfAsset.Sampler s = new GltfAsset.Sampler();
                s.wrapS = j.getInt("wrapS", 10497);
                s.wrapT = j.getInt("wrapT", 10497);
                s.minFilter = j.getInt("minFilter", 9987);
                s.magFilter = j.getInt("magFilter", 9729);
                asset.samplers.add(s);
            }
        }

        private void readTextures(GltfAsset asset) {
            JsonValue jt = arr("textures");
            if (jt == null) {
                return;
            }
            for (int i = 0; i < jt.size; i++) {
                JsonValue j = jt.get(i);
                GltfAsset.Texture t = new GltfAsset.Texture();
                t.name = j.getString("name", "");
                t.image = j.getInt("source", -1);
                t.sampler = j.getInt("sampler", -1);
                asset.textures.add(t);
            }
        }

        private int textureIndex(JsonValue parent, String key) {
            if (parent == null || !parent.has(key)) {
                return -1;
            }
            JsonValue info = parent.get(key);
            return info.isObject() ? info.getInt("index", -1) : info.asInt();
        }

        private void readMaterials(GltfAsset asset) {
            JsonValue jm = arr("materials");
            if (jm == null) {
                return;
            }
            for (int i = 0; i < jm.size; i++) {
                JsonValue j = jm.get(i);
                GltfAsset.Material m = new GltfAsset.Material();
                m.name = j.getString("name", "");
                JsonValue pbr = j.has("pbrMetallicRoughness") ? j.get("pbrMetallicRoughness") : null;
                if (pbr != null) {
                    if (pbr.has("baseColorFactor")) {
                        float[] f = pbr.get("baseColorFactor").asFloatArray();
                        System.arraycopy(f, 0, m.baseColor, 0, Math.min(4, f.length));
                    }
                    m.baseColorTexture = textureIndex(pbr, "baseColorTexture");
                    m.metallic = pbr.getFloat("metallicFactor", 1f);
                    m.roughness = pbr.getFloat("roughnessFactor", 1f);
                    m.metallicRoughnessTexture = textureIndex(pbr, "metallicRoughnessTexture");
                }
                m.normalTexture = textureIndex(j, "normalTexture");
                if (m.normalTexture >= 0 && j.get("normalTexture").isObject()) {
                    m.normalScale = j.get("normalTexture").getFloat("scale", 1f);
                }
                m.occlusionTexture = textureIndex(j, "occlusionTexture");
                if (m.occlusionTexture >= 0 && j.get("occlusionTexture").isObject()) {
                    m.occlusionStrength = j.get("occlusionTexture").getFloat("strength", 1f);
                }
                if (j.has("emissiveFactor")) {
                    float[] e = j.get("emissiveFactor").asFloatArray();
                    System.arraycopy(e, 0, m.emissive, 0, Math.min(3, e.length));
                }
                m.emissiveTexture = textureIndex(j, "emissiveTexture");
                String alpha = j.getString("alphaMode", "OPAQUE");
                m.alphaMode = alpha.equals("MASK") ? 1 : alpha.equals("BLEND") ? 2 : 0;
                m.alphaCutoff = j.getFloat("alphaCutoff", 0.5f);
                m.doubleSided = j.getBoolean("doubleSided", false);
                if (j.has("extensions") && j.get("extensions").has("KHR_materials_emissive_strength")) {
                    m.emissiveStrength = j.get("extensions").get("KHR_materials_emissive_strength").getFloat("emissiveStrength", 1f);
                }
                asset.materials.add(m);
            }
        }

        private void readMeshes(GltfAsset asset) {
            JsonValue jmesh = arr("meshes");
            if (jmesh == null) {
                return;
            }
            for (int i = 0; i < jmesh.size; i++) {
                JsonValue jm = jmesh.get(i);
                GltfAsset.Mesh mesh = new GltfAsset.Mesh();
                mesh.name = jm.getString("name", "");
                JsonValue prims = jm.get("primitives");
                for (int p = 0; prims != null && p < prims.size; p++) {
                    JsonValue jp = prims.get(p);
                    int mode = jp.getInt("mode", 4);
                    if (mode != 4) {
                        throw new GltfException("Unsupported primitive mode " + mode + " in mesh '" + mesh.name + "' (only TRIANGLES)");
                    }
                    if (jp.has("targets")) {
                        throw new GltfException("Morph targets are not supported (mesh '" + mesh.name + "')");
                    }
                    GltfAsset.Primitive prim = new GltfAsset.Primitive();
                    JsonValue attrs = jp.get("attributes");
                    prim.positions = readFloats(attrs.getInt("POSITION", -1));
                    if (prim.positions == null) {
                        throw new GltfException("Primitive without POSITION in mesh '" + mesh.name + "'");
                    }
                    int vertexCount = prim.positions.length / 3;
                    prim.normals = attrs.has("NORMAL") ? readFloats(attrs.getInt("NORMAL")) : null;
                    prim.tangents = attrs.has("TANGENT") ? readFloats(attrs.getInt("TANGENT")) : null;
                    prim.uvs = attrs.has("TEXCOORD_0") ? readFloats(attrs.getInt("TEXCOORD_0")) : null;
                    prim.colors = attrs.has("COLOR_0") ? readFloats(attrs.getInt("COLOR_0")) : null;
                    if (prim.colors != null && prim.colors.length == vertexCount * 3) {
                        float[] rgba = new float[vertexCount * 4];
                        for (int v = 0; v < vertexCount; v++) {
                            rgba[v * 4] = prim.colors[v * 3];
                            rgba[v * 4 + 1] = prim.colors[v * 3 + 1];
                            rgba[v * 4 + 2] = prim.colors[v * 3 + 2];
                            rgba[v * 4 + 3] = 1f;
                        }
                        prim.colors = rgba;
                    }
                    prim.joints = attrs.has("JOINTS_0") ? readInts(attrs.getInt("JOINTS_0")) : null;
                    prim.weights = attrs.has("WEIGHTS_0") ? readFloats(attrs.getInt("WEIGHTS_0")) : null;
                    prim.material = jp.getInt("material", -1);
                    if (jp.has("indices")) {
                        prim.indices = readInts(jp.getInt("indices"));
                    } else {
                        prim.indices = new int[vertexCount];
                        for (int v = 0; v < vertexCount; v++) {
                            prim.indices[v] = v;
                        }
                    }
                    finishPrimitive(prim, vertexCount);
                    mesh.primitives.add(prim);
                }
                asset.meshes.add(mesh);
            }
        }

        private void finishPrimitive(GltfAsset.Primitive prim, int vertexCount) {
            // Bounds.
            prim.boundsMin[0] = prim.boundsMin[1] = prim.boundsMin[2] = Float.POSITIVE_INFINITY;
            prim.boundsMax[0] = prim.boundsMax[1] = prim.boundsMax[2] = Float.NEGATIVE_INFINITY;
            for (int v = 0; v < vertexCount; v++) {
                for (int c = 0; c < 3; c++) {
                    float val = prim.positions[v * 3 + c];
                    prim.boundsMin[c] = Math.min(prim.boundsMin[c], val);
                    prim.boundsMax[c] = Math.max(prim.boundsMax[c], val);
                }
            }
            int triCount = prim.indices.length / 3;
            if (prim.normals == null) {
                // Generate smooth normals from face normals.
                float[] normals = new float[vertexCount * 3];
                for (int t = 0; t < triCount; t++) {
                    int i0 = prim.indices[t * 3] * 3;
                    int i1 = prim.indices[t * 3 + 1] * 3;
                    int i2 = prim.indices[t * 3 + 2] * 3;
                    float e1x = prim.positions[i1] - prim.positions[i0];
                    float e1y = prim.positions[i1 + 1] - prim.positions[i0 + 1];
                    float e1z = prim.positions[i1 + 2] - prim.positions[i0 + 2];
                    float e2x = prim.positions[i2] - prim.positions[i0];
                    float e2y = prim.positions[i2 + 1] - prim.positions[i0 + 1];
                    float e2z = prim.positions[i2 + 2] - prim.positions[i0 + 2];
                    float nx = e1y * e2z - e1z * e2y;
                    float ny = e1z * e2x - e1x * e2z;
                    float nz = e1x * e2y - e1y * e2x;
                    for (int k = 0; k < 3; k++) {
                        int vi = t * 3 + k;
                        int idx = prim.indices[vi] * 3;
                        normals[idx] += nx;
                        normals[idx + 1] += ny;
                        normals[idx + 2] += nz;
                    }
                }
                for (int v = 0; v < vertexCount; v++) {
                    float nx = normals[v * 3];
                    float ny = normals[v * 3 + 1];
                    float nz = normals[v * 3 + 2];
                    float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    if (len > 1e-12f) {
                        normals[v * 3] = nx / len;
                        normals[v * 3 + 1] = ny / len;
                        normals[v * 3 + 2] = nz / len;
                    } else {
                        normals[v * 3 + 1] = 1f;
                    }
                }
                prim.normals = normals;
            }
            if (prim.tangents == null) {
                float[] tangents = new float[vertexCount * 4];
                for (int v = 0; v < vertexCount; v++) {
                    tangents[v * 4 + 3] = 1f;
                }
                if (prim.uvs != null) {
                    float[] tan = new float[vertexCount * 3];
                    float[] bit = new float[vertexCount * 3];
                    for (int t = 0; t < triCount; t++) {
                        int a = prim.indices[t * 3];
                        int b = prim.indices[t * 3 + 1];
                        int c = prim.indices[t * 3 + 2];
                        float e1x = prim.positions[b * 3] - prim.positions[a * 3];
                        float e1y = prim.positions[b * 3 + 1] - prim.positions[a * 3 + 1];
                        float e1z = prim.positions[b * 3 + 2] - prim.positions[a * 3 + 2];
                        float e2x = prim.positions[c * 3] - prim.positions[a * 3];
                        float e2y = prim.positions[c * 3 + 1] - prim.positions[a * 3 + 1];
                        float e2z = prim.positions[c * 3 + 2] - prim.positions[a * 3 + 2];
                        float du1 = prim.uvs[b * 2] - prim.uvs[a * 2];
                        float dv1 = prim.uvs[b * 2 + 1] - prim.uvs[a * 2 + 1];
                        float du2 = prim.uvs[c * 2] - prim.uvs[a * 2];
                        float dv2 = prim.uvs[c * 2 + 1] - prim.uvs[a * 2 + 1];
                        float det = du1 * dv2 - du2 * dv1;
                        if (Math.abs(det) < 1e-12f) {
                            continue;
                        }
                        float r = 1f / det;
                        float tx = (e1x * dv2 - e2x * dv1) * r;
                        float ty = (e1y * dv2 - e2y * dv1) * r;
                        float tz = (e1z * dv2 - e2z * dv1) * r;
                        float bx = (e2x * du1 - e1x * du2) * r;
                        float by = (e2y * du1 - e1y * du2) * r;
                        float bz = (e2z * du1 - e1z * du2) * r;
                        int[] idx = {a, b, c};
                        for (int v : idx) {
                            tan[v * 3] += tx;
                            tan[v * 3 + 1] += ty;
                            tan[v * 3 + 2] += tz;
                            bit[v * 3] += bx;
                            bit[v * 3 + 1] += by;
                            bit[v * 3 + 2] += bz;
                        }
                    }
                    for (int v = 0; v < vertexCount; v++) {
                        float nx = prim.normals[v * 3];
                        float ny = prim.normals[v * 3 + 1];
                        float nz = prim.normals[v * 3 + 2];
                        float tx = tan[v * 3];
                        float ty = tan[v * 3 + 1];
                        float tz = tan[v * 3 + 2];
                        // Gram-Schmidt orthogonalise tangent against normal.
                        float dot = nx * tx + ny * ty + nz * tz;
                        tx -= nx * dot;
                        ty -= ny * dot;
                        tz -= nz * dot;
                        float len = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
                        if (len > 1e-8f) {
                            tx /= len;
                            ty /= len;
                            tz /= len;
                        } else {
                            // Arbitrary tangent perpendicular to normal.
                            if (Math.abs(nx) < 0.9f) {
                                tx = 0f - nz;
                                ty = 0f;
                                tz = nx;
                            } else {
                                tx = 1f;
                                ty = 0f;
                                tz = 0f;
                            }
                            len = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
                            tx /= len;
                            tz /= len;
                        }
                        float cx = ny * tz - nz * ty;
                        float cy = nz * tx - nx * tz;
                        float cz = nx * ty - ny * tx;
                        float handed = (cx * bit[v * 3] + cy * bit[v * 3 + 1] + cz * bit[v * 3 + 2]) < 0f ? -1f : 1f;
                        tangents[v * 4] = tx;
                        tangents[v * 4 + 1] = ty;
                        tangents[v * 4 + 2] = tz;
                        tangents[v * 4 + 3] = handed;
                    }
                } else {
                    for (int v = 0; v < vertexCount; v++) {
                        float nx = prim.normals[v * 3];
                        float ny = prim.normals[v * 3 + 1];
                        float nz = prim.normals[v * 3 + 2];
                        float ax = Math.abs(ny) < 0.9f ? 0f : 1f;
                        float ay = Math.abs(ny) < 0.9f ? 1f : 0f;
                        float az = 0f;
                        // t = normalize(cross(up, n))
                        float tx = ay * nz - az * ny;
                        float ty = az * nx - ax * nz;
                        float tz = ax * ny - ay * nx;
                        float len = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
                        tangents[v * 4] = tx / len;
                        tangents[v * 4 + 1] = ty / len;
                        tangents[v * 4 + 2] = tz / len;
                        tangents[v * 4 + 3] = 1f;
                    }
                }
                prim.tangents = tangents;
            }
        }

        private void readNodes(GltfAsset asset) {
            JsonValue jn = arr("nodes");
            if (jn == null) {
                return;
            }
            for (int i = 0; i < jn.size; i++) {
                JsonValue j = jn.get(i);
                GltfAsset.Node node = new GltfAsset.Node();
                node.name = j.getString("name", "node" + i);
                node.mesh = j.getInt("mesh", -1);
                node.skin = j.getInt("skin", -1);
                if (j.has("matrix")) {
                    float[] m = j.get("matrix").asFloatArray();
                    com.badlogic.gdx.math.Matrix4 mat = new com.badlogic.gdx.math.Matrix4();
                    System.arraycopy(m, 0, mat.val, 0, 16);
                    com.badlogic.gdx.math.Vector3 t = new com.badlogic.gdx.math.Vector3();
                    com.badlogic.gdx.math.Quaternion q = new com.badlogic.gdx.math.Quaternion();
                    com.badlogic.gdx.math.Vector3 s = new com.badlogic.gdx.math.Vector3();
                    mat.getTranslation(t);
                    mat.getRotation(q, true);
                    mat.getScale(s);
                    node.translation = new float[] {t.x, t.y, t.z};
                    node.rotation = new float[] {q.x, q.y, q.z, q.w};
                    node.scale = new float[] {s.x, s.y, s.z};
                } else {
                    if (j.has("translation")) node.translation = j.get("translation").asFloatArray();
                    if (j.has("rotation")) node.rotation = j.get("rotation").asFloatArray();
                    if (j.has("scale")) node.scale = j.get("scale").asFloatArray();
                }
                if (j.has("children")) {
                    for (JsonValue c : j.get("children")) {
                        node.children.add(c.asInt());
                    }
                }
                asset.nodes.add(node);
            }
        }

        private void readSkins(GltfAsset asset) {
            JsonValue js = arr("skins");
            if (js == null) {
                return;
            }
            for (int i = 0; i < js.size; i++) {
                JsonValue j = js.get(i);
                GltfAsset.Skin skin = new GltfAsset.Skin();
                skin.name = j.getString("name", "skin" + i);
                skin.joints = j.get("joints").asIntArray();
                skin.skeleton = j.getInt("skeleton", -1);
                if (j.has("inverseBindMatrices")) {
                    skin.inverseBindMatrices = readFloats(j.getInt("inverseBindMatrices"));
                } else {
                    skin.inverseBindMatrices = new float[skin.joints.length * 16];
                    for (int k = 0; k < skin.joints.length; k++) {
                        skin.inverseBindMatrices[k * 16] = 1f;
                        skin.inverseBindMatrices[k * 16 + 5] = 1f;
                        skin.inverseBindMatrices[k * 16 + 10] = 1f;
                        skin.inverseBindMatrices[k * 16 + 15] = 1f;
                    }
                }
                asset.skins.add(skin);
            }
        }

        private void readAnimations(GltfAsset asset) {
            JsonValue ja = arr("animations");
            if (ja == null) {
                return;
            }
            for (int i = 0; i < ja.size; i++) {
                JsonValue j = ja.get(i);
                GltfAsset.Animation anim = new GltfAsset.Animation();
                anim.name = j.getString("name", "animation" + i);
                JsonValue samplers = j.get("samplers");
                for (int s = 0; samplers != null && s < samplers.size; s++) {
                    JsonValue js = samplers.get(s);
                    GltfAsset.Animation.Sampler samp = new GltfAsset.Animation.Sampler();
                    samp.times = readFloats(js.getInt("input"));
                    int outputAccessor = js.getInt("output");
                    samp.values = readFloats(outputAccessor);
                    Accessor acc = accessors.get(outputAccessor);
                    samp.components = acc.components;
                    String interp = js.getString("interpolation", "LINEAR");
                    samp.interpolation = interp.equals("STEP") ? 1 : interp.equals("CUBICSPLINE") ? 2 : 0;
                    anim.samplers.add(samp);
                }
                JsonValue channels = j.get("channels");
                for (int c = 0; channels != null && c < channels.size; c++) {
                    JsonValue jc = channels.get(c);
                    GltfAsset.Animation.Channel ch = new GltfAsset.Animation.Channel();
                    JsonValue target = jc.get("target");
                    ch.node = target.getInt("node", -1);
                    String path = target.getString("path", "translation");
                    ch.path = path.equals("translation") ? 0 : path.equals("rotation") ? 1 : 2;
                    ch.sampler = jc.getInt("sampler", 0);
                    anim.channels.add(ch);
                }
                asset.animations.add(anim);
            }
        }

        private void readScene(GltfAsset asset) {
            JsonValue scenes = arr("scenes");
            int sceneIndex = root.getInt("scene", 0);
            if (scenes != null && scenes.size > 0) {
                JsonValue scene = scenes.get(Math.min(sceneIndex, scenes.size - 1));
                if (scene.has("nodes")) {
                    for (JsonValue n : scene.get("nodes")) {
                        asset.sceneRoots.add(n.asInt());
                    }
                }
            }
            if (asset.sceneRoots.isEmpty()) {
                // No scene: treat nodes that are not referenced as children as roots.
                boolean[] isChild = new boolean[asset.nodes.size()];
                for (GltfAsset.Node n : asset.nodes) {
                    for (int c : n.children) {
                        if (c >= 0 && c < isChild.length) {
                            isChild[c] = true;
                        }
                    }
                }
                for (int i = 0; i < asset.nodes.size(); i++) {
                    if (!isChild[i]) {
                        asset.sceneRoots.add(i);
                    }
                }
            }
        }
    }
}
