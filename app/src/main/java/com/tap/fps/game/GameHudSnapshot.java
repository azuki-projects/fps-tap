package com.tap.fps.game;

import java.util.ArrayList;
import java.util.List;

public class GameHudSnapshot {
    public static class ScoreboardRow {
        public final String name;
        public final int team;
        public final int kills, deaths, objectives, score;
        public final boolean isLocal;

        public ScoreboardRow(String name, int team, int kills, int deaths, int objectives, int score, boolean isLocal) {
            this.name = name; this.team = team; this.kills = kills;
            this.deaths = deaths; this.objectives = objectives; this.score = score; this.isLocal = isLocal;
        }
    }

    public static class RadarBlip {
        public final float relX, relZ; // relative to player in world meters
        public final int color;
        public final boolean isObjective;
        public final String label;

        public RadarBlip(float relX, float relZ, int color, boolean isObjective, String label) {
            this.relX = relX; this.relZ = relZ; this.color = color;
            this.isObjective = isObjective; this.label = label;
        }
    }

    public static class ScreenMarker {
        public final float screenX, screenY;
        public final String label;
        public final int color;
        public final float distMeters;

        public ScreenMarker(float screenX, float screenY, String label, int color, float distMeters) {
            this.screenX = screenX; this.screenY = screenY;
            this.label = label; this.color = color; this.distMeters = distMeters;
        }
    }

    public float health = 100f, maxHealth = 100f;
    public float armor = 50f, maxArmor = 50f;
    public float stamina = 100f;
    public int mag = 30, reserve = 150, magMax = 30;
    public String weaponName = "Kestrel-7 Pulse";
    public String equipName = "Aegis Barrier";
    public float equipCooldown = 0f;
    public boolean reloading = false;
    public boolean crouched = false;
    public boolean aiming = false;
    public boolean sniperScoped = false;
    public boolean alive = true;
    public float respawnTimer = 0f;
    public float crosshairSpreadPx = 18f;
    public float hitMarkerTimer = 0f;
    public boolean hitMarkerHeadshot = false;
    public boolean aimAssistLocked = false;
    public int matchCash = 500;
    public float damageDirTimer = 0f;
    public float damageDirAngleRad = 0f;

    public int alphaScore = 0;
    public int bravoScore = 0;
    public int targetScore = 25;
    public float timeRemainingSec = 180f;
    public int survivalWave = 1;
    public float playerYawDeg = 0f;
    public boolean matchEnded = false;
    public boolean playerWon = false;
    public String statusBanner = "";
    public String tutorialPrompt = "";
    public String perfStats = "";
    public String netStatus = "";
    public int pingMs = 0;

    public final List<String> killFeed = new ArrayList<>();
    public final List<ScoreboardRow> scoreboard = new ArrayList<>();
    public final List<RadarBlip> radarBlips = new ArrayList<>();
    public final List<ScreenMarker> screenMarkers = new ArrayList<>();
}
