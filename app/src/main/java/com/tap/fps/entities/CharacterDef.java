package com.tap.fps.entities;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class CharacterDef {
    public final String id;
    public final String callsign;
    public final String fullName;
    public final String role;
    public final float speedMult;
    public final float armorBonus;
    public final float primaryR, primaryG, primaryB;
    public final float accentR, accentG, accentB;
    public final float visorR, visorG, visorB;
    public final float skinToneR, skinToneG, skinToneB;
    public final boolean hasShoulderPack;
    public final boolean hasHeavyPlates;

    public CharacterDef(String id, String callsign, String fullName, String role,
                        float speedMult, float armorBonus,
                        float primaryR, float primaryG, float primaryB,
                        float accentR, float accentG, float accentB,
                        float visorR, float visorG, float visorB,
                        float skinToneR, float skinToneG, float skinToneB,
                        boolean hasShoulderPack, boolean hasHeavyPlates) {
        this.id = id;
        this.callsign = callsign;
        this.fullName = fullName;
        this.role = role;
        this.speedMult = speedMult;
        this.armorBonus = armorBonus;
        this.primaryR = primaryR;
        this.primaryG = primaryG;
        this.primaryB = primaryB;
        this.accentR = accentR;
        this.accentG = accentG;
        this.accentB = accentB;
        this.visorR = visorR;
        this.visorG = visorG;
        this.visorB = visorB;
        this.skinToneR = skinToneR;
        this.skinToneG = skinToneG;
        this.skinToneB = skinToneB;
        this.hasShoulderPack = hasShoulderPack;
        this.hasHeavyPlates = hasHeavyPlates;
    }

    private static final List<CharacterDef> ALL = Collections.unmodifiableList(Arrays.asList(
            new CharacterDef("VANGUARD", "VANGUARD", "Kael Vance", "Assault Operative — Balanced combat rig",
                    1.00f, 0f, 0.23f, 0.29f, 0.36f, 0.96f, 0.68f, 0.12f, 0.15f, 0.80f, 0.96f,
                    0.82f, 0.66f, 0.54f, false, false),
            new CharacterDef("RECON", "SPECTER", "Sora Lin", "Recon Flanker — Light agile silhouette",
                    1.06f, -5f, 0.17f, 0.22f, 0.26f, 0.14f, 0.84f, 0.78f, 0.20f, 0.95f, 0.85f,
                    0.88f, 0.74f, 0.60f, false, false),
            new CharacterDef("ENGINEER", "FORGE", "Marcus Cole", "Tactical Engineer — Comms pack & rig",
                    0.96f, 8f, 0.32f, 0.34f, 0.26f, 0.92f, 0.48f, 0.16f, 0.98f, 0.62f, 0.18f,
                    0.56f, 0.40f, 0.29f, true, false),
            new CharacterDef("MEDIC", "LIFELINE", "Nadia Cruz", "Field Medic — High-vis trauma armor",
                    1.02f, 2f, 0.72f, 0.76f, 0.79f, 0.12f, 0.72f, 0.62f, 0.25f, 0.92f, 0.75f,
                    0.76f, 0.56f, 0.44f, true, false),
            new CharacterDef("SENTINEL", "BASTION", "Tarek Omar", "Heavy Sentinel — Ballistic exo-plates",
                    0.93f, 15f, 0.20f, 0.24f, 0.28f, 0.88f, 0.26f, 0.28f, 0.98f, 0.28f, 0.32f,
                    0.68f, 0.50f, 0.38f, true, true)
    ));

    public static List<CharacterDef> getAll() { return ALL; }

    public static CharacterDef find(String id) {
        for (CharacterDef c : ALL) if (c.id.equals(id)) return c;
        return ALL.get(0);
    }
}
