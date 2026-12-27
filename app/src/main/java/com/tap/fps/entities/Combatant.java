package com.tap.fps.entities;

import com.tap.fps.animation.AnimState;
import com.tap.fps.animation.CharacterPose;
import com.tap.fps.weapons.AttachmentDef;
import com.tap.fps.weapons.EquipmentDef;
import com.tap.fps.weapons.WeaponCatalog;
import com.tap.fps.weapons.WeaponDef;
import com.tap.fps.weapons.WeaponSkin;

public class Combatant {
    public int id;
    public String name;
    public boolean isLocalPlayer;
    public boolean isBot;
    public boolean isRemoteHuman;
    public int team; // 0=Alpha, 1=Bravo, or unique in FFA

    public String characterId = "VANGUARD";
    public String outfitSkinId = "STANDARD";
    public String primaryWeaponId = "AR_KESTREL";
    public String secondaryWeaponId = "PISTOL_SIDEARM";
    public String attachmentId = "OPTIC_REFLEX";
    public String weaponSkinId = "STANDARD_SLATE";
    public String equipmentId = "SHIELD_AEGIS";

    // Transform & motion
    public float x, y, z;
    public float vx, vy, vz;
    public float yawDeg = 0f;   // 0 faces +Z
    public float pitchDeg = 0f; // positive looks up
    public float moveSpeed = 0f;
    public boolean grounded = true;
    public boolean crouched = false;
    public boolean sprinting = false;
    public boolean aiming = false;
    public boolean vaulting = false;
    public float vaultTimer = 0f;
    public float vaultStartY = 0f;
    public float vaultTargetY = 0f;

    // Vitals
    public float health = 100f;
    public float maxHealth = 100f;
    public float armor = 50f;
    public float maxArmor = 50f;
    public float stamina = 100f;
    public float maxStamina = 100f;
    public boolean alive = true;
    public float respawnTimer = 0f;
    public float timeSinceDamage = 10f;
    public int lastAttackerId = -1;

    // Weapon state
    public int activeSlot = 0; // 0=primary, 1=secondary
    public int primaryMag = 30;
    public int primaryReserve = 150;
    public int secondaryMag = 14;
    public int secondaryReserve = 70;
    public float fireCooldown = 0f;
    public float reloadTimer = 0f;
    public boolean reloading = false;
    public float muzzleFlashTimer = 0f;
    public float recoilKick = 0f;
    public float spreadBloom = 0f;
    public float inspectTimer = 0f;

    // Equipment state
    public float equipmentCooldown = 0f;
    public float shieldBoostTimer = 0f;
    public float scannedTimer = 0f;

    // Match stats
    public int kills = 0;
    public int deaths = 0;
    public int assists = 0;
    public int objectives = 0;
    public int score = 0;
    public int shotsFired = 0;
    public int shotsHit = 0;

    // Animation
    public AnimState animState = AnimState.IDLE;
    public float animTime = 0f;
    public float stridePhase = 0f;
    public float hitReactTimer = 0f;
    public float hitFlashTimer = 0f;
    public float landDip = 0f;
    public final CharacterPose pose = new CharacterPose();

    public Combatant(int id, String name, int team, boolean isLocal, boolean isBot) {
        this.id = id;
        this.name = name;
        this.team = team;
        this.isLocalPlayer = isLocal;
        this.isBot = isBot;
    }

    public WeaponDef getActiveWeapon() {
        return WeaponCatalog.findWeapon(activeSlot == 0 ? primaryWeaponId : secondaryWeaponId);
    }

    public AttachmentDef getAttachment() {
        return WeaponCatalog.findAttachment(attachmentId);
    }

    public EquipmentDef getEquipment() {
        return WeaponCatalog.findEquipment(equipmentId);
    }

    public WeaponSkin getWeaponSkin() {
        return WeaponCatalog.findSkin(weaponSkinId);
    }

    public CharacterDef getCharacterDef() {
        return CharacterDef.find(characterId);
    }

    public OutfitSkin getOutfitSkin() {
        return OutfitSkin.find(outfitSkinId);
    }

    public int getActiveMag() {
        return activeSlot == 0 ? primaryMag : secondaryMag;
    }

    public void setActiveMag(int value) {
        if (activeSlot == 0) primaryMag = value; else secondaryMag = value;
    }

    public int getActiveReserve() {
        return activeSlot == 0 ? primaryReserve : secondaryReserve;
    }

    public void setActiveReserve(int value) {
        if (activeSlot == 0) primaryReserve = value; else secondaryReserve = value;
    }

    public int getEffectiveMagSize() {
        WeaponDef w = getActiveWeapon();
        int bonus = activeSlot == 0 ? getAttachment().magBonus : 0;
        return w.magSize + bonus;
    }

    public void resetForSpawn(float sx, float sy, float sz, float syaw) {
        this.x = sx;
        this.y = sy;
        this.z = sz;
        this.vx = this.vy = this.vz = 0f;
        this.yawDeg = syaw;
        this.pitchDeg = 0f;
        this.grounded = true;
        this.crouched = false;
        this.sprinting = false;
        this.aiming = false;
        this.vaulting = false;
        this.alive = true;
        this.respawnTimer = 0f;

        CharacterDef cd = getCharacterDef();
        this.maxHealth = 100f;
        this.health = maxHealth;
        this.maxArmor = Math.max(25f, 50f + cd.armorBonus);
        this.armor = maxArmor;
        this.stamina = maxStamina;

        WeaponDef pw = WeaponCatalog.findWeapon(primaryWeaponId);
        WeaponDef sw = WeaponCatalog.findWeapon(secondaryWeaponId);
        this.primaryMag = pw.magSize + getAttachment().magBonus;
        this.primaryReserve = pw.reserveAmmo;
        this.secondaryMag = sw.magSize;
        this.secondaryReserve = sw.reserveAmmo;
        this.activeSlot = 0;
        this.reloading = false;
        this.reloadTimer = 0f;
        this.fireCooldown = 0f;
        this.muzzleFlashTimer = 0f;
        this.recoilKick = 0f;
        this.spreadBloom = 0f;
        this.hitReactTimer = 0f;
        this.hitFlashTimer = 0f;
        this.shieldBoostTimer = 0f;
        this.scannedTimer = 0f;
        this.timeSinceDamage = 10f;
        this.lastAttackerId = -1;
        this.animState = AnimState.IDLE;
    }

    public float getEyeHeight() {
        return crouched ? 1.15f : 1.62f;
    }

    public float getBodyHeight() {
        return crouched ? 1.32f : 1.82f;
    }

    public float getRadius() {
        return 0.40f;
    }
}
