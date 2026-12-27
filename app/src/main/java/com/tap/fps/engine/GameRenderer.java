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

    private Mesh boxMesh, groundMesh, flatQuadMesh, rampMesh, cylMesh, coneMesh, domeMesh, sphereMesh;

    private final float[] viewMatrix = new float[16];
    private final float[] projMatrix = new float[16];
    private final float[] vpMatrix = new float[16];
    private final float[] modelMatrix = new float[16];
    private final float[] mvpMatrix = new float[16];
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
            textures.build(settings.graphicsPreset.textureSize);
        }
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        // Keep onSurfaceCreated ultra-fast so SurfaceSyncGroup never hits the 1000ms timeout.
        // Heavy shader compilation, mesh building, and texture setup happen on frame 1 (after first clear swaps).
        cachedGlVer = GLES20.glGetString(GLES20.GL_VERSION);
        cachedGlRen = GLES20.glGetString(GLES20.GL_RENDERER);
        int[] maxTex = new int[1];
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxTex, 0);
        cachedMaxTex = maxTex[0];
        initStage = 0;
        warmupFrames = 0;
        GLES20.glClearColor(0.043f, 0.059f, 0.078f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
    }

    private void initializeResources() {
        boolean isEs3 = false; // MainActivity requests ES 2.0 EGL context for universal fast startup; compile #version 100 cleanly.
        shader.compile(isEs3);
        perfMonitor.setGpuCapabilities(preferEs3 && cachedGlVer != null && cachedGlVer.contains("3."), cachedGlVer, cachedGlRen, cachedMaxTex);

        textures.build(settings.graphicsPreset.textureSize);

        boxMesh = MeshBuilder.createUnitBox();
        groundMesh = MeshBuilder.createGroundQuad(24f);
        flatQuadMesh = MeshBuilder.createFlatQuad();
        rampMesh = MeshBuilder.createRampPosZ();
        cylMesh = MeshBuilder.createCylinder(12);
        coneMesh = MeshBuilder.createCone(10);
        domeMesh = MeshBuilder.createDome(12, 6);
        sphereMesh = MeshBuilder.createSphere(10, 6);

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

        float maxScale = settings.dynamicResolution
                ? settings.graphicsPreset.baseRenderScale
                : settings.renderScaleOverride;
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

        // Apply viewport cleanly (no stretching or blank areas on auto-rotation)
        GLES20.glViewport(0, 0, surfaceW, surfaceH);
        GLES20.glClearColor(light.skyHorR, light.skyHorG, light.skyHorB, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        GLES20.glUseProgram(shader.programId);
        GLES20.glUniform3f(shader.uSunDir, light.sunDirX, light.sunDirY, light.sunDirZ);
        GLES20.glUniform3f(shader.uSunColor, light.sunR, light.sunG, light.sunB);
        GLES20.glUniform3f(shader.uAmbient, light.ambR, light.ambG, light.ambB);
        GLES20.glUniform3f(shader.uFogColor, light.fogR, light.fogG, light.fogB);
        GLES20.glUniform1f(shader.uFogDensity, light.fogDensity);
        GLES20.glUniform3f(shader.uCameraPos, camera.posX, camera.posY, camera.posZ);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glUniform1i(shader.uTex, 0);

        // 1. Sky dome backdrop
        drawSky(light);

        // 2. Ground plane
        drawGround(map);

        // 3. Map architecture with user-controlled distance culling
        float effectiveDrawDist = settings.graphicsPreset.drawDistance * settings.drawDistanceScale;
        drawMapBlocks(map, effectiveDrawDist);

        // 4. Objective beacons & Escort payload
        drawObjectives();
        drawPayload();

        // 5. Training range targets
        drawTrainingTargets();

        // 6. Combatants with optional grounded shadows + full articulated skeletal rig
        boolean isFppActive = !sim.isMenuShowcase && (settings.firstPersonMode || (sim.localPlayer != null && sim.localPlayer.aiming && settings.firstPersonAds));
        boolean drawShadows = settings.shadowsEnabled && settings.shadowQuality > 0;
        synchronized (sim) {
            for (int i = 0; i < sim.combatants.size(); i++) {
                Combatant c = sim.combatants.get(i);
                if (c.isLocalPlayer && isFppActive) {
                    continue; // hide own body/head in First-Person mode
                }
                if (drawShadows) {
                    drawShadowBlob(c.x, map.sampleGroundHeight(c.x, c.z, c.y) + 0.03f, c.z, 1.15f);
                }
                drawCombatant(c);
            }
        }

        // 7. Active Aegis shields & Echo decoys
        drawShieldsAndDecoys();

        // 8. Bullet tracers, sparks & optional weather streaks
        drawTracersAndParticles();
        if (settings.weatherEnabled && settings.graphicsPreset.weatherEnabled && light.weather != LightingVariant.WeatherType.NONE && !sim.isMenuShowcase) {
            drawWeather(light.weather);
        }

        // 9. First-Person Viewmodel Weapon (hide cleanly while inside the big sniper scope lens!)
        boolean isSniperScoped = isFppActive && sim.localPlayer != null && sim.localPlayer.alive
                && sim.localPlayer.aiming && !sim.localPlayer.reloading
                && sim.localPlayer.getActiveWeapon().weaponClass == WeaponDef.WeaponClass.RAIL;
        if (isFppActive && sim.localPlayer != null && sim.localPlayer.alive && !isSniperScoped) {
            drawFirstPersonViewmodel(sim.localPlayer, light);
        }

        // 10. Project objective markers for HUD
        if (callback != null && !sim.isMenuShowcase) {
            projectMarkers();
        }
    }

    private float fpAdsLerp = 0f;
    private float fpBobPhase = 0f;
    private final float[] fpBase = new float[16];
    private final float[] fpSavedVp = new float[16];
    private final float[] fpProj = new float[16];
    private final float[] fpView = new float[16];

    private void drawFirstPersonViewmodel(Combatant p, LightingVariant light) {
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT);
        System.arraycopy(vpMatrix, 0, fpSavedVp, 0, 16);

        // Viewmodel lives in view space near origin: disable world fog and use view-space cameraPos/key light
        GLES20.glUniform1f(shader.uFogDensity, 0f);
        GLES20.glUniform3f(shader.uCameraPos, 0f, 0f, 0f);
        GLES20.glUniform3f(shader.uSunDir, 0.35f, 0.80f, 0.45f);

        float aspect = (float) surfaceW / (float) Math.max(1, surfaceH);
        Matrix.perspectiveM(fpProj, 0, 58f, aspect, 0.05f, 12f);
        Matrix.setLookAtM(fpView, 0, 0f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f);
        Matrix.multiplyMM(vpMatrix, 0, fpProj, 0, fpView, 0);

        // Smooth hip <-> ADS blend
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

        // Camera looks down -Z so gun barrel points along -Z
        float len = Math.max(0.32f, w.bodyLength * 0.85f);
        float bh = Math.max(0.08f, w.bodyHeight * 0.72f);
        float adsY = -(att != null && att.hasOptic ? bh * 0.78f : bh * 0.65f);

        float xPos = 0.22f * (1f - fpAdsLerp) + bobX;
        float yPos = (-0.21f * (1f - fpAdsLerp)) + (adsY * fpAdsLerp) - bobY;
        float zPos = -0.46f + p.recoilKick * 0.075f;

        float reloadDip = 0f;
        float reloadRoll = 0f;
        float magDrop = 0f;
        if (p.reloading) {
            float prog = 1f - Math.max(0f, p.reloadTimer / Math.max(0.2f, w.reloadTimeSec));
            float arc = (float) Math.sin(prog * Math.PI);
            reloadDip = arc * 0.18f;
            reloadRoll = arc * 32f;
            magDrop = -arc * 0.24f;
        }

        float sprintTilt = p.sprinting && !p.reloading ? 22f : 0f;
        float sprintDrop = p.sprinting && !p.reloading ? 0.06f : 0f;

        Matrix.setIdentityM(fpBase, 0);
        Matrix.translateM(fpBase, 0, xPos, yPos - reloadDip - sprintDrop, zPos);
        Matrix.rotateM(fpBase, 0, p.recoilKick * 6.5f - sprintTilt * 0.4f, 1f, 0f, 0f);
        Matrix.rotateM(fpBase, 0, reloadRoll + sprintTilt, 0f, 0f, 1f);
        Matrix.rotateM(fpBase, 0, p.sprinting ? 14f : 0f, 0f, 1f, 0f);

        // Receiver body (brushed anodized gunmetal)
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.GUN_METAL));
        drawPart(fpBase, 0f, 0f, 0f, 0.068f, bh, len, ws.r, ws.g, ws.b, 0.28f, 0f, 0f, 0f, boxMesh);
        // Top accent rail (woven carbon fiber)
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.CARBON_FIBER));
        drawPart(fpBase, 0f, bh * 0.50f, -0.02f, 0.044f, 0.022f, len * 0.78f, ws.accentR, ws.accentG, ws.accentB, 0.40f, 0f, 0f, 0f, boxMesh);
        // Barrel extending toward -Z (suppressor uses carbon fiber wrap)
        float barLen = w.barrelLength * 0.75f + (att != null && att.hasSuppressor ? 0.14f : 0f);
        float barW = (att != null && att.hasSuppressor) ? 0.042f : 0.026f;
        bindTex(textures.getModel(att != null && att.hasSuppressor
                ? TextureLibrary.ModelMaterial.CARBON_FIBER : TextureLibrary.ModelMaterial.GUN_METAL));
        drawPart(fpBase, 0f, 0.014f, -(len * 0.5f + barLen * 0.42f), barW, barW, barLen, 0.26f, 0.29f, 0.34f, 0.48f, 0f, 0f, 0f, boxMesh);
        // Iron sight / Optic frame
        if (att != null && att.hasOptic) {
            bindTex(textures.getModel(TextureLibrary.ModelMaterial.CARBON_FIBER));
            drawPart(fpBase, 0f, bh * 0.76f, 0.03f, 0.042f, 0.042f, 0.08f, 0.22f, 0.25f, 0.30f, 0.35f, 0f, 0f, 0f, boxMesh);
            bindTex(textures.getWhite());
            drawPartUnlit(fpBase, 0f, bh * 0.78f, 0.03f, 0.012f, 0.012f, 0.01f, 0.1f, 0.95f, 1.0f, 0.85f, boxMesh);
        } else {
            bindTex(textures.getModel(TextureLibrary.ModelMaterial.GUN_METAL));
            drawPart(fpBase, 0f, bh * 0.65f, -len * 0.42f, 0.016f, 0.026f, 0.016f, 0.30f, 0.34f, 0.38f, 0.35f, 0f, 0f, 0f, boxMesh);
        }
        // Magazine (textured diamond-knurled grip, drops down cleanly during reload!)
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.GUN_GRIP));
        drawPart(fpBase, 0f, -0.105f + magDrop, -0.04f, 0.036f, 0.13f, 0.068f, ws.accentR * 0.92f, ws.accentG * 0.92f, ws.accentB * 0.92f, 0.28f, 0f, 0f, 0f, boxMesh);
        // Foregrip
        if (att != null && att.hasGrip) {
            drawPart(fpBase, 0f, -0.085f, -len * 0.26f, 0.032f, 0.095f, 0.036f, 0.28f, 0.30f, 0.34f, 0.22f, 0f, 0f, 0f, boxMesh);
        }
        // Tactical sleeves / forearms (ballistic camo weave)
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.ARMOR_CAMO));
        drawPart(fpBase, 0.01f, -0.09f, 0.14f, 0.075f, 0.08f, 0.22f, cd.primaryR, cd.primaryG, cd.primaryB, 0.22f, 0f, 0f, 0f, boxMesh);
        drawPart(fpBase, -0.075f, -0.065f, -0.14f, 0.062f, 0.062f, 0.20f, cd.primaryR * 0.9f, cd.primaryG * 0.9f, cd.primaryB * 0.9f, 0.22f, 0f, 0f, 0f, boxMesh);
        // Gloved grip palms (diamond-knurled tactical glove texture)
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.GUN_GRIP));
        drawPart(fpBase, 0f, -0.06f, 0.07f, 0.068f, 0.06f, 0.06f, 0.24f, 0.26f, 0.28f, 0.18f, 0f, 0f, 0f, boxMesh);
        drawPart(fpBase, -0.02f, -0.05f, -0.16f, 0.064f, 0.052f, 0.06f, 0.24f, 0.26f, 0.28f, 0.18f, 0f, 0f, 0f, boxMesh);

        // First-person muzzle flash
        if (p.muzzleFlashTimer > 0f) {
            bindTex(textures.getGlow());
            GLES20.glDepthMask(false);
            drawPartUnlit(fpBase, 0f, 0.015f, -(len * 0.5f + barLen + 0.08f), 0.26f, 0.26f, 0.26f, 1.0f, 0.88f, 0.42f, 0.92f, sphereMesh);
            GLES20.glDepthMask(true);
        }

        // Restore world lighting & VP matrix for objective projection
        GLES20.glUniform1f(shader.uFogDensity, light.fogDensity);
        GLES20.glUniform3f(shader.uCameraPos, camera.posX, camera.posY, camera.posZ);
        GLES20.glUniform3f(shader.uSunDir, light.sunDirX, light.sunDirY, light.sunDirZ);
        System.arraycopy(fpSavedVp, 0, vpMatrix, 0, 16);
    }

    private void drawSky(LightingVariant light) {
        GLES20.glDepthMask(false);
        GLES20.glDisable(GLES20.GL_CULL_FACE);
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, camera.posX, camera.posY - 12f, camera.posZ);
        Matrix.scaleM(modelMatrix, 0, 260f, 180f, 260f);
        bindTex(textures.getWhite());
        setMaterialParams(1f, 0f, 0f, light.skyTopR, light.skyTopG, light.skyTopB, 1f, 0f, 0f, 0f);
        drawMesh(domeMesh, 1f, 1f);
        // Sun disc
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, camera.posX + light.sunDirX * 140f, camera.posY + light.sunDirY * 140f, camera.posZ + light.sunDirZ * 140f);
        Matrix.scaleM(modelMatrix, 0, 12f, 12f, 12f);
        setMaterialParams(1f, 0f, 0f, light.sunR, light.sunG, light.sunB, 1f, light.sunR * 0.6f, light.sunG * 0.6f, light.sunB * 0.6f);
        drawMesh(sphereMesh, 1f, 1f);
        GLES20.glEnable(GLES20.GL_CULL_FACE);
        GLES20.glDepthMask(true);
    }

    private void drawGround(MapData map) {
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.scaleM(modelMatrix, 0, map.halfExtentX * 2.5f, 1f, map.halfExtentZ * 2.5f);
        bindTex(textures.get(map.groundMaterial));
        setMaterialParams(0f, 0f, 0.08f, map.groundTintR, map.groundTintG, map.groundTintB, 1f, 0f, 0f, 0f);
        drawMesh(groundMesh, 1f, 1f);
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
                default: break;
            }
            if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f);
            Matrix.scaleM(modelMatrix, 0, b.sx, b.sy, b.sz);

            bindTex(textures.get(b.material));
            boolean isLampBulb = b.material == MapData.MaterialType.GLASS && b.sy < 0.4f;
            float spec = (b.material == MapData.MaterialType.METAL || b.material == MapData.MaterialType.GLASS || b.material == MapData.MaterialType.WATER) ? 0.55f : 0.08f;
            if (isLampBulb) {
                setMaterialParams(1f, 0f, 0f, b.tintR, b.tintG, b.tintB, 1f, b.tintR * 0.5f, b.tintG * 0.5f, b.tintB * 0.5f);
            } else {
                setMaterialParams(0f, 0f, spec, b.tintR, b.tintG, b.tintB, 1f, 0f, 0f, 0f);
            }
            float uvX = Math.max(1f, b.sx * b.tileScale);
            float uvY = Math.max(1f, b.sy * b.tileScale);
            drawMesh(mesh, uvX, uvY);
        }
    }

    private void drawShadowBlob(float x, float y, float z, float size) {
        GLES20.glDepthMask(false);
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, x, y, z);
        Matrix.scaleM(modelMatrix, 0, size, 1f, size);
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

        // Subtle team readability tint on shoulders/rim
        float teamR = c.team == 0 ? 0.18f : 0.96f;
        float teamG = c.team == 0 ? 0.68f : 0.24f;
        float teamB = c.team == 0 ? 1.00f : 0.30f;

        float flash = c.hitFlashTimer > 0f ? 0.7f : 0f;
        float rim = c.scannedTimer > 0f ? 1.4f : (c.isLocalPlayer ? 0.28f : 0.55f);
        float emR = flash + (c.scannedTimer > 0f ? 0.75f : 0f);
        float emG = flash * 0.25f + (c.scannedTimer > 0f ? 0.45f : 0f);
        float emB = flash * 0.2f;

        float[] base = new float[16];
        Matrix.setIdentityM(base, 0);
        Matrix.translateM(base, 0, c.x, c.y + pose.pelvisYOffset, c.z);
        Matrix.rotateM(base, 0, c.yawDeg, 0f, 1f, 0f);

        bindTex(textures.getModel(TextureLibrary.ModelMaterial.ARMOR_CAMO));

        // Legs (left & right hip -> knee -> boot)
        drawLeg(base, -0.14f, pose.leftHipPitchDeg, pose.leftKneePitchDeg, pr * 0.85f, pg * 0.85f, pb * 0.85f, rim, emR, emG, emB);
        drawLeg(base, 0.14f, pose.rightHipPitchDeg, pose.rightKneePitchDeg, pr * 0.85f, pg * 0.85f, pb * 0.85f, rim, emR, emG, emB);

        // Pelvis / belt
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.GUN_GRIP));
        drawPart(base, 0f, 0.86f, 0f, 0.42f, 0.20f, 0.28f, pr * 0.72f, pg * 0.72f, pb * 0.72f, rim, emR, emG, emB, boxMesh);

        // Torso group
        float[] torso = new float[16];
        System.arraycopy(base, 0, torso, 0, 16);
        Matrix.translateM(torso, 0, 0f, 0.96f, 0f);
        Matrix.rotateM(torso, 0, pose.torsoYawDeg, 0f, 1f, 0f);
        Matrix.rotateM(torso, 0, pose.torsoPitchDeg, 1f, 0f, 0f);
        Matrix.rotateM(torso, 0, pose.torsoRollDeg, 0f, 0f, 1f);

        float chestW = cd.hasHeavyPlates ? 0.56f : 0.48f;
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.ARMOR_CAMO));
        drawPart(torso, 0f, 0.28f, 0f, chestW, 0.52f, 0.30f, pr, pg, pb, rim, emR, emG, emB, boxMesh);
        // Tactical chest plate / team accent chevron (machined steel)
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.GUN_METAL));
        drawPart(torso, 0f, 0.34f, 0.15f, chestW * 0.75f, 0.22f, 0.06f, teamR, teamG, teamB, rim, emR, emG, emB, boxMesh);
        // Backpack / comms unit & pauldrons (carbon fiber)
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.CARBON_FIBER));
        float packH = cd.hasShoulderPack ? 0.46f : 0.34f;
        drawPart(torso, 0f, 0.28f, -0.20f, 0.30f, packH, 0.16f, cd.accentR * 0.85f, cd.accentG * 0.85f, cd.accentB * 0.85f, rim, emR, emG, emB, boxMesh);

        // Shoulders / pauldrons
        drawPart(torso, -chestW * 0.58f, 0.44f, 0f, 0.18f, 0.18f, 0.22f, cd.accentR, cd.accentG, cd.accentB, rim, emR, emG, emB, boxMesh);
        drawPart(torso, chestW * 0.58f, 0.44f, 0f, 0.18f, 0.18f, 0.22f, cd.accentR, cd.accentG, cd.accentB, rim, emR, emG, emB, boxMesh);

        // Head + face strip + helmet + visor
        float[] head = new float[16];
        System.arraycopy(torso, 0, head, 0, 16);
        Matrix.translateM(head, 0, 0f, 0.62f, 0f);
        Matrix.rotateM(head, 0, pose.headYawDeg, 0f, 1f, 0f);
        Matrix.rotateM(head, 0, pose.headPitchDeg, 1f, 0f, 0f);
        bindTex(textures.getWhite());
        drawPart(head, 0f, 0.08f, 0f, 0.24f, 0.24f, 0.24f, cd.skinToneR, cd.skinToneG, cd.skinToneB, rim, emR, emG, emB, sphereMesh);
        // Helmet dome (ballistic weave)
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.ARMOR_CAMO));
        drawPart(head, 0f, 0.15f, -0.01f, 0.28f, 0.24f, 0.28f, pr, pg, pb, rim, emR, emG, emB, domeMesh);
        // Glowing tactical visor
        bindTex(textures.getWhite());
        drawPart(head, 0f, 0.10f, 0.125f, 0.20f, 0.065f, 0.05f, cd.visorR, cd.visorG, cd.visorB, 0f, cd.visorR * 0.45f, cd.visorG * 0.45f, cd.visorB * 0.45f, boxMesh);

        // Right arm & weapon assembly
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.ARMOR_CAMO));
        float[] rightArm = new float[16];
        System.arraycopy(torso, 0, rightArm, 0, 16);
        Matrix.translateM(rightArm, 0, -chestW * 0.54f, 0.42f, 0f);
        Matrix.rotateM(rightArm, 0, pose.rightShoulderPitchDeg, 1f, 0f, 0f);
        drawPart(rightArm, 0f, -0.15f, 0f, 0.13f, 0.30f, 0.13f, pr * 0.92f, pg * 0.92f, pb * 0.92f, rim, emR, emG, emB, boxMesh);
        Matrix.translateM(rightArm, 0, 0f, -0.28f, 0f);
        Matrix.rotateM(rightArm, 0, pose.rightElbowDeg, 1f, 0f, 0f);
        drawPart(rightArm, 0f, -0.14f, 0f, 0.11f, 0.28f, 0.11f, cd.skinToneR * 0.9f, cd.skinToneG * 0.9f, cd.skinToneB * 0.9f, rim, emR, emG, emB, boxMesh);

        // Draw equipped weapon with skin & attachments
        drawWeaponOnHand(rightArm, c);

        // Left arm
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.ARMOR_CAMO));
        float[] leftArm = new float[16];
        System.arraycopy(torso, 0, leftArm, 0, 16);
        Matrix.translateM(leftArm, 0, chestW * 0.54f, 0.42f, 0f);
        Matrix.rotateM(leftArm, 0, pose.leftShoulderPitchDeg, 1f, 0f, 0f);
        drawPart(leftArm, 0f, -0.15f, 0f, 0.13f, 0.30f, 0.13f, pr * 0.92f, pg * 0.92f, pb * 0.92f, rim, emR, emG, emB, boxMesh);
        Matrix.translateM(leftArm, 0, 0f, -0.28f, 0f);
        Matrix.rotateM(leftArm, 0, pose.leftElbowDeg, 1f, 0f, 0f);
        drawPart(leftArm, 0f, -0.14f, 0f, 0.11f, 0.28f, 0.11f, cd.skinToneR * 0.9f, cd.skinToneG * 0.9f, cd.skinToneB * 0.9f, rim, emR, emG, emB, boxMesh);
    }

    private void drawLeg(float[] base, float xOff, float hipPitch, float kneePitch,
                         float r, float g, float b, float rim, float emR, float emG, float emB) {
        float[] leg = new float[16];
        System.arraycopy(base, 0, leg, 0, 16);
        Matrix.translateM(leg, 0, xOff, 0.80f, 0f);
        Matrix.rotateM(leg, 0, hipPitch, 1f, 0f, 0f);
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.ARMOR_CAMO));
        drawPart(leg, 0f, -0.20f, 0f, 0.16f, 0.42f, 0.17f, r, g, b, rim, emR, emG, emB, boxMesh);
        Matrix.translateM(leg, 0, 0f, -0.40f, 0f);
        Matrix.rotateM(leg, 0, kneePitch, 1f, 0f, 0f);
        drawPart(leg, 0f, -0.19f, 0f, 0.14f, 0.38f, 0.15f, r * 0.92f, g * 0.92f, b * 0.92f, rim, emR, emG, emB, boxMesh);
        // Boot (rubberized grip texture)
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.GUN_GRIP));
        drawPart(leg, 0f, -0.38f, 0.05f, 0.15f, 0.12f, 0.26f, 0.24f, 0.25f, 0.28f, rim, emR, emG, emB, boxMesh);
    }

    private void drawWeaponOnHand(float[] hand, Combatant c) {
        WeaponDef w = c.getActiveWeapon();
        WeaponSkin ws = c.getWeaponSkin();
        AttachmentDef att = c.activeSlot == 0 ? c.getAttachment() : null;

        float[] wm = new float[16];
        System.arraycopy(hand, 0, wm, 0, 16);
        Matrix.translateM(wm, 0, 0.08f, -0.24f, 0.12f + c.pose.weaponRecoilZ);
        Matrix.rotateM(wm, 0, 90f + c.pose.weaponPitchDeg, 1f, 0f, 0f);
        Matrix.rotateM(wm, 0, c.pose.weaponRollDeg, 0f, 0f, 1f);

        // Receiver body (brushed gunmetal)
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.GUN_METAL));
        drawPart(wm, 0f, 0f, 0f, 0.09f, w.bodyHeight, w.bodyLength, ws.r, ws.g, ws.b, 0.25f, 0f, 0f, 0f, boxMesh);
        // Accent rail strip (carbon fiber)
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.CARBON_FIBER));
        drawPart(wm, 0f, w.bodyHeight * 0.45f, 0f, 0.06f, 0.03f, w.bodyLength * 0.72f, ws.accentR, ws.accentG, ws.accentB, 0.32f, 0f, 0f, 0f, boxMesh);
        // Barrel
        float barLen = w.barrelLength + (att != null && att.hasSuppressor ? 0.18f : 0f);
        float barW = (att != null && att.hasSuppressor) ? 0.065f : 0.042f;
        bindTex(textures.getModel(att != null && att.hasSuppressor
                ? TextureLibrary.ModelMaterial.CARBON_FIBER : TextureLibrary.ModelMaterial.GUN_METAL));
        drawPart(wm, 0f, 0.02f, w.bodyLength * 0.5f + barLen * 0.4f, barW, barW, barLen, 0.26f, 0.29f, 0.34f, 0.35f, 0f, 0f, 0f, boxMesh);
        // Magazine (knurled grip texture, animates out on reload!)
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.GUN_GRIP));
        drawPart(wm, 0f, -0.14f + c.pose.reloadMagOffsetY, 0.06f, 0.05f, 0.18f, 0.09f, ws.accentR * 0.9f, ws.accentG * 0.9f, ws.accentB * 0.9f, 0.22f, 0f, 0f, 0f, boxMesh);
        // Optic attachment
        if (att != null && att.hasOptic) {
            bindTex(textures.getModel(TextureLibrary.ModelMaterial.CARBON_FIBER));
            drawPart(wm, 0f, w.bodyHeight * 0.65f, -0.04f, 0.06f, 0.07f, 0.14f, 0.22f, 0.25f, 0.30f, 0.32f, 0f, 0f, 0f, boxMesh);
        }
        // Tactical grip attachment
        if (att != null && att.hasGrip) {
            bindTex(textures.getModel(TextureLibrary.ModelMaterial.GUN_GRIP));
            drawPart(wm, 0f, -0.11f, w.bodyLength * 0.28f, 0.045f, 0.12f, 0.05f, 0.26f, 0.28f, 0.32f, 0.22f, 0f, 0f, 0f, boxMesh);
        }
        // Muzzle flash
        if (c.muzzleFlashTimer > 0f) {
            bindTex(textures.getGlow());
            GLES20.glDepthMask(false);
            drawPartUnlit(wm, 0f, 0.02f, w.bodyLength * 0.5f + barLen + 0.14f, 0.34f, 0.34f, 0.34f, 1.0f, 0.85f, 0.35f, 0.95f, sphereMesh);
            GLES20.glDepthMask(true);
        }
    }

    private void drawObjectives() {
        for (WorldObjects.ObjectivePoint op : sim.objectives) {
            if (!op.active) continue;
            float r = op.ownerTeam == 0 ? 0.18f : (op.ownerTeam == 1 ? 1.0f : 1.0f);
            float g = op.ownerTeam == 0 ? 0.68f : (op.ownerTeam == 1 ? 0.24f : 0.72f);
            float b = op.ownerTeam == 0 ? 1.00f : (op.ownerTeam == 1 ? 0.32f : 0.12f);

            bindTex(textures.getWhite());
            GLES20.glDepthMask(false);
            Matrix.setIdentityM(modelMatrix, 0);
            Matrix.translateM(modelMatrix, 0, op.x, op.y + 0.08f, op.z);
            Matrix.scaleM(modelMatrix, 0, op.radius * 2f, 0.08f, op.radius * 2f);
            setMaterialParams(1f, 0f, 0f, r, g, b, 0.26f, r * 0.4f, g * 0.4f, b * 0.4f);
            drawMesh(cylMesh, 1f, 1f);

            // Tall faint beacon pillar
            Matrix.setIdentityM(modelMatrix, 0);
            Matrix.translateM(modelMatrix, 0, op.x, op.y + 4.5f, op.z);
            Matrix.scaleM(modelMatrix, 0, 0.28f, 9f, 0.28f);
            setMaterialParams(1f, 0f, 0f, r, g, b, 0.45f, r * 0.5f, g * 0.5f, b * 0.5f);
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
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.HAZARD_STEEL));
        drawPart(m, 0f, 0f, 0f, 2.0f, 1.1f, 3.0f, 0.65f, 0.72f, 0.80f, 0.42f, 0f, 0f, 0f, boxMesh);
        bindTex(textures.getModel(TextureLibrary.ModelMaterial.CARBON_FIBER));
        drawPart(m, 0f, 0.75f, 0f, 1.2f, 0.55f, 1.2f, 0.16f, 0.88f, 1.0f, 0.62f, 0f, 0.25f, 0.35f, domeMesh);
    }

    private void drawTrainingTargets() {
        for (WorldObjects.TrainingTarget tt : sim.trainingTargets) {
            if (!tt.standing) continue;
            float[] m = new float[16];
            Matrix.setIdentityM(m, 0);
            Matrix.translateM(m, 0, tt.x, tt.y, tt.z);
            bindTex(textures.getModel(TextureLibrary.ModelMaterial.HAZARD_STEEL));
            drawPart(m, 0f, 0.45f, 0f, 0.2f, 0.9f, 0.2f, 0.75f, 0.78f, 0.82f, 0.25f, 0f, 0f, 0f, boxMesh);
            drawPart(m, 0f, 1.25f, 0f, 0.85f, 0.95f, 0.16f, 0.95f, 0.45f, 0.28f, 0.42f, 0.2f, 0f, 0f, boxMesh);
            bindTex(textures.getWhite());
            drawPart(m, 0f, 1.28f, 0.09f, 0.40f, 0.40f, 0.04f, 1.0f, 0.88f, 0.18f, 0f, 0.2f, 0.15f, 0f, boxMesh);
        }
    }

    private void drawShieldsAndDecoys() {
        bindTex(textures.getWhite());
        GLES20.glDepthMask(false);
        for (WorldObjects.ShieldBarrier sb : sim.shields) {
            float[] m = new float[16];
            Matrix.setIdentityM(m, 0);
            Matrix.translateM(m, 0, sb.x, sb.y + 1.0f, sb.z);
            Matrix.rotateM(m, 0, sb.yawDeg, 0f, 1f, 0f);
            drawPartUnlit(m, 0f, 0f, 0f, 2.8f, 1.75f, 0.14f, 0.08f, 0.82f, 1.0f, 0.42f, boxMesh);
        }
        for (WorldObjects.DecoyEntity d : sim.decoys) {
            float[] m = new float[16];
            Matrix.setIdentityM(m, 0);
            Matrix.translateM(m, 0, d.x, d.y + 0.9f, d.z);
            drawPartUnlit(m, 0f, 0f, 0f, 0.7f, 1.7f, 0.7f, 0.72f, 0.35f, 1.0f, 0.55f, cylMesh);
        }
        GLES20.glDepthMask(true);
    }

    private void drawTracersAndParticles() {
        bindTex(textures.getWhite());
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
            Matrix.scaleM(modelMatrix, 0, 0.055f, 0.055f, Math.min(len, 18f));
            setMaterialParams(1f, 0f, 0f, t.r, t.g, t.b, alpha * 0.85f, t.r * 0.6f, t.g * 0.6f, t.b * 0.6f);
            drawMesh(boxMesh, 1f, 1f);
        }

        for (WorldObjects.Particle p : sim.particles) {
            if (!p.active) continue;
            float alpha = Math.max(0f, p.life / p.maxLife);
            Matrix.setIdentityM(modelMatrix, 0);
            Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z);
            Matrix.scaleM(modelMatrix, 0, p.size, p.size, p.size);
            setMaterialParams(1f, 0f, 0f, p.r, p.g, p.b, alpha, p.r * 0.5f, p.g * 0.5f, p.b * 0.5f);
            drawMesh(boxMesh, 1f, 1f);
        }
        GLES20.glDepthMask(true);
    }

    private void drawWeather(LightingVariant.WeatherType weather) {
        boolean isSnow = (weather == LightingVariant.WeatherType.SNOW);
        int count = settings.graphicsPreset.ordinal() == 2 ? 42 : 24;
        bindTex(textures.getWhite());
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
        setMaterialParams(0f, rim, 0.25f, r, g, b, 1f, emR, emG, emB);
        drawMesh(mesh, 1f, 1f);
    }

    private void drawPartUnlit(float[] parent, float tx, float ty, float tz, float sx, float sy, float sz,
                               float r, float g, float b, float a, Mesh mesh) {
        System.arraycopy(parent, 0, modelMatrix, 0, 16);
        Matrix.translateM(modelMatrix, 0, tx, ty, tz);
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz);
        setMaterialParams(1f, 0f, 0f, r, g, b, a, r * 0.35f, g * 0.35f, b * 0.35f);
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

    private void bindTex(int texId) {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId);
    }

    private void drawMesh(Mesh mesh, float uvX, float uvY) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0);
        GLES20.glUniformMatrix4fv(shader.uMVP, 1, false, mvpMatrix, 0);
        GLES20.glUniformMatrix4fv(shader.uModel, 1, false, modelMatrix, 0);
        GLES20.glUniform2f(shader.uUvScale, uvX, uvY);
        mesh.draw(shader.aPos, shader.aNormal, shader.aUv);
    }

    public void release() {
        shader.release();
        textures.release();
        if (boxMesh != null) boxMesh.release();
        if (groundMesh != null) groundMesh.release();
        if (flatQuadMesh != null) flatQuadMesh.release();
        if (rampMesh != null) rampMesh.release();
        if (cylMesh != null) cylMesh.release();
        if (coneMesh != null) coneMesh.release();
        if (domeMesh != null) domeMesh.release();
        if (sphereMesh != null) sphereMesh.release();
    }
}
