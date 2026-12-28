package com.tap.fps.game;

import com.tap.fps.ai.BotController;
import com.tap.fps.ai.BotDifficulty;
import com.tap.fps.animation.Animator;
import com.tap.fps.audio.SoundEngine;
import com.tap.fps.controls.InputState;
import com.tap.fps.entities.Combatant;
import com.tap.fps.entities.WorldObjects;
import com.tap.fps.maps.LightingVariant;
import com.tap.fps.maps.MapBuilder;
import com.tap.fps.maps.MapData;
import com.tap.fps.maps.MapId;
import com.tap.fps.save.GameSettings;
import com.tap.fps.save.SaveData;
import com.tap.fps.weapons.AttachmentDef;
import com.tap.fps.weapons.EquipmentDef;
import com.tap.fps.weapons.WeaponCatalog;
import com.tap.fps.weapons.WeaponDef;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class GameSimulation {
    public interface EventListener {
        void onPlaySound(SoundEngine.Sfx sfx, float x, float y, float z, boolean local);
        void onHaptic(int strengthMs);
        void onCameraShake(float amount);
        void onMatchFinished(boolean playerWon, int xpEarned, int creditsEarned);
        void onNetEvent(String eventType, String payload);
    }

    private static final float GRAVITY = -22.5f;
    private static final int MAX_TRACERS = 48;
    private static final int MAX_PARTICLES = 128;

    public MapData map;
    public GameMode mode = GameMode.TEAM_ELIMINATION;
    public BotDifficulty difficulty = BotDifficulty.REGULAR;
    public BotController.SquadCommand squadCommand = BotController.SquadCommand.ATTACK;

    public final List<Combatant> combatants = new ArrayList<>();
    public final List<WorldObjects.ObjectivePoint> objectives = new ArrayList<>();
    public final WorldObjects.EscortPayload payload = new WorldObjects.EscortPayload();
    public final List<WorldObjects.TrainingTarget> trainingTargets = new ArrayList<>();
    public final List<WorldObjects.ShieldBarrier> shields = new ArrayList<>();
    public final List<WorldObjects.DecoyEntity> decoys = new ArrayList<>();
    public final List<WorldObjects.KillFeedEntry> killFeed = new ArrayList<>();
    public final WorldObjects.Tracer[] tracers = new WorldObjects.Tracer[MAX_TRACERS];
    public final WorldObjects.Particle[] particles = new WorldObjects.Particle[MAX_PARTICLES];

    private final Map<Integer, BotController> botControllers = new HashMap<>();
    private final Map<Integer, InputState> remoteInputs = new HashMap<>();
    private final Random rnd = new Random();

    public Combatant localPlayer;
    public int alphaScore = 0;
    public int bravoScore = 0;
    public int targetScore = 25;
    public float timeRemainingSec = 180f;
    public int survivalWave = 1;
    private float survivalWaveTimer = 0f;
    private float holdRotateTimer = 0f;
    private int activeHoldIdx = 0;

    public boolean matchActive = false;
    public boolean matchEnded = false;
    public boolean playerWon = false;
    public boolean isNetworkClient = false;
    public boolean isMenuShowcase = true;

    public float hitMarkerTimer = 0f;
    public boolean hitMarkerHeadshot = false;
    public boolean aimAssistLocked = false;
    public int matchCash = 500;
    public float damageDirTimer = 0f;
    public float damageDirAngleRad = 0f;
    public String statusBanner = "";
    private float bannerTimer = 0f;

    // Tutorial progression
    public boolean tutorialMode = false;
    public int tutorialStep = 0;
    private boolean tutMoved, tutLooked, tutAimed, tutShot, tutReloaded, tutJumped, tutCrouched;

    private SaveData saveData;
    private EventListener listener;

    private static final String[] BOT_CALLSIGNS = {
            "Kestrel", "Nomad", "Rook", "Valkyrie", "Jackal", "Echo", "Atlas", "Cipher", "Bishop", "Orion"
    };

    public GameSimulation() {
        for (int i = 0; i < MAX_TRACERS; i++) tracers[i] = new WorldObjects.Tracer();
        for (int i = 0; i < MAX_PARTICLES; i++) particles[i] = new WorldObjects.Particle();
        map = MapBuilder.build(MapId.COASTAL_TOWN, LightingVariant.DAYLIGHT);
    }

    public void setSaveData(SaveData data) { this.saveData = data; }
    public void setListener(EventListener listener) { this.listener = listener; }

    public void startMenuShowcase(SaveData data) {
        this.saveData = data;
        this.isMenuShowcase = true;
        this.matchActive = false;
        this.matchEnded = false;
        this.isNetworkClient = false;
        if (map == null) map = MapBuilder.build(MapId.COASTAL_TOWN, LightingVariant.DAYLIGHT);
        combatants.clear();
        botControllers.clear();
        objectives.clear();
        trainingTargets.clear();
        shields.clear();
        decoys.clear();
        payload.enabled = false;

        localPlayer = createLocalPlayer(1, 0, data);
        localPlayer.resetForSpawn(0f, 0.08f, 3.8f, 0f);
        combatants.add(localPlayer);
    }

    public void refreshShowcaseLoadout(SaveData data) {
        this.saveData = data;
        if (localPlayer == null || data == null) return;
        applyLoadout(localPlayer, data);
        WeaponDef pw = WeaponCatalog.findWeapon(localPlayer.primaryWeaponId);
        localPlayer.primaryMag = pw.magSize + localPlayer.getAttachment().magBonus;
        localPlayer.activeSlot = 0;
    }

    public void startMatch(MapId mapId, LightingVariant lighting, GameMode mode,
                           int minutes, BotDifficulty diff, int teamSize, SaveData data, boolean tutorial) {
        this.saveData = data;
        this.mode = mode;
        this.difficulty = diff;
        this.isMenuShowcase = false;
        this.isNetworkClient = false;
        this.matchActive = true;
        this.matchEnded = false;
        this.playerWon = false;
        this.tutorialMode = tutorial || mode == GameMode.TRAINING_RANGE;
        this.tutorialStep = 0;
        tutMoved = tutLooked = tutAimed = tutShot = tutReloaded = tutJumped = tutCrouched = false;

        map = MapBuilder.build(mapId, lighting);
        combatants.clear();
        botControllers.clear();
        remoteInputs.clear();
        objectives.clear();
        trainingTargets.clear();
        shields.clear();
        decoys.clear();
        killFeed.clear();
        for (WorldObjects.Tracer t : tracers) t.active = false;
        for (WorldObjects.Particle p : particles) p.active = false;

        alphaScore = 0;
        bravoScore = 0;
        targetScore = mode.targetScore;
        timeRemainingSec = Math.max(60, minutes * 60);
        survivalWave = 1;
        survivalWaveTimer = 0f;
        holdRotateTimer = 30f;
        activeHoldIdx = 0;
        aimAssistLocked = false;
        matchCash = (mode == GameMode.TRAINING_RANGE) ? 9999 : 500;
        statusBanner = mode.title.toUpperCase();
        bannerTimer = 2.6f;

        // Setup objectives
        payload.enabled = (mode == GameMode.ESCORT);
        if (payload.enabled) {
            payload.waypoints = new float[map.escortWaypoints.size()][];
            for (int i = 0; i < map.escortWaypoints.size(); i++) payload.waypoints[i] = map.escortWaypoints.get(i);
            payload.waypointIndex = 0;
            payload.routeProgress = 0f;
            float[] start = payload.waypoints[0];
            payload.x = start[0]; payload.y = start[1]; payload.z = start[2];
        } else if (mode == GameMode.CAPTURE_POINTS) {
            String[] labels = {"A", "B", "C"};
            for (int i = 0; i < Math.min(3, map.objectiveCoords.size()); i++) {
                float[] oc = map.objectiveCoords.get(i);
                objectives.add(new WorldObjects.ObjectivePoint(labels[i], oc[0], oc[1], oc[2], 4.8f));
            }
        } else if (mode == GameMode.HOLD_ZONE) {
            String[] labels = {"Z1", "Z2", "Z3"};
            for (int i = 0; i < Math.min(3, map.objectiveCoords.size()); i++) {
                float[] oc = map.objectiveCoords.get(i);
                WorldObjects.ObjectivePoint op = new WorldObjects.ObjectivePoint(labels[i], oc[0], oc[1], oc[2], 5.2f);
                op.active = (i == 0);
                objectives.add(op);
            }
        }

        // Spawn local player
        localPlayer = createLocalPlayer(1, 0, data);
        spawnAtTeam(localPlayer, 0);
        combatants.add(localPlayer);

        int nextId = 2;
        if (mode == GameMode.TRAINING_RANGE) {
            // Spawn moving and static targets
            float[][] tgts = {
                    {-10f, 0f, -12f, 0f}, {-4f, 0f, -14f, 3.5f}, {4f, 0f, -16f, 4.5f},
                    {10f, 0f, -12f, 0f}, {0f, 0f, -22f, 6.0f}, {-8f, 0f, -26f, 3.0f}
            };
            for (int i = 0; i < tgts.length; i++) {
                WorldObjects.TrainingTarget tt = new WorldObjects.TrainingTarget();
                tt.id = i + 1;
                tt.baseX = tgts[i][0]; tt.baseY = tgts[i][1]; tt.baseZ = tgts[i][2];
                tt.x = tt.baseX; tt.y = tt.baseY; tt.z = tt.baseZ;
                tt.moveAmp = tgts[i][3];
                tt.moveSpeed = 1.2f + (i % 3) * 0.45f;
                tt.phase = i * 1.1f;
                trainingTargets.add(tt);
            }
            localPlayer.resetForSpawn(0f, 0f, -2f, 180f);
        } else {
            int allies = (mode == GameMode.DUEL_1V1 || mode.freeForAll) ? 0 : Math.max(0, teamSize - 1);
            int enemies = mode == GameMode.DUEL_1V1 ? 1 : (mode == GameMode.SURVIVAL || mode == GameMode.COOP_SURVIVAL ? 4 : teamSize);
            if (mode.freeForAll) {
                for (int i = 0; i < Math.max(3, teamSize * 2 - 1); i++) {
                    Combatant bot = createBot(nextId++, i + 1, nextId);
                    spawnAtTeam(bot, i % 2);
                    combatants.add(bot);
                }
            } else {
                for (int i = 0; i < allies; i++) {
                    Combatant bot = createBot(nextId++, 0, nextId);
                    spawnAtTeam(bot, 0);
                    combatants.add(bot);
                }
                for (int i = 0; i < enemies; i++) {
                    Combatant bot = createBot(nextId++, 1, nextId);
                    spawnAtTeam(bot, 1);
                    combatants.add(bot);
                }
            }
        }
    }

    public void addRemoteHuman(int id, String name, int team, String charId, String primaryId) {
        for (Combatant c : combatants) {
            if (c.id == id) return;
        }
        Combatant c = new Combatant(id, name, team, false, false);
        c.isRemoteHuman = true;
        c.characterId = charId != null ? charId : "VANGUARD";
        c.primaryWeaponId = primaryId != null ? primaryId : "AR_KESTREL";
        spawnAtTeam(c, team);
        combatants.add(c);
    }

    public void submitRemoteInput(int playerId, InputState in) {
        synchronized (remoteInputs) {
            remoteInputs.put(playerId, in);
        }
    }

    public void removeCombatant(int id) {
        combatants.removeIf(c -> c.id == id && !c.isLocalPlayer);
        botControllers.remove(id);
        synchronized (remoteInputs) {
            remoteInputs.remove(id);
        }
    }

    private Combatant createLocalPlayer(int id, int team, SaveData data) {
        String name = data != null ? data.playerName : "Operator";
        Combatant p = new Combatant(id, name, team, true, false);
        if (data != null) applyLoadout(p, data);
        return p;
    }

    private void applyLoadout(Combatant p, SaveData d) {
        p.characterId = d.selectedCharacterId;
        p.outfitSkinId = d.selectedOutfitSkinId;
        p.primaryWeaponId = d.primaryWeaponId;
        p.secondaryWeaponId = d.secondaryWeaponId;
        p.attachmentId = d.selectedAttachmentId;
        p.weaponSkinId = d.selectedWeaponSkinId;
        p.equipmentId = d.selectedEquipmentId;
    }

    private Combatant createBot(int id, int team, int seedIdx) {
        String callsign = BOT_CALLSIGNS[Math.abs(seedIdx) % BOT_CALLSIGNS.length] + "-" + id;
        Combatant bot = new Combatant(id, callsign, team, false, true);
        String[] chars = {"VANGUARD", "RECON", "ENGINEER", "MEDIC", "SENTINEL"};
        String[] guns = {"AR_KESTREL", "SMG_VIPER", "DMR_LANCE", "LMG_BASTION", "SG_BREACHER"};
        bot.characterId = chars[Math.abs(seedIdx) % chars.length];
        bot.primaryWeaponId = guns[Math.abs(seedIdx + team) % guns.length];
        bot.equipmentId = (seedIdx % 2 == 0) ? "MEDKIT_NANO" : "SHIELD_AEGIS";
        botControllers.put(id, new BotController(seedIdx * 997L + 13L));
        return bot;
    }

    private void spawnAtTeam(Combatant c, int team) {
        List<float[]> list = team == 0 ? map.alphaSpawns : map.bravoSpawns;
        if (list.isEmpty()) {
            c.resetForSpawn(0f, 0f, team == 0 ? -25f : 25f, team == 0 ? 0f : 180f);
            return;
        }
        float[] sp = list.get(Math.abs(c.id + rnd.nextInt(3)) % list.size());
        float ox = (rnd.nextFloat() * 2f - 1f) * 1.4f;
        float oz = (rnd.nextFloat() * 2f - 1f) * 1.4f;
        c.resetForSpawn(sp[0] + ox, sp[1], sp[2] + oz, sp[3]);
    }

    public synchronized void step(float dt, InputState localInput, GameSettings settings) {
        if (dt > 0.05f) dt = 0.05f;
        if (isMenuShowcase) {
            if (localPlayer != null) {
                Animator.update(localPlayer, dt, false, false);
            }
            return;
        }

        // Update transient FX even after match ends
        updateTracers(dt);
        updateParticles(dt);
        if (hitMarkerTimer > 0f) hitMarkerTimer = Math.max(0f, hitMarkerTimer - dt);
        if (damageDirTimer > 0f) damageDirTimer = Math.max(0f, damageDirTimer - dt);
        if (bannerTimer > 0f) {
            bannerTimer -= dt;
            if (bannerTimer <= 0f) statusBanner = "";
        }
        for (int i = killFeed.size() - 1; i >= 0; i--) {
            killFeed.get(i).age += dt;
            if (killFeed.get(i).age > 6.5f) killFeed.remove(i);
        }

        if (isNetworkClient) {
            // Clients only animate entities from network snapshots
            for (Combatant c : combatants) {
                if (c.muzzleFlashTimer > 0f) c.muzzleFlashTimer -= dt;
                if (c.hitFlashTimer > 0f) c.hitFlashTimer -= dt;
                if (c.hitReactTimer > 0f) c.hitReactTimer -= dt;
                Animator.update(c, dt, matchEnded, matchEnded && c.team == (playerWon ? 0 : 1));
            }
            return;
        }

        if (!matchActive) return;

        if (matchEnded) {
            for (Combatant c : combatants) {
                Animator.update(c, dt, true, isWinner(c));
            }
            return;
        }

        // Timer
        if (mode != GameMode.TRAINING_RANGE) {
            timeRemainingSec -= dt;
            if (timeRemainingSec <= 0f) {
                timeRemainingSec = 0f;
                endMatch(alphaScore >= bravoScore);
                return;
            }
        }

        // Update combatants
        for (int i = 0; i < combatants.size(); i++) {
            Combatant c = combatants.get(i);
            InputState in;
            if (c.isLocalPlayer) {
                in = localInput;
                trackTutorial(in, c);
            } else if (c.isBot) {
                BotController bc = botControllers.get(c.id);
                if (bc == null) {
                    bc = new BotController(c.id * 31L);
                    botControllers.put(c.id, bc);
                }
                in = bc.think(c, combatants, map, objectives, payload, difficulty,
                        squadCommand, localPlayer, mode.freeForAll, dt);
            } else {
                synchronized (remoteInputs) {
                    in = remoteInputs.remove(c.id);
                }
                if (in == null) in = new InputState();
            }
            updateCombatant(c, in, settings, dt);
        }

        updateTrainingTargets(dt);
        updateShieldsAndDecoys(dt);
        updateObjectives(dt);

        if (mode == GameMode.SURVIVAL || mode == GameMode.COOP_SURVIVAL) {
            updateSurvival(dt);
        }
    }

    private void updateCombatant(Combatant c, InputState in, GameSettings settings, float dt) {
        if (!c.alive) {
            c.respawnTimer -= dt;
            if (c.respawnTimer <= 0f) {
                spawnAtTeam(c, mode.freeForAll ? rnd.nextInt(2) : c.team);
            }
            Animator.update(c, dt, false, false);
            return;
        }

        // Cooldowns & regen
        c.timeSinceDamage += dt;
        if (c.fireCooldown > 0f) c.fireCooldown -= dt;
        if (c.muzzleFlashTimer > 0f) c.muzzleFlashTimer -= dt;
        if (c.hitFlashTimer > 0f) c.hitFlashTimer -= dt;
        if (c.hitReactTimer > 0f) c.hitReactTimer -= dt;
        if (c.equipmentCooldown > 0f) c.equipmentCooldown -= dt;
        if (c.shieldBoostTimer > 0f) c.shieldBoostTimer -= dt;
        if (c.scannedTimer > 0f) c.scannedTimer -= dt;
        if (c.inspectTimer > 0f) c.inspectTimer -= dt;
        c.recoilKick = Math.max(0f, c.recoilKick - dt * 5.2f);
        c.spreadBloom = Math.max(0f, c.spreadBloom - dt * 3.8f);

        if (c.timeSinceDamage > 4.2f && c.armor < c.maxArmor) {
            c.armor = Math.min(c.maxArmor, c.armor + dt * 10f);
        }

        // Look rotation
        float sens = c.isLocalPlayer && settings != null
                ? (c.aiming ? settings.adsSensitivity : settings.lookSensitivity) : 1.0f;
        c.yawDeg = (c.yawDeg - in.lookDeltaX * sens) % 360f;
        c.pitchDeg = Math.max(-68f, Math.min(68f, c.pitchDeg - in.lookDeltaY * sens));

        // Slow magnetic auto-aim whenever crosshair is near a visible enemy
        if (c.isLocalPlayer) {
            aimAssistLocked = false;
            if (settings != null && settings.aimAssist > 0.05f) {
                applyAimAssist(c, settings.aimAssist, in.aimHeld || in.scopeHold || in.fireHeld, dt);
            }
        }

        // Toggles & weapon actions
        if (in.crouchToggleReq) c.crouched = !c.crouched;
        if (in.switchWeaponReq) {
            c.activeSlot = (c.activeSlot == 0) ? 1 : 0;
            c.reloading = false;
            c.reloadTimer = 0f;
            playSfx(SoundEngine.Sfx.RELOAD, c.x, c.y, c.z, c.isLocalPlayer);
        }
        if (in.inspectReq && !c.reloading) c.inspectTimer = 1.6f;

        if (in.reloadReq && !c.reloading && c.getActiveMag() < c.getEffectiveMagSize() && c.getActiveReserve() > 0) {
            c.reloading = true;
            c.reloadTimer = c.getActiveWeapon().reloadTimeSec;
            playSfx(SoundEngine.Sfx.RELOAD, c.x, c.y, c.z, c.isLocalPlayer);
        }
        if (c.reloading) {
            float dur = Math.max(0.2f, c.getActiveWeapon().reloadTimeSec);
            float prevU = 1f - Math.max(0f, c.reloadTimer / dur);
            c.reloadTimer -= dt;
            float currU = 1f - Math.max(0f, c.reloadTimer / dur);
            if (c.isLocalPlayer && listener != null) {
                if (prevU < 0.64f && currU >= 0.64f) listener.onHaptic(14);
                if (prevU < 0.84f && currU >= 0.84f) listener.onHaptic(22);
            }
            if (c.reloadTimer <= 0f) {
                int needed = c.getEffectiveMagSize() - c.getActiveMag();
                int take = Math.min(needed, c.getActiveReserve());
                c.setActiveMag(c.getActiveMag() + take);
                c.setActiveReserve(c.getActiveReserve() - take);
                c.reloading = false;
                if (c.isLocalPlayer) tutReloaded = true;
            }
        }

        if (in.equipReq && c.equipmentCooldown <= 0f) {
            activateEquipment(c);
        }

        // Vaulting arc
        if (c.vaulting) {
            c.vaultTimer -= dt;
            float p = 1f - Math.max(0f, c.vaultTimer / 0.34f);
            c.y = c.vaultStartY + (c.vaultTargetY - c.vaultStartY) * p + (float) Math.sin(p * Math.PI) * 0.45f;
            double yr = Math.toRadians(c.yawDeg);
            c.x += (float) Math.sin(yr) * dt * 4.8f;
            c.z += (float) Math.cos(yr) * dt * 4.8f;
            if (c.vaultTimer <= 0f) {
                c.vaulting = false;
                c.grounded = true;
            }
            Animator.update(c, dt, false, false);
            return;
        }

        // Try vault over low cover ahead
        if ((in.vaultReq || in.jumpReq) && c.grounded) {
            if (tryStartVault(c)) {
                Animator.update(c, dt, false, false);
                return;
            }
        }

        // Movement
        float mag = (float) Math.sqrt(in.moveX * in.moveX + in.moveY * in.moveY);
        if (mag > 1f) { in.moveX /= mag; in.moveY /= mag; }

        c.aiming = (in.aimHeld || in.scopeHold) && !c.sprinting;
        boolean wantSprint = in.sprintHeld && in.moveY > 0.35f && !c.crouched && !c.aiming && c.stamina > 6f;
        c.sprinting = wantSprint;
        if (c.sprinting) {
            c.stamina = Math.max(0f, c.stamina - dt * 22f);
        } else {
            c.stamina = Math.min(c.maxStamina, c.stamina + dt * 16f);
        }

        double yawRad = Math.toRadians(c.yawDeg);
        float fwdX = (float) Math.sin(yawRad);
        float fwdZ = (float) Math.cos(yawRad);
        float rightX = (float) -Math.cos(yawRad);
        float rightZ = (float) Math.sin(yawRad);

        float baseSpeed = 5.9f * c.getCharacterDef().speedMult * c.getActiveWeapon().moveSpeedMult;
        if (c.sprinting) baseSpeed *= 1.44f;
        else if (c.crouched) baseSpeed *= 0.56f;
        else if (c.aiming) baseSpeed *= 0.68f;

        c.vx = (fwdX * in.moveY + rightX * in.moveX) * baseSpeed;
        c.vz = (fwdZ * in.moveY + rightZ * in.moveX) * baseSpeed;
        c.moveSpeed = (float) Math.sqrt(c.vx * c.vx + c.vz * c.vz);

        if (in.jumpReq && c.grounded) {
            c.vy = 8.4f;
            c.grounded = false;
            c.crouched = false;
        }

        // Integrate horizontal with map collision & step-up
        float newX = c.x + c.vx * dt;
        float newZ = c.z + c.vz * dt;
        float r = c.getRadius();
        newX = Math.max(-map.halfExtentX + 1.2f, Math.min(map.halfExtentX - 1.2f, newX));
        newZ = Math.max(-map.halfExtentZ + 1.2f, Math.min(map.halfExtentZ - 1.2f, newZ));

        if (!collidesHorizontal(newX, c.y, c.z, r)) c.x = newX;
        if (!collidesHorizontal(c.x, c.y, newZ, r)) c.z = newZ;

        // Vertical physics & slope ground snapping
        float groundY = map.sampleGroundHeight(c.x, c.z, c.y);
        c.vy += GRAVITY * dt;
        c.y += c.vy * dt;
        if (c.y <= groundY) {
            if (!c.grounded && c.vy < -5f) c.landDip = Math.min(1f, Math.abs(c.vy) / 14f);
            c.y = groundY;
            c.vy = 0f;
            c.grounded = true;
        } else if (c.y - groundY < 0.25f && c.vy <= 0f) {
            c.y = groundY;
            c.vy = 0f;
            c.grounded = true;
        } else {
            c.grounded = false;
        }

        // Firing (sniper rifles support release-to-fire when hands come off!)
        WeaponDef w = c.getActiveWeapon();
        boolean sniperRelease = c.isLocalPlayer
                && (settings == null || settings.sniperReleaseFire)
                && w.weaponClass == WeaponDef.WeaponClass.RAIL;
        boolean trigger;
        if (sniperRelease) {
            trigger = in.fireReleaseShot;
        } else {
            trigger = w.automatic ? in.fireHeld : (in.fireJustPressed || (c.isBot && in.fireHeld));
        }
        if (trigger && !c.reloading && c.fireCooldown <= 0f) {
            if (c.getActiveMag() > 0) {
                boolean wasAiming = c.aiming;
                if (sniperRelease && in.fireReleaseShot) {
                    c.aiming = true; // guarantee crisp scoped accuracy on release shot
                }
                fireWeapon(c, w);
                if (sniperRelease && in.fireReleaseShot) {
                    c.aiming = wasAiming;
                }
            } else if (c.getActiveReserve() > 0) {
                c.reloading = true;
                c.reloadTimer = w.reloadTimeSec;
                playSfx(SoundEngine.Sfx.RELOAD, c.x, c.y, c.z, c.isLocalPlayer);
            }
        }

        Animator.update(c, dt, false, false);
        if (c.pose.footstepTriggered && c.grounded) {
            playSfx(SoundEngine.Sfx.FOOTSTEP, c.x, c.y, c.z, c.isLocalPlayer);
        }
    }

    private boolean collidesHorizontal(float x, float y, float z, float radius) {
        for (int i = 0; i < map.blocks.size(); i++) {
            MapData.MapBlock b = map.blocks.get(i);
            if (!b.collidable) continue;
            if (b.shape != MapData.ShapeType.BOX && b.shape != MapData.ShapeType.CYLINDER && b.shape != MapData.ShapeType.DOME) {
                continue; // ramps are walkable slopes
            }
            if (y + 0.55f >= b.maxY() || y + 1.7f <= b.minY()) continue;
            if (x + radius > b.minX() && x - radius < b.maxX()
                    && z + radius > b.minZ() && z - radius < b.maxZ()) {
                return true;
            }
        }
        return false;
    }

    private boolean tryStartVault(Combatant c) {
        double yr = Math.toRadians(c.yawDeg);
        float px = c.x + (float) Math.sin(yr) * 1.15f;
        float pz = c.z + (float) Math.cos(yr) * 1.15f;
        for (MapData.MapBlock b : map.blocks) {
            if (!b.vaultable) continue;
            if (px > b.minX() - 0.3f && px < b.maxX() + 0.3f && pz > b.minZ() - 0.3f && pz < b.maxZ() + 0.3f) {
                float hDiff = b.maxY() - c.y;
                if (hDiff > 0.5f && hDiff < 1.85f) {
                    c.vaulting = true;
                    c.vaultTimer = 0.34f;
                    c.vaultStartY = c.y;
                    c.vaultTargetY = b.maxY() + 0.05f;
                    return true;
                }
            }
        }
        return false;
    }

    private void applyAimAssist(Combatant p, float strength, boolean activeEngage, float dt) {
        double yr = Math.toRadians(p.yawDeg);
        double pr = Math.toRadians(p.pitchDeg);
        float fx = (float) (Math.sin(yr) * Math.cos(pr));
        float fy = (float) Math.sin(pr);
        float fz = (float) (Math.cos(yr) * Math.cos(pr));
        float ox = p.x, oy = p.y + p.getEyeHeight(), oz = p.z;

        // Generous cone when crosshair is near an enemy (slightly wider while ADS/firing)
        float bestDot = activeEngage ? 0.925f : 0.945f; // ~22 deg / ~19 deg
        Combatant best = null;
        float aimTargetY = 1.32f;

        for (int i = 0; i < combatants.size(); i++) {
            Combatant o = combatants.get(i);
            if (!o.alive || o.id == p.id || (!mode.freeForAll && o.team == p.team)) continue;
            float ty = o.y + (o.crouched ? 0.98f : 1.32f);
            float dx = o.x - ox, dy = ty - oy, dz = o.z - oz;
            float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > 58f || d < 0.8f) continue;
            float dot = (dx * fx + dy * fy + dz * fz) / d;
            if (dot > bestDot && map.hasLineOfSight(ox, oy, oz, o.x, ty, o.z)) {
                bestDot = dot;
                best = o;
                aimTargetY = ty;
            }
        }

        if (best != null) {
            aimAssistLocked = true;
            float dx = best.x - ox;
            float dy = aimTargetY - oy;
            float dz = best.z - oz;
            float hDist = (float) Math.sqrt(dx * dx + dz * dz);
            float targetYaw = (float) Math.toDegrees(Math.atan2(dx, dz));
            float targetPitch = Math.max(-68f, Math.min(68f, (float) Math.toDegrees(Math.atan2(dy, Math.max(0.1f, hDist)))));

            float yawDiff = ((targetYaw - p.yawDeg) + 540f) % 360f - 180f;
            float pitchDiff = targetPitch - p.pitchDeg;

            // Slow, smooth magnetic glide (never snaps violently)
            float trackSpeed = (activeEngage ? 3.4f : 2.1f) * strength;
            float maxStep = (activeEngage ? 56f : 36f) * strength * dt;

            if (Math.abs(yawDiff) > 0.5f) {
                float stepY = yawDiff * Math.min(1f, dt * trackSpeed);
                if (Math.abs(stepY) > maxStep) stepY = Math.copySign(maxStep, stepY);
                p.yawDeg = (p.yawDeg + stepY) % 360f;
            }
            if (Math.abs(pitchDiff) > 0.5f) {
                float stepP = pitchDiff * Math.min(1f, dt * (trackSpeed * 0.85f));
                if (Math.abs(stepP) > maxStep * 0.8f) stepP = Math.copySign(maxStep * 0.8f, stepP);
                p.pitchDeg = Math.max(-68f, Math.min(68f, p.pitchDeg + stepP));
            }
        }
    }

    // ---- In-Match Quick-Shop Actions ----
    public synchronized boolean buyWeaponInMatch(String weaponId) {
        if (localPlayer == null || isNetworkClient) return false;
        WeaponDef w = WeaponCatalog.findWeapon(weaponId);
        int cost = WeaponCatalog.getMatchPrice(w.id);
        if (matchCash < cost) return false;
        matchCash -= cost;
        if (w.isSecondary) {
            localPlayer.secondaryWeaponId = w.id;
            localPlayer.secondaryMag = w.magSize;
            localPlayer.secondaryReserve = w.reserveAmmo;
            localPlayer.activeSlot = 1;
        } else {
            localPlayer.primaryWeaponId = w.id;
            localPlayer.primaryMag = w.magSize + localPlayer.getAttachment().magBonus;
            localPlayer.primaryReserve = w.reserveAmmo;
            localPlayer.activeSlot = 0;
        }
        localPlayer.reloading = false;
        localPlayer.reloadTimer = 0f;
        playSfx(SoundEngine.Sfx.RELOAD, localPlayer.x, localPlayer.y, localPlayer.z, true);
        statusBanner = "EQUIPPED " + w.name.toUpperCase();
        bannerTimer = 1.6f;
        return true;
    }

    public synchronized boolean buyAttachmentInMatch(String attId) {
        if (localPlayer == null || isNetworkClient) return false;
        AttachmentDef a = WeaponCatalog.findAttachment(attId);
        int cost = WeaponCatalog.getAttachmentMatchPrice(a.id);
        if (matchCash < cost) return false;
        matchCash -= cost;
        localPlayer.attachmentId = a.id;
        WeaponDef pw = WeaponCatalog.findWeapon(localPlayer.primaryWeaponId);
        localPlayer.primaryMag = pw.magSize + a.magBonus;
        playSfx(SoundEngine.Sfx.UI_CLICK, localPlayer.x, localPlayer.y, localPlayer.z, true);
        statusBanner = "ATTACHED " + a.name.toUpperCase();
        bannerTimer = 1.4f;
        return true;
    }

    public synchronized boolean buyEquipmentInMatch(String eqId) {
        if (localPlayer == null || isNetworkClient) return false;
        EquipmentDef eq = WeaponCatalog.findEquipment(eqId);
        int cost = WeaponCatalog.getEquipmentMatchPrice(eq.id);
        if (matchCash < cost) return false;
        matchCash -= cost;
        localPlayer.equipmentId = eq.id;
        localPlayer.equipmentCooldown = 0f;
        playSfx(SoundEngine.Sfx.UI_CLICK, localPlayer.x, localPlayer.y, localPlayer.z, true);
        statusBanner = "EQUIPPED " + eq.name.toUpperCase();
        bannerTimer = 1.4f;
        return true;
    }

    public synchronized boolean buySupplyInMatch(String supplyType) {
        if (localPlayer == null || !localPlayer.alive || isNetworkClient) return false;
        switch (supplyType) {
            case "AMMO":
                if (matchCash < 80) return false;
                matchCash -= 80;
                WeaponDef pw = WeaponCatalog.findWeapon(localPlayer.primaryWeaponId);
                WeaponDef sw = WeaponCatalog.findWeapon(localPlayer.secondaryWeaponId);
                localPlayer.primaryMag = pw.magSize + localPlayer.getAttachment().magBonus;
                localPlayer.primaryReserve = pw.reserveAmmo;
                localPlayer.secondaryMag = sw.magSize;
                localPlayer.secondaryReserve = sw.reserveAmmo;
                localPlayer.reloading = false;
                playSfx(SoundEngine.Sfx.RELOAD, localPlayer.x, localPlayer.y, localPlayer.z, true);
                statusBanner = "AMMO REFILLED";
                bannerTimer = 1.2f;
                return true;
            case "MEDKIT":
                if (matchCash < 120) return false;
                matchCash -= 120;
                localPlayer.health = localPlayer.maxHealth;
                localPlayer.stamina = localPlayer.maxStamina;
                playSfx(SoundEngine.Sfx.EQUIP_HEAL, localPlayer.x, localPlayer.y, localPlayer.z, true);
                statusBanner = "HEALTH RESTORED";
                bannerTimer = 1.2f;
                return true;
            case "ARMOR":
                if (matchCash < 150) return false;
                matchCash -= 150;
                localPlayer.armor = localPlayer.maxArmor;
                playSfx(SoundEngine.Sfx.EQUIP_SHIELD, localPlayer.x, localPlayer.y, localPlayer.z, true);
                statusBanner = "ARMOR PLATED";
                bannerTimer = 1.2f;
                return true;
            case "OVERCHARGE":
                if (matchCash < 250) return false;
                matchCash -= 250;
                localPlayer.armor = localPlayer.maxArmor + 45f;
                localPlayer.shieldBoostTimer = 10f;
                playSfx(SoundEngine.Sfx.EQUIP_SHIELD, localPlayer.x, localPlayer.y, localPlayer.z, true);
                statusBanner = "SHIELD OVERCHARGED";
                bannerTimer = 1.4f;
                return true;
            default:
                return false;
        }
    }

    public synchronized void applyWeaponSkinInMatch(String skinId) {
        if (localPlayer == null) return;
        localPlayer.weaponSkinId = skinId;
    }

    private void fireWeapon(Combatant shooter, WeaponDef w) {
        AttachmentDef att = shooter.activeSlot == 0 ? shooter.getAttachment() : WeaponCatalog.findAttachment("OPTIC_REFLEX");
        shooter.fireCooldown = 1f / w.fireRatePerSec;
        shooter.setActiveMag(shooter.getActiveMag() - 1);
        shooter.muzzleFlashTimer = 0.065f;
        shooter.recoilKick = Math.min(1f, shooter.recoilKick + 0.55f);
        shooter.spreadBloom = Math.min(1.5f, shooter.spreadBloom + 0.35f);
        shooter.shotsFired++;
        if (shooter.isLocalPlayer) tutShot = true;

        float ox = shooter.x;
        float oy = shooter.y + shooter.getEyeHeight();
        float oz = shooter.z;

        SoundEngine.Sfx shotSfx = w.sfx;
        if (att != null && att.hasSuppressor) {
            switch (w.sfx) {
                case SMG: shotSfx = SoundEngine.Sfx.SMG_SUPPRESSED; break;
                case PISTOL: shotSfx = SoundEngine.Sfx.PISTOL_SUPPRESSED; break;
                case SNIPER:
                case RAIL_SNIPER: shotSfx = SoundEngine.Sfx.SNIPER_SUPPRESSED; break;
                default: shotSfx = SoundEngine.Sfx.RIFLE_SUPPRESSED; break;
            }
        }
        playSfx(shotSfx, ox, oy, oz, shooter.isLocalPlayer);
        if (shooter.isLocalPlayer && listener != null) {
            listener.onCameraShake(Math.min(0.65f, w.recoilPitchDeg * 0.14f));
            listener.onHaptic(18);
        }

        float baseSpread = (shooter.aiming ? w.adsSpreadDeg : w.spreadDeg) * att.spreadMult + shooter.spreadBloom * 0.85f;
        for (int p = 0; p < w.pellets; p++) {
            float spYaw = (rnd.nextFloat() * 2f - 1f) * baseSpread;
            float spPitch = (rnd.nextFloat() * 2f - 1f) * baseSpread;
            double yr = Math.toRadians(shooter.yawDeg + spYaw);
            double pr = Math.toRadians(shooter.pitchDeg + spPitch);
            float dx = (float) (Math.sin(yr) * Math.cos(pr));
            float dy = (float) Math.sin(pr);
            float dz = (float) (Math.cos(yr) * Math.cos(pr));

            float wallDist = map.raycast(ox, oy, oz, dx, dy, dz, w.range);
            float bestDist = wallDist;
            Combatant hitEnemy = null;
            boolean headshot = false;
            WorldObjects.TrainingTarget hitTarget = null;

            // Check enemy combatants
            for (int i = 0; i < combatants.size(); i++) {
                Combatant other = combatants.get(i);
                if (!other.alive || other.id == shooter.id) continue;
                if (!mode.freeForAll && other.team == shooter.team) continue;

                float hitT = raySphereDist(ox, oy, oz, dx, dy, dz, other.x, other.y + 1.0f, other.z, 0.52f);
                if (hitT > 0f && hitT < bestDist) {
                    bestDist = hitT;
                    hitEnemy = other;
                    float hy = oy + dy * hitT;
                    headshot = (hy >= other.y + (other.crouched ? 1.02f : 1.40f));
                }
            }

            // Check training targets
            for (WorldObjects.TrainingTarget tt : trainingTargets) {
                if (!tt.standing) continue;
                float hitT = raySphereDist(ox, oy, oz, dx, dy, dz, tt.x, tt.y + 1.25f, tt.z, 0.62f);
                if (hitT > 0f && hitT < bestDist) {
                    bestDist = hitT;
                    hitTarget = tt;
                    hitEnemy = null;
                }
            }

            float hx = ox + dx * bestDist;
            float hy = oy + dy * bestDist;
            float hz = oz + dz * bestDist;

            // Spawn tracer
            float mx = ox + dx * 0.7f;
            float my = oy + dy * 0.7f - 0.14f;
            float mz = oz + dz * 0.7f;
            spawnTracer(mx, my, mz, hx, hy, hz,
                    shooter.team == 0 ? 0.35f : 1.0f,
                    shooter.team == 0 ? 0.90f : 0.45f,
                    shooter.team == 0 ? 1.00f : 0.25f);

            if (hitEnemy != null) {
                shooter.shotsHit++;
                float dmg = w.damage * (headshot ? w.headshotMult : 1.0f);
                applyDamage(hitEnemy, shooter, dmg, headshot, w.name);
                spawnSparks(hx, hy, hz, 1.0f, 0.4f, 0.2f, 6);
            } else if (hitTarget != null) {
                hitTarget.standing = false;
                hitTarget.downTimer = 3.2f;
                shooter.shotsHit++;
                shooter.score += 50;
                alphaScore++;
                if (shooter.isLocalPlayer) {
                    hitMarkerTimer = 0.22f;
                    hitMarkerHeadshot = true;
                    playSfx(SoundEngine.Sfx.HEADSHOT, hx, hy, hz, true);
                }
                spawnSparks(hx, hy, hz, 1.0f, 0.85f, 0.2f, 8);
            } else if (wallDist < w.range) {
                spawnSparks(hx, hy, hz, 0.95f, 0.82f, 0.55f, 4);
                playSfx(SoundEngine.Sfx.IMPACT_METAL, hx, hy, hz, false);
            }
        }

        // Recoil climb
        shooter.pitchDeg = Math.min(68f, shooter.pitchDeg + w.recoilPitchDeg * att.recoilMult * 0.55f);
        shooter.yawDeg += (rnd.nextFloat() * 2f - 1f) * w.recoilYawDeg * att.recoilMult;
    }

    private void applyDamage(Combatant victim, Combatant attacker, float dmg, boolean headshot, String weaponName) {
        if (!victim.alive) return;
        victim.timeSinceDamage = 0f;
        victim.lastAttackerId = attacker.id;
        victim.hitFlashTimer = 0.14f;
        victim.hitReactTimer = 0.22f;

        float rem = dmg;
        if (victim.armor > 0f) {
            float absorb = Math.min(victim.armor, rem * 0.65f);
            victim.armor -= absorb;
            rem -= absorb;
        }
        victim.health = Math.max(0f, victim.health - rem);

        if (attacker.isLocalPlayer) {
            hitMarkerTimer = 0.20f;
            hitMarkerHeadshot = headshot;
            playSfx(headshot ? SoundEngine.Sfx.HEADSHOT : SoundEngine.Sfx.HIT_MARKER,
                    victim.x, victim.y, victim.z, true);
        }
        if (victim.isLocalPlayer) {
            damageDirTimer = 0.75f;
            float dx = attacker.x - victim.x;
            float dz = attacker.z - victim.z;
            damageDirAngleRad = (float) Math.atan2(dx, dz) - (float) Math.toRadians(victim.yawDeg);
            if (listener != null) {
                listener.onCameraShake(0.45f);
                listener.onHaptic(32);
            }
        }

        if (victim.health <= 0f) {
            victim.alive = false;
            victim.deaths++;
            victim.respawnTimer = (mode == GameMode.SURVIVAL || mode == GameMode.COOP_SURVIVAL) && victim.team == 1 ? 3.5f : 3.0f;

            attacker.kills++;
            attacker.score += headshot ? 150 : 100;
            if (attacker.isLocalPlayer) {
                matchCash += headshot ? 300 : 200;
            }
            killFeed.add(0, new WorldObjects.KillFeedEntry(attacker.name, victim.name, weaponName, headshot, attacker.team));
            if (killFeed.size() > 5) killFeed.remove(killFeed.size() - 1);

            if (listener != null) {
                listener.onNetEvent("KILL", attacker.name + "|" + victim.name + "|" + weaponName + "|" + (headshot ? "1" : "0"));
            }

            if (mode == GameMode.TEAM_ELIMINATION || mode == GameMode.DUEL_1V1
                    || mode == GameMode.TEAM_2V2 || mode == GameMode.TEAM_3V3) {
                if (attacker.team == 0) alphaScore++; else bravoScore++;
                checkScoreVictory();
            } else if (mode.freeForAll) {
                if (attacker.isLocalPlayer) alphaScore = attacker.kills;
                else bravoScore = Math.max(bravoScore, attacker.kills);
                if (attacker.kills >= targetScore) endMatch(attacker.isLocalPlayer);
            } else if ((mode == GameMode.SURVIVAL || mode == GameMode.COOP_SURVIVAL) && victim.team == 1) {
                alphaScore++;
            }
        }
    }

    private void activateEquipment(Combatant c) {
        EquipmentDef eq = c.getEquipment();
        c.equipmentCooldown = eq.cooldownSec;
        double yr = Math.toRadians(c.yawDeg);
        float fx = (float) Math.sin(yr), fz = (float) Math.cos(yr);

        switch (eq.id) {
            case "SHIELD_AEGIS": {
                c.armor = Math.min(c.maxArmor + 35f, c.armor + 40f);
                c.shieldBoostTimer = eq.durationSec;
                WorldObjects.ShieldBarrier sb = new WorldObjects.ShieldBarrier();
                sb.active = true; sb.team = c.team; sb.ownerId = c.id;
                sb.x = c.x + fx * 1.9f; sb.y = c.y; sb.z = c.z + fz * 1.9f;
                sb.yawDeg = c.yawDeg; sb.health = 160f; sb.life = eq.durationSec;
                shields.add(sb);
                playSfx(SoundEngine.Sfx.EQUIP_SHIELD, c.x, c.y, c.z, c.isLocalPlayer);
                break;
            }
            case "SCANNER_PULSE": {
                for (Combatant o : combatants) {
                    if (o.alive && o.team != c.team && dist(c, o) < 42f) {
                        o.scannedTimer = eq.durationSec;
                    }
                }
                playSfx(SoundEngine.Sfx.EQUIP_SCAN, c.x, c.y, c.z, c.isLocalPlayer);
                if (c.isLocalPlayer) { statusBanner = "PULSE RECON ACTIVE"; bannerTimer = 1.6f; }
                break;
            }
            case "DECOY_ECHO": {
                WorldObjects.DecoyEntity d = new WorldObjects.DecoyEntity();
                d.active = true; d.team = c.team; d.ownerId = c.id;
                d.x = c.x + fx * 5f; d.y = map.sampleGroundHeight(c.x + fx * 5f, c.z + fz * 5f, c.y + 1f);
                d.z = c.z + fz * 5f; d.life = eq.durationSec; d.pingTimer = 0.5f;
                decoys.add(d);
                playSfx(SoundEngine.Sfx.EQUIP_DECOY, d.x, d.y, d.z, c.isLocalPlayer);
                break;
            }
            case "MEDKIT_NANO": {
                c.health = Math.min(c.maxHealth, c.health + 55f);
                c.stamina = c.maxStamina;
                playSfx(SoundEngine.Sfx.EQUIP_HEAL, c.x, c.y, c.z, c.isLocalPlayer);
                spawnSparks(c.x, c.y + 1.1f, c.z, 0.2f, 1.0f, 0.5f, 10);
                break;
            }
        }
    }

    private void updateTrainingTargets(float dt) {
        for (WorldObjects.TrainingTarget tt : trainingTargets) {
            tt.phase += dt * tt.moveSpeed;
            tt.x = tt.baseX + (float) Math.sin(tt.phase) * tt.moveAmp;
            if (!tt.standing) {
                tt.downTimer -= dt;
                if (tt.downTimer <= 0f) tt.standing = true;
            }
        }
    }

    private void updateShieldsAndDecoys(float dt) {
        for (int i = shields.size() - 1; i >= 0; i--) {
            WorldObjects.ShieldBarrier sb = shields.get(i);
            sb.life -= dt;
            if (sb.life <= 0f || sb.health <= 0f) shields.remove(i);
        }
        for (int i = decoys.size() - 1; i >= 0; i--) {
            WorldObjects.DecoyEntity d = decoys.get(i);
            d.life -= dt;
            d.pingTimer -= dt;
            if (d.pingTimer <= 0f) {
                d.pingTimer = 0.9f;
                spawnSparks(d.x, d.y + 1.0f, d.z, 0.7f, 0.4f, 1.0f, 6);
                playSfx(SoundEngine.Sfx.RIFLE, d.x, d.y, d.z, false);
            }
            if (d.life <= 0f) decoys.remove(i);
        }
    }

    private void updateObjectives(float dt) {
        if (mode == GameMode.HOLD_ZONE && !objectives.isEmpty()) {
            holdRotateTimer -= dt;
            if (holdRotateTimer <= 0f) {
                holdRotateTimer = 32f;
                activeHoldIdx = (activeHoldIdx + 1) % objectives.size();
                for (int i = 0; i < objectives.size(); i++) objectives.get(i).active = (i == activeHoldIdx);
                statusBanner = "ZONE MOVED TO " + objectives.get(activeHoldIdx).label;
                bannerTimer = 2.0f;
            }
        }

        for (WorldObjects.ObjectivePoint op : objectives) {
            if (!op.active) continue;
            int aCount = 0, bCount = 0;
            Combatant lastAlpha = null;
            for (Combatant c : combatants) {
                if (!c.alive) continue;
                float dx = c.x - op.x, dz = c.z - op.z;
                if (dx * dx + dz * dz <= op.radius * op.radius) {
                    if (c.team == 0) { aCount++; lastAlpha = c; }
                    else bCount++;
                }
            }
            op.contested = (aCount > 0 && bCount > 0);
            if (!op.contested) {
                if (aCount > 0) op.progress = Math.min(1f, op.progress + dt * 0.25f * aCount);
                else if (bCount > 0) op.progress = Math.max(-1f, op.progress - dt * 0.25f * bCount);

                int prevOwner = op.ownerTeam;
                if (op.progress >= 0.99f) op.ownerTeam = 0;
                else if (op.progress <= -0.99f) op.ownerTeam = 1;
                if (op.ownerTeam != prevOwner && op.ownerTeam >= 0) {
                    playSfx(SoundEngine.Sfx.OBJECTIVE, op.x, op.y, op.z, true);
                    statusBanner = (op.ownerTeam == 0 ? "ALPHA SECURED " : "BRAVO SECURED ") + op.label;
                    bannerTimer = 1.9f;
                    if (op.ownerTeam == 0 && lastAlpha != null) lastAlpha.objectives++;
                }
            }
            if (op.ownerTeam == 0) alphaScore += (dt < 0.03f ? 0 : 0); // accumulate smoothly below
        }

        // Smooth objective tick scoring
        if (mode == GameMode.CAPTURE_POINTS || mode == GameMode.HOLD_ZONE) {
            float tick = dt * 1.6f;
            for (WorldObjects.ObjectivePoint op : objectives) {
                if (!op.active || op.contested) continue;
                if (op.ownerTeam == 0 && rnd.nextFloat() < tick) alphaScore++;
                else if (op.ownerTeam == 1 && rnd.nextFloat() < tick) bravoScore++;
            }
            checkScoreVictory();
        }

        if (payload.enabled && payload.waypoints != null && payload.waypoints.length > 1) {
            int aNear = 0, bNear = 0;
            for (Combatant c : combatants) {
                if (!c.alive) continue;
                float dx = c.x - payload.x, dz = c.z - payload.z;
                if (dx * dx + dz * dz < 32f) {
                    if (c.team == 0) aNear++; else bNear++;
                }
            }
            payload.contested = aNear > 0 && bNear > 0;
            payload.moving = aNear > 0 && bNear == 0;
            if (payload.moving) {
                float[] next = payload.waypoints[Math.min(payload.waypoints.length - 1, payload.waypointIndex + 1)];
                float dx = next[0] - payload.x, dz = next[2] - payload.z;
                float d = (float) Math.sqrt(dx * dx + dz * dz);
                if (d < 0.6f) {
                    payload.waypointIndex++;
                    if (payload.waypointIndex >= payload.waypoints.length - 1) {
                        alphaScore = targetScore;
                        endMatch(true);
                        return;
                    }
                } else {
                    float spd = 2.6f * dt;
                    payload.x += (dx / d) * spd;
                    payload.z += (dz / d) * spd;
                    payload.y = map.sampleGroundHeight(payload.x, payload.z, payload.y + 0.5f);
                    payload.yawDeg = (float) Math.toDegrees(Math.atan2(dx, dz));
                    alphaScore = Math.min(targetScore - 1, (int) ((payload.waypointIndex / (float) (payload.waypoints.length - 1)) * targetScore));
                }
            }
        }
    }

    private void updateSurvival(float dt) {
        survivalWaveTimer += dt;
        if (survivalWaveTimer > 24f) {
            survivalWaveTimer = 0f;
            survivalWave++;
            statusBanner = "WAVE " + survivalWave + " INCOMING";
            bannerTimer = 2.4f;
            playSfx(SoundEngine.Sfx.OBJECTIVE, 0f, 1f, 0f, true);
            if (survivalWave >= targetScore) {
                endMatch(true);
            }
        }
        if (localPlayer != null && !localPlayer.alive) {
            endMatch(false);
        }
    }

    private void checkScoreVictory() {
        if (alphaScore >= targetScore) endMatch(true);
        else if (bravoScore >= targetScore) endMatch(false);
    }

    private void endMatch(boolean won) {
        if (matchEnded) return;
        matchEnded = true;
        playerWon = won;
        playSfx(won ? SoundEngine.Sfx.VICTORY : SoundEngine.Sfx.DEFEAT, 0f, 0f, 0f, true);

        int xp = won ? 220 : 110;
        int cr = won ? 95 : 45;
        if (localPlayer != null) {
            xp += localPlayer.kills * 25 + localPlayer.objectives * 35;
            cr += localPlayer.kills * 8;
        }
        if (saveData != null && mode != GameMode.TRAINING_RANGE) {
            saveData.matchesPlayed++;
            if (won) saveData.matchesWon++;
            saveData.xp += xp;
            saveData.credits += cr;
            if (localPlayer != null) {
                saveData.totalKills += localPlayer.kills;
                saveData.totalDeaths += localPlayer.deaths;
                saveData.totalShotsFired += localPlayer.shotsFired;
                saveData.totalShotsHit += localPlayer.shotsHit;
                saveData.totalObjectives += localPlayer.objectives;
                saveData.addWeaponMasteryXp(localPlayer.primaryWeaponId, localPlayer.kills * 35 + 40);
                saveData.addMissionProgress("daily_elims", localPlayer.kills);
                saveData.addMissionProgress("weekly_elims", localPlayer.kills);
                saveData.addMissionProgress("daily_obj", localPlayer.objectives);
            }
            saveData.addMissionProgress("daily_match", 1);
            if (won) saveData.addMissionProgress("weekly_wins", 1);
            if (mode == GameMode.SURVIVAL || mode == GameMode.COOP_SURVIVAL) {
                saveData.bestSurvivalWave = Math.max(saveData.bestSurvivalWave, survivalWave);
                saveData.addMissionProgress("weekly_wave", survivalWave);
            }
            MissionCatalog.checkAchievements(saveData);
        }
        if (listener != null) listener.onMatchFinished(won, xp, cr);
    }

    private void trackTutorial(InputState in, Combatant p) {
        if (!tutorialMode) return;
        if (Math.abs(in.moveX) > 0.2f || Math.abs(in.moveY) > 0.2f) tutMoved = true;
        if (Math.abs(in.lookDeltaX) > 0.5f || Math.abs(in.lookDeltaY) > 0.5f) tutLooked = true;
        if (in.aimHeld) tutAimed = true;
        if (in.jumpReq) tutJumped = true;
        if (in.crouchToggleReq) tutCrouched = true;
        if (tutorialStep == 0 && tutMoved) tutorialStep = 1;
        else if (tutorialStep == 1 && tutLooked) tutorialStep = 2;
        else if (tutorialStep == 2 && tutAimed && tutShot) tutorialStep = 3;
        else if (tutorialStep == 3 && tutReloaded) tutorialStep = 4;
        else if (tutorialStep == 4 && (tutJumped || tutCrouched)) {
            tutorialStep = 5;
            if (saveData != null) {
                saveData.tutorialCompleted = true;
                MissionCatalog.checkAchievements(saveData);
            }
        }
    }

    public String getTutorialPrompt() {
        if (!tutorialMode) return "";
        switch (tutorialStep) {
            case 0: return "TUTORIAL 1/5: Use the LEFT JOYSTICK to move.";
            case 1: return "TUTORIAL 2/5: Drag the RIGHT side to aim the camera.";
            case 2: return "TUTORIAL 3/5: Hold AIM and FIRE at a moving target.";
            case 3: return "TUTORIAL 4/5: Tap RELOAD to refill your magazine.";
            case 4: return "TUTORIAL 5/5: Tap JUMP or CROUCH to test mobility.";
            default: return "TRAINING COMPLETE! Shoot targets or leave anytime.";
        }
    }

    private boolean isWinner(Combatant c) {
        return playerWon ? c.team == 0 : c.team == 1;
    }

    public void spawnTracer(float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float b) {
        for (WorldObjects.Tracer t : tracers) {
            if (!t.active) {
                t.active = true;
                t.x0 = x0; t.y0 = y0; t.z0 = z0;
                t.x1 = x1; t.y1 = y1; t.z1 = z1;
                t.r = r; t.g = g; t.b = b;
                t.maxLife = 0.09f; t.life = t.maxLife;
                return;
            }
        }
    }

    public void spawnSparks(float x, float y, float z, float r, float g, float b, int count) {
        int spawned = 0;
        for (WorldObjects.Particle p : particles) {
            if (!p.active) {
                p.active = true;
                p.x = x; p.y = y; p.z = z;
                p.vx = (rnd.nextFloat() * 2f - 1f) * 4.5f;
                p.vy = rnd.nextFloat() * 4.2f + 1.0f;
                p.vz = (rnd.nextFloat() * 2f - 1f) * 4.5f;
                p.r = r; p.g = g; p.b = b; p.a = 1f;
                p.size = 0.14f + rnd.nextFloat() * 0.12f;
                p.maxLife = 0.35f + rnd.nextFloat() * 0.25f;
                p.life = p.maxLife;
                p.gravity = -12f;
                if (++spawned >= count) return;
            }
        }
    }

    private void updateTracers(float dt) {
        for (WorldObjects.Tracer t : tracers) {
            if (!t.active) continue;
            t.life -= dt;
            if (t.life <= 0f) t.active = false;
        }
    }

    private void updateParticles(float dt) {
        for (WorldObjects.Particle p : particles) {
            if (!p.active) continue;
            p.life -= dt;
            if (p.life <= 0f) { p.active = false; continue; }
            p.vy += p.gravity * dt;
            p.x += p.vx * dt;
            p.y = Math.max(0.05f, p.y + p.vy * dt);
            p.z += p.vz * dt;
        }
    }

    private void playSfx(SoundEngine.Sfx sfx, float x, float y, float z, boolean local) {
        if (listener != null) listener.onPlaySound(sfx, x, y, z, local);
    }

    private static float dist(Combatant a, Combatant b) {
        float dx = a.x - b.x, dz = a.z - b.z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    private static float raySphereDist(float ox, float oy, float oz, float dx, float dy, float dz,
                                       float cx, float cy, float cz, float radius) {
        float lx = ox - cx, ly = oy - cy, lz = oz - cz;
        float b = lx * dx + ly * dy + lz * dz;
        float c = lx * lx + ly * ly + lz * lz - radius * radius;
        float disc = b * b - c;
        if (disc < 0f) return -1f;
        float t = -b - (float) Math.sqrt(disc);
        return t >= 0f ? t : -1f;
    }

    public GameHudSnapshot buildHudSnapshot(String perfStats, String netStatus, int pingMs) {
        GameHudSnapshot s = new GameHudSnapshot();
        if (localPlayer != null) {
            s.health = localPlayer.health;
            s.maxHealth = localPlayer.maxHealth;
            s.armor = localPlayer.armor;
            s.maxArmor = localPlayer.maxArmor;
            s.stamina = localPlayer.stamina;
            s.mag = localPlayer.getActiveMag();
            s.magMax = localPlayer.getEffectiveMagSize();
            s.reserve = localPlayer.getActiveReserve();
            s.weaponName = localPlayer.getActiveWeapon().name;
            s.equipName = localPlayer.getEquipment().name;
            s.equipCooldown = localPlayer.equipmentCooldown;
            s.reloading = localPlayer.reloading;
            s.crouched = localPlayer.crouched;
            s.aiming = localPlayer.aiming;
            s.sniperScoped = localPlayer.alive && localPlayer.aiming && !localPlayer.reloading
                    && localPlayer.getActiveWeapon().weaponClass == WeaponDef.WeaponClass.RAIL;
            s.alive = localPlayer.alive;
            s.respawnTimer = localPlayer.respawnTimer;
            s.playerYawDeg = localPlayer.yawDeg;
            float spreadBase = localPlayer.aiming ? 9f : 19f;
            s.crosshairSpreadPx = spreadBase + localPlayer.spreadBloom * 12f + localPlayer.moveSpeed * 1.4f;

            for (Combatant o : combatants) {
                if (!o.alive || o.id == localPlayer.id) continue;
                boolean ally = !mode.freeForAll && o.team == localPlayer.team;
                if (ally || o.scannedTimer > 0f || o.muzzleFlashTimer > 0f) {
                    s.radarBlips.add(new GameHudSnapshot.RadarBlip(
                            o.x - localPlayer.x, o.z - localPlayer.z,
                            ally ? 0xFF2F9BFF : 0xFFFF3B5C, false, ""));
                }
            }
            for (WorldObjects.ObjectivePoint op : objectives) {
                if (!op.active) continue;
                int col = op.ownerTeam == 0 ? 0xFF2F9BFF : (op.ownerTeam == 1 ? 0xFFFF3B5C : 0xFFFFB300);
                s.radarBlips.add(new GameHudSnapshot.RadarBlip(op.x - localPlayer.x, op.z - localPlayer.z, col, true, op.label));
            }
            if (payload.enabled) {
                s.radarBlips.add(new GameHudSnapshot.RadarBlip(payload.x - localPlayer.x, payload.z - localPlayer.z, 0xFF00D4FF, true, "P"));
            }
        }
        s.hitMarkerTimer = hitMarkerTimer;
        s.hitMarkerHeadshot = hitMarkerHeadshot;
        s.aimAssistLocked = aimAssistLocked;
        s.matchCash = matchCash;
        s.damageDirTimer = damageDirTimer;
        s.damageDirAngleRad = damageDirAngleRad;
        s.alphaScore = alphaScore;
        s.bravoScore = bravoScore;
        s.targetScore = targetScore;
        s.timeRemainingSec = timeRemainingSec;
        s.survivalWave = survivalWave;
        s.matchEnded = matchEnded;
        s.playerWon = playerWon;
        s.statusBanner = statusBanner;
        s.tutorialPrompt = getTutorialPrompt();
        s.perfStats = perfStats != null ? perfStats : "";
        s.netStatus = netStatus != null ? netStatus : "";
        s.pingMs = pingMs;

        for (WorldObjects.KillFeedEntry k : killFeed) {
            s.killFeed.add(k.killer + (k.headshot ? " [HS] " : " > ") + k.victim + " (" + k.weapon + ")");
        }

        List<Combatant> sorted = new ArrayList<>(combatants);
        Collections.sort(sorted, Comparator.comparingInt((Combatant c) -> -c.score));
        for (Combatant c : sorted) {
            s.scoreboard.add(new GameHudSnapshot.ScoreboardRow(
                    c.name, c.team, c.kills, c.deaths, c.objectives, c.score, c.isLocalPlayer));
        }
        return s;
    }
}
