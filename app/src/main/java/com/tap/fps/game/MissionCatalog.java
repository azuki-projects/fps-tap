package com.tap.fps.game;

import com.tap.fps.save.SaveData;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class MissionCatalog {
    public static class MissionDef {
        public final String id;
        public final String title;
        public final boolean weekly;
        public final int goal;
        public final int rewardXp;
        public final int rewardCredits;

        public MissionDef(String id, String title, boolean weekly, int goal, int rewardXp, int rewardCredits) {
            this.id = id;
            this.title = title;
            this.weekly = weekly;
            this.goal = goal;
            this.rewardXp = rewardXp;
            this.rewardCredits = rewardCredits;
        }
    }

    public static class AchievementDef {
        public final String id;
        public final String title;
        public final String description;

        public AchievementDef(String id, String title, String description) {
            this.id = id;
            this.title = title;
            this.description = description;
        }
    }

    private static final List<MissionDef> MISSIONS = Collections.unmodifiableList(Arrays.asList(
            new MissionDef("daily_elims", "Score 10 Eliminations", false, 10, 180, 90),
            new MissionDef("daily_match", "Complete 2 Matches", false, 2, 160, 80),
            new MissionDef("daily_obj", "Capture or Hold 3 Objectives", false, 3, 200, 110),
            new MissionDef("weekly_wins", "Win 5 Matches", true, 5, 450, 220),
            new MissionDef("weekly_elims", "Score 50 Eliminations", true, 50, 520, 260),
            new MissionDef("weekly_wave", "Survive 4 Waves in Survival", true, 4, 480, 240)
    ));

    private static final List<AchievementDef> ACHIEVEMENTS = Collections.unmodifiableList(Arrays.asList(
            new AchievementDef("ach_first_blood", "First Contact", "Score your first elimination."),
            new AchievementDef("ach_victor", "Match Victor", "Win your first match."),
            new AchievementDef("ach_sharpshooter", "Marksman Trained", "Complete the Training Range tutorial."),
            new AchievementDef("ach_veteran", "Field Veteran", "Play 10 matches across any mode."),
            new AchievementDef("ach_collector", "Quartermaster", "Unlock 4 cosmetic skins."),
            new AchievementDef("ach_survivor", "Iron Resolve", "Reach Wave 5 in Survival mode.")
    ));

    private MissionCatalog() {}

    public static List<MissionDef> getMissions() { return MISSIONS; }
    public static List<AchievementDef> getAchievements() { return ACHIEVEMENTS; }

    public static void checkAchievements(SaveData d) {
        if (d.totalKills >= 1) d.unlockedAchievements.add("ach_first_blood");
        if (d.matchesWon >= 1) d.unlockedAchievements.add("ach_victor");
        if (d.tutorialCompleted) d.unlockedAchievements.add("ach_sharpshooter");
        if (d.matchesPlayed >= 10) d.unlockedAchievements.add("ach_veteran");
        if (d.unlockedCosmetics.size() >= 4) d.unlockedAchievements.add("ach_collector");
        if (d.bestSurvivalWave >= 5) d.unlockedAchievements.add("ach_survivor");
    }
}
