package com.codyedwin.aurora.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.Vector4;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.Disposable;
import com.codyedwin.aurora.core.math.Frustum;
import com.codyedwin.aurora.render.gl.FullScreenTriangle;
import com.codyedwin.aurora.render.gl.Gl;
import com.codyedwin.aurora.render.gl.GlCapabilities;
import com.codyedwin.aurora.render.gl.GpuFramebuffer;
import com.codyedwin.aurora.render.gl.GpuMesh;
import com.codyedwin.aurora.render.gl.GpuTexture;
import com.codyedwin.aurora.render.gl.RenderState;
import com.codyedwin.aurora.render.gl.VertexLayout;
import com.codyedwin.aurora.render.shader.ShaderLibrary;
import java.nio.IntBuffer;

/**
 * Aurora Engine deferred HDR renderer (GLES 3.0-safe GL30 subset).
 *
 * <p>Pass order: cascaded shadow maps -> G-buffer (3xRGBA16F MRT + depth) -> SSAO (+bilateral blur)
 * -> deferred PBR lighting (sun+CSM, 24 point / 12 spot lights, IBL, AO, fog, sky) -> forward
 * transparents (water, particles, viewmodel) -> bloom mip chain -> GPU auto exposure -> sun shafts
 * -> ACES composite + grade -> FXAA. IBL cubemaps are prefiltered from the analytic sky whenever
 * the sun moves.
 */
