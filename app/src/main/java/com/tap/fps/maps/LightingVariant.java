package com.tap.fps.maps;

public enum LightingVariant {
    DAYLIGHT("Daylight",
            0.34f, 0.58f, 0.88f,  // sky top
            0.74f, 0.84f, 0.94f,  // sky horizon
            1.00f, 0.96f, 0.88f,  // sun color
            0.48f, 0.52f, 0.58f,  // ambient
            0.70f, 0.80f, 0.90f,  // fog color
            0.0085f,              // fog density
            0.55f, 0.72f, 0.42f,  // sun dir
            WeatherType.NONE),
    SUNSET("Sunset",
            0.22f, 0.24f, 0.48f,
            0.94f, 0.52f, 0.30f,
            1.00f, 0.68f, 0.40f,
            0.46f, 0.36f, 0.38f,
            0.85f, 0.50f, 0.34f,
            0.0105f,
            0.78f, 0.34f, 0.52f,
            WeatherType.NONE),
    NIGHT("Night",
            0.04f, 0.07f, 0.14f,
            0.11f, 0.16f, 0.26f,
            0.55f, 0.68f, 0.96f,
            0.26f, 0.31f, 0.42f,
            0.08f, 0.12f, 0.20f,
            0.0125f,
            -0.45f, 0.68f, 0.58f,
            WeatherType.NONE),
    FOG("Overcast Fog",
            0.46f, 0.54f, 0.58f,
            0.66f, 0.72f, 0.72f,
            0.84f, 0.88f, 0.86f,
            0.52f, 0.56f, 0.56f,
            0.64f, 0.70f, 0.70f,
            0.0165f,
            0.42f, 0.75f, 0.50f,
            WeatherType.RAIN),
    STORM("Alpine Storm",
            0.16f, 0.22f, 0.30f,
            0.46f, 0.53f, 0.62f,
            0.76f, 0.84f, 0.96f,
            0.42f, 0.48f, 0.56f,
            0.48f, 0.55f, 0.64f,
            0.0155f,
            -0.38f, 0.72f, 0.58f,
            WeatherType.SNOW);

    public enum WeatherType { NONE, RAIN, SNOW }

    public final String label;
    public final float skyTopR, skyTopG, skyTopB;
    public final float skyHorR, skyHorG, skyHorB;
    public final float sunR, sunG, sunB;
    public final float ambR, ambG, ambB;
    public final float fogR, fogG, fogB;
    public final float fogDensity;
    public final float sunDirX, sunDirY, sunDirZ;
    public final WeatherType weather;

    LightingVariant(String label,
                    float skyTopR, float skyTopG, float skyTopB,
                    float skyHorR, float skyHorG, float skyHorB,
                    float sunR, float sunG, float sunB,
                    float ambR, float ambG, float ambB,
                    float fogR, float fogG, float fogB,
                    float fogDensity,
                    float sunDirX, float sunDirY, float sunDirZ,
                    WeatherType weather) {
        this.label = label;
        this.skyTopR = skyTopR; this.skyTopG = skyTopG; this.skyTopB = skyTopB;
        this.skyHorR = skyHorR; this.skyHorG = skyHorG; this.skyHorB = skyHorB;
        this.sunR = sunR; this.sunG = sunG; this.sunB = sunB;
        this.ambR = ambR; this.ambG = ambG; this.ambB = ambB;
        this.fogR = fogR; this.fogG = fogG; this.fogB = fogB;
        this.fogDensity = fogDensity;
        float len = (float) Math.sqrt(sunDirX * sunDirX + sunDirY * sunDirY + sunDirZ * sunDirZ);
        this.sunDirX = sunDirX / len; this.sunDirY = sunDirY / len; this.sunDirZ = sunDirZ / len;
        this.weather = weather;
    }

    public static LightingVariant fromOrdinalSafe(int idx) {
        LightingVariant[] vals = values();
        if (idx < 0 || idx >= vals.length) return DAYLIGHT;
        return vals[idx];
    }
}
