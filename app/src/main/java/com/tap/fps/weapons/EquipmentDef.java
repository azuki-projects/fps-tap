package com.tap.fps.weapons;

public class EquipmentDef {
    public final String id;
    public final String name;
    public final String description;
    public final float cooldownSec;
    public final float durationSec;
    public final int accentColor;

    public EquipmentDef(String id, String name, String description, float cooldownSec, float durationSec, int accentColor) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.cooldownSec = cooldownSec;
        this.durationSec = durationSec;
        this.accentColor = accentColor;
    }
}
