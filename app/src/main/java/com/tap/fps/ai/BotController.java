package com.tap.fps.ai;

import com.tap.fps.controls.InputState;
import com.tap.fps.entities.Combatant;
import com.tap.fps.entities.WorldObjects;
import com.tap.fps.maps.MapData;
import java.util.List;
import java.util.Random;

public class BotController {
    public enum SquadCommand { ATTACK, FOLLOW, HOLD, REGROUP }

    private final Random rnd;
    private float repathTimer = 0f;
    private List<float[]> path;
    private int pathIdx = 0;

    private float reactionTimer = 0f;
    private int lastTargetId = -1;
    private float lastKnownX, lastKnownZ;
    private float lastKnownTimer = 0f;

    private float strafeSign = 1f;
    private float strafeTimer = 1.1f;
    private float crouchTimer = 0f;
    private float burstTimer = 0f;
    private boolean firingBurst = true;

    // Stuck detection
    private float stuckCheckTimer = 0.55f;
    private float lastCheckX = Float.NaN;
    private float lastCheckZ = Float.NaN;
    private float unstuckTimer = 0f;
    private float unstuckStrafe = 1f;

    public BotController(long seed) {
        this.rnd = new Random(seed);
    }

    public InputState think(Combatant bot, List<Combatant> all, MapData map,
                            List<WorldObjects.ObjectivePoint> objectives,
                            WorldObjects.EscortPayload payload,
                            BotDifficulty diff, SquadCommand squadCmd, Combatant playerLeader,
                            boolean isFfa, float dt) {
        InputState input = new InputState();
        if (!bot.alive) return input;

        repathTimer -= dt;
        strafeTimer -= dt;
        burstTimer -= dt;
        crouchTimer -= dt;
        lastKnownTimer = Math.max(0f, lastKnownTimer - dt);
        unstuckTimer = Math.max(0f, unstuckTimer - dt);

        if (strafeTimer <= 0f) {
            strafeSign = rnd.nextBoolean() ? 1f : -1f;
            strafeTimer = 0.65f + rnd.nextFloat() * 0.95f;
        }
        if (burstTimer <= 0f) {
            firingBurst = !firingBurst || rnd.nextFloat() < Math.max(0.65f, diff.burstEfficiency);
            burstTimer = firingBurst ? (0.45f + rnd.nextFloat() * 0.65f) : (0.14f + rnd.nextFloat() * 0.20f);
        }

        // Periodic stuck detection when navigating
        stuckCheckTimer -= dt;
        if (stuckCheckTimer <= 0f) {
            stuckCheckTimer = 0.55f;
            if (!Float.isNaN(lastCheckX)) {
                float moved = (float) Math.hypot(bot.x - lastCheckX, bot.z - lastCheckZ);
                if (moved < 0.35f && !bot.reloading) {
                    unstuckTimer = 0.65f;
                    unstuckStrafe = rnd.nextBoolean() ? 1f : -1f;
                    input.jumpReq = true;
                    input.vaultReq = true;
                    path = null;
                    repathTimer = 0f;
                }
            }
            lastCheckX = bot.x;
            lastCheckZ = bot.z;
        }

        // Always reload if empty
        int magMax = Math.max(1, bot.getEffectiveMagSize());
        if (bot.getActiveMag() == 0 && !bot.reloading) {
            input.reloadReq = true;
        }

        // 1. Find best visible enemy (honest LOS check, slight preference for low-HP & close threats)
        Combatant target = null;
        float bestScore = Float.MAX_VALUE;
        float bestDist = 60f;
        for (int i = 0; i < all.size(); i++) {
            Combatant other = all.get(i);
            if (!other.alive || other.id == bot.id) continue;
            if (!isFfa && other.team == bot.team) continue;

            float dx = other.x - bot.x;
            float dy = (other.y + 1.25f) - (bot.y + bot.getEyeHeight());
            float dz = other.z - bot.z;
            float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d >= 58f) continue;

            boolean canSee = map.hasLineOfSight(bot.x, bot.y + bot.getEyeHeight(), bot.z,
                    other.x, other.y + 1.25f, other.z);
            if (canSee || (other.scannedTimer > 0f && d < 32f)) {
                // Prefer closer and wounded enemies
                float priority = d * (0.65f + 0.35f * (other.health / Math.max(1f, other.maxHealth)));
                if (other.id == bot.lastAttackerId && bot.timeSinceDamage < 2.5f) {
                    priority *= 0.72f;
                }
                if (priority < bestScore) {
                    bestScore = priority;
                    bestDist = d;
                    target = other;
                }
            }
        }

