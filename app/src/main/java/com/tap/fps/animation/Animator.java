package com.tap.fps.animation;

import com.tap.fps.entities.Combatant;

public final class Animator {
    private static final CharacterPose TARGET = new CharacterPose();

    private Animator() {}

    public static void update(Combatant c, float dt, boolean matchEnded, boolean isWinner) {
        c.animTime += dt;
        c.pose.footstepTriggered = false;

        if (!c.alive) {
            c.animState = AnimState.DEFEAT;
        } else if (matchEnded) {
            c.animState = isWinner ? AnimState.VICTORY : AnimState.DEFEAT;
        } else if (c.vaulting) {
            c.animState = AnimState.VAULT;
        } else if (!c.grounded) {
            c.animState = AnimState.JUMP;
        } else if (c.hitReactTimer > 0.08f) {
            c.animState = AnimState.HIT_REACT;
        } else if (c.reloading) {
            c.animState = AnimState.RELOAD;
        } else if (c.inspectTimer > 0f) {
            c.animState = AnimState.INSPECT;
        } else if (c.muzzleFlashTimer > 0f) {
            c.animState = AnimState.FIRE;
        } else if (c.crouched) {
            c.animState = c.moveSpeed > 0.45f ? AnimState.CROUCH_WALK : AnimState.CROUCH_IDLE;
        } else if (c.sprinting && c.moveSpeed > 2.2f) {
            c.animState = AnimState.SPRINT;
        } else if (c.aiming) {
            c.animState = AnimState.AIM;
        } else if (c.moveSpeed > 3.6f) {
            c.animState = AnimState.RUN;
        } else if (c.moveSpeed > 0.35f) {
            c.animState = AnimState.WALK;
        } else {
            c.animState = AnimState.IDLE;
        }

        // Velocity-matched stride cycle prevents foot sliding
        float prevPhase = c.stridePhase;
        if (c.grounded && c.moveSpeed > 0.3f) {
            float cycleSpeed = c.moveSpeed * (c.crouched ? 1.85f : 1.55f);
            c.stridePhase = (c.stridePhase + dt * cycleSpeed) % ((float) (Math.PI * 2.0));
            if (crossedPi(prevPhase, c.stridePhase)) {
                c.pose.footstepTriggered = true;
            }
        } else {
            c.stridePhase *= Math.max(0f, 1f - dt * 6f);
        }

        if (c.landDip > 0f) {
            c.landDip = Math.max(0f, c.landDip - dt * 4.5f);
        }

        buildTargetPose(c, TARGET);
        float blend = 1f - (float) Math.exp(-dt * 12.5f);
        CharacterPose p = c.pose;
        p.pelvisYOffset = lerp(p.pelvisYOffset, TARGET.pelvisYOffset, blend);
        p.torsoPitchDeg = lerp(p.torsoPitchDeg, TARGET.torsoPitchDeg, blend);
        p.torsoYawDeg = lerp(p.torsoYawDeg, TARGET.torsoYawDeg, blend);
        p.torsoRollDeg = lerp(p.torsoRollDeg, TARGET.torsoRollDeg, blend);
        p.headPitchDeg = lerp(p.headPitchDeg, TARGET.headPitchDeg, blend);
        p.headYawDeg = lerp(p.headYawDeg, TARGET.headYawDeg, blend);
        p.leftHipPitchDeg = lerp(p.leftHipPitchDeg, TARGET.leftHipPitchDeg, blend);
        p.rightHipPitchDeg = lerp(p.rightHipPitchDeg, TARGET.rightHipPitchDeg, blend);
        p.leftKneePitchDeg = lerp(p.leftKneePitchDeg, TARGET.leftKneePitchDeg, blend);
        p.rightKneePitchDeg = lerp(p.rightKneePitchDeg, TARGET.rightKneePitchDeg, blend);
        p.rightShoulderPitchDeg = lerp(p.rightShoulderPitchDeg, TARGET.rightShoulderPitchDeg, blend);
        p.leftShoulderPitchDeg = lerp(p.leftShoulderPitchDeg, TARGET.leftShoulderPitchDeg, blend);
        p.rightElbowDeg = lerp(p.rightElbowDeg, TARGET.rightElbowDeg, blend);
        p.leftElbowDeg = lerp(p.leftElbowDeg, TARGET.leftElbowDeg, blend);
        p.weaponRecoilZ = lerp(p.weaponRecoilZ, TARGET.weaponRecoilZ, Math.min(1f, dt * 24f));
        p.weaponPitchDeg = lerp(p.weaponPitchDeg, TARGET.weaponPitchDeg, Math.min(1f, dt * 18f));
        p.weaponRollDeg = lerp(p.weaponRollDeg, TARGET.weaponRollDeg, blend);
        p.reloadMagOffsetY = lerp(p.reloadMagOffsetY, TARGET.reloadMagOffsetY, blend);
    }

