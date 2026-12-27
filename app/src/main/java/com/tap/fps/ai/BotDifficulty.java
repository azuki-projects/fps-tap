package com.tap.fps.ai;

public enum BotDifficulty {
    RECRUIT("Recruit", 0.95f, 10.5f, 0.35f, 0.72f),
    REGULAR("Regular", 0.58f, 6.2f, 0.58f, 0.85f),
    VETERAN("Veteran", 0.34f, 3.6f, 0.78f, 0.95f),
    ELITE("Elite", 0.20f, 2.0f, 0.92f, 1.00f);

    public final String label;
    public final float reactionDelaySec;
    public final float aimErrorDeg;
    public final float coverChance;
    public final float burstEfficiency;

    BotDifficulty(String label, float reactionDelaySec, float aimErrorDeg, float coverChance, float burstEfficiency) {
        this.label = label;
        this.reactionDelaySec = reactionDelaySec;
        this.aimErrorDeg = aimErrorDeg;
        this.coverChance = coverChance;
        this.burstEfficiency = burstEfficiency;
    }

    public static BotDifficulty fromOrdinalSafe(int i) {
        BotDifficulty[] vals = values();
        if (i < 0 || i >= vals.length) return REGULAR;
        return vals[i];
    }
}
