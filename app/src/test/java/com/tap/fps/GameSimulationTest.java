package com.tap.fps;

import com.tap.fps.ai.BotDifficulty;
import com.tap.fps.controls.InputState;
import com.tap.fps.game.GameMode;
import com.tap.fps.game.GameSimulation;
import com.tap.fps.maps.LightingVariant;
import com.tap.fps.maps.MapId;
import com.tap.fps.network.LanUtils;
import com.tap.fps.network.NetProtocol;
import com.tap.fps.save.GameSettings;
import com.tap.fps.save.SaveData;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameSimulationTest {
    @Test
    public void testMatchInitializationAndTick() {
        SaveData save = new SaveData();
        GameSettings settings = new GameSettings();
        GameSimulation sim = new GameSimulation();
        sim.startMatch(MapId.COASTAL_TOWN, LightingVariant.DAYLIGHT, GameMode.TEAM_ELIMINATION,
                3, BotDifficulty.REGULAR, 2, save, false);
        assertNotNull(sim.localPlayer);
        assertEquals(4, sim.combatants.size());
        InputState input = new InputState();
        input.moveY = 1.0f;
        float startZ = sim.localPlayer.z;
        for (int i = 0; i < 10; i++) {
            sim.step(0.016f, input, settings);
        }
        assertNotEquals(startZ, sim.localPlayer.z, 0.001f);
    }

    @Test
    public void testProtocolValidationAndIpv4Check() {
        assertTrue(NetProtocol.isValidLine("FLOPS1|PING|12345"));
        assertFalse(NetProtocol.isValidLine("BAD|PING|123"));
        assertEquals("hello world", NetProtocol.sanitizeText("hello|world\n", 20));
        assertTrue(LanUtils.isValidIpv4("192.168.43.1"));
        assertFalse(LanUtils.isValidIpv4("999.168.1.1"));
        assertFalse(LanUtils.isValidIpv4("not-an-ip"));
    }

    @Test
    public void testSaveDataLevelProgression() {
        SaveData d = new SaveData();
        assertEquals(1, d.getLevel());
        d.xp = 1000;
        assertEquals(3, d.getLevel());
        d.addWeaponMasteryXp("AR_KESTREL", 300);
        assertEquals(3, d.getWeaponMasteryLevel("AR_KESTREL"));
    }

    @Test
    public void testBotTurnsTowardEnemyAndFires() {
        SaveData save = new SaveData();
        GameSettings settings = new GameSettings();
        GameSimulation sim = new GameSimulation();
        sim.startMatch(MapId.COASTAL_TOWN, LightingVariant.DAYLIGHT, GameMode.TEAM_ELIMINATION,
                1, BotDifficulty.VETERAN, 2, save, false);

        com.tap.fps.entities.Combatant bot = null;
        for (com.tap.fps.entities.Combatant c : sim.combatants) {
            if (c.isBot && c.team != sim.localPlayer.team) {
                bot = c;
                break;
            }
        }
        assertNotNull(bot);
        // Place bot and player face-to-face in clear open space with bot initially facing away (180 deg off)
        sim.localPlayer.x = 0f; sim.localPlayer.y = 0f; sim.localPlayer.z = 0f;
        bot.x = 0f; bot.y = 0f; bot.z = 12f;
        // Enemy direction from bot is (0, 0, -12) -> desiredYaw = 180 deg; start bot at yaw = 60 deg
        bot.yawDeg = 60f;
        bot.pitchDeg = 0f;

        com.tap.fps.ai.BotController bc = new com.tap.fps.ai.BotController(42L);
        InputState out = bc.think(bot, sim.combatants, sim.map, sim.objectives, sim.payload,
                BotDifficulty.VETERAN, com.tap.fps.ai.BotController.SquadCommand.ATTACK, null, false, 0.05f);
        // GameSimulation subtracts lookDeltaX from yawDeg: to increase yaw from 60 toward 180, lookDeltaX must be negative!
        assertTrue("Expected negative lookDeltaX to turn yaw toward 180 deg, got " + out.lookDeltaX, out.lookDeltaX < 0f);
    }

    @Test
    public void testSlowAutoAimWhenCrosshairNearEnemy() {
        SaveData save = new SaveData();
        GameSettings settings = new GameSettings();
        settings.aimAssist = 0.7f;
        GameSimulation sim = new GameSimulation();
        sim.startMatch(MapId.COASTAL_TOWN, LightingVariant.DAYLIGHT, GameMode.TEAM_ELIMINATION,
                1, BotDifficulty.REGULAR, 2, save, false);

        com.tap.fps.entities.Combatant enemy = null;
        for (com.tap.fps.entities.Combatant c : sim.combatants) {
            if (c.isBot && c.team != sim.localPlayer.team) {
                enemy = c;
                break;
            }
        }
        assertNotNull(enemy);
        for (com.tap.fps.entities.Combatant c : sim.combatants) {
            if (c != sim.localPlayer && c != enemy) {
                c.alive = false;
            }
        }
        sim.localPlayer.x = 0f; sim.localPlayer.y = 0f; sim.localPlayer.z = 8f;
        // Enemy straight along +Z is yaw 0; start player slightly off at yaw = 10 deg (within near-crosshair cone)
        sim.localPlayer.yawDeg = 10f;
        sim.localPlayer.pitchDeg = 0f;
        enemy.x = 0f; enemy.y = 0f; enemy.z = 18f;

        InputState idle = new InputState();
        sim.step(0.05f, idle, settings);

        assertTrue("Expected aimAssistLocked to trigger near enemy", sim.aimAssistLocked);
        assertTrue("Expected yaw to move slowly toward 0 deg, got " + sim.localPlayer.yawDeg,
                sim.localPlayer.yawDeg < 10f && sim.localPlayer.yawDeg > 0f);
    }

    @Test
    public void testInMatchShopWeaponPurchase() {
        SaveData save = new SaveData();
        GameSimulation sim = new GameSimulation();
        sim.startMatch(MapId.COASTAL_TOWN, LightingVariant.DAYLIGHT, GameMode.TEAM_ELIMINATION,
                1, BotDifficulty.REGULAR, 2, save, false);
        int startCash = sim.matchCash;
        assertTrue(sim.buyWeaponInMatch("SG_BREACHER"));
        assertEquals("SG_BREACHER", sim.localPlayer.primaryWeaponId);
        assertTrue(sim.matchCash < startCash);
        // Refill ammo
        assertTrue(sim.buySupplyInMatch("AMMO"));
    }

    @Test
    public void testSniperReleaseToFireOneHitKill() {
        SaveData save = new SaveData();
        save.primaryWeaponId = "SNIPER_VANGUARD";
        save.unlockedWeapons.add("SNIPER_VANGUARD");
        GameSettings settings = new GameSettings();
        settings.sniperReleaseFire = true;
        settings.aimAssist = 0f;

        GameSimulation sim = new GameSimulation();
        sim.startMatch(MapId.COASTAL_TOWN, LightingVariant.DAYLIGHT, GameMode.TEAM_ELIMINATION,
                1, BotDifficulty.REGULAR, 2, save, false);

        com.tap.fps.entities.Combatant enemy = null;
        for (com.tap.fps.entities.Combatant c : sim.combatants) {
            if (c.isBot && c.team != sim.localPlayer.team) {
                enemy = c;
                break;
            }
        }
        assertNotNull(enemy);
        // Clear line of sight north of fountain
        sim.localPlayer.x = 0f; sim.localPlayer.y = 0f; sim.localPlayer.z = 8f;
        sim.localPlayer.yawDeg = 0f; sim.localPlayer.pitchDeg = -2.5f;
        enemy.x = 0f; enemy.y = 0f; enemy.z = 18f;
        enemy.health = 100f; enemy.armor = 50f;
        int startMag = sim.localPlayer.primaryMag;

        // Holding scope does NOT fire yet
        InputState holdScope = new InputState();
        holdScope.scopeHold = true;
        sim.step(0.05f, holdScope, settings);
        assertTrue(sim.localPlayer.aiming);
        assertEquals(startMag, sim.localPlayer.primaryMag);
        assertTrue(sim.buildHudSnapshot("", "", 0).sniperScoped);

        // Releasing triggers 1-hit kill shot!
        InputState releaseShot = new InputState();
        releaseShot.fireReleaseShot = true;
        sim.step(0.05f, releaseShot, settings);
        assertEquals(startMag - 1, sim.localPlayer.primaryMag);
        assertFalse("Expected 1-hit kill on enemy with 100 HP + 50 Armor", enemy.alive);
    }

    @Test
    public void testGameSettingsLayoutAndFpsPersistence() {
        GameSettings s = new GameSettings();
        s.targetFps = 120;
        s.renderScaleOverride = 0.75f;
        s.drawDistanceScale = 1.25f;
        s.shadowsEnabled = false;
        s.weatherEnabled = false;
        s.sniperReleaseFire = true;
        s.graphicsPreset = com.tap.fps.performance.QualityPreset.ULTRA;
        s.setControlLayout("fire", -42.5f, 18.0f, 1.35f);
        // Clamping test
        s.setControlLayout("jump", 999f, -999f, 4.0f);

        assertEquals(120, s.targetFps);
        assertEquals(com.tap.fps.performance.QualityPreset.ULTRA, s.graphicsPreset);
        assertEquals(0.75f, s.renderScaleOverride, 0.001f);
        assertEquals(1.25f, s.drawDistanceScale, 0.001f);
        assertFalse(s.shadowsEnabled);
        assertFalse(s.weatherEnabled);
        assertTrue(s.sniperReleaseFire);

        float[] fireLayout = s.getControlLayout("fire");
        assertEquals(-42.5f, fireLayout[0], 0.01f);
        assertEquals(18.0f, fireLayout[1], 0.01f);
        assertEquals(1.35f, fireLayout[2], 0.01f);

        float[] jumpLayout = s.getControlLayout("jump");
        assertEquals(600f, jumpLayout[0], 0.01f);
        assertEquals(-400f, jumpLayout[1], 0.01f);
        assertEquals(1.60f, jumpLayout[2], 0.01f);

        s.resetHudLayout();
        float[] resetFire = s.getControlLayout("fire");
        assertEquals(0f, resetFire[0], 0.01f);
        assertEquals(1f, resetFire[2], 0.01f);
    }
}
