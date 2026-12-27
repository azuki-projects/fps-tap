package com.tap.fps.controls;

public class InputState {
    public float moveX = 0f; // -1 left .. +1 right
    public float moveY = 0f; // -1 back .. +1 forward
    public float lookDeltaX = 0f;
    public float lookDeltaY = 0f;
    public boolean fireHeld = false;
    public boolean fireJustPressed = false;
    public boolean scopeHold = false;
    public boolean fireReleaseShot = false;
    public boolean aimHeld = false;
    public boolean sprintHeld = false;
    public boolean crouchToggleReq = false;
    public boolean jumpReq = false;
    public boolean vaultReq = false;
    public boolean reloadReq = false;
    public boolean switchWeaponReq = false;
    public boolean equipReq = false;
    public boolean inspectReq = false;

    public synchronized void addLookDelta(float dx, float dy) {
        this.lookDeltaX += dx;
        this.lookDeltaY += dy;
    }

    public synchronized InputState consumeFrame() {
        InputState copy = new InputState();
        copy.moveX = this.moveX;
        copy.moveY = this.moveY;
        copy.lookDeltaX = this.lookDeltaX;
        copy.lookDeltaY = this.lookDeltaY;
        copy.fireHeld = this.fireHeld;
        copy.fireJustPressed = this.fireJustPressed;
        copy.scopeHold = this.scopeHold;
        copy.fireReleaseShot = this.fireReleaseShot;
        copy.aimHeld = this.aimHeld;
        copy.sprintHeld = this.sprintHeld;
        copy.crouchToggleReq = this.crouchToggleReq;
        copy.jumpReq = this.jumpReq;
        copy.vaultReq = this.vaultReq;
        copy.reloadReq = this.reloadReq;
        copy.switchWeaponReq = this.switchWeaponReq;
        copy.equipReq = this.equipReq;
        copy.inspectReq = this.inspectReq;

        this.lookDeltaX = 0f;
        this.lookDeltaY = 0f;
        this.fireJustPressed = false;
        this.fireReleaseShot = false;
        this.crouchToggleReq = false;
        this.jumpReq = false;
        this.vaultReq = false;
        this.reloadReq = false;
        this.switchWeaponReq = false;
        this.equipReq = false;
        this.inspectReq = false;
        return copy;
    }

    public synchronized void reset() {
        moveX = moveY = lookDeltaX = lookDeltaY = 0f;
        fireHeld = fireJustPressed = scopeHold = fireReleaseShot = aimHeld = sprintHeld = false;
        crouchToggleReq = jumpReq = vaultReq = reloadReq = switchWeaponReq = equipReq = inspectReq = false;
    }
}
