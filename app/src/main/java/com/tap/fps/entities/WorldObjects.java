package com.tap.fps.entities;

public final class WorldObjects {
    private WorldObjects() {}

    public static class Tracer {
        public boolean active;
        public float x0, y0, z0;
        public float x1, y1, z1;
        public float r, g, b;
        public float life, maxLife;
    }

    public static class Particle {
        public boolean active;
        public float x, y, z;
        public float vx, vy, vz;
        public float r, g, b, a;
        public float size;
        public float life, maxLife;
        public float gravity;
    }

    public static class ShieldBarrier {
        public boolean active;
        public int team;
        public int ownerId;
        public float x, y, z;
        public float yawDeg;
        public float health;
        public float life;
    }

    public static class DecoyEntity {
        public boolean active;
        public int team;
        public int ownerId;
        public float x, y, z;
        public float life;
        public float pingTimer;
    }

    public static class TrainingTarget {
        public int id;
        public float baseX, baseY, baseZ;
        public float x, y, z;
        public float moveAmp;
        public float moveSpeed;
        public float phase;
        public boolean standing = true;
        public float downTimer = 0f;
    }

    public static class ObjectivePoint {
        public final String label;
        public final float x, y, z;
        public final float radius;
        public int ownerTeam = -1; // -1 neutral, 0 alpha, 1 bravo
        public float progress = 0f; // -1 bravo .. 0 neutral .. +1 alpha
        public boolean contested = false;
        public boolean active = true;

        public ObjectivePoint(String label, float x, float y, float z, float radius) {
            this.label = label;
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
        }
    }

    public static class EscortPayload {
        public boolean enabled = false;
        public float x, y, z;
        public float yawDeg = 0f;
        public float routeProgress = 0f; // 0..1
        public int waypointIndex = 0;
        public boolean contested = false;
        public boolean moving = false;
        public float[][] waypoints;
    }

    public static class KillFeedEntry {
        public final String killer;
        public final String victim;
        public final String weapon;
        public final boolean headshot;
        public final int killerTeam;
        public float age;

        public KillFeedEntry(String killer, String victim, String weapon, boolean headshot, int killerTeam) {
            this.killer = killer;
            this.victim = victim;
            this.weapon = weapon;
            this.headshot = headshot;
            this.killerTeam = killerTeam;
            this.age = 0f;
        }
    }

    public static class DamageNumber {
        public boolean active;
        public float worldX, worldY, worldZ;
        public int amount;
        public boolean headshot;
        public float life;
    }
}
