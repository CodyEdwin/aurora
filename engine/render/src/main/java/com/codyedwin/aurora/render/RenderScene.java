package com.codyedwin.aurora.render;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;
import com.codyedwin.aurora.render.gl.GpuMesh;
import java.util.ArrayList;
import java.util.List;

/**
 * Per-frame scene description consumed by {@link Renderer}. Systems fill lists directly (no hidden
 * allocation for batches: static instances are packed into reusable float arrays).
 */
public final class RenderScene {
    public static final int MAX_POINT_LIGHTS = 24;
    public static final int MAX_SPOT_LIGHTS = 12;
    public static final int INSTANCE_FLOATS = 20; // mat4 + rgba tint

    public final Camera camera = new Camera();
    public final Environment environment = new Environment();

    public final List<StaticBatch> staticBatches = new ArrayList<>();
    public final List<FoliageBatch> foliageBatches = new ArrayList<>();
    public final List<SkinnedInstance> skinned = new ArrayList<>();
    public final List<TerrainDraw> terrain = new ArrayList<>();
    public final List<WaterDraw> water = new ArrayList<>();
    public final List<ParticleBatch> particleBatches = new ArrayList<>();
    public final List<PointLight> pointLights = new ArrayList<>();
    public final List<SpotLight> spotLights = new ArrayList<>();
    public final List<ForwardDraw> forwardDraws = new ArrayList<>();

    /** Light-weight per-frame bookkeeping: frame counter resets batch counts lazily. */
    private int frameStamp = -1;
    private int currentFrame;

    public static final class StaticBatch {
        public GpuModel model;
        public float[] data = new float[16 * INSTANCE_FLOATS];
        public int count;
        public int stamp;
        public boolean castShadows = true;

        public void add(Matrix4 m, float r, float g, float b, float a) {
            if ((count + 1) * INSTANCE_FLOATS > data.length) {
                data = java.util.Arrays.copyOf(data, data.length * 2);
            }
            System.arraycopy(m.val, 0, data, count * INSTANCE_FLOATS, 16);
            int o = count * INSTANCE_FLOATS + 16;
            data[o] = r;
            data[o + 1] = g;
            data[o + 2] = b;
            data[o + 3] = a;
            count++;
        }
    }

    public static final class FoliageBatch {
        public GpuMesh mesh;
        public GpuTextureRef texture;
        /** 12 floats per instance: base xyz + height, cos/sin/width/phase, tint rgba. */
        public float[] data = new float[64 * 12];
        public int count;
        public int stamp;
        /** Current instance capacity of {@link #mesh}; grown by the renderer on demand. */
        public int meshCapacity = 256;

        public void add(float x, float y, float z, float height, float cosYaw, float sinYaw, float width, float phase,
                        float r, float g, float b, float a) {
            if ((count + 1) * 12 > data.length) {
                data = java.util.Arrays.copyOf(data, data.length * 2);
            }
            int o = count * 12;
            data[o] = x;
            data[o + 1] = y;
            data[o + 2] = z;
            data[o + 3] = height;
            data[o + 4] = cosYaw;
            data[o + 5] = sinYaw;
            data[o + 6] = width;
            data[o + 7] = phase;
            data[o + 8] = r;
            data[o + 9] = g;
            data[o + 10] = b;
            data[o + 11] = a;
            count++;
        }
    }

    /** Marker wrapper so scenes can reference a texture handle without importing GL classes everywhere. */
    public static final class GpuTextureRef {
        public final int handle;

        public GpuTextureRef(int handle) {
            this.handle = handle;
        }
    }

    public static final class SkinnedInstance {
        public GpuModel model;
        public final Matrix4 transform = new Matrix4();
        /** 16 floats per bone (world * inverseBind), already posed by the CPU animation evaluator. */
        public float[] boneMatrices;
        public int boneCount;
        public float tintR = 1f;
        public float tintG = 1f;
        public float tintB = 1f;
        public float tintA = 1f;
        public float emissiveBoost = 0f; // hit flash etc. (currently informational)
    }

    public static final class TerrainDraw {
        public GpuMesh mesh;
        /** Chunk center (world) + conservative bounding radius for frustum/shadow culling. */
        public float centerX, centerY, centerZ;
        public float radius = 75f;
    }

    public static final class WaterDraw {
        public Matrix4 transform = new Matrix4();
        public float deepR = 0.01f;
        public float deepG = 0.06f;
        public float deepB = 0.08f;
        public float absorption = 0.35f;
        public float waveStrength = 0.35f;
    }

    public static final class ParticleBatch {
        public float[] data = new float[64 * 12];
        public int count;
        public boolean additive;
        public int stamp;
        public float softDistance = 1.2f;