        if (target != null) {
            lastKnownX = target.x;
            lastKnownZ = target.z;
            lastKnownTimer = 4.0f;

            if (target.id != lastTargetId) {
                lastTargetId = target.id;
                reactionTimer = diff.reactionDelaySec * 0.65f;
            } else {
                reactionTimer = Math.max(0f, reactionTimer - dt);
            }

            // Slight velocity lead for smarter tracking on moving players
            float leadScale = (bestDist / 72f) * (0.35f + diff.ordinal() * 0.22f);
            float aimX = target.x + target.vx * leadScale;
            float aimY = target.y + (target.crouched ? 1.05f : 1.38f);
            float aimZ = target.z + target.vz * leadScale;

            float dx = aimX - bot.x;
            float dy = aimY - (bot.y + bot.getEyeHeight());
            float dz = aimZ - bot.z;
            float hDist = (float) Math.sqrt(dx * dx + dz * dz);

            float desiredYaw = (float) Math.toDegrees(Math.atan2(dx, dz));
            float desiredPitch = (float) Math.toDegrees(Math.atan2(dy, Math.max(0.1f, hDist)));

            float yawDiff = angleDelta(bot.yawDeg, desiredYaw);
            float pitchDiff = desiredPitch - bot.pitchDeg;
            float turnRate = Math.min(1f, dt * (7.5f + diff.ordinal() * 2.5f));
            float errJitter = diff.aimErrorDeg * 0.14f;

            // IMPORTANT: GameSimulation subtracts lookDeltaX/Y from yawDeg/pitchDeg, so negate deltas to turn TOWARD target!
            input.lookDeltaX = -(yawDiff * turnRate) + (rnd.nextFloat() * 2f - 1f) * errJitter;
            input.lookDeltaY = -(pitchDiff * turnRate) + (rnd.nextFloat() * 2f - 1f) * errJitter * 0.65f;

            // Tactical movement during combat
            boolean lowHp = bot.health < 42f;
            input.aimHeld = !lowHp && bestDist > 11f;
            if (lowHp && rnd.nextFloat() < diff.coverChance) {
                input.moveY = -0.82f;
                input.moveX = strafeSign * 0.95f;
                input.sprintHeld = bestDist > 16f;
            } else {
                input.moveX = strafeSign * (bestDist < 10f ? 0.95f : 0.78f);
                input.moveY = bestDist > 20f ? 0.62f : (bestDist < 6.5f ? -0.58f : 0.12f);
            }

            // Occasional crouch-peek at medium/long range
            if (bestDist > 15f && crouchTimer <= 0f && rnd.nextFloat() < 0.015f) {
                input.crouchToggleReq = true;
                crouchTimer = 1.8f;
            } else if (bot.crouched && bestDist < 10f) {
                input.crouchToggleReq = true;
            }

            // Unstick if pinned against wall while fighting
            if (unstuckTimer > 0f) {
                input.moveX = unstuckStrafe;
                input.moveY = -0.4f;
            }

            // Fire when aligned on target
            float fireCone = 13f + diff.aimErrorDeg * 0.9f;
            boolean aligned = Math.abs(yawDiff) < fireCone && Math.abs(pitchDiff) < 16f;
            if (reactionTimer <= 0f && aligned && (firingBurst || bestDist < 9f)) {
                input.fireHeld = true;
                input.fireJustPressed = true;
            }

            // Use tactical equipment smartly in combat
            if (bot.equipmentCooldown <= 0f) {
                String eqId = bot.getEquipment().id;
                if ((lowHp && "MEDKIT_NANO".equals(eqId))
                        || ((lowHp || bot.armor < 20f) && "SHIELD_AEGIS".equals(eqId))
                        || "DECOY_ECHO".equals(eqId)) {
                    input.equipReq = true;
                }
            }
            return input;
        } else {
            lastTargetId = -1;
            // Opportunistic reload when out of combat
            if (bot.getActiveMag() < magMax * 0.45f && !bot.reloading && bot.getActiveReserve() > 0) {
                input.reloadReq = true;
            }
            if (bot.crouched) {
                input.crouchToggleReq = true;
            }
            // If hurt from behind/flank with no target in front, turn toward attacker immediately!
            if (bot.timeSinceDamage < 2.2f && bot.lastAttackerId >= 0) {
                for (Combatant o : all) {
                    if (o.id == bot.lastAttackerId && o.alive) {
                        lastKnownX = o.x;
                        lastKnownZ = o.z;
                        lastKnownTimer = 3.5f;
                        float dx = o.x - bot.x;
                        float dz = o.z - bot.z;
                        float desiredYaw = (float) Math.toDegrees(Math.atan2(dx, dz));
                        float yawDiff = angleDelta(bot.yawDeg, desiredYaw);
                        input.lookDeltaX = -(yawDiff * Math.min(1f, dt * 9f));
                        input.moveX = strafeSign * 0.8f;
                        break;
                    }
                }
            }
            // Use recon scanner proactively when hunting
            if (bot.equipmentCooldown <= 0f && "SCANNER_PULSE".equals(bot.getEquipment().id) && lastKnownTimer <= 0f) {
                input.equipReq = true;
            }
        }