    private static void buildTargetPose(Combatant c, CharacterPose t) {
        float breath = (float) Math.sin(c.animTime * 2.1f);
        float s = (float) Math.sin(c.stridePhase);
        float c2 = (float) Math.abs(Math.sin(c.stridePhase));

        t.pelvisYOffset = breath * 0.012f - c.landDip * 0.14f;
        t.torsoPitchDeg = Math.max(-20f, Math.min(20f, -c.pitchDeg * 0.25f));
        t.torsoYawDeg = 0f;
        t.torsoRollDeg = 0f;
        t.headPitchDeg = Math.max(-38f, Math.min(38f, -c.pitchDeg * 0.72f));
        t.headYawDeg = 0f;

        t.leftHipPitchDeg = 0f;
        t.rightHipPitchDeg = 0f;
        t.leftKneePitchDeg = 0f;
        t.rightKneePitchDeg = 0f;

        t.rightShoulderPitchDeg = -62f - c.pitchDeg * 0.55f;
        t.leftShoulderPitchDeg = -58f - c.pitchDeg * 0.55f;
        t.rightElbowDeg = -28f;
        t.leftElbowDeg = -46f;
        t.weaponRecoilZ = -c.recoilKick * 0.055f;
        t.weaponPitchDeg = -c.recoilKick * 4.5f;
        t.weaponRollDeg = 0f;
        t.reloadMagOffsetY = 0f;

        if (c.crouched) {
            t.pelvisYOffset -= 0.34f;
            t.torsoPitchDeg += 12f;
            t.leftHipPitchDeg = -42f;
            t.rightHipPitchDeg = -38f;
            t.leftKneePitchDeg = 68f;
            t.rightKneePitchDeg = 64f;
        }

        if (c.moveSpeed > 0.35f && c.grounded) {
            float amp = Math.min(1f, c.moveSpeed / 5.5f);
            float legSwing = (c.sprinting ? 44f : (c.crouched ? 24f : 34f)) * amp;
            t.leftHipPitchDeg += s * legSwing;
            t.rightHipPitchDeg -= s * legSwing;
            t.leftKneePitchDeg += Math.max(0f, -s) * 34f * amp;
            t.rightKneePitchDeg += Math.max(0f, s) * 34f * amp;
            t.pelvisYOffset += (c2 - 0.5f) * 0.075f * amp;
            t.torsoYawDeg += s * 6f * amp;
        }

        switch (c.animState) {
            case SPRINT:
                t.torsoPitchDeg += 14f;
                t.rightShoulderPitchDeg = -35f + s * 22f;
                t.leftShoulderPitchDeg = -48f - s * 18f;
                t.weaponRollDeg = 22f;
                break;
            case AIM:
            case FIRE:
                t.rightShoulderPitchDeg = -84f - c.pitchDeg * 0.72f;
                t.leftShoulderPitchDeg = -78f - c.pitchDeg * 0.72f;
                t.rightElbowDeg = -14f;
                t.leftElbowDeg = -28f;
                t.torsoYawDeg = -8f;
                break;
            case JUMP:
                t.leftHipPitchDeg = -24f;
                t.rightHipPitchDeg = 18f;
                t.leftKneePitchDeg = 42f;
                t.rightKneePitchDeg = 22f;
                break;
            case VAULT:
                t.torsoPitchDeg = 28f;
                t.leftHipPitchDeg = -65f;
                t.rightHipPitchDeg = -32f;
                t.leftKneePitchDeg = 76f;
                t.rightKneePitchDeg = 55f;
                t.leftShoulderPitchDeg = -110f;
                t.rightShoulderPitchDeg = -52f;
                break;
            case RELOAD:
                float progress = 1f - Math.max(0f, c.reloadTimer / Math.max(0.2f, c.getActiveWeapon().reloadTimeSec));
                float dip = (float) Math.sin(progress * Math.PI);
                t.weaponRollDeg = 28f * dip;
                t.weaponPitchDeg = 18f * dip;
                t.leftShoulderPitchDeg = -40f + 26f * dip;
                t.reloadMagOffsetY = -0.22f * dip;
                break;
            case HIT_REACT:
                t.torsoPitchDeg -= 14f;
                t.headPitchDeg -= 16f;
                t.torsoRollDeg = 9f;
                break;
            case INSPECT:
                t.weaponRollDeg = -35f * (float) Math.sin(c.inspectTimer * 3.1f);
                t.weaponPitchDeg = -16f;
                t.rightShoulderPitchDeg = -72f;
                t.leftShoulderPitchDeg = -66f;
                break;
            case VICTORY:
                t.rightShoulderPitchDeg = -135f + (float) Math.sin(c.animTime * 4f) * 8f;
                t.leftShoulderPitchDeg = -45f;
                t.headPitchDeg = -8f;
                break;
            case DEFEAT:
                t.torsoPitchDeg = 22f;
                t.headPitchDeg = 26f;
                t.rightShoulderPitchDeg = -20f;
                t.leftShoulderPitchDeg = -20f;
                if (!c.alive) {
                    t.pelvisYOffset = -0.78f;
                    t.torsoPitchDeg = 82f;
                }
                break;
            default:
                break;
        }
    }

    private static boolean crossedPi(float prev, float curr) {
        return (prev < Math.PI && curr >= Math.PI) || (curr < prev);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
