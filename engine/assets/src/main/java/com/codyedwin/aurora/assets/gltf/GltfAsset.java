package com.codyedwin.aurora.assets.gltf;

import java.util.ArrayList;
import java.util.List;

/**
 * In-memory representation of a glTF 2.0 asset (meshes with PBR metallic-roughness materials,
 * node hierarchy, skins and keyframe animations). Independent of OpenGL; loaded by
 * {@link GltfLoader} and uploaded by the renderer.
 */
public final class GltfAsset {
    public String name = "";
    public final List<Node> nodes = new ArrayList<>();
    public final List<Mesh> meshes = new ArrayList<>();
    public final List<Material> materials = new ArrayList<>();
    public final List<Texture> textures = new ArrayList<>();
    public final List<Image> images = new ArrayList<>();
    public final List<Sampler> samplers = new ArrayList<>();
    public final List<Skin> skins = new ArrayList<>();
    public final List<Animation> animations = new ArrayList<>();
    public final List<Integer> sceneRoots = new ArrayList<>();

    public static final class Node {
        public String name = "";
        public int mesh = -1;
        public int skin = -1;
        /** Rest pose TRS. */
        public float[] translation = {0f, 0f, 0f};
        public float[] rotation = {0f, 0f, 0f, 1f};
        public float[] scale = {1f, 1f, 1f};
        public final List<Integer> children = new ArrayList<>();
    }

    public static final class Mesh {
        public String name = "";
        public final List<Primitive> primitives = new ArrayList<>();
    }

    public static final class Primitive {
        /** 3 floats per vertex. */
        public float[] positions;
        /** 3 floats per vertex (generated flat normals when absent). */
        public float[] normals;
        /** 4 floats per vertex: xyz tangent + handedness w. */
        public float[] tangents;
        /** 2 floats per vertex. */
        public float[] uvs;
        /** 4 floats per vertex RGBA (optional, null when absent). */
        public float[] colors;
        /** 4 joints per vertex (optional, null when absent). */
        public int[] joints;
        /** 4 weights per vertex (optional, null when absent). */
        public float[] weights;
        public int[] indices;
        public int material = -1;
        public final float[] boundsMin = new float[3];
        public final float[] boundsMax = new float[3];
    }

    public static final class Material {
        public String name = "";
        public float[] baseColor = {1f, 1f, 1f, 1f};
        public int baseColorTexture = -1;
        public float metallic = 1f;
        public float roughness = 1f;
        public int metallicRoughnessTexture = -1;
        public int normalTexture = -1;
        public float normalScale = 1f;
        public int occlusionTexture = -1;
        public float occlusionStrength = 1f;
        public float[] emissive = {0f, 0f, 0f};
        public int emissiveTexture = -1;
        public float emissiveStrength = 1f;
        /** 0 = OPAQUE, 1 = MASK (alpha cutout), 2 = BLEND. */
        public int alphaMode = 0;
        public float alphaCutoff = 0.5f;
        public boolean doubleSided = false;
    }

    public static final class Texture {
        public String name = "";
        public int image = -1;
        public int sampler = -1;
        public int texCoord = 0;
    }

    public static final class Image {
        public String name = "";
        public String mimeType = "";
        public String uri = "";
        /** Encoded bytes (PNG/JPEG) when embedded in the glTF buffer or a data URI; may be null for external URIs. */
        public byte[] data;
    }

    public static final class Sampler {
        public int wrapS = 10497;
        public int wrapT = 10497;
        public int minFilter = 9987;
        public int magFilter = 9729;
    }

    public static final class Skin {
        public String name = "";
        public int[] joints = new int[0];
        /** 16 floats per joint, column-major. */
        public float[] inverseBindMatrices;
        public int skeleton = -1;
    }

    public static final class Animation {
        public String name = "";
        public final List<Channel> channels = new ArrayList<>();
        public final List<Sampler> samplers = new ArrayList<>();

        public static final class Channel {
            public int node;
            /** 0 = translation, 1 = rotation, 2 = scale. */
            public int path;
            public int sampler;
        }

        public static final class Sampler {
            public float[] times;
            public float[] values;
            /** Components per keyframe value (3, 4 or 1). */
            public int components;
            /** 0 = LINEAR, 1 = STEP, 2 = CUBICSPLINE. */
            public int interpolation;
        }

        public float duration() {
            float max = 0f;
            for (Sampler s : samplers) {
                if (s.times != null && s.times.length > 0) {
                    max = Math.max(max, s.times[s.times.length - 1]);
                }
            }
            return max;
        }
    }

    public Animation animation(String name) {
        for (Animation a : animations) {
            if (a.name.equals(name)) {
                return a;
            }
        }
        return null;
    }

    public Material material(String name) {
        for (Material m : materials) {
            if (m.name.equals(name)) {
                return m;
            }
        }
        return null;
    }

    public Mesh mesh(String name) {
        for (Mesh m : meshes) {
            if (m.name.equals(name)) {
                return m;
            }
        }
        return null;
    }

    public int materialIndex(String name) {
        for (int i = 0; i < materials.size(); i++) {
            if (materials.get(i).name.equals(name)) {
                return i;
            }
        }
        return -1;
    }
}