        // 2. Strategic navigation goal
        float gx = 0f, gz = 0f;
        boolean hasGoal = false;

        if (lastKnownTimer > 0f) {
            // Advance toward last seen enemy spot!
            gx = lastKnownX;
            gz = lastKnownZ;
            hasGoal = true;
        }

        if (!hasGoal && playerLeader != null && playerLeader.team == bot.team && !isFfa && playerLeader.alive
                && (squadCmd == SquadCommand.FOLLOW || squadCmd == SquadCommand.REGROUP)) {
            gx = playerLeader.x + (bot.id % 2 == 0 ? 3.5f : -3.5f);
            gz = playerLeader.z - 2.5f;
            hasGoal = true;
        } else if (!hasGoal && squadCmd == SquadCommand.HOLD && bot.team == 0 && !isFfa) {
            return input;
        }

        if (!hasGoal && payload != null && payload.enabled) {
            gx = payload.x + (rnd.nextFloat() * 4f - 2f);
            gz = payload.z + (rnd.nextFloat() * 4f - 2f);
            hasGoal = true;
        } else if (!hasGoal && objectives != null && !objectives.isEmpty()) {
            WorldObjects.ObjectivePoint chosen = objectives.get(Math.abs(bot.id) % objectives.size());
            for (WorldObjects.ObjectivePoint op : objectives) {
                if (op.active && op.ownerTeam != bot.team) {
                    chosen = op;
                    break;
                }
            }
            gx = chosen.x;
            gz = chosen.z;
            hasGoal = true;
        }

        if (!hasGoal) {
            // Roam toward nearest enemy area so bots always stay active in combat
            Combatant nearestEnemy = null;
            float minD = Float.MAX_VALUE;
            for (Combatant o : all) {
                if (!o.alive || o.id == bot.id || (!isFfa && o.team == bot.team)) continue;
                float d = (float) Math.hypot(o.x - bot.x, o.z - bot.z);
                if (d < minD) { minD = d; nearestEnemy = o; }
            }
            if (nearestEnemy != null) {
                gx = nearestEnemy.x + (rnd.nextFloat() * 8f - 4f);
                gz = nearestEnemy.z + (rnd.nextFloat() * 8f - 4f);
            } else {
                gx = (rnd.nextFloat() * 2f - 1f) * (map.halfExtentX - 10f);
                gz = (rnd.nextFloat() * 2f - 1f) * (map.halfExtentZ - 10f);
            }
        }

        if (repathTimer <= 0f || path == null || pathIdx >= path.size()) {
            path = NavGraph.findPath(map, bot.x, bot.z, gx, gz);
            pathIdx = 0;
            repathTimer = 1.6f + rnd.nextFloat() * 1.1f;
        }

        if (path != null && pathIdx < path.size()) {
            float[] wp = path.get(pathIdx);
            float dx = wp[0] - bot.x;
            float dz = wp[1] - bot.z;
            float d = (float) Math.sqrt(dx * dx + dz * dz);
            if (d < 2.3f && pathIdx < path.size() - 1) {
                pathIdx++;
                wp = path.get(pathIdx);
                dx = wp[0] - bot.x;
                dz = wp[1] - bot.z;
            }
            float desiredYaw = (float) Math.toDegrees(Math.atan2(dx, dz));
            float yawDiff = angleDelta(bot.yawDeg, desiredYaw);
            // Fix inverted yaw/pitch turn sign!
            input.lookDeltaX = -(yawDiff * Math.min(1f, dt * 7.0f));
            input.lookDeltaY = -(-bot.pitchDeg * Math.min(1f, dt * 5.0f));
            if (unstuckTimer > 0f) {
                input.moveX = unstuckStrafe;
                input.moveY = 0.35f;
            } else {
                input.moveY = Math.abs(yawDiff) < 75f ? 0.94f : 0.35f;
                input.sprintHeld = d > 11f && Math.abs(yawDiff) < 35f;
            }
        }

        return input;
    }

    private static float angleDelta(float from, float to) {
        float d = (to - from) % 360f;
        if (d > 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }
}
