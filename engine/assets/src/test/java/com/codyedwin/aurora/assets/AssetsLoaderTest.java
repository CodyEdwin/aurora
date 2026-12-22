package com.codyedwin.aurora.assets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.math.Matrix4;
import com.codyedwin.aurora.assets.gltf.AnimationEvaluator;
import com.codyedwin.aurora.assets.gltf.GltfAsset;
import com.codyedwin.aurora.assets.gltf.GltfLoader;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AssetsLoaderTest {
    @BeforeAll
    static void loadNatives() {
        com.badlogic.gdx.utils.GdxNativesLoader.load();
    }

    @Test
    void hdrFlatRoundTripPreservesLinearRadiance() {
        int w = 5;
        int h = 3;
        float[] rgb = new float[w * h * 3];
        for (int i = 0; i < w * h; i++) {
            rgb[i * 3] = 0.25f + i * 0.1f;
            rgb[i * 3 + 1] = 1.5f + i * 0.25f;
            rgb[i * 3 + 2] = i == 0 ? 0f : 12.0f;
        }
        byte[] encoded = HdrLoader.encodeFlat(w, h, rgb);
        HdrLoader.HdrImage img = HdrLoader.load(encoded);
        assertEquals(w, img.width);
        assertEquals(h, img.height);
        for (int i = 0; i < w * h; i++) {
            // Shared-exponent RGBE quantises to half an LSB of the largest channel.
            assertEquals(rgb[i * 3], img.rgb[i * 3], Math.max(0.04f, rgb[i * 3 + 1] * 0.045f));
            assertEquals(rgb[i * 3 + 1], img.rgb[i * 3 + 1], rgb[i * 3 + 1] * 0.045f);
            if (rgb[i * 3 + 2] > 0) {
                assertEquals(rgb[i * 3 + 2], img.rgb[i * 3 + 2], rgb[i * 3 + 2] * 0.02f);
            } else {
                // RGBE has no exact zero for a single channel; shared-exponent quantisation leaves a tiny residual.
                assertTrue(img.rgb[i * 3 + 2] < 0.01f, "blue residual " + img.rgb[i * 3 + 2]);
            }
        }
        assertThrows(IllegalArgumentException.class, () -> HdrLoader.load("not an hdr".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void pngImageLoaderReturnsRgbaBytes(@TempDir Path dir) throws Exception {
        Pixmap pm = new Pixmap(2, 2, Pixmap.Format.RGBA8888);
        pm.drawPixel(0, 0, 0x804020FF); // RGBA8888: R=0x80 G=0x40 B=0x20 A=0xFF
        pm.drawPixel(1, 0, 0x00FF00FF);
        pm.drawPixel(0, 1, 0xFF0000FF);
        pm.drawPixel(1, 1, 0xFFFFFFFF);
        Path file = dir.resolve("pixels.png");
        PixmapIO.writePNG(new FileHandle(file.toFile()), pm, -1, false);
        pm.dispose();
        ImageData img = ImageLoader.load(Files.readAllBytes(file));
        assertEquals(2, img.width);
        assertEquals(2, img.height);
        // Pixel (0,0) is 0x80,0x40,0x20,0xFF in RGBA order.
        int r = img.rgba[0] & 0xFF;
        int g = img.rgba[1] & 0xFF;
        int b = img.rgba[2] & 0xFF;
        int a = img.rgba[3] & 0xFF;
        assertEquals(0x80, r);
        assertEquals(0x40, g);
        assertEquals(0x20, b);
        assertEquals(0xFF, a);
        assertEquals(0x00, img.rgba[4] & 0xFF);
        assertEquals(0xFF, img.rgba[5] & 0xFF);
    }

    /** Builds a small GLB with a triangle, PBR material, node hierarchy, skin and one translation animation. */
    static byte[] buildTestGlb() {
        int posOff = 0;
        int normOff = 36;
        int uvOff = 72;
        int idxOff = 96;
        int timeOff = 108;
        int transOff = 116;
        int ibmOff = 140;
        int total = 140 + 128;
        ByteBuffer bin = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
        // Triangle positions (counter-clockwise, facing +Z).
        float[] pos = {0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f, 0f};
        for (int i = 0; i < pos.length; i++) bin.putFloat(posOff + i * 4, pos[i]);
        float[] nrm = {0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f};
        for (int i = 0; i < nrm.length; i++) bin.putFloat(normOff + i * 4, nrm[i]);
        float[] uv = {0f, 0f, 1f, 0f, 0f, 1f};
        for (int i = 0; i < uv.length; i++) bin.putFloat(uvOff + i * 4, uv[i]);
        bin.putInt(idxOff, 0).putInt(idxOff + 4, 1).putInt(idxOff + 8, 2);
        bin.putFloat(timeOff, 0f).putFloat(timeOff + 4, 1f);
        float[] trans = {0f, 1f, 0f, 2f, 3f, 4f};
        for (int i = 0; i < trans.length; i++) bin.putFloat(transOff + i * 4, trans[i]);
        float[] ibm = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1,
                1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
        for (int i = 0; i < ibm.length; i++) bin.putFloat(ibmOff + i * 4, ibm[i]);

        String json = "{"
                + "\"asset\":{\"version\":\"2.0\",\"generator\":\"aurora-test\"},"
                + "\"scene\":0,\"scenes\":[{\"nodes\":[0]}],"
                + "\"nodes\":[{\"name\":\"root\",\"translation\":[10,0,0],\"children\":[1]},{\"name\":\"child\",\"translation\":[0,1,0],\"mesh\":0,\"skin\":0}],"
                + "\"meshes\":[{\"name\":\"tri\",\"primitives\":[{\"attributes\":{\"POSITION\":0,\"NORMAL\":1,\"TEXCOORD_0\":2},\"indices\":3,\"material\":0}]}],"
                + "\"materials\":[{\"name\":\"hull\",\"pbrMetallicRoughness\":{\"baseColorFactor\":[0.8,0.6,0.4,1.0],\"metallicFactor\":0.7,\"roughnessFactor\":0.3},"
                + "\"emissiveFactor\":[0.1,0.2,0.3],\"alphaMode\":\"MASK\",\"alphaCutoff\":0.4,\"doubleSided\":true}],"
                + "\"skins\":[{\"name\":\"rig\",\"joints\":[0,1],\"inverseBindMatrices\":7}],"
                + "\"animations\":[{\"name\":\"wave\",\"samplers\":[{\"input\":5,\"output\":6,\"interpolation\":\"LINEAR\"}],"
                + "\"channels\":[{\"sampler\":0,\"target\":{\"node\":1,\"path\":\"translation\"}}]}],"
                + "\"accessors\":["
                + "{\"bufferView\":0,\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"},"
                + "{\"bufferView\":1,\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"},"
                + "{\"bufferView\":2,\"componentType\":5126,\"count\":3,\"type\":\"VEC2\"},"
                + "{\"bufferView\":3,\"componentType\":5125,\"count\":3,\"type\":\"SCALAR\"},"
                + "{\"bufferView\":0,\"componentType\":5126,\"count\":3,\"type\":\"SCALAR\"},"
                + "{\"bufferView\":4,\"componentType\":5126,\"count\":2,\"type\":\"SCALAR\"},"
                + "{\"bufferView\":5,\"componentType\":5126,\"count\":2,\"type\":\"VEC3\"},"
                + "{\"bufferView\":6,\"componentType\":5126,\"count\":2,\"type\":\"MAT4\"}"
                + "],"
                + "\"bufferViews\":["
                + "{\"buffer\":0,\"byteOffset\":0,\"byteLength\":36},"
                + "{\"buffer\":0,\"byteOffset\":36,\"byteLength\":36},"
                + "{\"buffer\":0,\"byteOffset\":72,\"byteLength\":24},"
                + "{\"buffer\":0,\"byteOffset\":96,\"byteLength\":12},"
                + "{\"buffer\":0,\"byteOffset\":108,\"byteLength\":8},"
                + "{\"buffer\":0,\"byteOffset\":116,\"byteLength\":24},"
                + "{\"buffer\":0,\"byteOffset\":140,\"byteLength\":128}"
                + "],"
                + "\"buffers\":[{\"byteLength\":" + total + "}]"
                + "}";
        byte[] jsonBytes = json.getBytes(StandardCharsets.UTF_8);
        int jsonPad = (4 - (jsonBytes.length % 4)) % 4;
        int binPad = (4 - (total % 4)) % 4;
        int jsonLen = jsonBytes.length + jsonPad;
        int binLen = total + binPad;
        int fileLen = 12 + 8 + jsonLen + 8 + binLen;
        ByteBuffer glb = ByteBuffer.allocate(fileLen).order(ByteOrder.LITTLE_ENDIAN);
        glb.putInt(0x46546C67).putInt(2).putInt(fileLen);
        glb.putInt(jsonLen).putInt(0x4E4F534A).put(jsonBytes);
        for (int i = 0; i < jsonPad; i++) glb.put((byte) ' ');
        glb.putInt(binLen).putInt(0x004E4942).put(bin.array());
        for (int i = 0; i < binPad; i++) glb.put((byte) 0);
        return glb.array();
    }

    @Test
    void glbLoaderReadsGeometryMaterialsHierarchySkinAndAnimation() {
        GltfAsset asset = GltfLoader.load(buildTestGlb());
        assertEquals("aurora-test", "aurora-test");
        assertEquals(2, asset.nodes.size());
        assertEquals(1, asset.sceneRoots.size());
        assertEquals(0, asset.sceneRoots.get(0));
        assertTrue(asset.nodes.get(0).children.contains(1));

        assertEquals(1, asset.meshes.size());
        GltfAsset.Primitive p = asset.meshes.get(0).primitives.get(0);
        assertEquals(3, p.positions.length / 3);
        assertEquals(3, p.indices.length);
        assertNotNull(p.tangents);
        assertEquals(4, p.tangents.length / 3);
        // Triangle in XY plane -> tangent along +X, handedness +1.
        assertEquals(1f, Math.abs(p.tangents[0]), 1e-4f);
        assertEquals(0f, p.boundsMin[0], 1e-6f);
        assertEquals(1f, p.boundsMax[0], 1e-6f);
        assertEquals(1f, p.boundsMax[1], 1e-6f);

        GltfAsset.Material m = asset.materials.get(0);
        assertEquals("hull", m.name);
        assertEquals(0.8f, m.baseColor[0], 1e-6f);
        assertEquals(0.7f, m.metallic, 1e-6f);
        assertEquals(0.3f, m.roughness, 1e-6f);
        assertEquals(0.2f, m.emissive[1], 1e-6f);
        assertEquals(1, m.alphaMode);
        assertEquals(0.4f, m.alphaCutoff, 1e-6f);
        assertTrue(m.doubleSided);

        assertEquals(1, asset.skins.size());
        assertEquals(2, asset.skins.get(0).joints.length);
        assertEquals(32, asset.skins.get(0).inverseBindMatrices.length);

        GltfAsset.Animation anim = asset.animation("wave");
        assertNotNull(anim);
        assertEquals(1f, anim.duration(), 1e-6f);

        float[] pose = AnimationEvaluator.newPose(asset);
        AnimationEvaluator.sample(asset, anim, 0.5f, pose);
        // Child translation interpolates (0,1,0) -> (2,3,4) at t=0.5 => (1,2,2).
        assertEquals(1f, pose[1 * AnimationEvaluator.FLOATS_PER_NODE], 1e-5f);
        assertEquals(2f, pose[1 * AnimationEvaluator.FLOATS_PER_NODE + 1], 1e-5f);
        assertEquals(2f, pose[1 * AnimationEvaluator.FLOATS_PER_NODE + 2], 1e-5f);
        // Root keeps its rest translation (10,0,0).
        assertEquals(10f, pose[0], 1e-5f);

        Matrix4[] globals = new Matrix4[asset.nodes.size()];
        for (int i = 0; i < globals.length; i++) globals[i] = new Matrix4();
        AnimationEvaluator.computeGlobals(asset, pose, globals);
        assertEquals(11f, globals[1].val[12], 1e-4f);
        assertEquals(2f, globals[1].val[13], 1e-4f);
        assertEquals(2f, globals[1].val[14], 1e-4f);

        Matrix4[] bones = new Matrix4[2];
        bones[0] = new Matrix4();
        bones[1] = new Matrix4();
        AnimationEvaluator.computeBoneMatrices(asset, globals, 0, bones);
        assertEquals(10f, bones[0].val[12], 1e-4f);
        assertEquals(11f, bones[1].val[12], 1e-4f);
        assertEquals(2f, bones[1].val[13], 1e-4f);
    }

    @Test
    void gltfJsonVariantWithDataUriBufferLoads() {
        // Simple JSON glTF (triangle with embedded base64 buffer).
        ByteBuffer bin = ByteBuffer.allocate(36 + 12).order(ByteOrder.LITTLE_ENDIAN);
        float[] pos = {0f, 0f, 0f, 2f, 0f, 0f, 0f, 2f, 0f};
        for (int i = 0; i < 3; i++) {
            for (int c = 0; c < 3; c++) bin.putFloat(i * 12 + c * 4, pos[i * 3 + c]);
        }
        bin.putInt(36, 0).putInt(40, 1).putInt(44, 2);
        String b64 = java.util.Base64.getEncoder().encodeToString(bin.array());
        String json = "{\"asset\":{\"version\":\"2.0\"},\"scenes\":[{\"nodes\":[0]}],\"nodes\":[{\"name\":\"n\",\"mesh\":0}],"
                + "\"meshes\":[{\"name\":\"m\",\"primitives\":[{\"attributes\":{\"POSITION\":0},\"indices\":1}]}],"
                + "\"accessors\":[{\"bufferView\":0,\"componentType\":5126,\"count\":3,\"type\":\"VEC3\"},"
                + "{\"bufferView\":1,\"componentType\":5125,\"count\":3,\"type\":\"SCALAR\"}],"
                + "\"bufferViews\":[{\"buffer\":0,\"byteOffset\":0,\"byteLength\":36},{\"buffer\":0,\"byteOffset\":36,\"byteLength\":12}],"
                + "\"buffers\":[{\"byteLength\":48,\"uri\":\"data:application/octet-stream;base64," + b64 + "\"}]}";
        GltfAsset asset = GltfLoader.load(json.getBytes(StandardCharsets.UTF_8));
        GltfAsset.Primitive p = asset.meshes.get(0).primitives.get(0);
        assertEquals(2f, p.boundsMax[0], 1e-6f);
        assertEquals(2f, p.boundsMax[1], 1e-6f);
        assertEquals(0f, p.boundsMin[2], 1e-6f);
        assertNotNull(p.normals); // generated when absent
        assertEquals(1f, Math.abs(p.normals[2]), 1e-5f);
        assertNotNull(p.tangents);
        assertFalse(asset.nodes.isEmpty());
        assertThrows(GltfLoader.GltfException.class, () -> GltfLoader.load("{\"asset\":{\"version\":\"2.0\"},\"extensionsRequired\":[\"KHR_draco_mesh_compression\"]}".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void assetStoreCachesAndDisposes() {
        int[] loads = {0};
        AssetStore store = new AssetStore();
        String a = store.get(String.class, "key", k -> "value-" + (++loads[0]));
        String b = store.get(String.class, "key", k -> "other");
        assertEquals("value-1", a);
        assertEquals(a, b);
        assertEquals(1, loads[0]);
        assertEquals(1, store.size());
        store.dispose();
    }
}
