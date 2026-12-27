package com.tap.fps.network;

import com.tap.fps.entities.Combatant;
import java.util.HashMap;
import java.util.Map;

public class RemoteInterpolator {
    private static class Sample {
        float x, y, z, yaw, pitch;
        float hp, armor;
        boolean alive, crouched;
        long timeMs;
    }

    private final Map<Integer, Sample> latest = new HashMap<>();

    public synchronized void pushState(int id, float x, float y, float z, float yaw, float pitch,
                                       float hp, float armor, boolean alive, boolean crouched) {
        Sample s = latest.get(id);
        if (s == null) {
            s = new Sample();
            latest.put(id, s);
        }
        s.x = x; s.y = y; s.z = z;
        s.yaw = yaw; s.pitch = pitch;
        s.hp = hp; s.armor = armor;
        s.alive = alive; s.crouched = crouched;
        s.timeMs = System.currentTimeMillis();
    }

    public synchronized void applySmooth(Combatant c, float dt) {
        Sample s = latest.get(c.id);
        if (s == null) return;
        float blend = Math.min(1f, dt * 13f);
        float dx = s.x - c.x, dz = s.z - c.z;
        if (dx * dx + dz * dz > 36f) {
            c.x = s.x; c.y = s.y; c.z = s.z;
        } else {
            c.x += dx * blend;
            c.y += (s.y - c.y) * blend;
            c.z += dz * blend;
        }
        float yawDiff = ((s.yaw - c.yawDeg) + 540f) % 360f - 180f;
        c.yawDeg += yawDiff * blend;
        c.pitchDeg += (s.pitch - c.pitchDeg) * blend;
        c.moveSpeed = (float) Math.sqrt(dx * dx + dz * dz) * 8f;
        c.health = s.hp;
        c.armor = s.armor;
        c.alive = s.alive;
        c.crouched = s.crouched;
    }

    public synchronized void clear() {
        latest.clear();
    }
}
