package com.tap.fps.engine;

import com.tap.fps.entities.Combatant;
import com.tap.fps.maps.MapData;
import com.tap.fps.save.GameSettings;

public class ThirdPersonCamera {
    public float posX, posY, posZ;
    public float targetX, targetY, targetZ;
    public float fovDeg = 68f;
    private float currentFov = 68f;
    private float shakeTimer = 0f;
    private float shakeIntensity = 0f;
    private float currentDist = 3.8f;
    private float orbitAngle = 0f;
    private float currentEyeY = 1.62f;

    public void addShake(float amount) {
        shakeIntensity = Math.min(1f, Math.max(shakeIntensity, amount));
        shakeTimer = Math.max(shakeTimer, 0.14f);
    }

    public void updateMenuShowcase(Combatant hero, float dt) {
        orbitAngle += dt * 16f;
        double rad = Math.toRadians(hero.yawDeg + 20f + Math.sin(Math.toRadians(orbitAngle)) * 22f);
        float dist = 3.6f;
        posX = hero.x + (float) Math.sin(rad) * dist;
        posY = hero.y + 1.55f;
        posZ = hero.z + (float) Math.cos(rad) * dist;
        targetX = hero.x + (float) Math.cos(rad) * 0.55f;
        targetY = hero.y + 1.15f;
        targetZ = hero.z - (float) Math.sin(rad) * 0.55f;
        currentFov = 50f;
        fovDeg = 50f;
    }

    public void updateGameplay(Combatant p, MapData map, GameSettings settings, float dt) {
        boolean fpp = settings == null || settings.firstPersonMode;
        boolean isSniper = p.getActiveWeapon().weaponClass == com.tap.fps.weapons.WeaponDef.WeaponClass.RAIL;
        float aimFov = p.getActiveWeapon().adsZoomFov - (p.activeSlot == 0 ? p.getAttachment().adsZoomBonus : 0f);
        aimFov = Math.max(isSniper ? 14f : 22f, Math.min(58f, aimFov));
        float baseFov = settings != null
                ? (fpp ? settings.baseFov : Math.max(52f, settings.baseFov - 6f))
                : (fpp ? 70f : 64f);
        float desiredFov = p.aiming ? aimFov : (p.sprinting ? Math.min(105f, baseFov + 8f) : baseFov);
        float zoomSpeed = (isSniper && p.aiming) ? 18f : 14f;
        currentFov += (desiredFov - currentFov) * Math.min(1f, dt * zoomSpeed);
        fovDeg = currentFov;

        double yawRad = Math.toRadians(p.yawDeg);
        double pitchRad = Math.toRadians(p.pitchDeg);
        float fwdX = (float) (Math.sin(yawRad) * Math.cos(pitchRad));
        float fwdY = (float) Math.sin(pitchRad);
        float fwdZ = (float) (Math.cos(yawRad) * Math.cos(pitchRad));

        float rightX = (float) Math.cos(yawRad);
        float rightZ = (float) -Math.sin(yawRad);

        float targetEyeY = p.y + p.getEyeHeight() - p.landDip * 0.14f;
        currentEyeY += (targetEyeY - currentEyeY) * Math.min(1f, dt * 18f);

        if (fpp || (p.aiming && settings.firstPersonAds)) {
            float bobY = 0f;
            boolean bobOn = settings == null || settings.viewBobEnabled;
            if (bobOn && p.grounded && p.moveSpeed > 0.5f && !(isSniper && p.aiming)) {
                bobY = (float) Math.sin(p.stridePhase * 2.0f) * (p.sprinting ? 0.045f : (p.aiming ? 0.008f : 0.025f));
            }
            posX = p.x;
            posY = currentEyeY + bobY;
            posZ = p.z;
            targetX = posX + fwdX * 32f;
            targetY = posY + fwdY * 32f;
            targetZ = posZ + fwdZ * 32f;
        } else {
            float desiredDist = p.aiming ? 1.85f : 3.85f;
            float shoulderOffset = p.aiming ? 0.62f : 0.72f;
            float anchorX = p.x + rightX * shoulderOffset;
            float anchorY = currentEyeY + (p.aiming ? 0.08f : 0.28f);
            float anchorZ = p.z + rightZ * shoulderOffset;

            float backX = -fwdX;
            float backY = -fwdY + 0.12f;
            float backZ = -fwdZ;
            float bl = (float) Math.sqrt(backX * backX + backY * backY + backZ * backZ);
            backX /= bl; backY /= bl; backZ /= bl;

            float hitDist = map.raycast(anchorX, anchorY, anchorZ, backX, backY, backZ, desiredDist);
            float safeDist = Math.max(0.55f, hitDist - 0.28f);
            currentDist += (safeDist - currentDist) * Math.min(1f, dt * (safeDist < currentDist ? 24f : 10f));

            posX = anchorX + backX * currentDist;
            posY = Math.max(0.45f, anchorY + backY * currentDist);
            posZ = anchorZ + backZ * currentDist;

            targetX = anchorX + fwdX * 36f;
            targetY = anchorY + fwdY * 36f;
            targetZ = anchorZ + fwdZ * 36f;
        }

        if (shakeTimer > 0f) {
            shakeTimer -= dt;
            float s = shakeIntensity * (settings != null ? settings.screenShake : 0.5f) * 0.09f * (shakeTimer / 0.14f);
            posX += ((float) Math.random() * 2f - 1f) * s;
            posY += ((float) Math.random() * 2f - 1f) * s;
            if (shakeTimer <= 0f) shakeIntensity = 0f;
        }
    }
}
