package com.tap.fps.weapons;

import com.tap.fps.audio.SoundEngine;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class WeaponCatalog {
    private static final List<WeaponDef> PRIMARIES = new ArrayList<>();
    private static final List<WeaponDef> SECONDARIES = new ArrayList<>();
    private static final List<AttachmentDef> ATTACHMENTS = new ArrayList<>();
    private static final List<EquipmentDef> EQUIPMENTS = new ArrayList<>();
    private static final List<WeaponSkin> SKINS = new ArrayList<>();

    static {
        PRIMARIES.add(new WeaponDef("AR_KESTREL", "Kestrel-7 Pulse", WeaponDef.WeaponClass.ASSAULT,
                "Balanced tactical rifle for mid-range control.", false,
                22f, 1.65f, 8.5f, true, 1, 2.2f, 0.7f, 0.85f, 0.35f,
                30, 150, 1.85f, 95f, 0.96f, 48f, 0.42f, 0.56f, 0.14f, SoundEngine.Sfx.RIFLE));

        PRIMARIES.add(new WeaponDef("SMG_VIPER", "Viper-S Micro", WeaponDef.WeaponClass.SMG,
                "High mobility flanker with rapid burst rate.", false,
                16f, 1.50f, 12.2f, true, 1, 3.0f, 1.1f, 0.65f, 0.48f,
                32, 160, 1.50f, 52f, 1.05f, 52f, 0.24f, 0.40f, 0.13f, SoundEngine.Sfx.SMG));

        PRIMARIES.add(new WeaponDef("SG_BREACHER", "Breacher-12 Arc", WeaponDef.WeaponClass.SHOTGUN,
                "Close-quarters kinetic scatter blaster.", false,
                14f, 1.35f, 1.65f, false, 7, 6.2f, 4.4f, 2.4f, 0.8f,
                8, 40, 2.15f, 26f, 0.98f, 55f, 0.36f, 0.52f, 0.16f, SoundEngine.Sfx.SHOTGUN));

        PRIMARIES.add(new WeaponDef("DMR_LANCE", "Lance-X Marksman", WeaponDef.WeaponClass.MARKSMAN,
                "Crisp semi-auto carbine for lane dominance.", false,
                38f, 1.85f, 3.8f, false, 1, 1.5f, 0.32f, 1.5f, 0.28f,
                16, 80, 2.0f, 130f, 0.93f, 36f, 0.50f, 0.62f, 0.13f, SoundEngine.Sfx.DMR));

        PRIMARIES.add(new WeaponDef("LMG_BASTION", "Bastion-40 Saw", WeaponDef.WeaponClass.LMG,
                "Suppressive heavy drum for holding objectives.", false,
                21f, 1.50f, 7.6f, true, 1, 3.2f, 1.25f, 0.95f, 0.52f,
                60, 180, 2.8f, 88f, 0.84f, 50f, 0.48f, 0.64f, 0.19f, SoundEngine.Sfx.LMG));

        PRIMARIES.add(new WeaponDef("SNIPER_SPECTRE", "Spectre Rail", WeaponDef.WeaponClass.RAIL,
                "1-hit precision rail sniper with big scope.", false,
                155f, 2.60f, 0.92f, false, 1, 2.8f, 0.04f, 3.4f, 0.25f,
                6, 30, 2.30f, 210f, 0.88f, 18f, 0.66f, 0.72f, 0.14f, SoundEngine.Sfx.RAIL_SNIPER));

        PRIMARIES.add(new WeaponDef("SNIPER_VANGUARD", "Valkyrie .50 Bolt", WeaponDef.WeaponClass.RAIL,
                "Heavy 1-hit bolt sniper. Massive 8x scope zoom.", false,
                175f, 3.00f, 0.75f, false, 1, 3.2f, 0.02f, 3.8f, 0.22f,
                5, 25, 2.55f, 240f, 0.84f, 14f, 0.76f, 0.78f, 0.15f, SoundEngine.Sfx.SNIPER));

        PRIMARIES.add(new WeaponDef("AR_PHANTOM", "Phantom-9 Carbine", WeaponDef.WeaponClass.ASSAULT,
                "Low-recoil tactical rifle with crisp handling.", false,
                26f, 1.72f, 9.4f, true, 1, 1.7f, 0.50f, 0.65f, 0.25f,
                32, 160, 1.70f, 108f, 0.99f, 44f, 0.44f, 0.58f, 0.14f, SoundEngine.Sfx.RIFLE));

        PRIMARIES.add(new WeaponDef("SMG_NOVA", "Nova-X Vector", WeaponDef.WeaponClass.SMG,
                "Ultra-fast close-range shredder with tight spread.", false,
                19f, 1.58f, 13.8f, true, 1, 2.5f, 0.85f, 0.55f, 0.38f,
                36, 180, 1.42f, 62f, 1.08f, 50f, 0.28f, 0.44f, 0.13f, SoundEngine.Sfx.SMG));

        // --- New Expanded Arsenal (Full PBR Beveled Meshes & Shaders) ---
        PRIMARIES.add(new WeaponDef("AR_VALEN", "Valen-X Pulse", WeaponDef.WeaponClass.ASSAULT,
                "Bullpup rail-assisted rifle with glowing plasma core.", false,
                28f, 1.78f, 9.8f, true, 1, 1.5f, 0.38f, 0.60f, 0.22f,
                34, 170, 1.68f, 118f, 0.98f, 42f, 0.46f, 0.56f, 0.15f, SoundEngine.Sfx.RIFLE_PULSE));

        PRIMARIES.add(new WeaponDef("SMG_WRAITH", "Wraith-K Twin", WeaponDef.WeaponClass.SMG,
                "Blistering CQB SMG built for hyper-aggressive pushes.", false,
                17f, 1.52f, 15.0f, true, 1, 2.8f, 0.95f, 0.52f, 0.36f,
                40, 200, 1.48f, 54f, 1.10f, 52f, 0.22f, 0.38f, 0.13f, SoundEngine.Sfx.SMG));

        PRIMARIES.add(new WeaponDef("SG_TYPHOON", "Typhoon Auto-12", WeaponDef.WeaponClass.SHOTGUN,
                "Automatic drum shotgun built to clear tight rooms.", false,
                13f, 1.32f, 3.4f, true, 6, 5.8f, 4.1f, 2.0f, 0.72f,
                12, 48, 2.35f, 28f, 0.94f, 54f, 0.38f, 0.54f, 0.17f, SoundEngine.Sfx.SHOTGUN_AUTO));

        PRIMARIES.add(new WeaponDef("LMG_TITAN", "Titan-M60 Heavy", WeaponDef.WeaponClass.LMG,
                "Industrial 80-round belt-fed squad suppression cannon.", false,
                25f, 1.55f, 8.2f, true, 1, 2.9f, 1.05f, 0.88f, 0.48f,
                80, 240, 3.05f, 102f, 0.80f, 48f, 0.54f, 0.68f, 0.20f, SoundEngine.Sfx.LMG));

        PRIMARIES.add(new WeaponDef("SNIPER_CHRONOS", "Chronos Anti-Mat", WeaponDef.WeaponClass.RAIL,
                "Extreme 1-hit coilgun sniper with 10x rail scope.", false,
                195f, 3.20f, 0.68f, false, 1, 3.0f, 0.01f, 4.2f, 0.18f,
                4, 24, 2.65f, 280f, 0.80f, 11f, 0.84f, 0.82f, 0.16f, SoundEngine.Sfx.RAIL_SNIPER));

        SECONDARIES.add(new WeaponDef("PISTOL_SIDEARM", "P-9 Talon", WeaponDef.WeaponClass.SIDEARM,
                "Fast-draw tactical sidearm.", true,
                20f, 1.70f, 5.2f, false, 1, 2.3f, 0.85f, 0.9f, 0.25f,
                14, 70, 1.25f, 48f, 1.07f, 56f, 0.16f, 0.24f, 0.11f, SoundEngine.Sfx.PISTOL));

        SECONDARIES.add(new WeaponDef("PISTOL_VIPER", "Viper-9 Auto", WeaponDef.WeaponClass.SIDEARM,
                "Full-auto machine pistol backup weapon.", true,
                18f, 1.55f, 9.0f, true, 1, 2.9f, 1.15f, 0.78f, 0.35f,
                20, 100, 1.32f, 42f, 1.08f, 56f, 0.19f, 0.28f, 0.12f, SoundEngine.Sfx.PISTOL));

        ATTACHMENTS.add(new AttachmentDef("OPTIC_REFLEX", "Reflex Sight",
                "Low-profile sight with crisp center aim.", 0.94f, 0.88f, 4f, 0, true, false, false));
        ATTACHMENTS.add(new AttachmentDef("OPTIC_HOLOSIGHT", "Holo-Arc 2x",
                "Extended lens for tighter long-range tracking.", 0.96f, 0.80f, 8f, 0, true, false, false));
        ATTACHMENTS.add(new AttachmentDef("BARREL_SUPPRESSOR", "Echo Shroud",
                "Reduces recoil kick and dampens muzzle signature.", 0.82f, 0.92f, 0f, 0, false, true, false));
        ATTACHMENTS.add(new AttachmentDef("GRIP_TACTICAL", "Stabilizer Grip",
                "Steadies vertical climb during sustained fire.", 0.76f, 0.86f, 0f, 0, false, false, true));
        ATTACHMENTS.add(new AttachmentDef("MAG_EXTENDED", "Expanded Cell",
                "Adds extra capacity for longer engagements.", 1.02f, 1.02f, 0f, 6, false, false, false));

        EQUIPMENTS.add(new EquipmentDef("SHIELD_AEGIS", "Aegis Barrier",
                "Deploys forward energy cover + boosts armor.", 16f, 7.0f, 0xFF00D4FF));
        EQUIPMENTS.add(new EquipmentDef("SCANNER_PULSE", "Pulse Recon",
                "Pings nearby hostiles through fog & walls for 4s.", 14f, 4.5f, 0xFFFFB300));
        EQUIPMENTS.add(new EquipmentDef("DECOY_ECHO", "Echo Decoy",
                "Projects holographic flare & audio lure.", 13f, 6.0f, 0xFFB36BFF));
        EQUIPMENTS.add(new EquipmentDef("MEDKIT_NANO", "Nano-Med Injector",
                "Restores 55 HP and clears stamina fatigue.", 18f, 1.2f, 0xFF2ECC71));

        SKINS.add(new WeaponSkin("STANDARD_SLATE", "Tactical Slate", 0, 0.25f, 0.28f, 0.32f, 0.48f, 0.55f, 0.62f));
        SKINS.add(new WeaponSkin("DESERT_SAND", "Dune Recon", 0, 0.68f, 0.58f, 0.42f, 0.36f, 0.30f, 0.22f));
        SKINS.add(new WeaponSkin("ARCTIC_FROST", "Glacier Ops", 150, 0.78f, 0.84f, 0.88f, 0.25f, 0.52f, 0.74f));
        SKINS.add(new WeaponSkin("CRIMSON_OPS", "Crimson Vector", 220, 0.24f, 0.16f, 0.18f, 0.82f, 0.18f, 0.26f));
        SKINS.add(new WeaponSkin("COBALT_TACTICAL", "Cobalt Spec", 260, 0.18f, 0.30f, 0.48f, 0.15f, 0.76f, 0.92f));
        SKINS.add(new WeaponSkin("APEX_GOLD", "Apex Sovereign", 450, 0.18f, 0.18f, 0.20f, 0.92f, 0.72f, 0.18f));
        SKINS.add(new WeaponSkin("CYBER_NEON", "Hyperion Cyan", 340, 0.12f, 0.14f, 0.20f, 0.08f, 0.92f, 1.00f));
        SKINS.add(new WeaponSkin("TITAN_CHROME", "Liquid Titanium", 520, 0.72f, 0.76f, 0.82f, 0.95f, 0.55f, 0.12f));
    }

    private WeaponCatalog() {}

    public static List<WeaponDef> getPrimaries() { return Collections.unmodifiableList(PRIMARIES); }
    public static List<WeaponDef> getSecondaries() { return Collections.unmodifiableList(SECONDARIES); }
    public static List<AttachmentDef> getAttachments() { return Collections.unmodifiableList(ATTACHMENTS); }
    public static List<EquipmentDef> getEquipments() { return Collections.unmodifiableList(EQUIPMENTS); }
    public static List<WeaponSkin> getSkins() { return Collections.unmodifiableList(SKINS); }

    public static WeaponDef findWeapon(String id) {
        for (WeaponDef w : PRIMARIES) if (w.id.equals(id)) return w;
        for (WeaponDef w : SECONDARIES) if (w.id.equals(id)) return w;
        return PRIMARIES.get(0);
    }

    public static AttachmentDef findAttachment(String id) {
        for (AttachmentDef a : ATTACHMENTS) if (a.id.equals(id)) return a;
        return ATTACHMENTS.get(0);
    }

    public static EquipmentDef findEquipment(String id) {
        for (EquipmentDef e : EQUIPMENTS) if (e.id.equals(id)) return e;
        return EQUIPMENTS.get(0);
    }

    public static WeaponSkin findSkin(String id) {
        for (WeaponSkin s : SKINS) if (s.id.equals(id)) return s;
        return SKINS.get(0);
    }

    /** Persistent Armory Shop unlock cost (credits saved across matches). */
    public static int getArmoryPrice(String weaponId) {
        if (weaponId == null) return 0;
        switch (weaponId) {
            case "AR_KESTREL":
            case "SMG_VIPER":
            case "PISTOL_SIDEARM": return 0;
            case "PISTOL_VIPER": return 220;
            case "SG_BREACHER": return 240;
            case "DMR_LANCE": return 320;
            case "SMG_NOVA": return 380;
            case "LMG_BASTION": return 420;
            case "SMG_WRAITH": return 440;
            case "AR_PHANTOM": return 480;
            case "SG_TYPHOON": return 490;
            case "AR_VALEN": return 520;
            case "SNIPER_SPECTRE": return 550;
            case "LMG_TITAN": return 580;
            case "SNIPER_VANGUARD": return 650;
            case "SNIPER_CHRONOS": return 750;
            default: return 300;
        }
    }

    /** In-match quick-buy cash price during active gameplay. */
    public static int getMatchPrice(String weaponId) {
        if (weaponId == null) return 300;
        switch (weaponId) {
            case "PISTOL_SIDEARM": return 100;
            case "PISTOL_VIPER": return 240;
            case "SMG_VIPER": return 250;
            case "SG_BREACHER": return 320;
            case "AR_KESTREL": return 350;
            case "SMG_NOVA": return 420;
            case "SMG_WRAITH": return 470;
            case "DMR_LANCE": return 480;
            case "SG_TYPHOON": return 540;
            case "AR_PHANTOM": return 560;
            case "AR_VALEN": return 590;
            case "LMG_BASTION": return 620;
            case "LMG_TITAN": return 680;
            case "SNIPER_SPECTRE": return 750;
            case "SNIPER_VANGUARD": return 850;
            case "SNIPER_CHRONOS": return 950;
            default: return 350;
        }
    }

    public static int getAttachmentMatchPrice(String attId) {
        if (attId == null) return 150;
        switch (attId) {
            case "OPTIC_REFLEX": return 120;
            case "GRIP_TACTICAL": return 140;
            case "BARREL_SUPPRESSOR": return 160;
            case "MAG_EXTENDED": return 180;
            case "OPTIC_HOLOSIGHT": return 200;
            default: return 150;
        }
    }

    public static int getEquipmentMatchPrice(String eqId) {
        if (eqId == null) return 180;
        switch (eqId) {
            case "MEDKIT_NANO": return 140;
            case "DECOY_ECHO": return 160;
            case "SCANNER_PULSE": return 180;
            case "SHIELD_AEGIS": return 220;
            default: return 180;
        }
    }
}
