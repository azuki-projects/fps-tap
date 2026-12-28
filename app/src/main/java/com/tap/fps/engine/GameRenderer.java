package com.tap.fps.engine;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ConfigurationInfo;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import com.tap.fps.animation.CharacterPose;
import com.tap.fps.entities.CharacterDef;
import com.tap.fps.entities.Combatant;
import com.tap.fps.entities.OutfitSkin;
import com.tap.fps.entities.WorldObjects;
import com.tap.fps.game.GameHudSnapshot;
import com.tap.fps.game.GameSimulation;
import com.tap.fps.maps.LightingVariant;
import com.tap.fps.maps.MapData;
import com.tap.fps.performance.PerformanceMonitor;
import com.tap.fps.performance.QualityPreset;
import com.tap.fps.save.GameSettings;
import com.tap.fps.weapons.AttachmentDef;
import com.tap.fps.weapons.WeaponDef;
import com.tap.fps.weapons.WeaponSkin;
import java.util.List;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class GameRenderer implements GLSurfaceView.Renderer {
    public interface FrameCallback {
        void onRenderFrame(float dt);
        void onMarkersProjected(List<GameHudSnapshot.ScreenMarker> markers);
    }

    private final Context context;
    private final GameSimulation sim;
    private final PerformanceMonitor perfMonitor;
    private final GameSettings settings;
    private final ThirdPersonCamera camera = new ThirdPersonCamera();
    private final ShaderProgram shader = new ShaderProgram();
    private final TextureLibrary textures = new TextureLibrary();
    private final PostProcessPipeline post = new PostProcessPipeline();

    private Mesh boxMesh, bevelBoxMesh, groundMesh, flatQuadMesh, rampMesh;
    private Mesh cylMesh, coneMesh, domeMesh, sphereMesh, screenQuadMesh;

    private final float[] viewMatrix = new float[16];
    private final float[] projMatrix = new float[16];
    private final float[] vpMatrix = new float[16];
    private final float[] modelMatrix = new float[16];
    private final float[] mvpMatrix = new float[16];
    private final float[] lightView = new float[16];
    private final float[] lightProj = new float[16];
    private final float[] lightVP = new float[16];
    private final float[] reflectView = new float[16];
    private final float[] reflectVP = new float[16];
    private final float[] shadowMvp = new float[16];
    private final float[] tempVec = new float[4];
    private final float[] outVec = new float[4];

    private int surfaceW = 1280;
    private int surfaceH = 720;
    private float rainTime = 0f;
    private FrameCallback callback;
    private boolean preferEs3;
    private int initStage = 0;
    private int warmupFrames = 0;
    private String cachedGlVer = "";
    private String cachedGlRen = "";
    private int cachedMaxTex = 2048;
    private long lastFramePaceNs = 0L;

    private boolean hasPrevCam = false;
    private float prevCamYaw = 0f;
    private float prevCamPitch = 0f;
    private float smoothBlurX = 0f;
    private float smoothBlurY = 0f;

    // Active per-pass render toggles
    private boolean frameShadowsActive = false;
    private boolean frameReflectionsActive = false;
    private boolean inReflectionPass = false;
    private float frameLinearOutput = 0f;

    // Viewmodel saved state
    private float fpAdsLerp = 0f;
    private float fpBobPhase = 0f;
    private final float[] fpBase = new float[16];
    private final float[] fpSavedVp = new float[16];
    private final float[] fpProj = new float[16];
    private final float[] fpView = new float[16];

    public GameRenderer(Context context, GameSimulation sim, PerformanceMonitor perfMonitor, GameSettings settings) {
        this.context = context.getApplicationContext();
        this.sim = sim;
        this.perfMonitor = perfMonitor;
        this.settings = settings;
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ConfigurationInfo ci = am.getDeviceConfigurationInfo();
            preferEs3 = ci != null && ci.reqGlEsVersion >= 0x30000;
        }
    }

    public void setFrameCallback(FrameCallback cb) {
        this.callback = cb;
    }

    public ThirdPersonCamera getCamera() {
        return camera;
    }

    public void rebuildTexturesIfNeeded() {
        if (initStage >= 2) {
            textures.build(settings.getResolvedTextureSize());
        }
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        // Keep onSurfaceCreated ultra-fast so SurfaceSyncGroup never hits the 1000ms timeout.
        // Shader compilation, high-poly meshes, textures, and FBO setup run on frame 1.
        cachedGlVer = GLES20.glGetString(GLES20.GL_VERSION);
        cachedGlRen = GLES20.glGetString(GLES20.GL_RENDERER);
        int[] maxTex = new int[1];
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTex, 0);
        cachedMaxTex = maxTex[0];
        initStage = 0;
        warmupFrames = 0;
        hasPrevCam = false;
        GLES20.glClearColor(0.043f, 0.059f, 0.078f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
    }

    private void initializeResources() {
        shader.compile(false);
        post.init();
        perfMonitor.setGpuCapabilities(
                preferEs3 && cachedGlVer != null && cachedGlVer.contains("3."),
                cachedGlVer, cachedGlRen, cachedMaxTex);

        textures.build(settings.getResolvedTextureSize());

        // High-poly procedural meshes with smooth rounded bevels & dense curved segments
        boxMesh = MeshBuilder.createUnitBox();
        bevelBoxMesh = MeshBuilder.createBeveledBox(0.08f, 3);
        groundMesh = MeshBuilder.createGroundQuad(24f);
        flatQuadMesh = MeshBuilder.createFlatQuad();
        rampMesh = MeshBuilder.createRampPosZ();
        cylMesh = MeshBuilder.createCylinder(20);
        coneMesh = MeshBuilder.createCone(18);
        domeMesh = MeshBuilder.createDome(22, 10);
        sphereMesh = MeshBuilder.createSphere(18, 12);
        screenQuadMesh = MeshBuilder.createScreenQuad();

        Matrix.setIdentityM(lightVP, 0);

        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_CULL_FACE);
        GLES20.glCullFace(GLES20.GL_BACK);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        perfMonitor.resetTimer();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        surfaceW = Math.max(1, width);
        surfaceH = Math.max(1, height);
        GLES20.glViewport(0, 0, surfaceW, surfaceH);
        updateProjection();
    }

    private void updateProjection() {
        float aspect = (float) surfaceW / (float) Math.max(1, surfaceH);
        Matrix.perspectiveM(projMatrix, 0, camera.fovDeg, aspect, 0.2f, settings.graphicsPreset.drawDistance + 80f);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        if (initStage == 0) {
            // Frame 0: commit an immediate clear buffer so WindowManager's SurfaceSyncGroup finishes in <15ms.
            GLES20.glViewport(0, 0, surfaceW, surfaceH);
            GLES20.glClearColor(0.043f, 0.059f, 0.078f, 1f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            initStage = 1;
            return;
        }
        if (initStage == 1) {
            initializeResources();
            GLES20.glViewport(0, 0, surfaceW, surfaceH);
            GLES20.glClearColor(0.043f, 0.059f, 0.078f, 1f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
            initStage = 2;
            return;
        }
        warmupFrames++;
        if (warmupFrames >= 3) {
            textures.uploadPending(1);
        }

        // Lightweight frame pacing to honor user's Target FPS (30 / 60 / 90 / 120)
        int fpsCap = Math.max(30, Math.min(120, settings.targetFps));
        long targetNs = 1_000_000_000L / fpsCap;
        long nowNs = System.nanoTime();
        if (lastFramePaceNs != 0L) {
            long elapsedNs = nowNs - lastFramePaceNs;
            if (elapsedNs < targetNs) {
                long sleepMs = (targetNs - elapsedNs) / 1_000_000L;
                if (sleepMs > 1L) {
                    try {
                        Thread.sleep(sleepMs - 1L);
                    } catch (InterruptedException ignored) {
                    }
                }
            }
        }
        lastFramePaceNs = System.nanoTime();

        float maxScale = settings.renderScaleOverride;
        float dt = perfMonitor.recordFrame(settings.dynamicResolution, settings.graphicsPreset, fpsCap, maxScale);
        rainTime += dt;
        if (callback != null) callback.onRenderFrame(dt);

        MapData map = sim.map;
        if (map == null) return;
        LightingVariant light = map.lighting;

        if (sim.isMenuShowcase && sim.localPlayer != null) {
            camera.updateMenuShowcase(sim.localPlayer, dt);
        } else if (sim.localPlayer != null) {
            camera.updateGameplay(sim.localPlayer, map, settings, dt);
        }

        updateProjection();
        Matrix.setLookAtM(viewMatrix, 0,
                camera.posX, camera.posY, camera.posZ,
                camera.targetX, camera.targetY, camera.targetZ,
                0f, 1f, 0f);
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0);

        // Compute velocity-driven camera motion blur vector
        updateMotionBlurVector(dt);

        // Respect every individual graphics toggle directly (never locked out by preset!)
        boolean wantPost = settings.bloomEnabled || settings.motionBlurEnabled
                || settings.planarReflections || settings.vignetteEnabled;
        if (wantPost || (settings.shadowsEnabled && settings.softShadows)) {
            post.ensureSize(surfaceW, surfaceH, perfMonitor.getDynamicScale());
        }

        boolean useOffscreenScene = wantPost && post.isReady() && screenQuadMesh != null;
        frameShadowsActive = settings.shadowsEnabled && settings.softShadows && post.hasShadowFbo();
        frameReflectionsActive = settings.planarReflections && post.hasReflectFbo() && settings.reflectionStrength > 0.01f;

        float effectiveDrawDist = settings.graphicsPreset.drawDistance * settings.drawDistanceScale;
        boolean isFppActive = !sim.isMenuShowcase && (settings.firstPersonMode
                || (sim.localPlayer != null && sim.localPlayer.aiming && settings.firstPersonAds));

        // PASS 1: Soft Directional Shadow Map (512x512 RGB-packed 24-bit depth)
        if (frameShadowsActive) {
            buildLightVP(light);
            renderShadowPass(map, effectiveDrawDist, isFppActive);
        }

        // PASS 2: Mirrored Planar Reflection across y = 0 plane
        if (frameReflectionsActive) {
            renderReflectionPass(map, light, effectiveDrawDist);
        }

        // PASS 3: Main PBR Scene Pass (either into offscreen HDR-ish FBO or direct framebuffer 0)
        int sceneW = surfaceW;
        int sceneH = surfaceH;
        if (useOffscreenScene) {
            post.beginScenePass(light.skyHorR, light.skyHorG, light.skyHorB);
            sceneW = post.getSceneWidth();
            sceneH = post.getSceneHeight();
            frameLinearOutput = 1f;
        } else {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
            GLES20.glViewport(0, 0, surfaceW, surfaceH);
            GLES20.glClearColor(light.skyHorR, light.skyHorG, light.skyHorB, 1f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
            frameLinearOutput = 0f;
        }

        setupSceneShader(light, sceneW, sceneH, frameShadowsActive, frameReflectionsActive, frameLinearOutput);
        renderSceneContent(map, light, effectiveDrawDist, isFppActive, false);

        // First-Person Viewmodel Weapon (hide cleanly while inside the big sniper scope lens!)
        boolean isSniperScoped = isFppActive && sim.localPlayer != null && sim.localPlayer.alive
                && sim.localPlayer.aiming && !sim.localPlayer.reloading
                && sim.localPlayer.getActiveWeapon().weaponClass == WeaponDef.WeaponClass.RAIL;
        if (isFppActive && sim.localPlayer != null && sim.localPlayer.alive && !isSniperScoped) {
            drawFirstPersonViewmodel(sim.localPlayer, light);
        }

        // PASS 4: Bloom + Motion Blur + ACES Filmic Tone Mapping Composite to Screen
        if (useOffscreenScene) {
            boolean bloomOn = settings.bloomEnabled && settings.bloomStrength > 0.01f;
            boolean mbOn = settings.motionBlurEnabled && settings.motionBlurStrength > 0.01f
                    && !sim.isMenuShowcase && !isSniperScoped;
            float mbScale = settings.motionBlurStrength;
            float vignette = (settings.vignetteEnabled && !isSniperScoped) ? 0.26f : 0.0f;
            post.renderPostProcess(
                    screenQuadMesh,
                    bloomOn, settings.bloomStrength,
                    mbOn, smoothBlurX * mbScale, smoothBlurY * mbScale,
                    settings.acesToneMapping, settings.exposure, vignette,
                    surfaceW, surfaceH);
        }

        // Project objective markers for HUD
        if (callback != null && !sim.isMenuShowcase) {
            projectMarkers();
        }
    }

    private void updateMotionBlurVector(float dt) {
        float fx = camera.targetX - camera.posX;
        float fy = camera.targetY - camera.posY;
        float fz = camera.targetZ - camera.posZ;
        float hLen = (float) Math.sqrt(fx * fx + fz * fz);
        float yaw = (float) Math.atan2(fx, fz);
        float pitch = (float) Math.atan2(fy, Math.max(0.001f, hLen));

        float rawX = 0f;
        float rawY = 0f;
        if (hasPrevCam && dt > 0.001f) {
            float dYaw = yaw - prevCamYaw;
            while (dYaw > Math.PI) dYaw -= (float) (Math.PI * 2.0);
            while (dYaw < -Math.PI) dYaw += (float) (Math.PI * 2.0);
            float dPitch = pitch - prevCamPitch;

            // Clamp rotational blur so fast flicks feel smooth and never smear excessively
            rawX = clamp(dYaw * 0.24f, -0.020f, 0.020f);
            rawY = clamp(dPitch * 0.18f, -0.015f, 0.015f);

            // Subtle sprint forward rush blur
            if (sim.localPlayer != null && sim.localPlayer.sprinting && !sim.isMenuShowcase) {
                rawY += 0.0022f;
            }
        }
        prevCamYaw = yaw;
        prevCamPitch = pitch;
        hasPrevCam = true;

        smoothBlurX += (rawX - smoothBlurX) * 0.45f;
        smoothBlurY += (rawY - smoothBlurY) * 0.45f;
    }

    private void buildLightVP(LightingVariant light) {
        float cx = sim.localPlayer != null ? sim.localPlayer.x : 0f;
        float cz = sim.localPlayer != null ? sim.localPlayer.z : 0f;
        float dl = (float) Math.sqrt(light.sunDirX * light.sunDirX + light.sunDirY * light.sunDirY + light.sunDirZ * light.sunDirZ);
        float lx = light.sunDirX / Math.max(0.001f, dl);
        float ly = Math.max(0.28f, light.sunDirY / Math.max(0.001f, dl));
        float lz = light.sunDirZ / Math.max(0.001f, dl);
        float invL = 1f / (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx *= invL; ly *= invL; lz *= invL;

        Matrix.setLookAtM(lightView, 0,
                cx + lx * 48f, ly * 48f, cz + lz * 48f,
                cx, 0f, cz,
                0f, 1f, 0f);
        Matrix.orthoM(lightProj, 0, -34f, 34f, -34f, 34f, 4f, 115f);
        Matrix.multiplyMM(lightVP, 0, lightProj, 0, lightView, 0);
    }

    private void renderShadowPass(MapData map, float maxDist, boolean isFppActive) {
        post.beginShadowPass();
        int mvpLoc = post.getShadowMvpLoc();
        int posLoc = post.getShadowPosLoc();
        float maxD2 = Math.min(maxDist, 65f);
        maxD2 *= maxD2;

        // Architecture blocks
        for (int i = 0; i < map.blocks.size(); i++) {
            MapData.MapBlock b = map.blocks.get(i);
            if (b.material == MapData.MaterialType.GLASS || b.material == MapData.MaterialType.WATER) continue;
            float dx = b.cx - camera.posX, dz = b.cz - camera.posZ;
            if (dx * dx + dz * dz > maxD2 + b.sx * b.sx) continue;

            Matrix.setIdentityM(modelMatrix, 0);
            Matrix.translateM(modelMatrix, 0, b.cx, b.cy, b.cz);
            float rotY = 0f;
            Mesh mesh = boxMesh;
            switch (b.shape) {
                case RAMP_POS_Z: mesh = rampMesh; rotY = 0f; break;
                case RAMP_NEG_Z: mesh = rampMesh; rotY = 180f; break;
                case RAMP_POS_X: mesh = rampMesh; rotY = 90f; break;
                case RAMP_NEG_X: mesh = rampMesh; rotY = -90f; break;
                case CYLINDER: mesh = cylMesh; break;
                case CONE: mesh = coneMesh; break;
                case DOME: mesh = domeMesh; break;
                default: break;
            }
            if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f);
            Matrix.scaleM(modelMatrix, 0, b.sx, b.sy, b.sz);
            Matrix.multiplyMM(shadowMvp, 0, lightVP, 0, modelMatrix, 0);
            GLES20.glUniformMatrix4fv(mvpLoc, 1, false, shadowMvp, 0);
            mesh.draw(posLoc, -1, -1);
        }

        // Combatants cast clean grounded directional shadows
        synchronized (sim) {
            for (int i = 0; i < sim.combatants.size(); i++) {
                Combatant c = sim.combatants.get(i);
                if (!c.alive) continue;
                if (c.isLocalPlayer && isFppActive) continue;
                Matrix.setIdentityM(modelMatrix, 0);
                Matrix.translateM(modelMatrix, 0, c.x, c.y + 0.92f, c.z);
                Matrix.rotateM(modelMatrix, 0, c.yawDeg, 0f, 1f, 0f);
                Matrix.scaleM(modelMatrix, 0, 0.56f, 1.72f, 0.42f);
                Matrix.multiplyMM(shadowMvp, 0, lightVP, 0, modelMatrix, 0);
                GLES20.glUniformMatrix4fv(mvpLoc, 1, false, shadowMvp, 0);
                cylMesh.draw(posLoc, -1, -1);
            }
        }

        // Escort payload shadow
        if (sim.payload.enabled) {
            Matrix.setIdentityM(modelMatrix, 0);
            Matrix.translateM(modelMatrix, 0, sim.payload.x, sim.payload.y + 0.75f, sim.payload.z);
            Matrix.rotateM(modelMatrix, 0, sim.payload.yawDeg, 0f, 1f, 0f);
            Matrix.scaleM(modelMatrix, 0, 2.0f, 1.3f, 3.0f);
            Matrix.multiplyMM(shadowMvp, 0, lightVP, 0, modelMatrix, 0);
            GLES20.glUniformMatrix4fv(mvpLoc, 1, false, shadowMvp, 0);
            boxMesh.draw(posLoc, -1, -1);
        }

        post.endShadowPass();
    }

    private void renderReflectionPass(MapData map, LightingVariant light, float maxDist) {
        System.arraycopy(vpMatrix, 0, fpSavedVp, 0, 16);

        // Mirror camera across y = 0 ground plane
        float rPosY = -camera.posY;
        float rTgtY = -camera.targetY;
        Matrix.setLookAtM(reflectView, 0,
                camera.posX, rPosY, camera.posZ,
                camera.targetX, rTgtY, camera.targetZ,
                0f, 1f, 0f);
        Matrix.multiplyMM(reflectVP, 0, projMatrix, 0, reflectView, 0);
        System.arraycopy(reflectVP, 0, vpMatrix, 0, 16);

        inReflectionPass = true;
        try {
            post.beginReflectPass(light.skyHorR, light.skyHorG, light.skyHorB);
            setupSceneShader(light, Math.max(64, surfaceW / 2), Math.max(64, surfaceH / 2),
                    false, false, 1f);
            // Disable planar reflection sampling during reflection pass to avoid feedback loop
            GLES20.glUniform1f(shader.uReflectStrength, 0f);

            renderSceneContent(map, light, maxDist * 0.75f, false, true);

            post.endReflectPass();
        } finally {
            inReflectionPass = false;
        }
        System.arraycopy(fpSavedVp, 0, vpMatrix, 0, 16);
    }

    private void setupSceneShader(LightingVariant light, int viewW, int viewH,
                                  boolean shadowsOn, boolean reflectionsOn, float linearOut) {
        GLES20.glUseProgram(shader.programId);
        GLES20.glUniform3f(shader.uSunDir, light.sunDirX, light.sunDirY, light.sunDirZ);
        GLES20.glUniform3f(shader.uSunColor, light.sunR, light.sunG, light.sunB);
        GLES20.glUniform3f(shader.uAmbient, light.ambR, light.ambG, light.ambB);
        GLES20.glUniform3f(shader.uFogColor, light.fogR, light.fogG, light.fogB);
        float liveFog = settings.volumetricFog ? light.fogDensity * settings.fogDensityScale : 0f;
        GLES20.glUniform1f(shader.uFogDensity, liveFog);
        GLES20.glUniform3f(shader.uCameraPos, camera.posX, camera.posY, camera.posZ);
        GLES20.glUniformMatrix4fv(shader.uLightVP, 1, false, lightVP, 0);
        GLES20.glUniform1f(shader.uShadowsEnabled, shadowsOn ? 1f : 0f);
        GLES20.glUniform1f(shader.uShadowSoftness, settings.shadowSoftness);
        GLES20.glUniform1f(shader.uNoiseStrength, settings.proceduralNoise ? 1f : 0f);
        GLES20.glUniform1f(shader.uAoStrength, settings.aoStrength);
        GLES20.glUniform1f(shader.uAcesEnabled, settings.acesToneMapping ? 1f : 0f);
        GLES20.glUniform1f(shader.uExposure, settings.exposure);
        GLES20.glUniform1f(shader.uLinearOutput, linearOut);
        GLES20.glUniform2f(shader.uScreenSize, viewW, viewH);

        // Bind sampler texture units cleanly
        GLES20.glUniform1i(shader.uTex, 0);
        GLES20.glUniform1i(shader.uNormalTex, 1);
        GLES20.glUniform1i(shader.uOrmTex, 2);
        GLES20.glUniform1i(shader.uShadowTex, 3);
        GLES20.glUniform1i(shader.uReflectTex, 4);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE3);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,
                shadowsOn ? post.getShadowTex() : textures.getWhite());
        GLES20.glActiveTexture(GLES20.GL_TEXTURE4);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,
                reflectionsOn ? post.getReflectTex() : textures.getWhite());

        bindPbrDefaults();
        setPbrSurface(0.9f, 1.0f, 0.0f, 0.0f, 0.14f, 0.0f);
    }

    private void renderSceneContent(MapData map, LightingVariant light, float effectiveDrawDist,
                                    boolean isFppActive, boolean isReflection) {
        // 1. Sky dome backdrop
        drawSky(light);

        // 2. Ground plane (skip in reflection pass since ground is the mirror plane)
        if (!isReflection) {
            drawGround(map);
        }

        // 3. Map architecture with user-controlled distance culling
        drawMapBlocks(map, effectiveDrawDist);

        // 4. Objective beacons & Escort payload
        drawObjectives();
        drawPayload();

        // 5. Training range targets
        drawTrainingTargets();

        // 6. Combatants with soft blob shadow fallback + full articulated skeletal rig
        boolean drawBlobShadows = !frameShadowsActive && settings.shadowsEnabled && !isReflection;
        synchronized (sim) {
            for (int i = 0; i < sim.combatants.size(); i++) {
                Combatant c = sim.combatants.get(i);
                if (c.isLocalPlayer && isFppActive && !isReflection) {
                    continue; // hide own body/head in First-Person mode
                }
                if (drawBlobShadows) {
                    drawShadowBlob(c.x, map.sampleGroundHeight(c.x, c.z, c.y) + 0.03f, c.z, 1.15f);
                }
                drawCombatant(c);
            }
        }

        // 7. Active Aegis shields & Echo decoys
        drawShieldsAndDecoys();

        // 8. Bullet tracers, sparks & optional weather streaks
        drawTracersAndParticles();
        if (!isReflection && settings.weatherEnabled && settings.graphicsPreset.weatherEnabled
                && light.weather != LightingVariant.WeatherType.NONE && !sim.isMenuShowcase) {
            drawWeather(light.weather);
        }
    }

    private void drawFirstPersonViewmodel(Combatant p, LightingVariant light) {
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT);
        System.arraycopy(vpMatrix, 0, fpSavedVp, 0, 16);

        // Viewmodel lives in view space near origin: disable world fog, world shadows & planar reflection
        GLES20.glUniform1f(shader.uFogDensity, 0f);
        GLES20.glUniform3f(shader.uCameraPos, 0f, 0f, 0f);
        GLES20.glUniform3f(shader.uSunDir, 0.35f, 0.80f, 0.45f);
        GLES20.glUniform1f(shader.uShadowsEnabled, 0f);
        GLES20.glUniform1f(shader.uReflectStrength, 0f);

        float aspect = (float) surfaceW / (float) Math.max(1, surfaceH);
        Matrix.perspectiveM(fpProj, 0, 58f, aspect, 0.05f, 12f);
        Matrix.setLookAtM(fpView, 0, 0f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f);
        Matrix.multiplyMM(vpMatrix, 0, fpProj, 0, fpView, 0);

        float targetAds = p.aiming && !p.sprinting && !p.reloading ? 1f : 0f;
        fpAdsLerp += (targetAds - fpAdsLerp) * 0.22f;

        if (settings.viewBobEnabled && p.grounded && p.moveSpeed > 0.4f) {
            fpBobPhase += (p.sprinting ? 0.20f : 0.13f);
        }
        float bobScale = settings.viewBobEnabled
                ? (1f - fpAdsLerp * 0.85f) * (p.grounded && p.moveSpeed > 0.4f ? 1f : 0.12f)
                : 0f;
        float bobX = (float) Math.cos(fpBobPhase) * 0.016f * bobScale;
        float bobY = (float) Math.abs(Math.sin(fpBobPhase)) * 0.016f * bobScale;

        WeaponDef w = p.getActiveWeapon();
        WeaponSkin ws = p.getWeaponSkin();
        CharacterDef cd = p.getCharacterDef();
        AttachmentDef att = p.activeSlot == 0 ? p.getAttachment() : null;

        float len = Math.max(0.32f, w.bodyLength * 0.85f);
        float bh = Math.max(0.08f, w.bodyHeight * 0.72f);
        float adsY = -(att != null && att.hasOptic ? bh * 0.78f : bh * 0.65f);

        float xPos = 0.22f * (1f - fpAdsLerp) + bobX;
        float yPos = (-0.21f * (1f - fpAdsLerp)) + (adsY * fpAdsLerp) - bobY;
        float zPos = -0.46f + p.recoilKick * 0.075f;

        float reloadX = 0f, reloadDip = 0f, reloadZ = 0f;
        float reloadPitch = 0f, reloadRoll = 0f, reloadYaw = 0f;
        float magX = 0f, magY = 0f, magZ = 0f, magTilt = 0f;
        boolean showMag = true;
        float boltPull = 0f;
        float lHandX = 0f, lHandY = 0f, lHandZ = 0f;
        if (p.reloading) {
            float u = 1f - Math.max(0f, p.reloadTimer / Math.max(0.2f, w.reloadTimeSec));
            boolean isPistol = w.weaponClass == WeaponDef.WeaponClass.SIDEARM;
            boolean isShotgun = w.weaponClass == WeaponDef.WeaponClass.SHOTGUN;
            boolean isSniper = w.weaponClass == WeaponDef.WeaponClass.RAIL;
            boolean isLmg = w.weaponClass == WeaponDef.WeaponClass.LMG;
            float rollScale = isLmg ? 1.18f : (isPistol ? 0.78f : 1.0f);
            if (u < 0.16f) {
                // Phase 1: Tactical cant & dip as off-hand releases grip and reaches for magazine
                float k = smooth01(u / 0.16f);
                reloadX = -0.045f * k;
                reloadDip = 0.08f * k;
                reloadZ = 0.025f * k;
                reloadPitch = 14f * k;
                reloadRoll = 36f * k * rollScale;
                reloadYaw = -16f * k;
                lHandX = 0.02f * k;
                lHandY = -0.06f * k;
                lHandZ = 0.12f * k;
            } else if (u < 0.36f) {
                // Phase 2: Magazine release & gravity drop with slight tumble
                float k = smooth01((u - 0.16f) / 0.20f);
                reloadX = -0.045f;
                reloadDip = 0.08f + 0.03f * k;
                reloadZ = 0.025f;
                reloadPitch = 14f + 5f * k;
                reloadRoll = 36f * rollScale;
                reloadYaw = -16f;
                if (isShotgun && !"SG_TYPHOON".equals(w.id)) {
                    // Pump shotgun shell-loading motion
                    float shellPulse = (float) Math.sin(k * Math.PI * 2f);
                    boltPull = Math.max(0f, shellPulse) * 0.4f;
                    lHandY = -0.08f + 0.06f * Math.abs(shellPulse);
                    lHandZ = 0.10f;
                } else {
                    magY = -0.42f * k * k;
                    magX = -0.06f * k;
                    magTilt = 26f * k;
                    lHandX = 0.02f - 0.03f * k;
                    lHandY = -0.06f - 0.18f * k;
                    lHandZ = 0.12f + 0.04f * k;
                }
            } else if (u < 0.62f) {
                // Phase 3: Fresh mag brought smoothly from belt/pouch into mag well
                float k = smooth01((u - 0.36f) / 0.26f);
                if (k < 0.25f) {
                    showMag = !(isLmg || !isShotgun || "SG_TYPHOON".equals(w.id));
                }
                float up = k < 0.25f ? 0f : smooth01((k - 0.25f) / 0.75f);
                reloadX = -0.045f + 0.01f * up;
                reloadDip = 0.11f - 0.02f * up;
                reloadZ = 0.025f;
                reloadPitch = 19f - 6f * up;
                reloadRoll = 36f * rollScale - 8f * up;
                reloadYaw = -16f + 4f * up;
                if (!(isShotgun && !"SG_TYPHOON".equals(w.id))) {
                    magY = -0.40f * (1f - up);
                    magX = -0.07f * (1f - up);
                    magTilt = 24f * (1f - up);
                }
                lHandX = -0.01f + 0.03f * up;
                lHandY = -0.24f + 0.17f * up;
                lHandZ = 0.16f - 0.04f * up;
            } else if (u < 0.72f) {
                // Phase 4: Firm palm-slap lock bump!
                float k = (u - 0.62f) / 0.10f;
                float bump = (float) Math.sin(k * Math.PI);
                reloadX = -0.035f;
                reloadDip = 0.09f - 0.038f * bump;
                reloadZ = 0.025f - 0.015f * bump;
                reloadPitch = 13f - 10f * bump;
                reloadRoll = 28f * rollScale - 8f * bump;
                reloadYaw = -12f;
                magY = 0.016f * bump;
                lHandX = 0.02f;
                lHandY = -0.07f + 0.035f * bump;
                lHandZ = 0.12f;
            } else if (u < 0.90f) {
                // Phase 5: Bolt / Charging handle / Pump rack / Pistol slide cycle
                float k = (u - 0.72f) / 0.18f;
                float rack = (float) Math.sin(k * Math.PI);
                boltPull = rack;
                reloadX = -0.035f * (1f - k * 0.55f);
                reloadDip = 0.09f - 0.04f * k;
                reloadZ = 0.025f + (isSniper ? 0.052f : 0.036f) * rack;
                reloadPitch = 13f * (1f - k * 0.6f) - (isPistol ? 8f : 11f) * rack;
                reloadRoll = (isSniper ? 32f : 24f) * (1f - k * 0.45f);
                reloadYaw = -12f * (1f - k * 0.75f);
                lHandX = 0.01f + (isPistol ? 0.01f : 0.03f) * rack;
                lHandY = 0.05f * rack + (isShotgun ? -0.03f : 0.02f);
                lHandZ = 0.05f + 0.09f * rack;
            } else {
                // Phase 6: Smooth settle back to aim-ready position
                float inv = 1f - smooth01((u - 0.90f) / 0.10f);
                reloadX = -0.016f * inv;
                reloadDip = 0.05f * inv;
                reloadZ = 0.01f * inv;
                reloadPitch = 5f * inv;
                reloadRoll = 13f * inv;
                reloadYaw = -3f * inv;
                lHandX = 0.01f * inv;
                lHandY = 0.01f * inv;
                lHandZ = 0.02f * inv;
            }
        }

        float sprintTilt = p.sprinting && !p.reloading ? 22f : 0f;
        float sprintDrop = p.sprinting && !p.reloading ? 0.06f : 0f;

        Matrix.setIdentityM(fpBase, 0);
        Matrix.translateM(fpBase, 0, xPos + reloadX, yPos - reloadDip - sprintDrop, zPos + reloadZ);
        Matrix.rotateM(fpBase, 0, p.recoilKick * 6.5f - sprintTilt * 0.4f + reloadPitch, 1f, 0f, 0f);
        Matrix.rotateM(fpBase, 0, reloadYaw, 0f, 1f, 0f);
        Matrix.rotateM(fpBase, 0, reloadRoll + sprintTilt, 0f, 0f, 1f);
        Matrix.rotateM(fpBase, 0, p.sprinting ? 14f : 0f, 0f, 1f, 0f);

        Mesh gunBox = activeBoxMesh();
        boolean isHeavySteel = "LMG_TITAN".equals(w.id) || "SG_TYPHOON".equals(w.id);

        // Receiver body (high-poly beveled brushed anodized gunmetal / hazard steel + clearcoat sheen)
        bindModelPbr(isHeavySteel ? TextureLibrary.ModelMaterial.HAZARD_STEEL : TextureLibrary.ModelMaterial.GUN_METAL);
        setPbrSurface(1.25f, 0.72f, 0.85f, 0.65f, 0.10f, 0f);
        drawPart(fpBase, 0f, 0f, 0f, 0.068f, bh, len, ws.r, ws.g, ws.b, 0.30f, 0f, 0f, 0f, gunBox);

        // Top accent rail (woven carbon fiber + glossy clearcoat)
        bindModelPbr(TextureLibrary.ModelMaterial.CARBON_FIBER);
        setPbrSurface(1.30f, 0.65f, 0.45f, 0.85f, 0.08f, 0f);
        drawPart(fpBase, 0f, bh * 0.50f, -0.02f, 0.044f, 0.022f, len * 0.78f, ws.accentR, ws.accentG, ws.accentB, 0.42f, 0f, 0f, 0f, gunBox);

        // Barrel extending toward -Z (suppressor uses carbon fiber wrap)
        float barLen = w.barrelLength * 0.75f + (att != null && att.hasSuppressor ? 0.14f : 0f);
        float barW = (att != null && att.hasSuppressor) ? 0.042f : 0.026f;
        bindModelPbr(att != null && att.hasSuppressor
                ? TextureLibrary.ModelMaterial.CARBON_FIBER : TextureLibrary.ModelMaterial.GUN_METAL);
        setPbrSurface(1.15f, 0.62f, 0.90f, 0.55f, 0.12f, 0f);
        drawPart(fpBase, 0f, 0.014f, -(len * 0.5f + barLen * 0.42f), barW, barW, barLen, 0.26f, 0.29f, 0.34f, 0.48f, 0f, 0f, 0f, gunBox);

        // Distinct weapon-class PBR silhouettes (same shaders, clearcoat & emissive bloom accents!)
        if (w.weaponClass == WeaponDef.WeaponClass.RAIL) {
            // Dual magnetic rail sidebars + glowing accelerator coils for snipers
            boolean isChronos = "SNIPER_CHRONOS".equals(w.id);
            float er = isChronos ? 0.1f : 1.0f;
            float eg = isChronos ? 0.95f : 0.72f;
            float eb = isChronos ? 1.0f : 0.18f;
            bindModelPbr(TextureLibrary.ModelMaterial.CARBON_FIBER);
            setPbrSurface(1.25f, 0.60f, 0.65f, 0.85f, 0.08f, 0f);
            drawPart(fpBase, 0.026f, 0.015f, -(len * 0.5f + barLen * 0.36f), 0.014f, 0.024f, barLen * 0.82f, 0.20f, 0.23f, 0.28f, 0.38f, 0f, 0f, 0f, gunBox);
            drawPart(fpBase, -0.026f, 0.015f, -(len * 0.5f + barLen * 0.36f), 0.014f, 0.024f, barLen * 0.82f, 0.20f, 0.23f, 0.28f, 0.38f, 0f, 0f, 0f, gunBox);
            bindPbrDefaults();
            drawPartUnlit(fpBase, 0f, 0.014f, -(len * 0.5f + barLen * 0.40f), 0.046f, 0.012f, barLen * 0.56f, er, eg, eb, 0.95f, 1.35f, boxMesh);
        } else if (w.weaponClass == WeaponDef.WeaponClass.SHOTGUN) {
            // Wide vented heat shroud for kinetic/auto shotguns
            bindModelPbr(TextureLibrary.ModelMaterial.GUN_METAL);
            setPbrSurface(1.30f, 0.70f, 0.82f, 0.50f, 0.12f, 0f);
            drawPart(fpBase, 0f, 0.012f, -(len * 0.48f + barLen * 0.26f), 0.056f, 0.054f, barLen * 0.58f, 0.24f, 0.26f, 0.30f, 0.40f, 0f, 0f, 0f, gunBox);
        } else if ("AR_VALEN".equals(w.id)) {
            // Bullpup plasma core glowing strip
            bindPbrDefaults();
            drawPartUnlit(fpBase, 0.036f, 0.010f, -0.04f, 0.008f, 0.016f, len * 0.52f, 0.08f, 0.92f, 1.0f, 0.95f, 1.35f, boxMesh);
            drawPartUnlit(fpBase, -0.036f, 0.010f, -0.04f, 0.008f, 0.016f, len * 0.52f, 0.08f, 0.92f, 1.0f, 0.95f, 1.35f, boxMesh);
        } else if ("SMG_WRAITH".equals(w.id) || "PISTOL_VIPER".equals(w.id)) {
            // Dual-port tactical muzzle compensator
            bindModelPbr(TextureLibrary.ModelMaterial.HAZARD_STEEL);
            setPbrSurface(1.25f, 0.65f, 0.88f, 0.62f, 0.10f, 0f);
            drawPart(fpBase, 0f, 0.014f, -(len * 0.5f + barLen * 0.84f), 0.044f, 0.042f, 0.068f, 0.34f, 0.38f, 0.44f, 0.42f, 0f, 0f, 0f, gunBox);
        }

        // Iron sight / Optic frame with bright emissive dot for bloom
        if (att != null && att.hasOptic) {
            bindModelPbr(TextureLibrary.ModelMaterial.CARBON_FIBER);
            setPbrSurface(1.1f, 0.65f, 0.5f, 0.72f, 0.10f, 0f);
            drawPart(fpBase, 0f, bh * 0.76f, 0.03f, 0.042f, 0.042f, 0.08f, 0.22f, 0.25f, 0.30f, 0.35f, 0f, 0f, 0f, gunBox);
            bindPbrDefaults();
            drawPartUnlit(fpBase, 0f, bh * 0.78f, 0.03f, 0.012f, 0.012f, 0.01f, 0.1f, 1.0f, 1.0f, 0.95f, 1.45f, boxMesh);
        } else {
            bindModelPbr(TextureLibrary.ModelMaterial.GUN_METAL);
            setPbrSurface(1.0f, 0.70f, 0.85f, 0.45f, 0.12f, 0f);
            drawPart(fpBase, 0f, bh * 0.65f, -len * 0.42f, 0.016f, 0.026f, 0.016f, 0.30f, 0.34f, 0.38f, 0.35f, 0f, 0f, 0f, gunBox);
        }

        // Animated charging handle / bolt / pistol slide (cycles on recoil AND reload rack!)
        float slideOffset = Math.max(boltPull * 0.085f, p.recoilKick * 0.045f);
        bindModelPbr(TextureLibrary.ModelMaterial.HAZARD_STEEL);
        setPbrSurface(1.30f, 0.58f, 0.92f, 0.72f, 0.10f, 0f);
        drawPart(fpBase, 0.036f, bh * 0.30f, 0.01f + slideOffset, 0.022f, 0.020f, 0.072f, 0.52f, 0.56f, 0.62f, 0.42f, 0f, 0f, 0f, gunBox);
        if (w.weaponClass == WeaponDef.WeaponClass.RAIL) {
            // Side bolt handle knob on snipers
            drawPart(fpBase, 0.056f, bh * 0.32f, 0.03f + slideOffset, 0.028f, 0.016f, 0.018f, 0.72f, 0.75f, 0.80f, 0.45f, 0f, 0f, 0f, gunBox);
        }

        // Animated Magazine (tilts & drops out smoothly during reload, drum for LMGs / Typhoon Auto-12)
        if (showMag) {
            float[] magM = new float[16];
            System.arraycopy(fpBase, 0, magM, 0, 16);
            Matrix.translateM(magM, 0, magX, -0.105f + magY, -0.045f + magZ);
            if (Math.abs(magTilt) > 0.1f) {
                Matrix.rotateM(magM, 0, magTilt, 1f, 0f, 0f);
                Matrix.rotateM(magM, 0, magTilt * 0.45f, 0f, 0f, 1f);
            }
            boolean isDrumMag = (w.weaponClass == WeaponDef.WeaponClass.LMG) || "SG_TYPHOON".equals(w.id);
            bindModelPbr(isDrumMag ? TextureLibrary.ModelMaterial.HAZARD_STEEL : TextureLibrary.ModelMaterial.GUN_GRIP);
            setPbrSurface(1.35f, isDrumMag ? 0.72f : 1.0f, isDrumMag ? 0.75f : 0.12f, isDrumMag ? 0.55f : 0.12f, 0.20f, 0f);
            if (isDrumMag) {
                drawPart(magM, 0f, 0f, 0f, 0.12f, 0.10f, 0.12f, ws.accentR * 0.92f, ws.accentG * 0.92f, ws.accentB * 0.92f, 0.30f, 0f, 0f, 0f, cylMesh);
            } else {
                drawPart(magM, 0f, 0f, 0f, 0.036f, 0.13f, 0.068f, ws.accentR * 0.92f, ws.accentG * 0.92f, ws.accentB * 0.92f, 0.28f, 0f, 0f, 0f, gunBox);
            }
        }

        if (att != null && att.hasGrip) {
            drawPart(fpBase, 0f, -0.085f, -len * 0.26f, 0.032f, 0.095f, 0.036f, 0.28f, 0.30f, 0.34f, 0.22f, 0f, 0f, 0f, gunBox);
        }

        // Tactical sleeves / forearms (ballistic camo weave — left arm tracks reload phases!)
        bindModelPbr(TextureLibrary.ModelMaterial.ARMOR_CAMO);
        setPbrSurface(1.15f, 0.95f, 0.15f, 0.20f, 0.22f, 0f);
        drawPart(fpBase, 0.01f, -0.09f, 0.14f, 0.075f, 0.08f, 0.22f, cd.primaryR, cd.primaryG, cd.primaryB, 0.22f, 0f, 0f, 0f, gunBox);
        drawPart(fpBase, -0.075f + lHandX, -0.065f + lHandY, -0.14f + lHandZ, 0.062f, 0.062f, 0.20f, cd.primaryR * 0.9f, cd.primaryG * 0.9f, cd.primaryB * 0.9f, 0.22f, 0f, 0f, 0f, gunBox);

        // Gloved grip palms
        bindModelPbr(TextureLibrary.ModelMaterial.GUN_GRIP);
        setPbrSurface(1.25f, 1.0f, 0.05f, 0.08f, 0.28f, 0f);
        drawPart(fpBase, 0f, -0.06f, 0.07f, 0.068f, 0.06f, 0.06f, 0.24f, 0.26f, 0.28f, 0.18f, 0f, 0f, 0f, gunBox);
        drawPart(fpBase, -0.02f + lHandX, -0.05f + lHandY, -0.16f + lHandZ, 0.064f, 0.052f, 0.06f, 0.24f, 0.26f, 0.28f, 0.18f, 0f, 0f, 0f, gunBox);

        // First-person muzzle flash (bright emissive bloom source)
        if (p.muzzleFlashTimer > 0f) {
            bindTex(textures.getGlow());
            GLES20.glDepthMask(false);
            drawPartUnlit(fpBase, 0f, 0.015f, -(len * 0.5f + barLen + 0.08f), 0.28f, 0.28f, 0.28f, 1.0f, 0.88f, 0.42f, 0.94f, 1.55f, sphereMesh);
            GLES20.glDepthMask(true);
        }

        // Restore world lighting, shadow flag & VP matrix
        float liveFog = settings.volumetricFog ? light.fogDensity * settings.fogDensityScale : 0f;
        GLES20.glUniform1f(shader.uFogDensity, liveFog);
        GLES20.glUniform3f(shader.uCameraPos, camera.posX, camera.posY, camera.posZ);
        GLES20.glUniform3f(shader.uSunDir, light.sunDirX, light.sunDirY, light.sunDirZ);
        GLES20.glUniform1f(shader.uShadowsEnabled, frameShadowsActive ? 1f : 0f);
        System.arraycopy(fpSavedVp, 0, vpMatrix, 0, 16);
    }

    private void drawSky(LightingVariant light) {
        GLES20.glDepthMask(false);
        GLES20.glDisable(GLES20.GL_CULL_FACE);
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, camera.posX, camera.posY - 12f, camera.posZ);
        Matrix.scaleM(modelMatrix, 0, 260f, 180f, 260f);
        bindPbrDefaults();
        setMaterialParams(1f, 0f, 0f, light.skyTopR, light.skyTopG, light.skyTopB, 1f, 0f, 0f, 0f);
        drawMesh(domeMesh, 1f, 1f);

        // Glowing sun disc (feeds emissive bloom!)
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, camera.posX + light.sunDirX * 140f, camera.posY + light.sunDirY * 140f, camera.posZ + light.sunDirZ * 140f);
        Matrix.scaleM(modelMatrix, 0, 14f, 14f, 14f);
        setMaterialParams(1f, 0f, 0f, light.sunR, light.sunG, light.sunB, 1f,
                light.sunR * 1.15f, light.sunG * 1.05f, light.sunB * 0.85f);
        drawMesh(sphereMesh, 1f, 1f);

        GLES20.glEnable(GLES20.GL_CULL_FACE);
        GLES20.glDepthMask(true);
    }

    private void drawGround(MapData map) {
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.scaleM(modelMatrix, 0, map.halfExtentX * 2.5f, 1f, map.halfExtentZ * 2.5f);
        bindMaterialPbr(map.groundMaterial);

        float refl = 0f;
        float cc = 0f;
        float roughScale = 1.0f;
        if (map.groundMaterial == MapData.MaterialType.ASPHALT) {
            refl = frameReflectionsActive ? 0.30f : 0f;
            cc = 0.22f;
            roughScale = 0.88f;
        } else if (map.groundMaterial == MapData.MaterialType.WATER) {
            refl = frameReflectionsActive ? 0.65f : 0f;
            cc = 0.85f;
            roughScale = 0.35f;
        } else if (map.groundMaterial == MapData.MaterialType.SNOW) {
            refl = frameReflectionsActive ? 0.16f : 0f;
            cc = 0.25f;
        }
        setPbrSurface(1.05f, roughScale, 0.0f, cc, 0.16f, refl);
        setMaterialParams(0f, 0f, 0.16f, map.groundTintR, map.groundTintG, map.groundTintB, 1f, 0f, 0f, 0f);
        drawMesh(groundMesh, 1f, 1f);
        setPbrSurface(0.95f, 1.0f, 0.0f, 0f, 0.14f, 0f);
    }

    private void drawMapBlocks(MapData map, float maxDist) {
        float maxD2 = maxDist * maxDist;
        for (int i = 0; i < map.blocks.size(); i++) {
            MapData.MapBlock b = map.blocks.get(i);
            float dx = b.cx - camera.posX, dz = b.cz - camera.posZ;
            if (dx * dx + dz * dz > maxD2 + b.sx * b.sx) continue;

            Matrix.setIdentityM(modelMatrix, 0);
            Matrix.translateM(modelMatrix, 0, b.cx, b.cy, b.cz);
            float rotY = 0f;
            Mesh mesh = boxMesh;
            switch (b.shape) {
                case RAMP_POS_Z: mesh = rampMesh; rotY = 0f; break;
                case RAMP_NEG_Z: mesh = rampMesh; rotY = 180f; break;
                case RAMP_POS_X: mesh = rampMesh; rotY = 90f; break;
                case RAMP_NEG_X: mesh = rampMesh; rotY = -90f; break;
                case CYLINDER: mesh = cylMesh; break;
                case CONE: mesh = coneMesh; break;
                case DOME: mesh = domeMesh; break;
                default:
                    // Use smooth beveled boxes on compact props/crates/cover blocks when High-Poly Meshes is ON
                    if (b.material == MapData.MaterialType.CRATE || (b.sx <= 3.5f && b.sy <= 3.5f && b.sz <= 3.5f)) {
                        mesh = activeBoxMesh();
                    }
                    break;
            }
            if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f);
            Matrix.scaleM(modelMatrix, 0, b.sx, b.sy, b.sz);

            bindMaterialPbr(b.material);
            boolean isLampBulb = b.material == MapData.MaterialType.GLASS && b.sy < 0.4f;
            if (isLampBulb) {
                setPbrSurface(0f, 0.2f, 0f, 0.8f, 0.08f, 0f);
                setMaterialParams(1f, 0f, 0f, b.tintR, b.tintG, b.tintB, 1f,
                        b.tintR * 1.35f, b.tintG * 1.35f, b.tintB * 1.35f);
            } else {
                float spec = 0.14f, cc = 0f, ccRough = 0.16f, metal = 0f, refl = 0f, nStr = 1.0f;
                switch (b.material) {
                    case GLASS:
                        spec = 0.82f; cc = 0.95f; ccRough = 0.06f; metal = 0.15f;
                        refl = frameReflectionsActive ? 0.58f : 0f;
                        break;
                    case WATER:
                        spec = 0.88f; cc = 0.90f; ccRough = 0.07f;
                        refl = frameReflectionsActive ? 0.65f : 0f;
                        break;
                    case METAL:
                        spec = 0.62f; cc = 0.35f; ccRough = 0.14f; metal = 0.65f; nStr = 1.15f;
                        refl = frameReflectionsActive ? 0.22f : 0f;
                        break;
                    case RUST:
                        spec = 0.32f; metal = 0.25f; nStr = 1.25f;
                        break;
                    case BRICK:
                    case STONE:
                    case CRATE:
                        nStr = 1.25f;
                        break;
                    default:
                        break;
                }
                setPbrSurface(nStr, 1.0f, metal, cc, ccRough, refl);
                setMaterialParams(0f, 0f, spec, b.tintR, b.tintG, b.tintB, 1f, 0f, 0f, 0f);
            }
            float uvX = Math.max(1f, b.sx * b.tileScale);
            float uvY = Math.max(1f, b.sy * b.tileScale);
            drawMesh(mesh, uvX, uvY);
        }
        setPbrSurface(0.95f, 1.0f, 0f, 0f, 0.14f, 0f);
    }

    private void drawShadowBlob(float x, float y, float z, float size) {
        GLES20.glDepthMask(false);
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, x, y, z);
        Matrix.scaleM(modelMatrix, 0, size, 1f, size);
        bindPbrDefaults();
        bindTex(textures.getShadowBlob());
        setMaterialParams(1f, 0f, 0f, 1f, 1f, 1f, settings.shadowQuality == 0 ? 0.45f : 0.65f, 0f, 0f, 0f);
        drawMesh(flatQuadMesh, 1f, 1f);
        GLES20.glDepthMask(true);
    }

    private void drawCombatant(Combatant c) {
        CharacterDef cd = c.getCharacterDef();
        OutfitSkin skin = c.getOutfitSkin();
        CharacterPose pose = c.pose;

        float pr = skin.overridePalette ? skin.tintR : cd.primaryR;
        float pg = skin.overridePalette ? skin.tintG : cd.primaryG;
        float pb = skin.overridePalette ? skin.tintB : cd.primaryB;

        float teamR = c.team == 0 ? 0.18f : 0.96f;
        float teamG = c.team == 0 ? 0.68f : 0.24f;
        float teamB = c.team == 0 ? 1.00f : 0.30f;

        float flash = c.hitFlashTimer > 0f ? 0.85f : 0f;
        float rim = c.scannedTimer > 0f ? 1.4f : (c.isLocalPlayer ? 0.28f : 0.55f);
        float emR = flash + (c.scannedTimer > 0f ? 0.85f : 0f);
        float emG = flash * 0.25f + (c.scannedTimer > 0f ? 0.48f : 0f);
        float emB = flash * 0.2f;

        float[] base = new float[16];
        Matrix.setIdentityM(base, 0);
        Matrix.translateM(base, 0, c.x, c.y + pose.pelvisYOffset, c.z);
        Matrix.rotateM(base, 0, c.yawDeg, 0f, 1f, 0f);

        bindModelPbr(TextureLibrary.ModelMaterial.ARMOR_CAMO);
        setPbrSurface(1.1f, 0.92f, 0.12f, 0.18f, 0.20f, 0f);

        // Legs
        drawLeg(base, -0.14f, pose.leftHipPitchDeg, pose.leftKneePitchDeg, pr * 0.85f, pg * 0.85f, pb * 0.85f, rim, emR, emG, emB);
        drawLeg(base, 0.14f, pose.rightHipPitchDeg, pose.rightKneePitchDeg, pr * 0.85f, pg * 0.85f, pb * 0.85f, rim, emR, emG, emB);

        // Pelvis / belt
        bindModelPbr(TextureLibrary.ModelMaterial.GUN_GRIP);
        setPbrSurface(1.2f, 1.0f, 0.06f, 0.10f, 0.26f, 0f);
        drawPart(base, 0f, 0.86f, 0f, 0.42f, 0.20f, 0.28f, pr * 0.72f, pg * 0.72f, pb * 0.72f, rim, emR, emG, emB, activeBoxMesh());

        // Torso group
        float[] torso = new float[16];
        System.arraycopy(base, 0, torso, 0, 16);
        Matrix.translateM(torso, 0, 0f, 0.96f, 0f);
        Matrix.rotateM(torso, 0, pose.torsoYawDeg, 0f, 1f, 0f);
        Matrix.rotateM(torso, 0, pose.torsoPitchDeg, 1f, 0f, 0f);
        Matrix.rotateM(torso, 0, pose.torsoRollDeg, 0f, 0f, 1f);

        float chestW = cd.hasHeavyPlates ? 0.56f : 0.48f;
        bindModelPbr(TextureLibrary.ModelMaterial.ARMOR_CAMO);
        setPbrSurface(1.1f, 0.90f, 0.15f, 0.25f, 0.18f, 0f);
        drawPart(torso, 0f, 0.28f, 0f, chestW, 0.52f, 0.30f, pr, pg, pb, rim, emR, emG, emB, activeBoxMesh());

        // Tactical chest plate (clearcoat painted ballistic steel)
        bindModelPbr(TextureLibrary.ModelMaterial.GUN_METAL);
        setPbrSurface(1.2f, 0.65f, 0.78f, 0.72f, 0.10f, frameReflectionsActive ? 0.18f : 0f);
        drawPart(torso, 0f, 0.34f, 0.15f, chestW * 0.75f, 0.22f, 0.06f, teamR, teamG, teamB, rim, emR, emG, emB, activeBoxMesh());

        // Backpack / comms unit & pauldrons (carbon fiber + clearcoat)
        bindModelPbr(TextureLibrary.ModelMaterial.CARBON_FIBER);
        setPbrSurface(1.2f, 0.62f, 0.45f, 0.75f, 0.10f, 0f);
        float packH = cd.hasShoulderPack ? 0.46f : 0.34f;
        drawPart(torso, 0f, 0.28f, -0.20f, 0.30f, packH, 0.16f, cd.accentR * 0.85f, cd.accentG * 0.85f, cd.accentB * 0.85f, rim, emR, emG, emB, activeBoxMesh());

        drawPart(torso, -chestW * 0.58f, 0.44f, 0f, 0.18f, 0.18f, 0.22f, cd.accentR, cd.accentG, cd.accentB, rim, emR, emG, emB, activeBoxMesh());
        drawPart(torso, chestW * 0.58f, 0.44f, 0f, 0.18f, 0.18f, 0.22f, cd.accentR, cd.accentG, cd.accentB, rim, emR, emG, emB, activeBoxMesh());

        // Head + helmet + glowing visor
        float[] head = new float[16];
        System.arraycopy(torso, 0, head, 0, 16);
        Matrix.translateM(head, 0, 0f, 0.62f, 0f);
        Matrix.rotateM(head, 0, pose.headYawDeg, 0f, 1f, 0f);
        Matrix.rotateM(head, 0, pose.headPitchDeg, 1f, 0f, 0f);
        bindPbrDefaults();
        setPbrSurface(0.2f, 0.85f, 0f, 0.08f, 0.30f, 0f);
        drawPart(head, 0f, 0.08f, 0f, 0.24f, 0.24f, 0.24f, cd.skinToneR, cd.skinToneG, cd.skinToneB, rim, emR, emG, emB, sphereMesh);

        // Helmet dome (clearcoat armor finish)
        bindModelPbr(TextureLibrary.ModelMaterial.ARMOR_CAMO);
        setPbrSurface(1.1f, 0.72f, 0.25f, 0.68f, 0.10f, frameReflectionsActive ? 0.16f : 0f);
        drawPart(head, 0f, 0.15f, -0.01f, 0.28f, 0.24f, 0.28f, pr, pg, pb, rim, emR, emG, emB, domeMesh);

        // Glowing tactical visor (bloom source!)
        bindPbrDefaults();
        setPbrSurface(0f, 0.12f, 0.2f, 0.92f, 0.05f, frameReflectionsActive ? 0.35f : 0f);
        drawPart(head, 0f, 0.10f, 0.125f, 0.20f, 0.065f, 0.05f, cd.visorR, cd.visorG, cd.visorB, 0f,
                cd.visorR * 0.95f, cd.visorG * 0.95f, cd.visorB * 0.95f, activeBoxMesh());

        // Right arm & weapon assembly
        bindModelPbr(TextureLibrary.ModelMaterial.ARMOR_CAMO);
        setPbrSurface(1.05f, 0.92f, 0.12f, 0.18f, 0.22f, 0f);
        float[] rightArm = new float[16];
        System.arraycopy(torso, 0, rightArm, 0, 16);
        Matrix.translateM(rightArm, 0, -chestW * 0.54f, 0.42f, 0f);
        Matrix.rotateM(rightArm, 0, pose.rightShoulderPitchDeg, 1f, 0f, 0f);
        drawPart(rightArm, 0f, -0.15f, 0f, 0.13f, 0.30f, 0.13f, pr * 0.92f, pg * 0.92f, pb * 0.92f, rim, emR, emG, emB, activeBoxMesh());
        Matrix.translateM(rightArm, 0, 0f, -0.28f, 0f);
        Matrix.rotateM(rightArm, 0, pose.rightElbowDeg, 1f, 0f, 0f);
        drawPart(rightArm, 0f, -0.14f, 0f, 0.11f, 0.28f, 0.11f, cd.skinToneR * 0.9f, cd.skinToneG * 0.9f, cd.skinToneB * 0.9f, rim, emR, emG, emB, activeBoxMesh());

        drawWeaponOnHand(rightArm, c);

        // Left arm
        bindModelPbr(TextureLibrary.ModelMaterial.ARMOR_CAMO);
        setPbrSurface(1.05f, 0.92f, 0.12f, 0.18f, 0.22f, 0f);
        float[] leftArm = new float[16];
        System.arraycopy(torso, 0, leftArm, 0, 16);
        Matrix.translateM(leftArm, 0, chestW * 0.54f, 0.42f, 0f);
        Matrix.rotateM(leftArm, 0, pose.leftShoulderPitchDeg, 1f, 0f, 0f);
        drawPart(leftArm, 0f, -0.15f, 0f, 0.13f, 0.30f, 0.13f, pr * 0.92f, pg * 0.92f, pb * 0.92f, rim, emR, emG, emB, activeBoxMesh());
        Matrix.translateM(leftArm, 0, 0f, -0.28f, 0f);
        Matrix.rotateM(leftArm, 0, pose.leftElbowDeg, 1f, 0f, 0f);
        drawPart(leftArm, 0f, -0.14f, 0f, 0.11f, 0.28f, 0.11f, cd.skinToneR * 0.9f, cd.skinToneG * 0.9f, cd.skinToneB * 0.9f, rim, emR, emG, emB, activeBoxMesh());
    }

    private void drawLeg(float[] base, float xOff, float hipPitch, float kneePitch,
                         float r, float g, float b, float rim, float emR, float emG, float emB) {
        float[] leg = new float[16];
        System.arraycopy(base, 0, leg, 0, 16);
        Matrix.translateM(leg, 0, xOff, 0.80f, 0f);
        Matrix.rotateM(leg, 0, hipPitch, 1f, 0f, 0f);
        bindModelPbr(TextureLibrary.ModelMaterial.ARMOR_CAMO);
        drawPart(leg, 0f, -0.20f, 0f, 0.16f, 0.42f, 0.17f, r, g, b, rim, emR, emG, emB, activeBoxMesh());
        Matrix.translateM(leg, 0, 0f, -0.40f, 0f);
        Matrix.rotateM(leg, 0, kneePitch, 1f, 0f, 0f);
        drawPart(leg, 0f, -0.19f, 0f, 0.14f, 0.38f, 0.15f, r * 0.92f, g * 0.92f, b * 0.92f, rim, emR, emG, emB, activeBoxMesh());
        bindModelPbr(TextureLibrary.ModelMaterial.GUN_GRIP);
        drawPart(leg, 0f, -0.38f, 0.05f, 0.15f, 0.12f, 0.26f, 0.24f, 0.25f, 0.28f, rim, emR, emG, emB, activeBoxMesh());
    }

    private void drawWeaponOnHand(float[] hand, Combatant c) {
        WeaponDef w = c.getActiveWeapon();
        WeaponSkin ws = c.getWeaponSkin();
        AttachmentDef att = c.activeSlot == 0 ? c.getAttachment() : null;

        float[] wm = new float[16];
        System.arraycopy(hand, 0, wm, 0, 16);
        Matrix.translateM(wm, 0, 0.08f, -0.24f, 0.12f + c.pose.weaponRecoilZ);
        Matrix.rotateM(wm, 0, 90f + c.pose.weaponPitchDeg, 1f, 0f, 0f);
        Matrix.rotateM(wm, 0, c.pose.weaponYawDeg, 0f, 1f, 0f);
        Matrix.rotateM(wm, 0, c.pose.weaponRollDeg, 0f, 0f, 1f);

        Mesh tpBox = activeBoxMesh();
        boolean tpHeavy = "LMG_TITAN".equals(w.id) || "SG_TYPHOON".equals(w.id);
        bindModelPbr(tpHeavy ? TextureLibrary.ModelMaterial.HAZARD_STEEL : TextureLibrary.ModelMaterial.GUN_METAL);
        setPbrSurface(1.2f, 0.68f, 0.85f, 0.65f, 0.10f, 0f);
        drawPart(wm, 0f, 0f, 0f, 0.09f, w.bodyHeight, w.bodyLength, ws.r, ws.g, ws.b, 0.25f, 0f, 0f, 0f, tpBox);

        bindModelPbr(TextureLibrary.ModelMaterial.CARBON_FIBER);
        setPbrSurface(1.2f, 0.62f, 0.45f, 0.78f, 0.09f, 0f);
        drawPart(wm, 0f, w.bodyHeight * 0.45f, 0f, 0.06f, 0.03f, w.bodyLength * 0.72f, ws.accentR, ws.accentG, ws.accentB, 0.32f, 0f, 0f, 0f, tpBox);

        float barLen = w.barrelLength + (att != null && att.hasSuppressor ? 0.18f : 0f);
        float barW = (att != null && att.hasSuppressor) ? 0.065f : 0.042f;
        bindModelPbr(att != null && att.hasSuppressor
                ? TextureLibrary.ModelMaterial.CARBON_FIBER : TextureLibrary.ModelMaterial.GUN_METAL);
        drawPart(wm, 0f, 0.02f, w.bodyLength * 0.5f + barLen * 0.4f, barW, barW, barLen, 0.26f, 0.29f, 0.34f, 0.35f, 0f, 0f, 0f, tpBox);

        if (w.weaponClass == WeaponDef.WeaponClass.RAIL) {
            boolean isChronos = "SNIPER_CHRONOS".equals(w.id);
            bindPbrDefaults();
            drawPartUnlit(wm, 0f, 0.02f, w.bodyLength * 0.5f + barLen * 0.45f, 0.058f, 0.016f, barLen * 0.55f,
                    isChronos ? 0.1f : 1.0f, isChronos ? 0.95f : 0.72f, isChronos ? 1.0f : 0.18f, 0.95f, 1.35f, boxMesh);
        } else if ("AR_VALEN".equals(w.id)) {
            bindPbrDefaults();
            drawPartUnlit(wm, 0.046f, 0.01f, 0f, 0.012f, 0.02f, w.bodyLength * 0.55f, 0.08f, 0.92f, 1.0f, 0.95f, 1.25f, boxMesh);
        }

        boolean tpDrum = (w.weaponClass == WeaponDef.WeaponClass.LMG) || "SG_TYPHOON".equals(w.id);
        float[] tpMag = new float[16];
        System.arraycopy(wm, 0, tpMag, 0, 16);
        Matrix.translateM(tpMag, 0, c.pose.reloadMagOffsetX, -0.135f + c.pose.reloadMagOffsetY, 0.06f + c.pose.reloadMagOffsetZ);
        if (Math.abs(c.pose.reloadMagRotDeg) > 0.1f) {
            Matrix.rotateM(tpMag, 0, c.pose.reloadMagRotDeg, 1f, 0f, 0f);
        }
        bindModelPbr(tpDrum ? TextureLibrary.ModelMaterial.HAZARD_STEEL : TextureLibrary.ModelMaterial.GUN_GRIP);
        setPbrSurface(1.25f, tpDrum ? 0.72f : 1.0f, tpDrum ? 0.75f : 0.10f, tpDrum ? 0.55f : 0.10f, 0.22f, 0f);
        if (tpDrum) {
            drawPart(tpMag, 0f, 0f, 0f, 0.15f, 0.12f, 0.15f, ws.accentR * 0.9f, ws.accentG * 0.9f, ws.accentB * 0.9f, 0.24f, 0f, 0f, 0f, cylMesh);
        } else {
            drawPart(tpMag, 0f, 0f, 0f, 0.05f, 0.18f, 0.09f, ws.accentR * 0.9f, ws.accentG * 0.9f, ws.accentB * 0.9f, 0.22f, 0f, 0f, 0f, tpBox);
        }
        // Third-person charging handle / bolt cycle
        drawPart(wm, 0.048f, w.bodyHeight * 0.30f, -0.02f - c.pose.reloadBoltPull * 0.11f, 0.028f, 0.025f, 0.09f, 0.55f, 0.60f, 0.65f, 0.38f, 0f, 0f, 0f, tpBox);

        if (att != null && att.hasOptic) {
            bindModelPbr(TextureLibrary.ModelMaterial.CARBON_FIBER);
            setPbrSurface(1.1f, 0.6f, 0.5f, 0.75f, 0.1f, 0f);
            drawPart(wm, 0f, w.bodyHeight * 0.65f, -0.04f, 0.06f, 0.07f, 0.14f, 0.22f, 0.25f, 0.30f, 0.32f, 0f, 0f, 0f, tpBox);
        }
        if (att != null && att.hasGrip) {
            bindModelPbr(TextureLibrary.ModelMaterial.GUN_GRIP);
            drawPart(wm, 0f, -0.11f, w.bodyLength * 0.28f, 0.045f, 0.12f, 0.05f, 0.26f, 0.28f, 0.32f, 0.22f, 0f, 0f, 0f, tpBox);
        }
        if (c.muzzleFlashTimer > 0f) {
            bindPbrDefaults();
            bindTex(textures.getGlow());
            GLES20.glDepthMask(false);
            drawPartUnlit(wm, 0f, 0.02f, w.bodyLength * 0.5f + barLen + 0.14f, 0.36f, 0.36f, 0.36f, 1.0f, 0.85f, 0.35f, 0.95f, 1.65f, sphereMesh);
            GLES20.glDepthMask(true);
        }
    }

    private void drawObjectives() {
        bindPbrDefaults();
        for (WorldObjects.ObjectivePoint op : sim.objectives) {
            if (!op.active) continue;
            float r = op.ownerTeam == 0 ? 0.18f : (op.ownerTeam == 1 ? 1.0f : 1.0f);
            float g = op.ownerTeam == 0 ? 0.68f : (op.ownerTeam == 1 ? 0.24f : 0.72f);
            float b = op.ownerTeam == 0 ? 1.00f : (op.ownerTeam == 1 ? 0.32f : 0.12f);

            GLES20.glDepthMask(false);
            Matrix.setIdentityM(modelMatrix, 0);
            Matrix.translateM(modelMatrix, 0, op.x, op.y + 0.08f, op.z);
            Matrix.scaleM(modelMatrix, 0, op.radius * 2f, 0.08f, op.radius * 2f);
            setMaterialParams(1f, 0f, 0f, r, g, b, 0.28f, r * 0.95f, g * 0.95f, b * 0.95f);
            drawMesh(cylMesh, 1f, 1f);

            Matrix.setIdentityM(modelMatrix, 0);
            Matrix.translateM(modelMatrix, 0, op.x, op.y + 4.5f, op.z);
            Matrix.scaleM(modelMatrix, 0, 0.28f, 9f, 0.28f);
            setMaterialParams(1f, 0f, 0f, r, g, b, 0.50f, r * 1.15f, g * 1.15f, b * 1.15f);
            drawMesh(cylMesh, 1f, 1f);
            GLES20.glDepthMask(true);
        }
    }

    private void drawPayload() {
        WorldObjects.EscortPayload pl = sim.payload;
        if (!pl.enabled) return;
        float[] m = new float[16];
        Matrix.setIdentityM(m, 0);
        Matrix.translateM(m, 0, pl.x, pl.y + 0.75f, pl.z);
        Matrix.rotateM(m, 0, pl.yawDeg, 0f, 1f, 0f);
        bindModelPbr(TextureLibrary.ModelMaterial.HAZARD_STEEL);
        setPbrSurface(1.25f, 0.72f, 0.78f, 0.65f, 0.12f, frameReflectionsActive ? 0.22f : 0f);
        drawPart(m, 0f, 0f, 0f, 2.0f, 1.1f, 3.0f, 0.65f, 0.72f, 0.80f, 0.42f, 0f, 0f, 0f, activeBoxMesh());

        bindModelPbr(TextureLibrary.ModelMaterial.CARBON_FIBER);
        setPbrSurface(1.1f, 0.55f, 0.55f, 0.85f, 0.08f, frameReflectionsActive ? 0.30f : 0f);
        drawPart(m, 0f, 0.75f, 0f, 1.2f, 0.55f, 1.2f, 0.16f, 0.88f, 1.0f, 0.62f, 0f, 0.85f, 1.15f, domeMesh);
    }

    private void drawTrainingTargets() {
        for (WorldObjects.TrainingTarget tt : sim.trainingTargets) {
            if (!tt.standing) continue;
            float[] m = new float[16];
            Matrix.setIdentityM(m, 0);
            Matrix.translateM(m, 0, tt.x, tt.y, tt.z);
            bindModelPbr(TextureLibrary.ModelMaterial.HAZARD_STEEL);
            setPbrSurface(1.2f, 0.78f, 0.65f, 0.45f, 0.14f, 0f);
            drawPart(m, 0f, 0.45f, 0f, 0.2f, 0.9f, 0.2f, 0.75f, 0.78f, 0.82f, 0.25f, 0f, 0f, 0f, activeBoxMesh());
            drawPart(m, 0f, 1.25f, 0f, 0.85f, 0.95f, 0.16f, 0.95f, 0.45f, 0.28f, 0.42f, 0.35f, 0f, 0f, activeBoxMesh());
            bindPbrDefaults();
            drawPart(m, 0f, 1.28f, 0.09f, 0.40f, 0.40f, 0.04f, 1.0f, 0.88f, 0.18f, 0f, 0.45f, 0.32f, 0f, activeBoxMesh());
        }
    }

    private void drawShieldsAndDecoys() {
        bindPbrDefaults();
        GLES20.glDepthMask(false);
        for (WorldObjects.ShieldBarrier sb : sim.shields) {
            float[] m = new float[16];
            Matrix.setIdentityM(m, 0);
            Matrix.translateM(m, 0, sb.x, sb.y + 1.0f, sb.z);
            Matrix.rotateM(m, 0, sb.yawDeg, 0f, 1f, 0f);
            drawPartUnlit(m, 0f, 0f, 0f, 2.8f, 1.75f, 0.14f, 0.08f, 0.82f, 1.0f, 0.45f, 0.95f, activeBoxMesh());
        }
        for (WorldObjects.DecoyEntity d : sim.decoys) {
            float[] m = new float[16];
            Matrix.setIdentityM(m, 0);
            Matrix.translateM(m, 0, d.x, d.y + 0.9f, d.z);
            drawPartUnlit(m, 0f, 0f, 0f, 0.7f, 1.7f, 0.7f, 0.72f, 0.35f, 1.0f, 0.58f, 1.05f, cylMesh);
        }
        GLES20.glDepthMask(true);
    }

    private void drawTracersAndParticles() {
        bindPbrDefaults();
        GLES20.glDepthMask(false);
        for (WorldObjects.Tracer t : sim.tracers) {
            if (!t.active) continue;
            float mx = (t.x0 + t.x1) * 0.5f;
            float my = (t.y0 + t.y1) * 0.5f;
            float mz = (t.z0 + t.z1) * 0.5f;
            float dx = t.x1 - t.x0, dy = t.y1 - t.y0, dz = t.z1 - t.z0;
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 0.2f) continue;
            float yaw = (float) Math.toDegrees(Math.atan2(dx, dz));
            float hLen = (float) Math.sqrt(dx * dx + dz * dz);
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, hLen));
            float alpha = Math.max(0f, t.life / t.maxLife);

            Matrix.setIdentityM(modelMatrix, 0);
            Matrix.translateM(modelMatrix, 0, mx, my, mz);
            Matrix.rotateM(modelMatrix, 0, yaw, 0f, 1f, 0f);
            Matrix.rotateM(modelMatrix, 0, pitch, 1f, 0f, 0f);
            Matrix.scaleM(modelMatrix, 0, 0.06f, 0.06f, Math.min(len, 18f));
            setMaterialParams(1f, 0f, 0f, t.r, t.g, t.b, alpha * 0.88f, t.r * 1.45f, t.g * 1.45f, t.b * 1.45f);
            drawMesh(boxMesh, 1f, 1f);
        }

        for (WorldObjects.Particle p : sim.particles) {
            if (!p.active) continue;
            float alpha = Math.max(0f, p.life / p.maxLife);
            Matrix.setIdentityM(modelMatrix, 0);
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z);
            Matrix.scaleM(modelMatrix, 0, p.size, p.size, p.size);
            setMaterialParams(1f, 0f, 0f, p.r, p.g, p.b, alpha, p.r * 1.25f, p.g * 1.25f, p.b * 1.25f);
            drawMesh(boxMesh, 1f, 1f);
        }
        GLES20.glDepthMask(true);
    }

    private void drawWeather(LightingVariant.WeatherType weather) {
        boolean isSnow = (weather == LightingVariant.WeatherType.SNOW);
        int count = settings.effectsQuality >= 2 ? 56 : (settings.effectsQuality == 1 ? 30 : 14);
        bindPbrDefaults();
        GLES20.glDepthMask(false);
        for (int i = 0; i < count; i++) {
            float seed = i * 17.3f;
            float rx = ((seed * 3.1f) % 24f) - 12f;
            float rz = ((seed * 5.7f) % 24f) - 12f;
            float fallSpeed = isSnow ? 3.2f : 18f;
            float ry = 12f - ((rainTime * fallSpeed + seed * 1.9f) % 14f);
            Matrix.setIdentityM(modelMatrix, 0);
            Matrix.translateM(modelMatrix, 0, camera.posX + rx, Math.max(0.2f, camera.posY + ry - 2f), camera.posZ + rz);
            Matrix.scaleM(modelMatrix, 0, isSnow ? 0.11f : 0.03f, isSnow ? 0.11f : 0.72f, isSnow ? 0.11f : 0.03f);
            setMaterialParams(1f, 0f, 0f, isSnow ? 0.96f : 0.76f, isSnow ? 0.98f : 0.84f, 1.0f, isSnow ? 0.72f : 0.34f, 0f, 0f, 0f);
            drawMesh(boxMesh, 1f, 1f);
        }
        GLES20.glDepthMask(true);
    }

    private void projectMarkers() {
        List<GameHudSnapshot.ScreenMarker> markers = new java.util.ArrayList<>();
        for (WorldObjects.ObjectivePoint op : sim.objectives) {
            if (!op.active) continue;
            float[] pt = project(op.x, op.y + 3.2f, op.z);
            if (pt != null) {
                int col = op.ownerTeam == 0 ? 0xFF2F9BFF : (op.ownerTeam == 1 ? 0xFFFF3B5C : 0xFFFFB300);
                float dx = op.x - camera.posX, dz = op.z - camera.posZ;
                markers.add(new GameHudSnapshot.ScreenMarker(pt[0], pt[1], op.label, col, (float) Math.sqrt(dx * dx + dz * dz)));
            }
        }
        if (sim.payload.enabled) {
            float[] pt = project(sim.payload.x, sim.payload.y + 2.8f, sim.payload.z);
            if (pt != null) {
                float dx = sim.payload.x - camera.posX, dz = sim.payload.z - camera.posZ;
                markers.add(new GameHudSnapshot.ScreenMarker(pt[0], pt[1], "ESCORT", 0xFF00D4FF, (float) Math.sqrt(dx * dx + dz * dz)));
            }
        }
        callback.onMarkersProjected(markers);
    }

    private float[] project(float wx, float wy, float wz) {
        tempVec[0] = wx; tempVec[1] = wy; tempVec[2] = wz; tempVec[3] = 1f;
        Matrix.multiplyMV(outVec, 0, vpMatrix, 0, tempVec, 0);
        if (outVec[3] <= 0.1f) return null;
        float ndcX = outVec[0] / outVec[3];
        float ndcY = outVec[1] / outVec[3];
        if (ndcX < -1.2f || ndcX > 1.2f || ndcY < -1.2f || ndcY > 1.2f) return null;
        return new float[]{(ndcX * 0.5f + 0.5f) * surfaceW, (1f - (ndcY * 0.5f + 0.5f)) * surfaceH};
    }

    private void drawPart(float[] parent, float tx, float ty, float tz, float sx, float sy, float sz,
                          float r, float g, float b, float rim, float emR, float emG, float emB, Mesh mesh) {
        System.arraycopy(parent, 0, modelMatrix, 0, 16);
        Matrix.translateM(modelMatrix, 0, tx, ty, tz);
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz);
        setMaterialParams(0f, rim, 0.30f, r, g, b, 1f, emR, emG, emB);
        drawMesh(mesh, 1f, 1f);
    }

    private void drawPartUnlit(float[] parent, float tx, float ty, float tz, float sx, float sy, float sz,
                               float r, float g, float b, float a, float emissiveBoost, Mesh mesh) {
        System.arraycopy(parent, 0, modelMatrix, 0, 16);
        Matrix.translateM(modelMatrix, 0, tx, ty, tz);
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz);
        setMaterialParams(1f, 0f, 0f, r, g, b, a, r * emissiveBoost, g * emissiveBoost, b * emissiveBoost);
        drawMesh(mesh, 1f, 1f);
    }

    private void setMaterialParams(float unlit, float rim, float spec,
                                   float r, float g, float b, float a,
                                   float emR, float emG, float emB) {
        GLES20.glUniform1f(shader.uUnlit, unlit);
        GLES20.glUniform1f(shader.uRimStrength, rim);
        GLES20.glUniform1f(shader.uSpecStrength, spec);
        GLES20.glUniform4f(shader.uTint, r, g, b, a);
        GLES20.glUniform3f(shader.uEmissive, emR, emG, emB);
    }

    private Mesh activeBoxMesh() {
        return settings.highPolyMeshes ? bevelBoxMesh : boxMesh;
    }

    private void setPbrSurface(float normalStrength, float roughScale, float metalBias,
                               float clearcoat, float clearcoatRough, float reflectStrength) {
        float liveNormal = settings.normalMapping ? (normalStrength * settings.normalStrength) : 0f;
        float liveClearcoat = settings.clearcoatEnabled ? (clearcoat * settings.clearcoatStrength) : 0f;
        float liveReflect = inReflectionPass ? 0f : (reflectStrength * settings.reflectionStrength);
        GLES20.glUniform1f(shader.uNormalStrength, liveNormal);
        GLES20.glUniform1f(shader.uRoughnessScale, roughScale);
        GLES20.glUniform1f(shader.uMetalnessBias, metalBias);
        GLES20.glUniform1f(shader.uClearcoat, liveClearcoat);
        GLES20.glUniform1f(shader.uClearcoatRough, clearcoatRough);
        GLES20.glUniform1f(shader.uReflectStrength, liveReflect);
    }

    private void bindPbrTriplet(int albedoTex, int normalTex, int ormTex) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, normalTex);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ormTex);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, albedoTex);
    }

    private void bindMaterialPbr(MapData.MaterialType mat) {
        bindPbrTriplet(textures.get(mat), textures.getNormal(mat), textures.getOrm(mat));
    }

    private void bindModelPbr(TextureLibrary.ModelMaterial mm) {
        bindPbrTriplet(textures.getModel(mm), textures.getModelNormal(mm), textures.getModelOrm(mm));
    }

    private void bindPbrDefaults() {
        bindPbrTriplet(textures.getWhite(), textures.getFlatNormal(), textures.getNeutralOrm());
    }

    private void bindTex(int texId) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId);
    }

    private void drawMesh(Mesh mesh, float uvX, float uvY) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0);
        GLES20.glUniformMatrix4fv(shader.uMVP, 1, false, mvpMatrix, 0);
        GLES20.glUniformMatrix4fv(shader.uModel, 1, false, modelMatrix, 0);
        GLES20.glUniform2f(shader.uUvScale, uvX, uvY);
        mesh.draw(shader.aPos, shader.aNormal, shader.aUv);
    }

    private static float clamp(float v, float min, float max) {
        return v < min ? min : (v > max ? max : v);
    }

    private static float smooth01(float x) {
        float c = clamp(x, 0f, 1f);
        return c * c * (3f - 2f * c);
    }

    public void release() {
        shader.release();
        post.release();
        textures.release();
        if (boxMesh != null) boxMesh.release();
        if (bevelBoxMesh != null) bevelBoxMesh.release();
        if (groundMesh != null) groundMesh.release();
        if (flatQuadMesh != null) flatQuadMesh.release();
        if (rampMesh != null) rampMesh.release();
        if (cylMesh != null) cylMesh.release();
        if (coneMesh != null) coneMesh.release();
        if (domeMesh != null) domeMesh.release();
        if (sphereMesh != null) sphereMesh.release();
        if (screenQuadMesh != null) screenQuadMesh.release();
    }
}
