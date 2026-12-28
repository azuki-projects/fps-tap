package com.tap.fps.engine;

import android.opengl.GLES20;
import android.util.Log;

/**
 * Pure OpenGL ES 2.0 multi-pass pipeline (zero required extensions):
 * - 512x512 RGB-packed 24-bit directional Shadow Map FBO
 * - Half-res Planar Reflection FBO
 * - Offscreen Scene FBO (scaled by dynamic resolution)
 * - Quarter-res Emissive Bloom ping-pong FBOs (bright-pass + separable 5-tap Gaussian blur)
 * - Fullscreen Composite: velocity-driven Motion Blur + additive Bloom + ACES Filmic Tone Mapping + sRGB gamma
 */
public class PostProcessPipeline {
    private static final String TAG = "PostProcessPipeline";
    public static final int SHADOW_SIZE = 512;

    private static final String VS_SHADOW =
            "uniform mat4 uMVP;\n" +
            "attribute vec3 aPos;\n" +
            "void main() {\n" +
            "  gl_Position = uMVP * vec4(aPos, 1.0);\n" +
            "}\n";

    private static final String FS_SHADOW =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
            "precision highp float;\n" +
            "#else\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "vec3 packDepth(float d) {\n" +
            "  float v = clamp(d, 0.0, 0.9999);\n" +
            "  float r = floor(v * 255.0) / 255.0;\n" +
            "  float rem1 = (v - r) * 255.0;\n" +
            "  float g = floor(rem1 * 255.0) / 255.0;\n" +
            "  float b = clamp((rem1 - g) * 255.0, 0.0, 1.0);\n" +
            "  return vec3(r, g, b);\n" +
            "}\n" +
            "void main() {\n" +
            "  gl_FragColor = vec4(packDepth(gl_FragCoord.z), 1.0);\n" +
            "}\n";

    private static final String VS_QUAD =
            "attribute vec3 aPos;\n" +
            "attribute vec2 aUv;\n" +
            "varying vec2 vUv;\n" +
            "void main() {\n" +
            "  vUv = aUv;\n" +
            "  gl_Position = vec4(aPos.xy, 0.0, 1.0);\n" +
            "}\n";

    private static final String FS_BRIGHT =
            "precision mediump float;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform float uThreshold;\n" +
            "varying vec2 vUv;\n" +
            "void main() {\n" +
            "  vec3 col = texture2D(uTex, vUv).rgb;\n" +
            "  float lum = dot(col, vec3(0.2126, 0.7152, 0.0722));\n" +
            "  float knee = 0.25;\n" +
            "  float soft = clamp((lum - uThreshold + knee) / (2.0 * knee), 0.0, 1.0);\n" +
            "  float w = max(lum - uThreshold, soft * soft * knee) / max(lum, 0.001);\n" +
            "  gl_FragColor = vec4(col * clamp(w, 0.0, 2.2), 1.0);\n" +
            "}\n";

    private static final String FS_BLUR =
            "precision mediump float;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec2 uTexelDir;\n" +
            "varying vec2 vUv;\n" +
            "void main() {\n" +
            "  vec3 sum = texture2D(uTex, vUv).rgb * 0.227027;\n" +
            "  sum += texture2D(uTex, vUv + uTexelDir * 1.3846).rgb * 0.316216;\n" +
            "  sum += texture2D(uTex, vUv - uTexelDir * 1.3846).rgb * 0.316216;\n" +
            "  sum += texture2D(uTex, vUv + uTexelDir * 3.2308).rgb * 0.070270;\n" +
            "  sum += texture2D(uTex, vUv - uTexelDir * 3.2308).rgb * 0.070270;\n" +
            "  gl_FragColor = vec4(sum, 1.0);\n" +
            "}\n";

    private static final String FS_COMPOSITE =
            "precision mediump float;\n" +
            "uniform sampler2D uSceneTex;\n" +
            "uniform sampler2D uBloomTex;\n" +
            "uniform float uBloomStrength;\n" +
            "uniform vec2 uBlurDir;\n" +
            "uniform float uMotionBlurEnabled;\n" +
            "uniform float uAcesEnabled;\n" +
            "uniform float uExposure;\n" +
            "uniform float uVignette;\n" +
            "varying vec2 vUv;\n" +
            "vec3 acesFilmic(vec3 x) {\n" +
            "  return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);\n" +
            "}\n" +
            "void main() {\n" +
            "  vec3 scene;\n" +
            "  float speed = length(uBlurDir);\n" +
            "  if (uMotionBlurEnabled > 0.5 && speed > 0.0005) {\n" +
            "    // 5-tap directional velocity motion blur\n" +
            "    scene = texture2D(uSceneTex, vUv).rgb * 0.30;\n" +
            "    scene += texture2D(uSceneTex, clamp(vUv + uBlurDir * 0.5, 0.002, 0.998)).rgb * 0.22;\n" +
            "    scene += texture2D(uSceneTex, clamp(vUv - uBlurDir * 0.5, 0.002, 0.998)).rgb * 0.22;\n" +
            "    scene += texture2D(uSceneTex, clamp(vUv + uBlurDir * 1.15, 0.002, 0.998)).rgb * 0.13;\n" +
            "    scene += texture2D(uSceneTex, clamp(vUv - uBlurDir * 1.15, 0.002, 0.998)).rgb * 0.13;\n" +
            "  } else {\n" +
            "    scene = texture2D(uSceneTex, vUv).rgb;\n" +
            "  }\n" +
            "  vec3 bloom = (uBloomStrength > 0.001) ? texture2D(uBloomTex, vUv).rgb * uBloomStrength : vec3(0.0);\n" +
            "  vec3 hdr = (scene + bloom) * uExposure;\n" +
            "  vec3 mapped = (uAcesEnabled > 0.5) ? acesFilmic(hdr) : clamp(hdr, 0.0, 1.0);\n" +
            "  // Subtle cinematic edge vignette\n" +
            "  vec2 dv = vUv - 0.5;\n" +
            "  float vig = 1.0 - dot(dv, dv) * uVignette;\n" +
            "  mapped *= clamp(vig, 0.65, 1.0);\n" +
            "  // Linear -> sRGB gamma encode\n" +
            "  gl_FragColor = vec4(pow(max(mapped, vec3(0.0)), vec3(0.4545)), 1.0);\n" +
            "}\n";

    private int shadowProg, shadowMvpLoc, shadowPosLoc;
    private int brightProg, brightTexLoc, brightThreshLoc, brightPosLoc, brightUvLoc;
    private int blurProg, blurTexLoc, blurDirLoc, blurPosLoc, blurUvLoc;
    private int compProg, compSceneLoc, compBloomLoc, compBloomStrLoc, compBlurDirLoc;
    private int compMbOnLoc, compAcesLoc, compExposureLoc, compVigLoc, compPosLoc, compUvLoc;

    private int shadowFbo, shadowTex, shadowRbo;
    private int reflectFbo, reflectTex, reflectRbo;
    private int sceneFbo, sceneTex, sceneRbo;
    private int bloomFboA, bloomTexA;
    private int bloomFboB, bloomTexB;

    private int curSceneW = 0, curSceneH = 0;
    private int curReflectW = 0, curReflectH = 0;
    private int curBloomW = 0, curBloomH = 0;
    private boolean shadersReady = false;
    private boolean fbosReady = false;

    public void init() {
        release();
        shadowProg = ShaderProgram.linkProgram(VS_SHADOW, FS_SHADOW);
        brightProg = ShaderProgram.linkProgram(VS_QUAD, FS_BRIGHT);
        blurProg = ShaderProgram.linkProgram(VS_QUAD, FS_BLUR);
        compProg = ShaderProgram.linkProgram(VS_QUAD, FS_COMPOSITE);

        if (shadowProg == 0 || brightProg == 0 || blurProg == 0 || compProg == 0) {
            Log.w(TAG, "Post-process shader compile failed; falling back to direct render.");
            shadersReady = false;
            return;
        }

        shadowMvpLoc = GLES20.glGetUniformLocation(shadowProg, "uMVP");
        shadowPosLoc = GLES20.glGetAttribLocation(shadowProg, "aPos");

        brightTexLoc = GLES20.glGetUniformLocation(brightProg, "uTex");
        brightThreshLoc = GLES20.glGetUniformLocation(brightProg, "uThreshold");
        brightPosLoc = GLES20.glGetAttribLocation(brightProg, "aPos");
        brightUvLoc = GLES20.glGetAttribLocation(brightProg, "aUv");

        blurTexLoc = GLES20.glGetUniformLocation(blurProg, "uTex");
        blurDirLoc = GLES20.glGetUniformLocation(blurProg, "uTexelDir");
        blurPosLoc = GLES20.glGetAttribLocation(blurProg, "aPos");
        blurUvLoc = GLES20.glGetAttribLocation(blurProg, "aUv");

        compSceneLoc = GLES20.glGetUniformLocation(compProg, "uSceneTex");
        compBloomLoc = GLES20.glGetUniformLocation(compProg, "uBloomTex");
        compBloomStrLoc = GLES20.glGetUniformLocation(compProg, "uBloomStrength");
        compBlurDirLoc = GLES20.glGetUniformLocation(compProg, "uBlurDir");
        compMbOnLoc = GLES20.glGetUniformLocation(compProg, "uMotionBlurEnabled");
        compAcesLoc = GLES20.glGetUniformLocation(compProg, "uAcesEnabled");
        compExposureLoc = GLES20.glGetUniformLocation(compProg, "uExposure");
        compVigLoc = GLES20.glGetUniformLocation(compProg, "uVignette");
        compPosLoc = GLES20.glGetAttribLocation(compProg, "aPos");
        compUvLoc = GLES20.glGetAttribLocation(compProg, "aUv");

        shadersReady = true;
        fbosReady = createShadowFbo();
    }

    public boolean isReady() {
        return shadersReady && fbosReady && sceneFbo != 0;
    }

    public boolean hasShadowFbo() {
        return shadersReady && shadowFbo != 0 && shadowTex != 0;
    }

    public boolean hasReflectFbo() {
        return shadersReady && reflectFbo != 0 && reflectTex != 0;
    }

    public int getShadowTex() { return shadowTex; }
    public int getReflectTex() { return reflectTex; }
    public int getShadowProgram() { return shadowProg; }
    public int getShadowMvpLoc() { return shadowMvpLoc; }
    public int getShadowPosLoc() { return shadowPosLoc; }
    public int getSceneWidth() { return curSceneW; }
    public int getSceneHeight() { return curSceneH; }

    public void ensureSize(int surfaceW, int surfaceH, float scale) {
        if (!shadersReady) return;
        float clampedScale = Math.max(0.50f, Math.min(1.0f, scale));
        int sw = Math.max(64, Math.round(surfaceW * clampedScale));
        int sh = Math.max(64, Math.round(surfaceH * clampedScale));
        // Only rebuild if dimensions changed meaningfully (> 24px) to avoid churn
        if (sceneFbo != 0 && Math.abs(sw - curSceneW) < 24 && Math.abs(sh - curSceneH) < 24) {
            return;
        }
        destroySizeDependentFbos();
        curSceneW = sw;
        curSceneH = sh;
        curReflectW = Math.max(64, sw / 2);
        curReflectH = Math.max(64, sh / 2);
        curBloomW = Math.max(32, sw / 4);
        curBloomH = Math.max(32, sh / 4);

        int[] sceneArr = createFbo(curSceneW, curSceneH, true);
        int[] reflArr = createFbo(curReflectW, curReflectH, true);
        int[] bAArr = createFbo(curBloomW, curBloomH, false);
        int[] bBArr = createFbo(curBloomW, curBloomH, false);

        if (sceneArr != null && reflArr != null && bAArr != null && bBArr != null) {
            sceneFbo = sceneArr[0]; sceneTex = sceneArr[1]; sceneRbo = sceneArr[2];
            reflectFbo = reflArr[0]; reflectTex = reflArr[1]; reflectRbo = reflArr[2];
            bloomFboA = bAArr[0]; bloomTexA = bAArr[1];
            bloomFboB = bBArr[0]; bloomTexB = bBArr[1];
            fbosReady = (shadowFbo != 0);
        } else {
            if (sceneArr != null) deleteFbo(sceneArr[0], sceneArr[1], sceneArr[2]);
            if (reflArr != null) deleteFbo(reflArr[0], reflArr[1], reflArr[2]);
            if (bAArr != null) deleteFbo(bAArr[0], bAArr[1], bAArr[2]);
            if (bBArr != null) deleteFbo(bBArr[0], bBArr[1], bBArr[2]);
            fbosReady = false;
            Log.w(TAG, "Offscreen FBO allocation failed; using direct framebuffer fallback.");
        }
    }

    private boolean createShadowFbo() {
        int[] arr = createFbo(SHADOW_SIZE, SHADOW_SIZE, true);
        if (arr == null) return false;
        shadowFbo = arr[0];
        shadowTex = arr[1];
        shadowRbo = arr[2];
        return true;
    }

    private int[] createFbo(int w, int h, boolean withDepth) {
        int[] fbo = new int[1];
        int[] tex = new int[1];
        int[] rbo = new int[1];

        GLES20.glGenFramebuffers(1, fbo, 0);
        GLES20.glGenTextures(1, tex, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0]);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0]);
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                GLES20.GL_TEXTURE_2D, tex[0], 0);

        if (withDepth) {
            GLES20.glGenRenderbuffers(1, rbo, 0);
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, rbo[0]);
            GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, w, h);
            GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT,
                    GLES20.GL_RENDERBUFFER, rbo[0]);
        }

        int status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);

        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            Log.w(TAG, "Framebuffer incomplete (" + status + ") for " + w + "x" + h);
            deleteFbo(fbo[0], tex[0], rbo[0]);
            return null;
        }
        return new int[]{fbo[0], tex[0], rbo[0]};
    }

    public void beginShadowPass() {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, shadowFbo);
        GLES20.glViewport(0, 0, SHADOW_SIZE, SHADOW_SIZE);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthMask(true);
        // Clear RGB to 1.0 so unoccluded pixels unpack to max depth (>= 1.0)
        GLES20.glClearColor(1f, 1f, 1f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glCullFace(GLES20.GL_FRONT);
        GLES20.glUseProgram(shadowProg);
    }

    public void endShadowPass() {
        GLES20.glCullFace(GLES20.GL_BACK);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
    }

    public void beginReflectPass(float r, float g, float b) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, reflectFbo);
        GLES20.glViewport(0, 0, curReflectW, curReflectH);
        GLES20.glClearColor(r, g, b, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
    }

    public void endReflectPass() {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
    }

    public void beginScenePass(float r, float g, float b) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFbo);
        GLES20.glViewport(0, 0, curSceneW, curSceneH);
        GLES20.glClearColor(r, g, b, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
    }

    public void renderPostProcess(Mesh screenQuad, boolean bloomOn, float bloomStrength,
                                  boolean motionBlurOn, float blurX, float blurY,
                                  boolean acesOn, float exposure, float vignette, int outW, int outH) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glDisable(GLES20.GL_CULL_FACE);

        if (bloomOn && bloomFboA != 0 && bloomFboB != 0) {
            // Pass 1: Bright-pass extract into bloomFboA
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboA);
            GLES20.glViewport(0, 0, curBloomW, curBloomH);
            GLES20.glUseProgram(brightProg);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneTex);
            GLES20.glUniform1i(brightTexLoc, 0);
            GLES20.glUniform1f(brightThreshLoc, 0.62f);
            screenQuad.draw(brightPosLoc, -1, brightUvLoc);

            // Pass 2: Horizontal Gaussian blur A -> B
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboB);
            GLES20.glUseProgram(blurProg);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bloomTexA);
            GLES20.glUniform1i(blurTexLoc, 0);
            GLES20.glUniform2f(blurDirLoc, 1.5f / curBloomW, 0f);
            screenQuad.draw(blurPosLoc, -1, blurUvLoc);

            // Pass 3: Vertical Gaussian blur B -> A
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bloomFboA);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bloomTexB);
            GLES20.glUniform2f(blurDirLoc, 0f, 1.5f / curBloomH);
            screenQuad.draw(blurPosLoc, -1, blurUvLoc);
        }

        // Pass 4: Composite (Motion Blur + Emissive Bloom + ACES Filmic Tone Mapping + Vignette + sRGB)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, outW, outH);
        GLES20.glUseProgram(compProg);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneTex);
        GLES20.glUniform1i(compSceneLoc, 0);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bloomOn ? bloomTexA : sceneTex);
        GLES20.glUniform1i(compBloomLoc, 1);

        GLES20.glUniform1f(compBloomStrLoc, bloomOn ? bloomStrength : 0f);
        GLES20.glUniform2f(compBlurDirLoc, blurX, blurY);
        GLES20.glUniform1f(compMbOnLoc, motionBlurOn ? 1f : 0f);
        GLES20.glUniform1f(compAcesLoc, acesOn ? 1f : 0f);
        GLES20.glUniform1f(compExposureLoc, exposure);
        GLES20.glUniform1f(compVigLoc, vignette);

        screenQuad.draw(compPosLoc, -1, compUvLoc);

        // Restore GL state cleanly for next frame
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glEnable(GLES20.GL_CULL_FACE);
    }

    private void destroySizeDependentFbos() {
        deleteFbo(sceneFbo, sceneTex, sceneRbo);
        deleteFbo(reflectFbo, reflectTex, reflectRbo);
        deleteFbo(bloomFboA, bloomTexA, 0);
        deleteFbo(bloomFboB, bloomTexB, 0);
        sceneFbo = sceneTex = sceneRbo = 0;
        reflectFbo = reflectTex = reflectRbo = 0;
        bloomFboA = bloomTexA = 0;
        bloomFboB = bloomTexB = 0;
        curSceneW = curSceneH = curReflectW = curReflectH = curBloomW = curBloomH = 0;
    }

    private void deleteFbo(int fbo, int tex, int rbo) {
        if (fbo != 0) GLES20.glDeleteFramebuffers(1, new int[]{fbo}, 0);
        if (tex != 0) GLES20.glDeleteTextures(1, new int[]{tex}, 0);
        if (rbo != 0) GLES20.glDeleteRenderbuffers(1, new int[]{rbo}, 0);
    }

    public void release() {
        destroySizeDependentFbos();
        deleteFbo(shadowFbo, shadowTex, shadowRbo);
        shadowFbo = shadowTex = shadowRbo = 0;

        if (shadowProg != 0) { GLES20.glDeleteProgram(shadowProg); shadowProg = 0; }
        if (brightProg != 0) { GLES20.glDeleteProgram(brightProg); brightProg = 0; }
        if (blurProg != 0) { GLES20.glDeleteProgram(blurProg); blurProg = 0; }
        if (compProg != 0) { GLES20.glDeleteProgram(compProg); compProg = 0; }
        shadersReady = false;
        fbosReady = false;
    }
}