        public void add(float x, float y, float z, float size, float r, float g, float b, float a,
                        float stretch, float shape, float rotation, float noise) {
            if ((count + 1) * 12 > data.length) {
                data = java.util.Arrays.copyOf(data, data.length * 2);
            }
            int o = count * 12;
            data[o] = x;
            data[o + 1] = y;
            data[o + 2] = z;
            data[o + 3] = size;
            data[o + 4] = r;
            data[o + 5] = g;
            data[o + 6] = b;
            data[o + 7] = a;
            data[o + 8] = stretch;
            data[o + 9] = shape;
            data[o + 10] = rotation;
            data[o + 11] = noise;
            count++;
        }

        public void add(float x, float y, float z, float size, float r, float g, float b, float a) {
            add(x, y, z, size, r, g, b, a, 1f, 0f, 0f, 0f);
        }
    }

    public static final class ForwardDraw {
        public GpuModel model;
        public final Matrix4 transform = new Matrix4();
        public final Vector3 localLightPos = new Vector3(0f, -100f, 0f);
        public float localLightR;
        public float localLightG;
        public float localLightB;
    }

    /** Lightweight point light descriptor (pooled by systems). */
    public static final class PointLight {
        public final Vector3 position = new Vector3();
        public float r = 1f;
        public float g = 1f;
        public float b = 1f;
        public float intensity = 1f;
        public float range = 12f;

        public PointLight set(float x, float y, float z, float r, float g, float b, float intensity, float range) {
            position.set(x, y, z);
            this.r = r;
            this.g = g;
            this.b = b;
            this.intensity = intensity;
            this.range = range;
            return this;
        }
    }

    /** Lightweight spot light descriptor. */
    public static final class SpotLight {
        public final Vector3 position = new Vector3();
        public final Vector3 direction = new Vector3(0f, -1f, 0f);
        public float r = 1f;
        public float g = 1f;
        public float b = 1f;
        public float intensity = 1f;
        public float range = 20f;
        public float innerDeg = 18f;
        public float outerDeg = 32f;

        public SpotLight set(float px, float py, float pz, float dx, float dy, float dz, float r, float g, float b, float intensity, float range, float innerDeg, float outerDeg) {
            position.set(px, py, pz);
            direction.set(dx, dy, dz).nor();
            this.r = r;
            this.g = g;
            this.b = b;
            this.intensity = intensity;
            this.range = range;
            this.innerDeg = innerDeg;
            this.outerDeg = outerDeg;
            return this;
        }
    }

    /** Clears all per-frame content. Call before building the frame's scene. */
    public void beginFrame() {
        currentFrame++;
        pointLights.clear();
        spotLights.clear();
        terrain.clear();
        skinned.clear();
        water.clear();
        forwardDraws.clear();
        environment.update(0f);
    }

    /** Adds one model instance to this frame's static batch for the model. */
    public StaticBatch draw(GpuModel model, Matrix4 transform, float r, float g, float b, float a) {
        StaticBatch batch = null;
        for (StaticBatch candidate : staticBatches) {
            if (candidate.model == model) {
                batch = candidate;
                break;
            }
        }
        if (batch == null) {
            batch = new StaticBatch();
            batch.model = model;
            staticBatches.add(batch);
        } else if (batch.stamp != currentFrame) {
            batch.count = 0;
        }
        batch.stamp = currentFrame;
        batch.add(transform, r, g, b, a);
        return batch;
    }

    public StaticBatch draw(GpuModel model, Matrix4 transform) {
        return draw(model, transform, 1f, 1f, 1f, 1f);
    }

    public FoliageBatch foliage(GpuMesh mesh, GpuTextureRef texture) {
        for (FoliageBatch b : foliageBatches) {
            if (b.mesh == mesh && b.texture == texture) {
                if (b.stamp != currentFrame) {
                    b.count = 0;
                }
                b.stamp = currentFrame;
                return b;
            }
        }
        FoliageBatch b = new FoliageBatch();
        b.mesh = mesh;
        b.texture = texture;
        b.stamp = currentFrame;
        foliageBatches.add(b);
        return b;
    }

    public ParticleBatch particles(boolean additive) {
        for (ParticleBatch b : particleBatches) {
            if (b.additive == additive) {
                if (b.stamp != currentFrame) {
                    b.count = 0;
                }
                b.stamp = currentFrame;
                return b;
            }
        }
        ParticleBatch b = new ParticleBatch();
        b.additive = additive;
        b.stamp = currentFrame;
        particleBatches.add(b);
        return b;
    }

    public SkinnedInstance skinned(GpuModel model) {
        SkinnedInstance s = new SkinnedInstance();
        s.model = model;
        skinned.add(s);
        return s;
    }

    public ForwardDraw forward(GpuModel model, Matrix4 transform) {
        ForwardDraw f = new ForwardDraw();
        f.model = model;
        f.transform.set(transform);
        forwardDraws.add(f);
        return f;
    }

    public void endFrameCleanup() {
        // Remove batches that were not touched this frame (e.g. streaming models out of range).
        staticBatches.removeIf(b -> b.stamp != currentFrame);
        foliageBatches.removeIf(b -> b.stamp != currentFrame);
        particleBatches.removeIf(b -> b.stamp != currentFrame);
    }
}
