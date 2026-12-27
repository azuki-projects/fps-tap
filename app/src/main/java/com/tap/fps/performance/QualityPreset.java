package com.tap.fps.performance;

public enum QualityPreset {
    LOW("Low", 0.68f, 0, 36, 95f, 128, false, 30),
    MEDIUM("Medium", 0.85f, 1, 72, 145f, 256, true, 60),
    HIGH("High", 1.00f, 2, 128, 210f, 256, true, 60),
    ULTRA("Ultra", 1.00f, 2, 128, 250f, 256, true, 120);

    public final String label;
    public final float baseRenderScale;
    public final int shadowQuality; // 0=blob only, 1=soft grounded, 2=soft+dynamic light rim
    public final int maxParticles;
    public final float drawDistance;
    public final int textureSize;
    public final boolean weatherEnabled;
    public final int targetFps;

    QualityPreset(String label, float baseRenderScale, int shadowQuality, int maxParticles,
                  float drawDistance, int textureSize, boolean weatherEnabled, int targetFps) {
        this.label = label;
        this.baseRenderScale = baseRenderScale;
        this.shadowQuality = shadowQuality;
        this.maxParticles = maxParticles;
        this.drawDistance = drawDistance;
        this.textureSize = textureSize;
        this.weatherEnabled = weatherEnabled;
        this.targetFps = targetFps;
    }

    public static QualityPreset fromOrdinalSafe(int index) {
        QualityPreset[] vals = values();
        if (index < 0 || index >= vals.length) return MEDIUM;
        return vals[index];
    }
}
