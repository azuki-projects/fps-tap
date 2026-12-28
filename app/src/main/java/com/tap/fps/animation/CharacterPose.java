package com.tap.fps.animation;

public class CharacterPose {
    public float pelvisYOffset = 0f;
    public float torsoPitchDeg = 0f;
    public float torsoYawDeg = 0f;
    public float torsoRollDeg = 0f;
    public float headPitchDeg = 0f;
    public float headYawDeg = 0f;

    public float leftHipPitchDeg = 0f;
    public float rightHipPitchDeg = 0f;
    public float leftKneePitchDeg = 0f;
    public float rightKneePitchDeg = 0f;

    public float rightShoulderPitchDeg = -35f;
    public float leftShoulderPitchDeg = -30f;
    public float rightElbowDeg = -25f;
    public float leftElbowDeg = -35f;

    public float weaponRecoilZ = 0f;
    public float weaponPitchDeg = 0f;
    public float weaponRollDeg = 0f;
    public float weaponYawDeg = 0f;
    public float reloadMagOffsetX = 0f;
    public float reloadMagOffsetY = 0f;
    public float reloadMagOffsetZ = 0f;
    public float reloadMagRotDeg = 0f;
    public float reloadBoltPull = 0f;
    public boolean footstepTriggered = false;

    public void copyFrom(CharacterPose o) {
        pelvisYOffset = o.pelvisYOffset;
        torsoPitchDeg = o.torsoPitchDeg;
        torsoYawDeg = o.torsoYawDeg;
        torsoRollDeg = o.torsoRollDeg;
        headPitchDeg = o.headPitchDeg;
        headYawDeg = o.headYawDeg;
        leftHipPitchDeg = o.leftHipPitchDeg;
        rightHipPitchDeg = o.rightHipPitchDeg;
        leftKneePitchDeg = o.leftKneePitchDeg;
        rightKneePitchDeg = o.rightKneePitchDeg;
        rightShoulderPitchDeg = o.rightShoulderPitchDeg;
        leftShoulderPitchDeg = o.leftShoulderPitchDeg;
        rightElbowDeg = o.rightElbowDeg;
        leftElbowDeg = o.leftElbowDeg;
        weaponRecoilZ = o.weaponRecoilZ;
        weaponPitchDeg = o.weaponPitchDeg;
        weaponRollDeg = o.weaponRollDeg;
        weaponYawDeg = o.weaponYawDeg;
        reloadMagOffsetX = o.reloadMagOffsetX;
        reloadMagOffsetY = o.reloadMagOffsetY;
        reloadMagOffsetZ = o.reloadMagOffsetZ;
        reloadMagRotDeg = o.reloadMagRotDeg;
        reloadBoltPull = o.reloadBoltPull;
    }
}