public final class Renderer implements Disposable {
    private static final float[] IDENTITY_AND_WHITE = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 1, 1, 1, 1};
    private static final int GL_TEXTURE_2D_ARRAY = 0x8C1A;
    private static final int GL_TEXTURE_COMPARE_MODE = 0x884C;
    private static final int GL_TEXTURE_COMPARE_FUNC = 0x884D;
    private static final int GL_COMPARE_REF_TO_TEXTURE = 0x884E;
    private static final int GL_DEPTH_ATTACHMENT = 0x8D00;
    private static final int GL_HALF_FLOAT = 0x140B;
    private static final int GL_DEPTH_COMPONENT24 = 0x81A6;

    private final ShaderLibrary shaders;
    private final FullScreenTriangle fsTriangle;
    private final GlCapabilities caps;
    private final RenderStats stats = new RenderStats();
    private final MaterialLibrary materialLibrary = new MaterialLibrary();
    private QualitySettings quality;

    private int backWidth;
    private int backHeight;
    private int width;
    private int height;

    // Screen-sized targets.
    private GpuFramebuffer gbuffer;
    private GpuFramebuffer hdrOpaque;
    private GpuFramebuffer hdrScene;
    private GpuFramebuffer ssaoFbo;
    private GpuFramebuffer ssaoBlurFbo;
    private GpuFramebuffer shaftsFbo;
    private GpuFramebuffer ldrFbo;
    private GpuFramebuffer lumFbo;
    private GpuFramebuffer[] exposureFbo = new GpuFramebuffer[2];
    private GpuFramebuffer[] bloomDown = new GpuFramebuffer[6];
    private GpuFramebuffer[] bloomUp = new GpuFramebuffer[6];
    private final Matrix4[] bloomUps = new Matrix4[6];
    // Transparent pass target: hdrScene color + shared gbuffer depth texture (raw FBO).
    private int transparentFbo;
    private GpuFramebuffer dummy1x1;
    private GpuFramebuffer dummyCubeTarget;
    private GpuTexture whiteTex;

    // Shadow maps.
    private int shadowFbo;
    private int shadowResolution;
    private int shadowLayers;
    private GpuTexture shadowArray;
    private final Matrix4[] cascadeMatrices = {new Matrix4(), new Matrix4(), new Matrix4(), new Matrix4()};
    private final float[] cascadeSplits = new float[4];

    // Environment (IBL).
    private int cubeFbo;
    private int envSkyCube;
    private int envPrefilterCube;
    private int envIrradCube;
    private GpuFramebuffer brdfFbo;
    private float envLastElevation = Float.NaN;
    private float envLastAzimuth = Float.NaN;
    private boolean envLastSpace;
    private boolean envDirty = true;
    private int envBuiltSkySize = -1;
    private int envBuiltPrefilterLevels = -1;
    private int envBuiltBrdfSize = -1;
    private static final int ENV_IRRADIANCE_SIZE = 16;

    // Dynamic resolution: when &gt; 0 overrides quality.renderScale (governor-driven); -1 = preset base.
    private float renderScaleOverride = -1f;

    // Shared meshes.
    private GpuMesh waterQuad;
    private int waterCapacity = 8;
    private final float[] waterData = new float[8 * 20];
    private GpuMesh particleQuad;
    private int particleCapacity = 256;

    private int exposureIndex;
    private boolean firstExposureFrame = true;
    private float lastSunScreenX;
    private float lastSunScreenY;
    private boolean sunOnScreen;
    private float hazeTime;
    private int lastWidth = -1;
    private int lastHeight = -1;

    // Scratch.
    private final Frustum frustum = new Frustum();
    private final Vector3 tmpA = new Vector3();
    private final Vector3 tmpB = new Vector3();
    private final Vector3 tmpC = new Vector3();
    private final Vector4 sunClip = new Vector4();
    private final Vector3[] corners = new Vector3[8];
    private final Matrix4 tmpMat = new Matrix4();
    private final Matrix4 tmpMat2 = new Matrix4();
    private final float[] tmpFloats = new float[24 * 4];
    private final float[] tmpFloats2 = new float[12 * 4];
    private final float[] tmpFloats3 = new float[12 * 4];
    private final float[] tmpPointColors = new float[24 * 4];
    private final float[] cascadeFloatArray = new float[4 * 16];

    public Renderer(int backWidth, int backHeight, QualitySettings quality) {
        for (int i = 0; i < 8; i++) {
            corners[i] = new Vector3();
        }
        Gl.gl();
        // Shaders share uniform blocks (sky/fog/shadow) but not every program uses every uniform.
        ShaderProgram.pedantic = false;
        caps = GlCapabilities.probe();
        shaders = new ShaderLibrary(ShaderLibrary.detectMode());
        fsTriangle = new FullScreenTriangle();
        this.quality = quality.copy();
        this.backWidth = backWidth;
        this.backHeight = backHeight;
        whiteTex = GpuTexture.color(1, 1, GpuTexture.Format.RGBA8, GL20.GL_NEAREST, GL20.GL_CLAMP_TO_EDGE, false, new byte[] {(byte) 255, (byte) 255, (byte) 255, (byte) 255});
        createSharedGeometry();
        createEnvironmentTargets();
        createTargetsForQuality();
        applyRenderSize();
    }

    public GlCapabilities caps() {
        return caps;
    }

    public RenderStats stats() {
        return stats;
    }

    public ShaderLibrary shaders() {
        return shaders;
    }

    public MaterialLibrary materialLibrary() {
        return materialLibrary;
    }

    public QualitySettings quality() {
        return quality;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    private GpuTexture.Format hdrFormat() {
        return caps.rgba16fRenderable ? GpuTexture.Format.RGBA16F : GpuTexture.Format.RGBA8;
    }

    // ------------------------------------------------------------------ setup

    private void createSharedGeometry() {
        waterQuad = new GpuMesh(VertexLayout.builder().add(0, 3).build(),
                new float[] {-0.5f, 0, -0.5f, 0.5f, 0, -0.5f, 0.5f, 0, 0.5f, -0.5f, 0, 0.5f},
                new int[] {0, 1, 2, 0, 2, 3}, 4);
        waterQuad.setInstances(GpuModel.INSTANCE_LAYOUT, new float[waterCapacity * 20], waterCapacity);
        particleQuad = new GpuMesh(VertexLayout.builder().add(0, 3).add(1, 2).build(),
                new float[] {-0.5f, -0.5f, 0, 0, 0, 0.5f, -0.5f, 0, 1, 0, 0.5f, 0.5f, 0, 1, 1, -0.5f, 0.5f, 0, 0, 1},
                new int[] {0, 1, 2, 0, 2, 3}, 4);
        particleQuad.setInstances(VertexLayout.builder().add(4, 4).add(5, 4).add(6, 4).build(), new float[particleCapacity * 12], particleCapacity);
    }

    /**
     * Allocates the IBL cubemaps and BRDF LUT from the current quality settings and bakes the LUT
     * once. Called at startup and whenever quality changes the bake sizes.
     */
    private void createEnvironmentTargets() {
        GL30 gl = Gl.gl();
        int skySize = Math.max(16, quality.envSkySize);
        int levels = Math.max(2, Math.min(6, quality.envPrefilterLevels));
        int brdf = Math.max(16, quality.brdfSize);
        envSkyCube = createCubeTexture(skySize, 1, true);
        envPrefilterCube = createCubeTexture(skySize, levels, false);
        envIrradCube = createCubeTexture(ENV_IRRADIANCE_SIZE, 1, false);
        if (cubeFbo == 0) {
            cubeFbo = gl.glGenFramebuffer();
        }
        brdfFbo = new GpuFramebuffer(brdf, brdf, new GpuTexture.Format[] {GpuTexture.Format.RGBA16F}, false, false, GL20.GL_LINEAR);
        envBuiltSkySize = skySize;
        envBuiltPrefilterLevels = levels;
        envBuiltBrdfSize = brdf;
        // One-time BRDF LUT generation.
        brdfFbo.bind();
        RenderState.depthTest(false);
        ShaderProgram brdfProg = shaders.program("fullscreen.vert", "env_brdf.frag");
        brdfProg.bind();
        fsTriangle.draw();
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }

    /** Releases the quality-sized IBL targets (the shared cube FBO handle is kept). */
    private void disposeEnvironmentTargets() {
        GL30 gl = Gl.gl();
        if (envSkyCube != 0) {
            gl.glDeleteTexture(envSkyCube);
            envSkyCube = 0;
        }
        if (envPrefilterCube != 0) {
            gl.glDeleteTexture(envPrefilterCube);
            envPrefilterCube = 0;
        }
        if (envIrradCube != 0) {
            gl.glDeleteTexture(envIrradCube);
            envIrradCube = 0;
        }
        if (brdfFbo != null) {
            brdfFbo.dispose();
            brdfFbo = null;
        }
        envBuiltSkySize = -1;
        envBuiltPrefilterLevels = -1;
        envBuiltBrdfSize = -1;
    }

    private int createCubeTexture(int size, int levels, boolean mipChain) {
        GL30 gl = Gl.gl();
        int handle = gl.glGenTexture();
        gl.glBindTexture(GL30.GL_TEXTURE_CUBE_MAP, handle);
        int maxLevel = mipChain ? 6 : levels;
        for (int face = 0; face < 6; face++) {
            for (int level = 0; level < maxLevel; level++) {
                int s = Math.max(1, size >> level);
                gl.glTexImage2D(GL30.GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, level, hdrFormat().internalFormat, s, s, 0, GL20.GL_RGBA, GL_HALF_FLOAT, (java.nio.Buffer) null);
            }
        }
        gl.glTexParameteri(GL30.GL_TEXTURE_CUBE_MAP, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR_MIPMAP_LINEAR);
        gl.glTexParameteri(GL30.GL_TEXTURE_CUBE_MAP, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
        gl.glTexParameteri(GL30.GL_TEXTURE_CUBE_MAP, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
        gl.glTexParameteri(GL30.GL_TEXTURE_CUBE_MAP, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
        gl.glTexParameteri(GL30.GL_TEXTURE_CUBE_MAP, 0x8072 /* GL_TEXTURE_WRAP_R */, GL20.GL_CLAMP_TO_EDGE);
        gl.glBindTexture(GL30.GL_TEXTURE_CUBE_MAP, 0);
        return handle;
    }

    private void createTargetsForQuality() {
        // Shadow map array.
        int layers = Math.max(1, Math.min(4, quality.shadowCascades));
        int res = Math.max(256, quality.shadowResolution);
        if (shadowArray != null && (layers != shadowLayers || res != shadowResolution)) {
            disposeShadowTargets();
        }
        if (shadowArray == null) {
            GL30 gl = Gl.gl();
            shadowResolution = res;
            shadowLayers = layers;
            shadowArray = GpuTexture.target(1, 1, GpuTexture.Format.RGBA8, GL20.GL_NEAREST); // placeholder to reuse dispose; replaced below
            shadowArray.dispose();
            int handle = gl.glGenTexture();
            gl.glBindTexture(GL_TEXTURE_2D_ARRAY, handle);
            gl.glTexImage3D(GL_TEXTURE_2D_ARRAY, 0, GL_DEPTH_COMPONENT24, shadowResolution, shadowResolution, shadowLayers, 0, GL20.GL_DEPTH_COMPONENT, GL20.GL_UNSIGNED_INT, (java.nio.Buffer) null);
            gl.glTexParameteri(GL_TEXTURE_2D_ARRAY, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR);
            gl.glTexParameteri(GL_TEXTURE_2D_ARRAY, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
            gl.glTexParameteri(GL_TEXTURE_2D_ARRAY, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
            gl.glTexParameteri(GL_TEXTURE_2D_ARRAY, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
            gl.glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE);
            gl.glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_COMPARE_FUNC, GL20.GL_LEQUAL);
            gl.glBindTexture(GL_TEXTURE_2D_ARRAY, 0);
            shadowFbo = gl.glGenFramebuffer();
            gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, shadowFbo);
            IntBuffer none = Gl.ints(new int[] {GL20.GL_NONE});
            gl.glDrawBuffers(1, none);
            gl.glReadBuffer(GL20.GL_NONE);
            gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            // Store the raw handle in a thin GpuTexture wrapper is not possible (fields private); keep handle separately.
            shadowArrayHandle = handle;
        }
    }

    private int shadowArrayHandle = 0;

    private void disposeShadowTargets() {
        GL30 gl = Gl.gl();
        if (shadowArrayHandle != 0) {
            gl.glDeleteTexture(shadowArrayHandle);
            shadowArrayHandle = 0;
        }
        if (shadowFbo != 0) {
            gl.glDeleteFramebuffer(shadowFbo);
            shadowFbo = 0;
        }
        if (shadowArray != null) {
            shadowArray = null;
        }
    }

    /** Changes the active quality settings; reallocates targets when sizes change. */
    public void setQuality(QualitySettings newQuality) {
        this.quality = newQuality.copy();
        this.renderScaleOverride = -1f;
        createTargetsForQuality();
        int skySize = Math.max(16, quality.envSkySize);
        int levels = Math.max(2, Math.min(6, quality.envPrefilterLevels));
        int brdf = Math.max(16, quality.brdfSize);
        if (skySize != envBuiltSkySize || levels != envBuiltPrefilterLevels || brdf != envBuiltBrdfSize) {
            disposeEnvironmentTargets();
            createEnvironmentTargets();
        }
        envDirty = true;
        applyRenderSize();
    }

    /** Called on window/backbuffer resize. */
    public void resize(int backWidth, int backHeight) {
        this.backWidth = Math.max(1, backWidth);
        this.backHeight = Math.max(1, backHeight);
        applyRenderSize();
    }

    /**
     * Sets the adaptive render scale (0.25..1.0). This is a cheap dynamic-resolution control: only
     * the screen-sized targets are reallocated and only when the rounded pixel size changes. The
     * scale never exceeds the active quality preset's base {@link QualitySettings#renderScale}.
     */
    public void setRenderScale(float scale) {
        float s = Math.max(0.25f, Math.min(1f, scale));
        float before = effectiveRenderScale();
        renderScaleOverride = s;
        if (Math.abs(effectiveRenderScale() - before) > 0.002f) {
            applyRenderSize();
        }
    }

    /** Current effective render scale (governor override if active, else the preset base). */
    public float renderScale() {
        return effectiveRenderScale();
    }

    private float effectiveRenderScale() {
        float base = Math.max(0.25f, Math.min(1f, quality.renderScale));
        return renderScaleOverride > 0f ? Math.min(renderScaleOverride, base) : base;
    }

    private void applyRenderSize() {
        int w = Math.max(160, Math.round(backWidth * effectiveRenderScale()));
        int h = Math.max(90, Math.round(backHeight * effectiveRenderScale()));
        if (w != width || h != height || gbuffer == null) {
            width = w;
            height = h;
            rebuildScreenTargets();
        }
    }

    private void rebuildScreenTargets() {
        disposeScreenTargets();
        GpuTexture.Format hdr = hdrFormat();
        GpuTexture.Format[] gbufFormats = {hdr, hdr, hdr};
        gbuffer = new GpuFramebuffer(width, height, gbufFormats, true, false, GL20.GL_NEAREST);
        hdrOpaque = new GpuFramebuffer(width, height, new GpuTexture.Format[] {hdr}, false, false, GL20.GL_LINEAR);
        hdrScene = new GpuFramebuffer(width, height, new GpuTexture.Format[] {hdr}, false, false, GL20.GL_LINEAR);
        ssaoFbo = new GpuFramebuffer(Math.max(1, width / 2), Math.max(1, height / 2), new GpuTexture.Format[] {GpuTexture.Format.RGBA8}, false, false, GL20.GL_LINEAR);
        ssaoBlurFbo = new GpuFramebuffer(Math.max(1, width / 2), Math.max(1, height / 2), new GpuTexture.Format[] {GpuTexture.Format.RGBA8}, false, false, GL20.GL_LINEAR);
        shaftsFbo = new GpuFramebuffer(Math.max(1, width / 2), Math.max(1, height / 2), new GpuTexture.Format[] {hdr}, false, false, GL20.GL_LINEAR);
        ldrFbo = new GpuFramebuffer(width, height, new GpuTexture.Format[] {GpuTexture.Format.RGBA8}, false, false, GL20.GL_LINEAR);
        lumFbo = new GpuFramebuffer(64, 64, new GpuTexture.Format[] {hdr}, false, false, GL20.GL_LINEAR);
        exposureFbo[0] = new GpuFramebuffer(1, 1, new GpuTexture.Format[] {hdr}, false, false, GL20.GL_NEAREST);
        exposureFbo[1] = new GpuFramebuffer(1, 1, new GpuTexture.Format[] {hdr}, false, false, GL20.GL_NEAREST);
        dummy1x1 = new GpuFramebuffer(1, 1, new GpuTexture.Format[] {hdr}, false, false, GL20.GL_NEAREST);
        dummy1x1.bind();
        Gdx.gl.glClearColor(0f, 0f, 0f, 0f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        // Bloom chain.
        int bw = Math.max(1, width / 2);
        int bh = Math.max(1, height / 2);
        for (int i = 0; i < 6; i++) {
            bloomDown[i] = new GpuFramebuffer(bw, bh, new GpuTexture.Format[] {hdr}, false, false, GL20.GL_LINEAR);
            bloomUp[i] = new GpuFramebuffer(bw, bh, new GpuTexture.Format[] {hdr}, false, false, GL20.GL_LINEAR);
            bw = Math.max(1, bw / 2);
            bh = Math.max(1, bh / 2);
        }
        // Transparent FBO sharing the G-buffer depth texture.
        GL30 gl = Gl.gl();
        if (transparentFbo == 0) {
            transparentFbo = gl.glGenFramebuffer();
        }
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, transparentFbo);
        gl.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL20.GL_TEXTURE_2D, hdrScene.color(0).handle(), 0);
        gl.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL20.GL_TEXTURE_2D, gbuffer.depthTexture().handle(), 0);
        IntBuffer one = Gl.ints(new int[] {GL30.GL_COLOR_ATTACHMENT0});
        gl.glDrawBuffers(1, one);
        int status = gl.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Transparent framebuffer incomplete: 0x" + Integer.toHexString(status));
        }
        firstExposureFrame = true;
        exposureIndex = 0;
    }

    private void disposeScreenTargets() {
        GpuFramebuffer[] all = new GpuFramebuffer[2 + 12 + 4 + 2 + 8];
        // Explicit list to avoid missing any target.
        for (GpuFramebuffer f : new GpuFramebuffer[] {gbuffer, hdrOpaque, hdrScene, ssaoFbo, ssaoBlurFbo, shaftsFbo, ldrFbo, lumFbo, exposureFbo[0], exposureFbo[1], dummy1x1}) {
            if (f != null) f.dispose();
        }
        for (int i = 0; i < 6; i++) {
            if (bloomDown[i] != null) bloomDown[i].dispose();
            if (bloomUp[i] != null) bloomUp[i].dispose();
            bloomDown[i] = null;
            bloomUp[i] = null;
        }
        exposureFbo[0] = null;
        exposureFbo[1] = null;
    }

    // ------------------------------------------------------------------ frame

    public void render(RenderScene scene, float dt) {
        stats.beginFrame();
        Environment env = scene.environment;
        env.update(dt);
        Camera cam = scene.camera;
        cam.aspect = width / (float) height;
        cam.update();
        frustum.set(cam.viewProj);
        // Per-pass CPU timings (nanoTime around issue of each pass) feed RenderStats for Android profiling.
        long t = System.nanoTime();
        updateEnvironmentIfNeeded(env);
        stats.pass("env", (System.nanoTime() - t) * 1e-6f);
        t = System.nanoTime();
        shadowPass(scene, env);
        stats.pass("shadow", (System.nanoTime() - t) * 1e-6f);
        t = System.nanoTime();
        gbufferPass(scene);
        stats.pass("gbuffer", (System.nanoTime() - t) * 1e-6f);
        t = System.nanoTime();
        ssaoPass(scene);
        stats.pass("ssao", (System.nanoTime() - t) * 1e-6f);
        t = System.nanoTime();
        lightingPass(scene, env);
        stats.pass("lighting", (System.nanoTime() - t) * 1e-6f);
        t = System.nanoTime();
        transparentPass(scene, env, dt);
        stats.pass("transparent", (System.nanoTime() - t) * 1e-6f);
        t = System.nanoTime();
        postPass(scene, env, dt);
        stats.pass("post", (System.nanoTime() - t) * 1e-6f);
        stats.setLightCount(Math.min(scene.pointLights.size(), quality.maxPointLights) + Math.min(scene.spotLights.size(), quality.maxSpotLights) + 1);
        scene.endFrameCleanup();
    }

    // ------------------------------------------------------------------ environment (IBL)

    private void updateEnvironmentIfNeeded(Environment env) {
        boolean changed = envLastElevation != env.sunElevationDeg || envLastAzimuth != env.sunAzimuthDeg || envLastSpace != env.space || envDirty;
        if (!changed) {
            return;
        }
        envLastElevation = env.sunElevationDeg;
        envLastAzimuth = env.sunAzimuthDeg;
        envLastSpace = env.space;
        envDirty = false;
        GL30 gl = Gl.gl();
        RenderState.depthTest(false);
        // 1) Render the analytic sky into the environment cubemap.
        ShaderProgram sky = shaders.program("fullscreen.vert", "env_sky.frag");
        sky.bind();
        bindSkyUniforms(sky, env);
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, cubeFbo);
        int skySize = envBuiltSkySize;
        int levels = envBuiltPrefilterLevels;
        for (int face = 0; face < 6; face++) {
            gl.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL30.GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, envSkyCube, 0);
            gl.glViewport(0, 0, skySize, skySize);
            bindCubeFaceBasis(sky, face);
            fsTriangle.draw();
        }
        gl.glBindTexture(GL30.GL_TEXTURE_CUBE_MAP, envSkyCube);
        gl.glGenerateMipmap(GL30.GL_TEXTURE_CUBE_MAP);
        // 2) Irradiance convolution.
        ShaderProgram irr = shaders.program("fullscreen.vert", "env_irradiance.frag");
        irr.bind();
        gl.glActiveTexture(GL20.GL_TEXTURE0);
        gl.glBindTexture(GL30.GL_TEXTURE_CUBE_MAP, envSkyCube);
        irr.setUniformi("uEnv", 0);
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, cubeFbo);
        for (int face = 0; face < 6; face++) {
            gl.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL30.GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, envIrradCube, 0);
            gl.glViewport(0, 0, ENV_IRRADIANCE_SIZE, ENV_IRRADIANCE_SIZE);
            bindCubeFaceBasis(irr, face);
            fsTriangle.draw();
        }
        // 3) Prefiltered specular chain.
        ShaderProgram pre = shaders.program("fullscreen.vert", "env_prefilter.frag");
        pre.bind();
        gl.glActiveTexture(GL20.GL_TEXTURE0);
        gl.glBindTexture(GL30.GL_TEXTURE_CUBE_MAP, envSkyCube);
        pre.setUniformi("uEnv", 0);
        pre.setUniformf("uEnvMaxMip", levels - 1f);
        pre.setUniformi("uPrefilterSamples", Math.max(4, Math.min(64, quality.envPrefilterSamples)));
        for (int mip = 0; mip < levels; mip++) {
            float roughness = mip / (float) (levels - 1);
            int size = Math.max(1, skySize >> mip);
            pre.setUniformf("uRoughness", roughness);
            gl.glViewport(0, 0, size, size);
            for (int face = 0; face < 6; face++) {
                gl.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL30.GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, envPrefilterCube, mip);
                bindCubeFaceBasis(pre, face);
                fsTriangle.draw();
            }
        }
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        gl.glBindTexture(GL30.GL_TEXTURE_CUBE_MAP, 0);
    }

    private static void bindCubeFaceBasis(ShaderProgram p, int face) {
        float[] f;
        float[] r;
        float[] u;
        switch (face) {
            case 0 -> { f = new float[] {1, 0, 0}; r = new float[] {0, 0, -1}; u = new float[] {0, -1, 0}; }
            case 1 -> { f = new float[] {-1, 0, 0}; r = new float[] {0, 0, 1}; u = new float[] {0, -1, 0}; }
            case 2 -> { f = new float[] {0, 1, 0}; r = new float[] {1, 0, 0}; u = new float[] {0, 0, 1}; }
            case 3 -> { f = new float[] {0, -1, 0}; r = new float[] {1, 0, 0}; u = new float[] {0, 0, -1}; }
            case 4 -> { f = new float[] {0, 0, 1}; r = new float[] {1, 0, 0}; u = new float[] {0, -1, 0}; }
            default -> { f = new float[] {0, 0, -1}; r = new float[] {-1, 0, 0}; u = new float[] {0, -1, 0}; }
        }
        p.setUniformf("uEnvForward", f[0], f[1], f[2]);
        p.setUniformf("uEnvRight", r[0], r[1], r[2]);
        p.setUniformf("uEnvUp", u[0], u[1], u[2]);
    }

    private void bindSkyUniforms(ShaderProgram p, Environment env) {
        p.setUniformf("uSunDir", env.sunDir);
        p.setUniformf("uSunDiscColor", env.sunDiscColor);
        p.setUniformf("uZenithColor", env.zenithColor);
        p.setUniformf("uHorizonColor", env.horizonColor);
        p.setUniformf("uGroundColor", env.groundColor);
        p.setUniformf("uSunsetColor", env.sunsetColor);
        p.setUniformf("uCloudLitColor", env.cloudLitColor);
        p.setUniformf("uCloudShadowColor", env.cloudShadowColor);
        p.setUniformf("uCloudCoverage", env.cloudCoverage);
        p.setUniformf("uCloudOpacity", env.clouds && !env.space ? env.cloudOpacity : 0f);
        p.setUniformf("uCloudTime", env.cloudTime);
        p.setUniformf("uStarIntensity", env.starIntensity);
        p.setUniformf("uLowCostSky", quality.lowCostSky ? 1f : 0f);
        // Galaxy band orientation (tilted great circle).
        p.setUniformf("uGalaxyNormal", 0.32f, 0.86f, 0.39f);
        boolean bodies = env.skyBodies && !env.space;
        p.setUniformf("uGasGiantDir", env.gasGiantDir);
        setGasGiantBasis(p, env);
        p.setUniformf("uGasGiantLight", tmpA.set(env.sunDir).dot(tmpB.set(-1, 0, 0)), 0f, 0f); // overwritten below
        // Compute gas giant local light direction.
        Vector3 up = gasUp.set(0f, 1f, 0f);
        Vector3 right = gasRight.set(gasUp).crs(env.gasGiantDir).nor();
        Vector3 localUp = gasLocalUp.set(right).crs(env.gasGiantDir).nor();
        // Keep the basis right-handed: right = up x dir, localUp = dir x right? Recompute consistently with shader usage.
        Vector3 ggRight = gasRight.set(new Vector3(0f, 1f, 0f)).crs(env.gasGiantDir).nor();
        Vector3 ggUp = gasLocalUp.set(env.gasGiantDir).crs(ggRight).nor();
        p.setUniformf("uGasGiantRight", ggRight);
        p.setUniformf("uGasGiantUp", ggUp);
        p.setUniformf("uGasGiantLight", env.sunDir.dot(ggRight), env.sunDir.dot(ggUp), -env.sunDir.dot(env.gasGiantDir));
        p.setUniformf("uGasGiantRadius", bodies ? env.gasGiantRadius : 0f);
        float day = env.dayFactor;
        float invSun = 1f / Math.max(env.sunIntensity, 0.001f);
        float sr = env.sunDiscColor.x * invSun, sg = env.sunDiscColor.y * invSun, sb = env.sunDiscColor.z * invSun;
        p.setUniformf("uGasGiantColorA", 0.92f * sr * (0.35f + 0.65f * day), 0.66f * sg * (0.35f + 0.65f * day), 0.46f * sb * (0.35f + 0.65f * day));
        p.setUniformf("uGasGiantColorB", 0.5f * sr * (0.35f + 0.65f * day), 0.3f * sg * (0.35f + 0.65f * day), 0.24f * sb * (0.35f + 0.65f * day));
        // Ring plane normal: tilted so the rings arc diagonally across the sky.
        Vector3 ringNormal = gasRingNormal.set(ggUp).scl(0.72f).add(tmpA.set(ggRight).scl(0.58f)).add(tmpA.set(env.gasGiantDir).scl(0.2f)).nor();
        p.setUniformf("uRingNormal", ringNormal);
        p.setUniformf("uRingRadii", 1.32f, 2.28f);
        p.setUniformf("uRingColor", 0.82f * day + 0.05f, 0.72f * day + 0.04f, 0.6f * day + 0.05f);
        p.setUniformf("uMoonDir", env.moonDir);
        p.setUniformf("uMoonRadius", bodies ? 0.027f : 0f);
        p.setUniformf("uMoonColor", 0.55f * day + 0.05f, 0.6f * day + 0.05f, 0.72f * day + 0.06f);
    }

    private final Vector3 gasUp = new Vector3();
    private final Vector3 gasRight = new Vector3();
    private final Vector3 gasLocalUp = new Vector3();
    private final Vector3 gasRingNormal = new Vector3();

    private void setGasGiantBasis(ShaderProgram p, Environment env) {
        // Placeholder to keep uniform binding order stable; values are set in bindSkyUniforms below.
    }

    // ------------------------------------------------------------------ shadow pass

    private void computeCascades(Camera cam, Environment env, int cascades, float maxDistance) {
        float near = cam.near;
        float far = Math.min(cam.far, Math.max(maxDistance, near + 1f));
        float lambda = 0.72f;
        for (int i = 0; i < 4; i++) {
            int c = Math.min(i, cascades - 1);
            float p = (c + 1) / (float) cascades;
            float logSplit = near * (float) Math.pow(far / near, p);
            float uniSplit = near + (far - near) * p;
            cascadeSplits[i] = lambda * logSplit + (1f - lambda) * uniSplit;
        }
        float tanY = (float) Math.tan(Math.toRadians(cam.fovDeg * 0.5f));
        float tanX = tanY * cam.aspect;
        Vector3 lightDir = env.sunDir;
        for (int i = 0; i < cascades; i++) {
            float n = i == 0 ? near : cascadeSplits[i - 1];
            float f = cascadeSplits[i];
            int idx = 0;
            for (int zi = 0; zi < 2; zi++) {
                float d = zi == 0 ? n : f;
                for (int yi = -1; yi <= 1; yi += 2) {
                    for (int xi = -1; xi <= 1; xi += 2) {
                        Vector3 v = corners[idx++];
                        v.set(xi * tanX * d, yi * tanY * d, -d).mul(cam.rotation).add(cam.position);
                    }
                }
            }
            Vector3 center = tmpA.set(0f, 0f, 0f);
            for (int k = 0; k < 8; k++) {
                center.add(corners[k]);
            }
            center.scl(0.125f);
            float radius = 0f;
            for (int k = 0; k < 8; k++) {
                radius = Math.max(radius, tmpB.set(corners[k]).sub(center).len());
            }
            radius = Math.max(radius, 1f);
            float eyeDist = radius + 20f;
            Vector3 eye = tmpC.set(center).add(tmpB.set(lightDir).scl(eyeDist));
            Vector3 up = Math.abs(lightDir.y) > 0.98f ? upZ.set(0f, 0f, 1f) : upY.set(0f, 1f, 0f);
            Matrix4 lightView = tmpMat.setToLookAt(eye, center, up);
            // Fit the ortho box in light space.
            float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            for (int k = 0; k < 8; k++) {
                Vector3 p = tmpB.set(corners[k]).mul(lightView);
                minX = Math.min(minX, p.x);
                maxX = Math.max(maxX, p.x);
                minY = Math.min(minY, p.y);
                maxY = Math.max(maxY, p.y);
            }
            float texel = Math.max(maxX - minX, maxY - minY) / shadowResolution;
            float size = (float) Math.ceil(Math.max(maxX - minX, maxY - minY) / texel) * texel;
            minX = (float) Math.floor(minX / texel) * texel;
            minY = (float) Math.floor(minY / texel) * texel;
            Matrix4 lightProj = tmpMat2.setToOrtho(minX, minX + size, minY, minY + size, 1f, 2f * radius + 60f);
            cascadeMatrices[i].set(lightProj).mul(lightView);
        }
    }

    private final Vector3 upZ = new Vector3(0f, 0f, 1f);
    private final Vector3 upY = new Vector3(0f, 1f, 0f);

    private void shadowPass(RenderScene scene, Environment env) {
        RenderState.depthTest(true);
        RenderState.depthMask(true);
        RenderState.depthFunc(GL20.GL_LEQUAL);
        RenderState.noBlend();
        if (!quality.shadows) {
            return;
        }
        GL30 gl = Gl.gl();
        int cascades = shadowLayers;
        computeCascades(scene.camera, env, cascades, quality.shadowDistance);
        ShaderProgram staticProg = shaders.program("shadow.vert", "shadow.frag");
        ShaderProgram skinProg = shaders.program("shadow_skin.vert", "shadow_skin.frag");
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, shadowFbo);
        gl.glDisable(GL20.GL_BLEND);
        RenderState.cull(GL20.GL_BACK);
        float camX = scene.camera.position.x;
        float camZ = scene.camera.position.z;
        for (int c = 0; c < cascades; c++) {
            // Only casters that can influence this cascade's depth range are submitted; this cuts
            // shadow draw calls sharply (especially for the single-cascade MOBILE preset).
            float cascadeEnd = cascadeSplits[c];
            float batchLimit = cascadeEnd + 8f;
            float batchLimitSq = batchLimit * batchLimit;
            gl.glFramebufferTextureLayer(GL30.GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, shadowArrayHandle, 0, c);
            gl.glViewport(0, 0, shadowResolution, shadowResolution);
            gl.glDepthMask(true);
            gl.glClear(GL20.GL_DEPTH_BUFFER_BIT);
            int fboStatus = gl.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
            if (fboStatus != GL30.GL_FRAMEBUFFER_COMPLETE && System.getProperty("starfall.debugshadow") != null) {
                Gdx.app.error("AuroraShadow", "shadow FBO incomplete: 0x" + Integer.toHexString(fboStatus) + " cascade " + c);
            }
            staticProg.bind();
            staticProg.setUniformMatrix("uViewProj", cascadeMatrices[c]);
            for (RenderScene.StaticBatch batch : scene.staticBatches) {
                if (!batch.castShadows || batch.count == 0 || batch.model.skinned) {
                    continue;
                }
                if (!batchNearCamera(batch, camX, camZ, batchLimitSq)) {
                    continue;
                }
                for (GpuModel.GpuPrimitive prim : batch.model.primitives) {
                    batch.model.ensureInstanceCapacity(prim, batch.count);
                    prim.mesh.updateInstances(batch.data, batch.count);
                    prim.mesh.drawInstanced(GL20.GL_TRIANGLES, batch.count);
                    stats.addShadowDraw(prim.mesh.triangleCount() * batch.count);
                }
            }
            for (RenderScene.TerrainDraw t : scene.terrain) {
                float tdx = t.centerX - camX, tdz = t.centerZ - camZ;
                float limit = cascadeEnd + t.radius;
                if (tdx * tdx + tdz * tdz > limit * limit) {
                    continue;
                }
                t.mesh.drawInstanced(GL20.GL_TRIANGLES, 1);
                stats.addShadowDraw(t.mesh.triangleCount());
            }
            if (!scene.skinned.isEmpty()) {
                skinProg.bind();
                skinProg.setUniformMatrix("uViewProj", cascadeMatrices[c]);
                for (RenderScene.SkinnedInstance s : scene.skinned) {
                    if (s.boneMatrices == null) {
                        continue;
                    }
                    float sdx = s.transform.val[12] - camX, sdz = s.transform.val[14] - camZ;
                    float slim = cascadeEnd + 3f;
                    if (sdx * sdx + sdz * sdz > slim * slim) {
                        continue;
                    }
                    skinProg.setUniformMatrix4fv("uBones", s.boneMatrices, 0, Math.min(s.boneCount, GpuModel.MAX_BONES) * 16);
                    for (GpuModel.GpuPrimitive prim : s.model.primitives) {
                        if (!prim.skinned) {
                            continue;
                        }
                        prim.mesh.updateInstances(transformWithTint(s.transform, s.tintR, s.tintG, s.tintB, s.tintA), 1);
                        prim.mesh.drawInstanced(GL20.GL_TRIANGLES, 1);
                        stats.addShadowDraw(prim.mesh.triangleCount());
                    }
                }
            }
        }
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }

    /** True when at least one instance of the batch lies within {@code maxDistSq} of the camera on XZ. */
    private static boolean batchNearCamera(RenderScene.StaticBatch batch, float camX, float camZ, float maxDistSq) {
        float[] d = batch.data;
        int stride = RenderScene.INSTANCE_FLOATS;
        for (int i = 0, o = 12; i < batch.count; i++, o += stride) {
            float dx = d[o] - camX;
            float dz = d[o + 2] - camZ;
            if (dx * dx + dz * dz <= maxDistSq) {
                return true;
            }
        }
        return false;
    }

    private float[] transformWithTint(Matrix4 m, float r, float g, float b, float a) {
        System.arraycopy(m.val, 0, tmpFloats, 0, 16);
        tmpFloats[16] = r;
        tmpFloats[17] = g;
        tmpFloats[18] = b;
        tmpFloats[19] = a;
        return tmpFloats;
    }

    // ------------------------------------------------------------------ G-buffer pass

    private void gbufferPass(RenderScene scene) {
        GL30 gl = Gl.gl();
        gbuffer.bind();
        gl.glClearColor(0f, 0f, 0f, 0f);
        gl.glDepthMask(true);
        gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        RenderState.depthTest(true);
        RenderState.depthFunc(GL20.GL_LESS);
        RenderState.noBlend();
        RenderState.cull(GL20.GL_BACK);
        Camera cam = scene.camera;

        // Static / instanced opaque geometry.
        ShaderProgram geom = shaders.program("geometry.vert", "geometry.frag");
        geom.bind();
        geom.setUniformMatrix("uViewProj", cam.viewProj);
        boolean cullingDisabled = false;
        for (RenderScene.StaticBatch batch : scene.staticBatches) {
            GpuModel model = batch.model;
            if (batch.count == 0 || model.skinned) {
                continue;
            }
            for (GpuModel.GpuPrimitive prim : model.primitives) {
                boolean doubleSided = prim.material.hasFlag(Material.FLAG_DOUBLE_SIDED);
                if (doubleSided && !cullingDisabled) {
                    RenderState.cull(GL20.GL_NONE);
                    cullingDisabled = true;
                } else if (!doubleSided && cullingDisabled) {
                    RenderState.cull(GL20.GL_BACK);
                    cullingDisabled = false;
                }
                model.ensureInstanceCapacity(prim, batch.count);
                prim.mesh.updateInstances(batch.data, batch.count);
                bindMaterial(geom, prim.material);
                prim.mesh.drawInstanced(GL20.GL_TRIANGLES, batch.count);
                stats.addDraw(prim.mesh.triangleCount(), prim.mesh.indexCount(), batch.count);
            }
        }
        if (cullingDisabled) {
            RenderState.cull(GL20.GL_BACK);
        }

        // Terrain chunks.
        if (!scene.terrain.isEmpty()) {
            RenderState.cull(GL20.GL_BACK);
            ShaderProgram terrain = shaders.program("terrain.vert", "terrain.frag");
            terrain.bind();
            terrain.setUniformMatrix("uViewProj", cam.viewProj);
            bindTerrainMaterials(terrain);
            for (RenderScene.TerrainDraw t : scene.terrain) {
                // Chunks outside the view frustum (e.g. behind the camera) are skipped entirely.
                if (!frustum.intersectsSphere(t.centerX, t.centerY, t.centerZ, t.radius)) {
                    continue;
                }
                t.mesh.draw(GL20.GL_TRIANGLES);
                stats.addDraw(t.mesh.triangleCount(), t.mesh.indexCount(), 1);
            }
        }

        // Skinned characters.
        if (!scene.skinned.isEmpty()) {
            RenderState.cull(GL20.GL_BACK);
            ShaderProgram skin = shaders.program("geometry_skin.vert", "geometry_skin.frag");
            skin.bind();
            skin.setUniformMatrix("uViewProj", cam.viewProj);
            Material lastMaterial = null;
            for (RenderScene.SkinnedInstance s : scene.skinned) {
                if (s.boneMatrices == null || s.model.primitives.length == 0) {
                    continue;
                }
                skin.setUniformMatrix4fv("uBones", s.boneMatrices, 0, Math.min(s.boneCount, GpuModel.MAX_BONES) * 16);
                float[] inst = transformWithTint(s.transform, s.tintR, s.tintG, s.tintB, s.tintA);
                for (GpuModel.GpuPrimitive prim : s.model.primitives) {
                    if (!prim.skinned) {
                        continue;
                    }
                    s.model.ensureInstanceCapacity(prim, 1);
                    prim.mesh.updateInstances(inst, 1);
                    if (prim.material != lastMaterial) {
                        bindMaterial(skin, prim.material);
                        lastMaterial = prim.material;
                    }
                    prim.mesh.drawInstanced(GL20.GL_TRIANGLES, 1);
                    stats.addDraw(prim.mesh.triangleCount(), prim.mesh.indexCount(), 1);
                }
            }
        }

        // Foliage (alpha-masked cards, double sided).
        if (!scene.foliageBatches.isEmpty()) {
            RenderState.cull(GL20.GL_NONE);
            ShaderProgram fol = shaders.program("foliage.vert", "foliage.frag");
            fol.bind();
            fol.setUniformMatrix("uViewProj", cam.viewProj);
            fol.setUniformf("uTime", scene.environment.cloudTime * 1.0f + hazeTime);
            fol.setUniformf("uWindDir", 0.86f, 0.5f);
            fol.setUniformf("uWindStrength", 1.15f);
            fol.setUniformi("uAlbedo", 0);
            for (RenderScene.FoliageBatch b : scene.foliageBatches) {
                if (b.count == 0) {
                    continue;
                }
                if (b.count > b.meshCapacity) {
                    int cap = Math.max(b.count, Math.max(256, b.meshCapacity * 2));
                    b.mesh.setInstances(VertexLayout.builder().add(4, 4).add(5, 4).add(6, 4).build(), new float[cap * 12], cap);
                    b.meshCapacity = cap;
                }
                b.mesh.updateInstances(b.data, b.count);
                gl.glActiveTexture(GL20.GL_TEXTURE0);
                gl.glBindTexture(GL20.GL_TEXTURE_2D, b.texture.handle);
                b.mesh.drawInstanced(GL20.GL_TRIANGLES, b.count);
                stats.addDraw(b.mesh.triangleCount(), b.mesh.indexCount(), b.count);
            }
            RenderState.cull(GL20.GL_BACK);
        }
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }

    private void bindMaterial(ShaderProgram p, Material m) {
        GL30 gl = Gl.gl();
        p.setUniformi("uAlbedo", 0);
        p.setUniformi("uNormalMap", 1);
        p.setUniformi("uMaskMap", 2);
        p.setUniformi("uEmissiveMap", 3);
        gl.glActiveTexture(GL20.GL_TEXTURE0);
        gl.glBindTexture(GL20.GL_TEXTURE_2D, m.albedo != null ? m.albedo.handle() : whiteTex.handle());
        gl.glActiveTexture(GL20.GL_TEXTURE1);
        gl.glBindTexture(GL20.GL_TEXTURE_2D, m.normalMap != null ? m.normalMap.handle() : whiteTex.handle());
        gl.glActiveTexture(GL20.GL_TEXTURE2);
        gl.glBindTexture(GL20.GL_TEXTURE_2D, m.maskMap != null ? m.maskMap.handle() : whiteTex.handle());
        gl.glActiveTexture(GL20.GL_TEXTURE3);
        gl.glBindTexture(GL20.GL_TEXTURE_2D, m.emissiveMap != null ? m.emissiveMap.handle() : whiteTex.handle());
        p.setUniformf("uBaseColor", m.baseColor[0], m.baseColor[1], m.baseColor[2], m.baseColor[3]);
        p.setUniformf("uMetallic", m.metallic);
        p.setUniformf("uRoughness", m.roughness);
        p.setUniformf("uEmissiveColor", m.emissiveColor[0], m.emissiveColor[1], m.emissiveColor[2]);
        p.setUniformf("uEmissiveStrength", m.emissiveStrength);
        p.setUniformf("uNormalScale", m.normalScale);
        p.setUniformf("uUvScale", m.uvScale);
        p.setUniformf("uAlphaCutoff", m.alphaCutoff);
        p.setUniformi("uFlags", m.flags);
    }

    private void bindTerrainMaterials(ShaderProgram p) {
        MaterialLibrary lib = materialLibrary;
        GpuTexture t = null;
        Material[] layers = {lib.textured("regolith"), lib.textured("alien_grass"), lib.textured("rock_basalt"), lib.textured("cobalt_ore")};
        for (int i = 0; i < 4; i++) {
            Material m = layers[i];
            bindTex(p, "uAlbedo" + i, 0 + i * 3, m.albedo);
            bindTex(p, "uNormal" + i, 1 + i * 3, m.normalMap);
            bindTex(p, "uMask" + i, 2 + i * 3, m.maskMap);
        }
        bindTex(p, "uEmissive3", 12, layers[3].emissiveMap != null ? layers[3].emissiveMap : whiteTex);
        p.setUniformf("uTile", layers[0].tileMeters, layers[1].tileMeters, layers[2].tileMeters, layers[3].tileMeters);
        p.setUniformf("uNormalScale", layers[0].normalScale, layers[1].normalScale, layers[2].normalScale, layers[3].normalScale);
        p.setUniformf("uEmissiveStrength", layers[3].emissiveStrength);
    }

    private void bindTex(ShaderProgram p, String name, int unit, GpuTexture tex) {
        GL30 gl = Gl.gl();
        gl.glActiveTexture(GL20.GL_TEXTURE0 + unit);
        gl.glBindTexture(GL20.GL_TEXTURE_2D, tex != null ? tex.handle() : whiteTex.handle());
        p.setUniformi(name, unit);
    }

    // ------------------------------------------------------------------ SSAO

    private void ssaoPass(RenderScene scene) {
        if (!quality.ssao) {
            return;
        }
        GL30 gl = Gl.gl();
        RenderState.depthTest(false);
        RenderState.noBlend();
        Camera cam = scene.camera;
        ShaderProgram ssao = shaders.program("fullscreen.vert", "ssao.frag");
        ssaoFbo.bind();
        ssao.bind();
        gbuffer.bindDepth(0);
        gbuffer.bindColor(1, 1);
        ssao.setUniformi("uDepthTex", 0);
        ssao.setUniformi("uNormalTex", 1);
        ssao.setUniformMatrix("uInvProj", cam.invProj);
        ssao.setUniformMatrix("uProj", cam.proj);
        ssao.setUniformMatrix("uView", cam.view);
        ssao.setUniformf("uViewportSize", width, height);
        ssao.setUniformf("uParams", 0.75f, 0.025f, 1.25f, 0f);
        float[] kernel = ssaoKernel;
        ssao.setUniform3fv("uKernel", kernel, 0, 16 * 3);
        fsTriangle.draw();

        ShaderProgram blur = shaders.program("fullscreen.vert", "ssao_blur.frag");
        ssaoBlurFbo.bind();
        blur.bind();
        ssaoFbo.bindColor(0, 0);
        gbuffer.bindDepth(1);
        blur.setUniformi("uSsaoTex", 0);
        blur.setUniformi("uDepthTex", 1);
        blur.setUniformf("uTexelSize", 1f / ssaoFbo.width(), 1f / ssaoFbo.height());
        fsTriangle.draw();
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }

    private final float[] ssaoKernel = buildSsaoKernel();

    private static float[] buildSsaoKernel() {
        float[] k = new float[16 * 3];
        java.util.Random rnd = new java.util.Random(1337L);
        for (int i = 0; i < 16; i++) {
            double a = rnd.nextDouble() * Math.PI * 2.0;
            double z = 0.15 + rnd.nextDouble() * 0.85;
            double xy = Math.sqrt(Math.max(0.0, 1.0 - z * z));
            float scale = (i + 1) / 16f;
            scale = 0.12f + 0.88f * scale * scale;
            k[i * 3] = (float) (Math.cos(a) * xy * scale);
            k[i * 3 + 1] = (float) (Math.sin(a) * xy * scale);
            k[i * 3 + 2] = (float) (z * scale);
        }
        return k;
    }

    // ------------------------------------------------------------------ lighting

    private void lightingPass(RenderScene scene, Environment env) {
        GL30 gl = Gl.gl();
        Camera cam = scene.camera;
        hdrOpaque.bind();
        RenderState.depthTest(false);
        RenderState.noBlend();
        ShaderProgram light = shaders.program("fullscreen.vert", "lighting.frag");
        light.bind();
        gbuffer.bindColor(0, 0);
        gbuffer.bindColor(1, 1);
        gbuffer.bindColor(2, 2);
        gbuffer.bindDepth(3);
        if (quality.ssao) {
            ssaoBlurFbo.bindColor(0, 4);
        } else {
            gl.glActiveTexture(GL20.GL_TEXTURE0 + 4);
            gl.glBindTexture(GL20.GL_TEXTURE_2D, whiteTex.handle());
        }
        bindCube(5, envPrefilterCube);
        bindCube(6, envIrradCube);
        brdfFbo.bindColor(0, 7);
        gl.glActiveTexture(GL20.GL_TEXTURE0 + 8);
        gl.glBindTexture(GL_TEXTURE_2D_ARRAY, shadowArrayHandle);
        light.setUniformi("uAlbedoMetal", 0);
        light.setUniformi("uNormalRough", 1);
        light.setUniformi("uEmissive", 2);
        light.setUniformi("uDepthTex", 3);
        light.setUniformi("uSsaoTex", 4);
        light.setUniformi("uEnvSpec", 5);
        light.setUniformi("uEnvIrradiance", 6);
        light.setUniformi("uBrdfLut", 7);
        light.setUniformi("uShadowMap", 8);
        light.setUniformMatrix("uInvViewProj", cam.invViewProj);
        light.setUniformMatrix("uView", cam.view);
        light.setUniformf("uCameraPos", cam.position);
        light.setUniformf("uSunLightColor", env.sunLightColor);
        light.setUniformf("uEnvIntensity", env.envIntensity);
        light.setUniformf("uEnvMaxMip", envBuiltPrefilterLevels - 1f);
        light.setUniformf("uSsaoStrength", quality.ssao ? 1f : 0f);
        light.setUniformf("uDebugShadow", "1".equals(System.getProperty("starfall.debugshadow")) ? 1f : 0f);
        bindSkyUniforms(light, env);
        bindFogUniforms(light, env);
        // Shadows.
        if (quality.shadows) {
            for (int i = 0; i < 4; i++) {
                System.arraycopy(cascadeMatrices[i].val, 0, cascadeFloatArray, i * 16, 16);
            }
            light.setUniformMatrix4fv("uShadowMatrices", cascadeFloatArray, 0, 64);
            light.setUniformf("uCascadeSplits", cascadeSplits[0], cascadeSplits[1], cascadeSplits[2], cascadeSplits[3]);
            light.setUniformf("uShadowParams", 1f, 1.0f, 0.0009f, 0.035f);
            light.setUniformf("uShadowTexelSize", 1f / shadowResolution);
            light.setUniformf("uShadowCascadeCount", (float) Math.max(1, shadowLayers));
            light.setUniformf("uShadowStrength", 0.92f);
            light.setUniformf("uShadowFade", Math.max(6f, quality.shadowDistance * 0.12f));
        } else {
            light.setUniformf("uShadowParams", 0f, 1f, 0f, 0f);
            light.setUniformf("uShadowTexelSize", 1f / 1024f);
            light.setUniformf("uShadowCascadeCount", 1f);
            light.setUniformf("uShadowStrength", 0f);
            light.setUniformf("uShadowFade", 1f);
        }
        // Local lights.
        int pc = Math.min(scene.pointLights.size(), Math.min(quality.maxPointLights, RenderScene.MAX_POINT_LIGHTS));
        for (int i = 0; i < pc; i++) {
            RenderScene.PointLight l = scene.pointLights.get(i);
            int o = i * 4;
            tmpFloats[o] = l.position.x;
            tmpFloats[o + 1] = l.position.y;
            tmpFloats[o + 2] = l.position.z;
            tmpFloats[o + 3] = l.range;
            tmpPointColors[o] = l.r * l.intensity;
            tmpPointColors[o + 1] = l.g * l.intensity;
            tmpPointColors[o + 2] = l.b * l.intensity;
            tmpPointColors[o + 3] = 1f;
        }
        light.setUniformi("uPointLightCount", pc);
        if (pc > 0) {
            light.setUniform4fv("uPointPosRange", tmpFloats, 0, pc * 4);
            light.setUniform4fv("uPointColor", tmpPointColors, 0, pc * 4);
        }
        int sc = Math.min(scene.spotLights.size(), Math.min(quality.maxSpotLights, RenderScene.MAX_SPOT_LIGHTS));
        for (int i = 0; i < sc; i++) {
            RenderScene.SpotLight l = scene.spotLights.get(i);
            int o = i * 4;
            tmpFloats[o] = l.position.x;
            tmpFloats[o + 1] = l.position.y;
            tmpFloats[o + 2] = l.position.z;
            tmpFloats[o + 3] = l.range;
            tmpFloats2[o] = l.direction.x;
            tmpFloats2[o + 1] = l.direction.y;
            tmpFloats2[o + 2] = l.direction.z;
            tmpFloats2[o + 3] = (float) Math.cos(Math.toRadians(l.innerDeg));
            tmpFloats3[o] = l.r * l.intensity;
            tmpFloats3[o + 1] = l.g * l.intensity;
            tmpFloats3[o + 2] = l.b * l.intensity;
            tmpFloats3[o + 3] = (float) Math.cos(Math.toRadians(l.outerDeg));
        }
        light.setUniformi("uSpotLightCount", sc);
        if (sc > 0) {
            light.setUniform4fv("uSpotPosRange", tmpFloats, 0, sc * 4);
            light.setUniform4fv("uSpotDirCos", tmpFloats2, 0, sc * 4);
            light.setUniform4fv("uSpotColorCos", tmpFloats3, 0, sc * 4);
        }
        fsTriangle.draw();
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }

    private void bindCube(int unit, int cubeHandle) {
        GL30 gl = Gl.gl();
        gl.glActiveTexture(GL20.GL_TEXTURE0 + unit);
        gl.glBindTexture(GL30.GL_TEXTURE_CUBE_MAP, cubeHandle);
    }

    private void bindFogUniforms(ShaderProgram p, Environment env) {
        p.setUniformf("uFogColor", env.fogColor);
        p.setUniformf("uFogSunColor", env.fogSunColor);
        p.setUniformf("uFogDensity", env.fogDensity);
        p.setUniformf("uFogHeightFalloff", env.fogHeightFalloff);
        p.setUniformf("uFogBaseHeight", env.fogBaseHeight);
        p.setUniformf("uFogSunScatter", env.fogSunScatter);
        p.setUniformf("uFogMaxOpacity", env.fogMaxOpacity);
    }

    // ------------------------------------------------------------------ transparent pass

    private void transparentPass(RenderScene scene, Environment env, float dt) {
        GL30 gl = Gl.gl();
        Camera cam = scene.camera;
        // Copy opaque HDR result into the scene target (blit).
        gl.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, hdrOpaque.handle());
        gl.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, hdrScene.handle());
        gl.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL20.GL_COLOR_BUFFER_BIT, GL20.GL_NEAREST);
        // Bind transparent target (hdrScene + shared depth).
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, transparentFbo);
        gl.glViewport(0, 0, width, height);
        RenderState.depthTest(true);
        RenderState.depthFunc(GL20.GL_LEQUAL);
        RenderState.depthMask(false);
        RenderState.cull(GL20.GL_NONE);

        // ---- Water ----
        if (quality.water && !scene.water.isEmpty()) {
            ShaderProgram water = shaders.program("water.vert", "water.frag");
            water.bind();
            water.setUniformMatrix("uViewProj", cam.viewProj);
            hdrOpaque.bindColor(0, 0);
            gbuffer.bindDepth(1);
            bindCube(2, envPrefilterCube);
            water.setUniformi("uOpaqueColor", 0);
            water.setUniformi("uDepthTex", 1);
            water.setUniformi("uEnvSpec", 2);
            water.setUniformf("uCameraPos", cam.position);
            water.setUniformf("uSunDir", env.sunDir);
            water.setUniformf("uSunLightColor", env.sunLightColor);
            water.setUniformf("uInvViewport", 1f / width, 1f / height);
            for (RenderScene.WaterDraw w : scene.water) {
                for (int i = 0; i < waterData.length; i++) {
                    waterData[i] = 0f;
                }
                System.arraycopy(w.transform.val, 0, waterData, 0, 16);
                waterData[16] = 1f;
                waterData[17] = 1f;
                waterData[18] = 1f;
                waterData[19] = 1f;
                waterQuad.updateInstances(waterData, 1);
                water.setUniformf("uDeepColor", w.deepR, w.deepG, w.deepB);
                water.setUniformf("uShallowColor", 0.55f, 0.82f, 0.86f);
                water.setUniformf("uWaterParams", w.waveStrength, env.cloudTime + hazeTime, w.absorption, 0.6f);
                waterQuad.drawInstanced(GL20.GL_TRIANGLES, 1);
                stats.addDraw(waterQuad.triangleCount(), waterQuad.indexCount(), 1);
            }
        }

        // ---- Particles ----
        if (quality.particles && !scene.particleBatches.isEmpty()) {
            ShaderProgram particles = shaders.program("particle.vert", "particle.frag");
            particles.bind();
            particles.setUniformMatrix("uViewProj", cam.viewProj);
            cam.right(tmpA);
            cam.up(tmpB);
            particles.setUniformf("uCamRight", tmpA);
            particles.setUniformf("uCamUp", tmpB);
            gbuffer.bindDepth(0);
            particles.setUniformi("uDepthTex", 0);
            particles.setUniformf("uViewportSize", width, height);
            particles.setUniformf("uNear", cam.near);
            particles.setUniformf("uFar", cam.far);
            for (int pass = 0; pass < 2; pass++) {
                boolean additive = pass == 0;
                for (RenderScene.ParticleBatch b : scene.particleBatches) {
                    if (b.additive != additive || b.count == 0) {
                        continue;
                    }
                    ensureParticleCapacity(b.count);
                    particleQuad.updateInstances(b.data, b.count);
                    particles.setUniformf("uSoftDistance", b.softDistance);
                    if (additive) {
                        RenderState.blendAdditive();
                    } else {
                        RenderState.blendPremultiplied();
                    }
                    particleQuad.drawInstanced(GL20.GL_TRIANGLES, b.count);
                    stats.addDraw(particleQuad.triangleCount(), particleQuad.indexCount(), b.count);
                }
            }
            RenderState.noBlend();
        }

        // ---- Forward draws (first-person viewmodel) ----
        if (!scene.forwardDraws.isEmpty()) {
            RenderState.depthMask(true);
            RenderState.depthFunc(GL20.GL_LEQUAL);
            RenderState.cull(GL20.GL_BACK);
            RenderState.noBlend();
            ShaderProgram fwd = shaders.program("forward.vert", "forward.frag");
            fwd.bind();
            fwd.setUniformMatrix("uViewProj", cam.viewProj);
            bindCube(5, envPrefilterCube);
            bindCube(6, envIrradCube);
            brdfFbo.bindColor(0, 7);
            fwd.setUniformi("uEnvSpec", 5);
            fwd.setUniformi("uEnvIrradiance", 6);
            fwd.setUniformi("uBrdfLut", 7);
            fwd.setUniformf("uSunDir", env.sunDir);
            fwd.setUniformf("uSunLightColor", env.sunLightColor);
            fwd.setUniformf("uCameraPos", cam.position);
            fwd.setUniformf("uEnvIntensity", env.envIntensity);
            fwd.setUniformf("uEnvMaxMip", envBuiltPrefilterLevels - 1f);
            for (RenderScene.ForwardDraw f : scene.forwardDraws) {
                fwd.setUniformf("uLocalLightPos", f.localLightPos);
                fwd.setUniformf("uLocalLightColor", f.localLightR, f.localLightG, f.localLightB);
                float[] inst = transformWithTint(f.transform, 1f, 1f, 1f, 1f);
                for (GpuModel.GpuPrimitive prim : f.model.primitives) {
                    boolean doubleSided = prim.material.hasFlag(Material.FLAG_DOUBLE_SIDED);
                    RenderState.cull(doubleSided ? GL20.GL_NONE : GL20.GL_BACK);
                    f.model.ensureInstanceCapacity(prim, 1);
                    prim.mesh.updateInstances(inst, 1);
                    bindForwardMaterial(fwd, prim.material);
                    prim.mesh.drawInstanced(GL20.GL_TRIANGLES, 1);
                    stats.addDraw(prim.mesh.triangleCount(), prim.mesh.indexCount(), 1);
                }
            }
            RenderState.cull(GL20.GL_BACK);
        }
        RenderState.depthMask(true);
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }

    private void bindForwardMaterial(ShaderProgram p, Material m) {
        bindMaterial(p, m);
    }

    private void ensureParticleCapacity(int count) {
        if (count <= particleCapacity) {
            return;
        }
        particleCapacity = Math.max(count, particleCapacity * 2);
        particleQuad.setInstances(VertexLayout.builder().add(4, 4).add(5, 4).add(6, 4).build(), new float[particleCapacity * 12], particleCapacity);
    }

    // ------------------------------------------------------------------ post processing

    private void postPass(RenderScene scene, Environment env, float dt) {
        GL30 gl = Gl.gl();
        Camera cam = scene.camera;
        RenderState.depthTest(false);
        RenderState.noBlend();
        float frameTime = dt;

        // ---- Bloom ----
        boolean bloom = quality.bloom;
        if (bloom) {
            ShaderProgram down = shaders.program("fullscreen.vert", "bloom_down.frag");
            down.bind();
            down.setUniformi("uSource", 0);
            int srcW = width;
            int srcH = height;
            int srcHandle = hdrScene.color(0).handle();
            for (int i = 0; i < 6; i++) {
                bloomDown[i].bind();
                gl.glActiveTexture(GL20.GL_TEXTURE0);
                gl.glBindTexture(GL20.GL_TEXTURE_2D, srcHandle);
                down.setUniformf("uTexelSize", 1f / srcW, 1f / srcH);
                down.setUniformf("uParams", quality.bloomThreshold, quality.bloomKnee, i == 0 ? 1f : 0f, 0f);
                fsTriangle.draw();
                srcW = bloomDown[i].width();
                srcH = bloomDown[i].height();
                srcHandle = bloomDown[i].color(0).handle();
            }
            ShaderProgram up = shaders.program("fullscreen.vert", "bloom_up.frag");
            up.bind();
            up.setUniformi("uSource", 0);
            up.setUniformi("uBase", 1);
            for (int i = 4; i >= 0; i--) {
                bloomUp[i].bind();
                gl.glActiveTexture(GL20.GL_TEXTURE0);
                gl.glBindTexture(GL20.GL_TEXTURE_2D, (i == 4 ? bloomDown[5] : bloomUp[i + 1]).color(0).handle());
                gl.glActiveTexture(GL20.GL_TEXTURE1);
                gl.glBindTexture(GL20.GL_TEXTURE_2D, bloomDown[i].color(0).handle());
                up.setUniformf("uTexelSize", 1f / bloomDown[i + 1].width(), 1f / bloomDown[i + 1].height());
                up.setUniformf("uIntensity", 1.0f);
                fsTriangle.draw();
            }
        }

        // ---- Luminance + exposure ----
        // Environment can opt out (space scenes: a black starfield would push auto-exposure to its
        // maximum and lift the sky to grey-blue while blowing out ships/planets).
        boolean autoExposure = quality.autoExposure && env.autoExposure;
        if (autoExposure) {
            ShaderProgram lum = shaders.program("fullscreen.vert", "luminance.frag");
            lumFbo.bind();
            lum.bind();
            hdrScene.bindColor(0, 0);
            lum.setUniformi("uSource", 0);
            lum.setUniformf("uTexelSize", 1f / width, 1f / height);
            fsTriangle.draw();
            ShaderProgram reduce = shaders.program("fullscreen.vert", "luminance_reduce.frag");
            dummy1x1.bind();
            reduce.bind();
            lumFbo.bindColor(0, 0);
            reduce.setUniformi("uSource", 0);
            fsTriangle.draw();
            ShaderProgram exposure = shaders.program("fullscreen.vert", "exposure.frag");
            int next = exposureIndex ^ 1;
            exposureFbo[next].bind();
            exposure.bind();
            dummy1x1.bindColor(0, 0);
            exposureFbo[exposureIndex].bindColor(0, 1);
            exposure.setUniformi("uLum", 0);
            exposure.setUniformi("uPrevExposure", 1);
            exposure.setUniformf("uDt", firstExposureFrame ? 1000f : Math.min(frameTime, 0.1f));
            exposure.setUniformf("uAdaptRate", env.adaptRate);
            exposure.setUniformf("uExposureParams", env.exposureKey, env.minExposure, env.maxExposure, env.exposureBiasEV);
            fsTriangle.draw();
            exposureIndex = next;
            firstExposureFrame = false;
        }

        // ---- Sun shafts ----
        sunOnScreen = false;
        if (quality.sunShafts && env.sunDir.y > 0.01f) {
            Vector3 sunWorld = tmpA.set(cam.position).add(tmpB.set(env.sunDir).scl(1000f));
            float[] vm = cam.viewProj.val;
            float clipX = vm[0] * sunWorld.x + vm[4] * sunWorld.y + vm[8] * sunWorld.z + vm[12];
            float clipY = vm[1] * sunWorld.x + vm[5] * sunWorld.y + vm[9] * sunWorld.z + vm[13];
            float clipW = vm[3] * sunWorld.x + vm[7] * sunWorld.y + vm[11] * sunWorld.z + vm[15];
            float sx = clipX / Math.max(Math.abs(clipW), 1e-4f);
            float sy = clipY / Math.max(Math.abs(clipW), 1e-4f);
            if (clipW > 0f && Math.abs(sx) < 1.35f && Math.abs(sy) < 1.35f) {
                lastSunScreenX = sx * 0.5f + 0.5f;
                lastSunScreenY = sy * 0.5f + 0.5f;
                sunOnScreen = true;
                shaftsFbo.bind();
                ShaderProgram shafts = shaders.program("fullscreen.vert", "shafts.frag");
                shafts.bind();
                hdrScene.bindColor(0, 0);
                shafts.setUniformi("uHdr", 0);
                shafts.setUniformf("uSunScreen", lastSunScreenX, lastSunScreenY, 1f);
                shafts.setUniformf("uShaftColor", 1.0f, 0.82f, 0.62f);
                shafts.setUniformf("uAspect", width / (float) height, 1f);
                shafts.setUniformf("uThreshold", quality.bloomThreshold * 1.6f);
                fsTriangle.draw();
            }
        }

        // ---- Composite ----
        ldrFbo.bind();
        ShaderProgram comp = shaders.program("fullscreen.vert", "composite.frag");
        comp.bind();
        hdrScene.bindColor(0, 0);
        comp.setUniformi("uHdr", 0);
        if (bloom) {
            bloomUp[0].bindColor(0, 1);
        } else {
            dummy1x1.bindColor(0, 1);
        }
        comp.setUniformi("uBloomTex", 1);
        if (autoExposure) {
            exposureFbo[exposureIndex].bindColor(0, 2);
        } else {
            dummy1x1.bindColor(0, 2);
        }
        comp.setUniformi("uExposureTex", 2);
        if (sunOnScreen) {
            shaftsFbo.bindColor(0, 3);
        } else {
            dummy1x1.bindColor(0, 3);
        }
        comp.setUniformi("uShaftsTex", 3);
        comp.setUniformf("uTexelSize", 1f / width, 1f / height);
        comp.setUniformf("uTime", hazeTime);
        comp.setUniformf("uBloomParams", quality.bloomIntensity * 6.0f, quality.shaftsIntensity, 0f, 0f);
        comp.setUniformf("uGradeA", quality.saturation, quality.contrast, quality.temperature, quality.tint);
        comp.setUniformf("uGradeB", quality.vignetteStrength, quality.grainStrength, quality.chromaticAberrationStrength, quality.sharpenStrength);
        comp.setUniformf("uExposureOverride", autoExposure ? 0f : env.fixedExposure, 0f, 0f, 0f);
        int flags = 0;
        if (bloom) flags |= 1;
        if (sunOnScreen) flags |= 2;
        if (quality.chromaticAberration) flags |= 4;
        if (quality.filmGrain) flags |= 8;
        if (quality.vignette) flags |= 16;
        if (quality.sharpening) flags |= 32;
        comp.setUniformi("uFlags", flags);
        fsTriangle.draw();

        // ---- Final: FXAA (or blit) to the back buffer ----
        gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        gl.glViewport(0, 0, backWidth, backHeight);
        if (quality.fxaa) {
            ShaderProgram fxaa = shaders.program("fullscreen.vert", "fxaa.frag");
            fxaa.bind();
            ldrFbo.bindColor(0, 0);
            fxaa.setUniformi("uTexture", 0);
            fxaa.setUniformf("uTexelSize", 1f / width, 1f / height);
            fsTriangle.draw();
        } else {
            gl.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, ldrFbo.handle());
            gl.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
            gl.glBlitFramebuffer(0, 0, width, height, 0, 0, backWidth, backHeight, GL20.GL_COLOR_BUFFER_BIT, GL20.GL_LINEAR);
            gl.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        }
        hazeTime += dt;
    }

    @Override
    public void dispose() {
        disposeScreenTargets();
        disposeShadowTargets();
        if (transparentFbo != 0) {
            Gl.gl().glDeleteFramebuffer(transparentFbo);
        }
        if (cubeFbo != 0) {
            Gl.gl().glDeleteFramebuffer(cubeFbo);
        }
        GL30 gl = Gl.gl();
        disposeEnvironmentTargets();
        whiteTex.dispose();
        fsTriangle.dispose();
        waterQuad.dispose();
        particleQuad.dispose();
        shaders.dispose();
        materialLibrary.dispose();
    }
}
