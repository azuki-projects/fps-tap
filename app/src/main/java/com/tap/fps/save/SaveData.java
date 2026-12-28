package com.tap.fps.save;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class SaveData {
    public String playerName = "Operator";
    public int xp = 0;
    public int credits = 600;
    public int matchesPlayed = 0;
    public int matchesWon = 0;
    public int totalKills = 0;
    public int totalDeaths = 0;
    public int totalShotsFired = 0;
    public int totalShotsHit = 0;
    public int totalObjectives = 0;
    public int bestSurvivalWave = 0;
    public boolean tutorialCompleted = false;

    public String selectedCharacterId = "VANGUARD";
    public String selectedOutfitSkinId = "STANDARD";
    public String primaryWeaponId = "AR_KESTREL";
    public String secondaryWeaponId = "PISTOL_SIDEARM";
    public String selectedAttachmentId = "OPTIC_REFLEX";
    public String selectedWeaponSkinId = "STANDARD_SLATE";
    public String selectedEquipmentId = "SHIELD_AEGIS";

    public final Map<String, Integer> weaponMasteryXp = new HashMap<>();
    public final Map<String, Integer> missionProgress = new HashMap<>();
    public final Set<String> claimedMissions = new HashSet<>();
    public final Set<String> unlockedCosmetics = new HashSet<>();
    public final Set<String> unlockedWeapons = new HashSet<>();
    public final Set<String> unlockedAchievements = new HashSet<>();
    public GameSettings settings = new GameSettings();
    public String lastServerIp = "10.0.2.2";
    public int lastServerPort = 7777;
    public final List<String> savedServers = new ArrayList<>();
    public long lastSavedMs = 0L;

    public void rememberServer(String ip, int port) {
        if (ip == null || ip.trim().isEmpty() || port < 1 || port > 65535) return;
        String cleanIp = ip.trim();
        lastServerIp = cleanIp;
        lastServerPort = port;
        String entry = cleanIp + ":" + port;
        savedServers.remove(entry);
        savedServers.add(0, entry);
        while (savedServers.size() > 6) savedServers.remove(savedServers.size() - 1);
    }

    public SaveData() {
        unlockedCosmetics.add("STANDARD");
        unlockedCosmetics.add("STANDARD_SLATE");
        unlockedCosmetics.add("DESERT_SAND");
        unlockedWeapons.add("AR_KESTREL");
        unlockedWeapons.add("SMG_VIPER");
        unlockedWeapons.add("PISTOL_SIDEARM");
    }

    public int getLevel() {
        return 1 + (int) Math.floor(Math.sqrt(xp / 250.0));
    }

    public int getXpForNextLevel() {
        int next = getLevel();
        return next * next * 250;
    }

    public int getXpForCurrentLevel() {
        int lvl = getLevel() - 1;
        return lvl * lvl * 250;
    }

    public int getWeaponMasteryLevel(String weaponId) {
        Integer wxp = weaponMasteryXp.get(weaponId);
        int val = wxp == null ? 0 : wxp;
        return 1 + val / 150;
    }

    public void addWeaponMasteryXp(String weaponId, int delta) {
        if (weaponId == null || delta <= 0) return;
        int cur = weaponMasteryXp.containsKey(weaponId) ? weaponMasteryXp.get(weaponId) : 0;
        weaponMasteryXp.put(weaponId, cur + delta);
    }

    public int getMissionProgress(String id) {
        Integer v = missionProgress.get(id);
        return v == null ? 0 : v;
    }

    public void addMissionProgress(String id, int delta) {
        missionProgress.put(id, getMissionProgress(id) + delta);
    }

    public float getKdRatio() {
        if (totalDeaths == 0) return totalKills;
        return (float) totalKills / (float) totalDeaths;
    }

    public float getAccuracyPct() {
        if (totalShotsFired == 0) return 0f;
        return Math.min(100f, (100f * totalShotsHit) / totalShotsFired);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("version", 1);
        o.put("playerName", playerName);
        o.put("xp", xp);
        o.put("credits", credits);
        o.put("matchesPlayed", matchesPlayed);
        o.put("matchesWon", matchesWon);
        o.put("totalKills", totalKills);
        o.put("totalDeaths", totalDeaths);
        o.put("totalShotsFired", totalShotsFired);
        o.put("totalShotsHit", totalShotsHit);
        o.put("totalObjectives", totalObjectives);
        o.put("bestSurvivalWave", bestSurvivalWave);
        o.put("tutorialCompleted", tutorialCompleted);
        o.put("selectedCharacterId", selectedCharacterId);
        o.put("selectedOutfitSkinId", selectedOutfitSkinId);
        o.put("primaryWeaponId", primaryWeaponId);
        o.put("secondaryWeaponId", secondaryWeaponId);
        o.put("selectedAttachmentId", selectedAttachmentId);
        o.put("selectedWeaponSkinId", selectedWeaponSkinId);
        o.put("selectedEquipmentId", selectedEquipmentId);
        o.put("lastSavedMs", System.currentTimeMillis());

        JSONObject masteryObj = new JSONObject();
        for (Map.Entry<String, Integer> e : weaponMasteryXp.entrySet()) {
            masteryObj.put(e.getKey(), e.getValue());
        }
        o.put("weaponMasteryXp", masteryObj);

        JSONObject missionObj = new JSONObject();
        for (Map.Entry<String, Integer> e : missionProgress.entrySet()) {
            missionObj.put(e.getKey(), e.getValue());
        }
        o.put("missionProgress", missionObj);

        o.put("claimedMissions", toJsonArray(claimedMissions));
        o.put("unlockedCosmetics", toJsonArray(unlockedCosmetics));
        o.put("unlockedWeapons", toJsonArray(unlockedWeapons));
        o.put("unlockedAchievements", toJsonArray(unlockedAchievements));
        o.put("settings", settings.toJson());
        o.put("lastServerIp", lastServerIp);
        o.put("lastServerPort", lastServerPort);
        JSONArray srvArr = new JSONArray();
        for (String s : savedServers) srvArr.put(s);
        o.put("savedServers", srvArr);
        return o;
    }

    public static SaveData fromJson(JSONObject o) {
        SaveData d = new SaveData();
        if (o == null) return d;
        String name = o.optString("playerName", "Operator").trim();
        d.playerName = name.isEmpty() ? "Operator" : name.substring(0, Math.min(18, name.length()));
        d.xp = Math.max(0, o.optInt("xp", 0));
        d.credits = Math.max(0, o.optInt("credits", 600));
        d.matchesPlayed = Math.max(0, o.optInt("matchesPlayed", 0));
        d.matchesWon = Math.max(0, o.optInt("matchesWon", 0));
        d.totalKills = Math.max(0, o.optInt("totalKills", 0));
        d.totalDeaths = Math.max(0, o.optInt("totalDeaths", 0));
        d.totalShotsFired = Math.max(0, o.optInt("totalShotsFired", 0));
        d.totalShotsHit = Math.max(0, o.optInt("totalShotsHit", 0));
        d.totalObjectives = Math.max(0, o.optInt("totalObjectives", 0));
        d.bestSurvivalWave = Math.max(0, o.optInt("bestSurvivalWave", 0));
        d.tutorialCompleted = o.optBoolean("tutorialCompleted", false);
        d.selectedCharacterId = o.optString("selectedCharacterId", "VANGUARD");
        d.selectedOutfitSkinId = o.optString("selectedOutfitSkinId", "STANDARD");
        d.primaryWeaponId = o.optString("primaryWeaponId", "AR_KESTREL");
        d.secondaryWeaponId = o.optString("secondaryWeaponId", "PISTOL_SIDEARM");
        d.selectedAttachmentId = o.optString("selectedAttachmentId", "OPTIC_REFLEX");
        d.selectedWeaponSkinId = o.optString("selectedWeaponSkinId", "STANDARD_SLATE");
        d.selectedEquipmentId = o.optString("selectedEquipmentId", "SHIELD_AEGIS");
        d.lastSavedMs = o.optLong("lastSavedMs", 0L);

        readIntMap(o.optJSONObject("weaponMasteryXp"), d.weaponMasteryXp);
        readIntMap(o.optJSONObject("missionProgress"), d.missionProgress);
        readStringSet(o.optJSONArray("claimedMissions"), d.claimedMissions);
        readStringSet(o.optJSONArray("unlockedCosmetics"), d.unlockedCosmetics);
        readStringSet(o.optJSONArray("unlockedWeapons"), d.unlockedWeapons);
        d.unlockedCosmetics.add("STANDARD");
        d.unlockedCosmetics.add("STANDARD_SLATE");
        d.unlockedWeapons.add("AR_KESTREL");
        d.unlockedWeapons.add("SMG_VIPER");
        d.unlockedWeapons.add("PISTOL_SIDEARM");
        d.unlockedWeapons.add(d.primaryWeaponId);
        d.unlockedWeapons.add(d.secondaryWeaponId);
        readStringSet(o.optJSONArray("unlockedAchievements"), d.unlockedAchievements);
        d.settings = GameSettings.fromJson(o.optJSONObject("settings"));
        d.lastServerIp = o.optString("lastServerIp", "10.0.2.2");
        d.lastServerPort = Math.max(1, Math.min(65535, o.optInt("lastServerPort", 7777)));
        JSONArray srvArr = o.optJSONArray("savedServers");
        if (srvArr != null) {
            for (int i = 0; i < srvArr.length() && d.savedServers.size() < 6; i++) {
                String entry = srvArr.optString(i, "");
                if (!entry.isEmpty() && !d.savedServers.contains(entry)) d.savedServers.add(entry);
            }
        }
        return d;
    }

    private static JSONArray toJsonArray(Set<String> set) {
        JSONArray a = new JSONArray();
        for (String s : set) a.put(s);
        return a;
    }

    private static void readIntMap(JSONObject obj, Map<String, Integer> map) {
        if (obj == null) return;
        Iterator<String> it = obj.keys();
        while (it.hasNext()) {
            String k = it.next();
            map.put(k, Math.max(0, obj.optInt(k, 0)));
        }
    }

    private static void readStringSet(JSONArray arr, Set<String> set) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            String s = arr.optString(i, null);
            if (s != null && !s.isEmpty()) set.add(s);
        }
    }
}
