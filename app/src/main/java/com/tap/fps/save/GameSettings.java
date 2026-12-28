package com.tap.fps.save;

import com.tap.fps.performance.QualityPreset;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class GameSettings {
    public static final int ORIENTATION_AUTO = 0;
    public static final int ORIENTATION_LANDSCAPE_LEFT = 1;
    public static final int ORIENTATION_LANDSCAPE_RIGHT = 2;

    public int orientationMode = ORIENTATION_AUTO;
    public boolean holdToFire = true;
    public boolean sniperReleaseFire = true;
    public boolean leftHanded = false;
    public float joystickScale = 1.0f;
    public float buttonScale = 1.0f;
    public float buttonOpacity = 0.88f;
    public float lookSensitivity = 1.0f;
    public float adsSensitivity = 0.60f;
    public float aimAssist = 0.65f;
    public boolean gyroEnabled = false;
    public float gyroSensitivity = 0.65f;
    public boolean hapticFeedback = true;
    public float screenShake = 0.55f;
    public boolean firstPersonMode = true;
    public boolean firstPersonAds = true;
    public float baseFov = 70f; // 55 .. 95
    public boolean viewBobEnabled = true;
    public boolean hitIndicators = true;
    public boolean damageNumbers = true;
    public boolean showPerfStats = false;

    public QualityPreset graphicsPreset = QualityPreset.MEDIUM;
    public int targetFps = 60; // 30, 60, 90, 120
    public boolean dynamicResolution = true;
    public float renderScaleOverride = 0.90f; // 0.50 .. 1.00
    public float drawDistanceScale = 1.0f; // 0.60 .. 1.50
    public int textureQuality = 1; // 0=64, 1=128, 2=256
    public boolean highPolyMeshes = true;
    public boolean proceduralNoise = true;
    public boolean normalMapping = true;
    public float normalStrength = 1.0f; // 0.0 .. 2.0
    public float aoStrength = 1.0f; // 0.0 .. 2.0
    public boolean clearcoatEnabled = true;
    public float clearcoatStrength = 1.0f; // 0.0 .. 1.5
    public boolean shadowsEnabled = true;
    public boolean softShadows = true;
    public float shadowSoftness = 1.45f; // 0.5 .. 2.5
    public boolean planarReflections = true;
    public float reflectionStrength = 1.0f; // 0.0 .. 1.5
    public boolean volumetricFog = true;
    public float fogDensityScale = 1.0f; // 0.0 .. 2.0
    public boolean bloomEnabled = true;
    public float bloomStrength = 0.55f; // 0.0 .. 1.5
    public boolean motionBlurEnabled = true;
    public float motionBlurStrength = 1.0f; // 0.0 .. 2.0
    public boolean acesToneMapping = true;
    public float exposure = 1.18f; // 0.6 .. 1.8
    public boolean vignetteEnabled = true;
    public boolean weatherEnabled = true;
    public int shadowQuality = 1;
    public int effectsQuality = 1; // 0=Low, 1=Med, 2=High

    public float masterVolume = 0.9f;
    public float musicVolume = 0.45f;
    public float sfxVolume = 0.9f;
    public float voiceVolume = 0.85f;

    /** Per-control custom HUD layout: key -> [dxDp, dyDp, scale] */
    public final Map<String, float[]> hudLayout = new HashMap<>();

    public int getResolvedTextureSize() {
        if (textureQuality <= 0) return 64;
        if (textureQuality == 1) return 128;
        return 256;
    }

    public void applyPresetDefaults(QualityPreset qp) {
        graphicsPreset = qp;
        shadowQuality = qp.shadowQuality;
        shadowsEnabled = qp.shadowQuality > 0;
        weatherEnabled = qp.weatherEnabled;
        renderScaleOverride = qp.baseRenderScale;
        switch (qp) {
            case LOW:
                textureQuality = 0;
                highPolyMeshes = false;
                proceduralNoise = false;
                normalMapping = false;
                clearcoatEnabled = false;
                softShadows = false;
                planarReflections = false;
                volumetricFog = false;
                bloomEnabled = false;
                motionBlurEnabled = false;
                acesToneMapping = true;
                vignetteEnabled = false;
                effectsQuality = 0;
                break;
            case MEDIUM:
                textureQuality = 1;
                highPolyMeshes = true;
                proceduralNoise = true;
                normalMapping = true;
                clearcoatEnabled = true;
                softShadows = true;
                planarReflections = false;
                volumetricFog = true;
                bloomEnabled = true;
                bloomStrength = 0.48f;
                motionBlurEnabled = false;
                acesToneMapping = true;
                vignetteEnabled = true;
                effectsQuality = 1;
                break;
            case HIGH:
                textureQuality = 2;
                highPolyMeshes = true;
                proceduralNoise = true;
                normalMapping = true;
                clearcoatEnabled = true;
                softShadows = true;
                planarReflections = true;
                volumetricFog = true;
                bloomEnabled = true;
                bloomStrength = 0.56f;
                motionBlurEnabled = true;
                acesToneMapping = true;
                vignetteEnabled = true;
                effectsQuality = 2;
                break;
            case ULTRA:
                textureQuality = 2;
                highPolyMeshes = true;
                proceduralNoise = true;
                normalMapping = true;
                normalStrength = 1.25f;
                clearcoatEnabled = true;
                clearcoatStrength = 1.20f;
                softShadows = true;
                shadowSoftness = 1.65f;
                planarReflections = true;
                reflectionStrength = 1.20f;
                volumetricFog = true;
                bloomEnabled = true;
                bloomStrength = 0.68f;
                motionBlurEnabled = true;
                motionBlurStrength = 1.15f;
                acesToneMapping = true;
                vignetteEnabled = true;
                effectsQuality = 2;
                break;
        }
    }

    public float[] getControlLayout(String key) {
        float[] v = hudLayout.get(key);
        if (v == null || v.length < 3) return new float[]{0f, 0f, 1f};
        return new float[]{v[0], v[1], v[2]};
    }

    public void setControlLayout(String key, float dxDp, float dyDp, float scale) {
        hudLayout.put(key, new float[]{
                clamp(dxDp, -600f, 600f),
                clamp(dyDp, -400f, 400f),
                clamp(scale, 0.60f, 1.60f)
        });
    }

    public void resetHudLayout() {
        hudLayout.clear();
        buttonScale = 1.0f;
        joystickScale = 1.0f;
        buttonOpacity = 0.88f;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("orientationMode", orientationMode);
        o.put("holdToFire", holdToFire);
        o.put("sniperReleaseFire", sniperReleaseFire);
        o.put("leftHanded", leftHanded);
        o.put("joystickScale", joystickScale);
        o.put("buttonScale", buttonScale);
        o.put("buttonOpacity", buttonOpacity);
        o.put("lookSensitivity", lookSensitivity);
        o.put("adsSensitivity", adsSensitivity);
        o.put("aimAssist", aimAssist);
        o.put("gyroEnabled", gyroEnabled);
        o.put("gyroSensitivity", gyroSensitivity);
        o.put("hapticFeedback", hapticFeedback);
        o.put("screenShake", screenShake);
        o.put("firstPersonMode", firstPersonMode);
        o.put("firstPersonAds", firstPersonAds);
        o.put("baseFov", baseFov);
        o.put("viewBobEnabled", viewBobEnabled);
        o.put("hitIndicators", hitIndicators);
        o.put("damageNumbers", damageNumbers);
        o.put("showPerfStats", showPerfStats);
        o.put("graphicsPreset", graphicsPreset.ordinal());
        o.put("targetFps", targetFps);
        o.put("dynamicResolution", dynamicResolution);
        o.put("renderScaleOverride", renderScaleOverride);
        o.put("drawDistanceScale", drawDistanceScale);
        o.put("textureQuality", textureQuality);
        o.put("highPolyMeshes", highPolyMeshes);
        o.put("proceduralNoise", proceduralNoise);
        o.put("normalMapping", normalMapping);
        o.put("normalStrength", normalStrength);
        o.put("aoStrength", aoStrength);
        o.put("clearcoatEnabled", clearcoatEnabled);
        o.put("clearcoatStrength", clearcoatStrength);
        o.put("shadowsEnabled", shadowsEnabled);
        o.put("softShadows", softShadows);
        o.put("shadowSoftness", shadowSoftness);
        o.put("planarReflections", planarReflections);
        o.put("reflectionStrength", reflectionStrength);
        o.put("volumetricFog", volumetricFog);
        o.put("fogDensityScale", fogDensityScale);
        o.put("bloomEnabled", bloomEnabled);
        o.put("bloomStrength", bloomStrength);
        o.put("motionBlurEnabled", motionBlurEnabled);
        o.put("motionBlurStrength", motionBlurStrength);
        o.put("acesToneMapping", acesToneMapping);
        o.put("exposure", exposure);
        o.put("vignetteEnabled", vignetteEnabled);
        o.put("weatherEnabled", weatherEnabled);
        o.put("shadowQuality", shadowQuality);
        o.put("effectsQuality", effectsQuality);
        o.put("masterVolume", masterVolume);
        o.put("musicVolume", musicVolume);
        o.put("sfxVolume", sfxVolume);
        o.put("voiceVolume", voiceVolume);

        JSONObject layoutObj = new JSONObject();
        for (Map.Entry<String, float[]> e : hudLayout.entrySet()) {
            float[] v = e.getValue();
            if (v == null || v.length < 3) continue;
            JSONArray arr = new JSONArray();
            arr.put(v[0]);
            arr.put(v[1]);
            arr.put(v[2]);
            layoutObj.put(e.getKey(), arr);
        }
        o.put("hudLayout", layoutObj);
        return o;
    }

    public static GameSettings fromJson(JSONObject o) {
        GameSettings s = new GameSettings();
        if (o == null) return s;
        s.orientationMode = clampInt(o.optInt("orientationMode", 0), 0, 2);
        s.holdToFire = o.optBoolean("holdToFire", true);
        s.sniperReleaseFire = o.optBoolean("sniperReleaseFire", true);
        s.leftHanded = o.optBoolean("leftHanded", false);
        s.joystickScale = clamp((float) o.optDouble("joystickScale", 1.0), 0.7f, 1.5f);
        s.buttonScale = clamp((float) o.optDouble("buttonScale", 1.0), 0.7f, 1.5f);
        s.buttonOpacity = clamp((float) o.optDouble("buttonOpacity", 0.88), 0.35f, 1.0f);
        s.lookSensitivity = clamp((float) o.optDouble("lookSensitivity", 1.0), 0.25f, 2.5f);
        s.adsSensitivity = clamp((float) o.optDouble("adsSensitivity", 0.60), 0.2f, 2.0f);
        s.aimAssist = clamp((float) o.optDouble("aimAssist", 0.65), 0.0f, 1.0f);
        s.gyroEnabled = o.optBoolean("gyroEnabled", false);
        s.gyroSensitivity = clamp((float) o.optDouble("gyroSensitivity", 0.65), 0.1f, 2.0f);
        s.hapticFeedback = o.optBoolean("hapticFeedback", true);
        s.screenShake = clamp((float) o.optDouble("screenShake", 0.55), 0.0f, 1.0f);
        s.firstPersonMode = o.optBoolean("firstPersonMode", true);
        s.firstPersonAds = o.optBoolean("firstPersonAds", true);
        s.baseFov = clamp((float) o.optDouble("baseFov", 70.0), 55f, 95f);
        s.viewBobEnabled = o.optBoolean("viewBobEnabled", true);
        s.hitIndicators = o.optBoolean("hitIndicators", true);
        s.damageNumbers = o.optBoolean("damageNumbers", true);
        s.showPerfStats = o.optBoolean("showPerfStats", false);
        s.graphicsPreset = QualityPreset.fromOrdinalSafe(o.optInt("graphicsPreset", 1));
        int fps = o.optInt("targetFps", 60);
        if (fps != 30 && fps != 60 && fps != 90 && fps != 120) fps = 60;
        s.targetFps = fps;
        s.dynamicResolution = o.optBoolean("dynamicResolution", true);
        s.renderScaleOverride = clamp((float) o.optDouble("renderScaleOverride", 0.90), 0.50f, 1.00f);
        s.drawDistanceScale = clamp((float) o.optDouble("drawDistanceScale", 1.0), 0.60f, 1.50f);
        s.textureQuality = clampInt(o.optInt("textureQuality", 1), 0, 2);
        s.highPolyMeshes = o.optBoolean("highPolyMeshes", true);
        s.proceduralNoise = o.optBoolean("proceduralNoise", true);
        s.normalMapping = o.optBoolean("normalMapping", true);
        s.normalStrength = clamp((float) o.optDouble("normalStrength", 1.0), 0.0f, 2.0f);
        s.aoStrength = clamp((float) o.optDouble("aoStrength", 1.0), 0.0f, 2.0f);
        s.clearcoatEnabled = o.optBoolean("clearcoatEnabled", true);
        s.clearcoatStrength = clamp((float) o.optDouble("clearcoatStrength", 1.0), 0.0f, 1.5f);
        s.shadowsEnabled = o.optBoolean("shadowsEnabled", true);
        s.softShadows = o.optBoolean("softShadows", true);
        s.shadowSoftness = clamp((float) o.optDouble("shadowSoftness", 1.45), 0.5f, 2.5f);
        s.planarReflections = o.optBoolean("planarReflections", true);
        s.reflectionStrength = clamp((float) o.optDouble("reflectionStrength", 1.0), 0.0f, 1.5f);
        s.volumetricFog = o.optBoolean("volumetricFog", true);
        s.fogDensityScale = clamp((float) o.optDouble("fogDensityScale", 1.0), 0.0f, 2.0f);
        s.bloomEnabled = o.optBoolean("bloomEnabled", true);
        s.bloomStrength = clamp((float) o.optDouble("bloomStrength", 0.55), 0.0f, 1.5f);
        s.motionBlurEnabled = o.optBoolean("motionBlurEnabled", true);
        s.motionBlurStrength = clamp((float) o.optDouble("motionBlurStrength", 1.0), 0.0f, 2.0f);
        s.acesToneMapping = o.optBoolean("acesToneMapping", true);
        s.exposure = clamp((float) o.optDouble("exposure", 1.18), 0.60f, 1.80f);
        s.vignetteEnabled = o.optBoolean("vignetteEnabled", true);
        s.weatherEnabled = o.optBoolean("weatherEnabled", true);
        s.shadowQuality = clampInt(o.optInt("shadowQuality", 1), 0, 2);
        s.effectsQuality = clampInt(o.optInt("effectsQuality", 1), 0, 2);
        s.masterVolume = clamp((float) o.optDouble("masterVolume", 0.9), 0f, 1f);
        s.musicVolume = clamp((float) o.optDouble("musicVolume", 0.45), 0f, 1f);
        s.sfxVolume = clamp((float) o.optDouble("sfxVolume", 0.9), 0f, 1f);
        s.voiceVolume = clamp((float) o.optDouble("voiceVolume", 0.85), 0f, 1f);

        JSONObject layoutObj = o.optJSONObject("hudLayout");
        if (layoutObj != null) {
            Iterator<String> keys = layoutObj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                JSONArray arr = layoutObj.optJSONArray(k);
                if (arr != null && arr.length() >= 3) {
                    s.setControlLayout(k, (float) arr.optDouble(0, 0),
                            (float) arr.optDouble(1, 0),
                            (float) arr.optDouble(2, 1));
                }
            }
        }
        return s;
    }

    public static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    public static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
