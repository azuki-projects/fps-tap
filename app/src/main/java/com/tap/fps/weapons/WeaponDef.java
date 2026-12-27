package com.tap.fps.weapons;

import com.tap.fps.audio.SoundEngine;

public class WeaponDef {
    public enum WeaponClass { ASSAULT, SMG, SHOTGUN, MARKSMAN, LMG, RAIL, SIDEARM }

    public final String id;
    public final String name;
    public final WeaponClass weaponClass;
    public final String role;
    public final boolean isSecondary;
    public final float damage;
    public final float headshotMult;
    public final float fireRatePerSec;
    public final boolean automatic;
    public final int pellets;
    public final float spreadDeg;
    public final float adsSpreadDeg;
    public final float recoilPitchDeg;
    public final float recoilYawDeg;
    public final int magSize;
    public final int reserveAmmo;
    public final float reloadTimeSec;
    public final float range;
    public final float moveSpeedMult;
    public final float adsZoomFov;
    public final float barrelLength;
    public final float bodyLength;
    public final float bodyHeight;
    public final SoundEngine.Sfx sfx;

    public WeaponDef(String id, String name, WeaponClass weaponClass, String role, boolean isSecondary,
                     float damage, float headshotMult, float fireRatePerSec, boolean automatic,
                     int pellets, float spreadDeg, float adsSpreadDeg, float recoilPitchDeg, float recoilYawDeg,
                     int magSize, int reserveAmmo, float reloadTimeSec, float range, float moveSpeedMult,
                     float adsZoomFov, float barrelLength, float bodyLength, float bodyHeight, SoundEngine.Sfx sfx) {
        this.id = id;
        this.name = name;
        this.weaponClass = weaponClass;
        this.role = role;
        this.isSecondary = isSecondary;
        this.damage = damage;
        this.headshotMult = headshotMult;
        this.fireRatePerSec = fireRatePerSec;
        this.automatic = automatic;
        this.pellets = pellets;
        this.spreadDeg = spreadDeg;
        this.adsSpreadDeg = adsSpreadDeg;
        this.recoilPitchDeg = recoilPitchDeg;
        this.recoilYawDeg = recoilYawDeg;
        this.magSize = magSize;
        this.reserveAmmo = reserveAmmo;
        this.reloadTimeSec = reloadTimeSec;
        this.range = range;
        this.moveSpeedMult = moveSpeedMult;
        this.adsZoomFov = adsZoomFov;
        this.barrelLength = barrelLength;
        this.bodyLength = bodyLength;
        this.bodyHeight = bodyHeight;
        this.sfx = sfx;
    }
}
