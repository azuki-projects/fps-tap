package com.tap.fps.weapons;

public class WeaponSkin {
    public final String id;
    public final String name;
    public final int unlockCost;
    public final float r, g, b;
    public final float accentR, accentG, accentB;

    public WeaponSkin(String id, String name, int unlockCost,
                      float r, float g, float b, float accentR, float accentG, float accentB) {
        this.id = id;
        this.name = name;
        this.unlockCost = unlockCost;
        this.r = r;
        this.g = g;
        this.b = b;
        this.accentR = accentR;
        this.accentG = accentG;
        this.accentB = accentB;
    }
}
