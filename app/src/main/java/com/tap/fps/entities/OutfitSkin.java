package com.tap.fps.entities;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class OutfitSkin {
    public final String id;
    public final String name;
    public final int unlockCost;
    public final float tintR, tintG, tintB;
    public final boolean overridePalette;

    public OutfitSkin(String id, String name, int unlockCost, float tintR, float tintG, float tintB, boolean overridePalette) {
        this.id = id;
        this.name = name;
        this.unlockCost = unlockCost;
        this.tintR = tintR;
        this.tintG = tintG;
        this.tintB = tintB;
        this.overridePalette = overridePalette;
    }

    private static final List<OutfitSkin> ALL = Collections.unmodifiableList(Arrays.asList(
            new OutfitSkin("STANDARD", "Default Issue", 0, 1f, 1f, 1f, false),
            new OutfitSkin("DESERT_SAND", "Arid Khaki", 0, 0.72f, 0.61f, 0.45f, true),
            new OutfitSkin("WOODLAND", "Canopy Olive", 140, 0.29f, 0.39f, 0.24f, true),
            new OutfitSkin("NIGHT_SHADOW", "Midnight Carbon", 200, 0.14f, 0.16f, 0.20f, true),
            new OutfitSkin("ARCTIC_WHITE", "Alpine Frost", 240, 0.76f, 0.82f, 0.86f, true),
            new OutfitSkin("CRIMSON_VANGUARD", "Redline Ops", 350, 0.56f, 0.18f, 0.20f, true)
    ));

    public static List<OutfitSkin> getAll() { return ALL; }

    public static OutfitSkin find(String id) {
        for (OutfitSkin s : ALL) if (s.id.equals(id)) return s;
        return ALL.get(0);
    }
}
