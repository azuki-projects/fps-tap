package com.tap.fps.performance;

public class PerformanceMonitor {
    private static final int SAMPLE_COUNT = 30;
    private final float[] frameTimesMs = new float[SAMPLE_COUNT];
    private int writeIndex = 0;
    private int sampleFilled = 0;
    private long lastFrameNs = 0L;

    private volatile float averageFps = 60f;
    private volatile float averageFrameMs = 16.6f;
    private volatile float dynamicScale = 1.0f;
    private volatile String glVersionInfo = "Detecting...";
    private volatile String glRendererInfo = "Unknown GPU";
    private volatile boolean isEs3Supported = false;
    private volatile int maxTextureSize = 2048;

    private long lastScaleAdjustMs = 0L;

    public void setGpuCapabilities(boolean es3, String version, String renderer, int maxTex) {
        this.isEs3Supported = es3;
        this.glVersionInfo = version != null ? version : "Unknown";
        this.glRendererInfo = renderer != null ? renderer : "Unknown";
        this.maxTextureSize = Math.max(512, maxTex);
    }

    public void resetTimer() {
        lastFrameNs = 0L;
    }

    private volatile int lastTargetFps = 60;

    public float recordFrame(boolean dynamicResEnabled, QualityPreset preset) {
        return recordFrame(dynamicResEnabled, preset, preset.targetFps, preset.baseRenderScale);
    }

    public float recordFrame(boolean dynamicResEnabled, QualityPreset preset, int targetFps, float maxRenderScale) {
        this.lastTargetFps = Math.max(30, Math.min(120, targetFps));
        long now = System.nanoTime();
        if (lastFrameNs == 0L) {
            lastFrameNs = now;
            return 0.016f;
        }
        float dtSec = (now - lastFrameNs) / 1_000_000_000.0f;
        lastFrameNs = now;
        if (dtSec > 0.1f) dtSec = 0.1f;
        if (dtSec < 0.001f) dtSec = 0.001f;

        float ms = dtSec * 1000f;
        frameTimesMs[writeIndex] = ms;
        writeIndex = (writeIndex + 1) % SAMPLE_COUNT;
        if (sampleFilled < SAMPLE_COUNT) sampleFilled++;

        float sum = 0f;
        for (int i = 0; i < sampleFilled; i++) {
            sum += frameTimesMs[i];
        }
        averageFrameMs = sum / Math.max(1, sampleFilled);
        averageFps = Math.min(120f, 1000f / Math.max(1f, averageFrameMs));

        long nowMs = now / 1_000_000L;
        float ceiling = Math.max(0.50f, Math.min(1.0f, maxRenderScale));
        if (dynamicResEnabled && nowMs - lastScaleAdjustMs > 1200L && sampleFilled >= 15) {
            lastScaleAdjustMs = nowMs;
            float target = lastTargetFps;
            if (averageFps < target * 0.78f && dynamicScale > 0.55f) {
                dynamicScale = Math.max(0.55f, dynamicScale - 0.06f);
            } else if (averageFps > target * 0.96f && dynamicScale < ceiling) {
                dynamicScale = Math.min(ceiling, dynamicScale + 0.04f);
            }
        } else if (!dynamicResEnabled) {
            dynamicScale = ceiling;
        }
        return dtSec;
    }

    public void syncScaleToPreset(QualityPreset preset) {
        dynamicScale = preset.baseRenderScale;
    }

    public void syncRenderScale(float scale) {
        dynamicScale = Math.max(0.50f, Math.min(1.0f, scale));
    }

    public float getAverageFps() { return averageFps; }
    public float getAverageFrameMs() { return averageFrameMs; }
    public float getDynamicScale() { return dynamicScale; }
    public boolean isEs3Supported() { return isEs3Supported; }
    public String getGlVersionInfo() { return glVersionInfo; }
    public String getGlRendererInfo() { return glRendererInfo; }
    public int getMaxTextureSize() { return maxTextureSize; }

    public String getShortReport() {
        return String.format(java.util.Locale.US, "%d/%d FPS | %.1f ms | Scale %d%% | %s",
                Math.round(averageFps), lastTargetFps, averageFrameMs, Math.round(dynamicScale * 100f),
                isEs3Supported ? "ES3" : "ES2");
    }
}
