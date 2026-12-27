package com.tap.fps.game;

public enum GameMode {
    TEAM_ELIMINATION("Team Elimination", "Eliminate hostiles to reach the score limit.", 25, 3, true, false),
    CAPTURE_POINTS("Capture Points", "Control A, B, and C beacons to earn score.", 150, 4, true, false),
    HOLD_ZONE("Hold Zone", "Contest and secure the rotating tactical zone.", 120, 4, true, false),
    ESCORT("Payload Escort", "Escort or stop the armored relay cart.", 100, 4, true, false),
    SURVIVAL("Survival", "Hold off escalating hostile bot waves.", 10, 5, true, false),
    DUEL_1V1("1v1 Duel", "Pure head-to-head tactical duel.", 10, 3, false, false),
    TEAM_2V2("2v2 Tactical", "Tight squad combat match.", 20, 3, true, false),
    TEAM_3V3("3v3 Skirmish", "Balanced team firefight.", 30, 4, true, false),
    FREE_FOR_ALL("Free-For-All", "Every operative for themselves.", 18, 4, false, true),
    COOP_SURVIVAL("Co-op Survival", "Squad up against endless AI waves.", 10, 5, true, false),
    TRAINING_RANGE("Training Range", "Practice recoil & moving targets with tutorial.", 99, 10, false, false);

    public final String title;
    public final String description;
    public final int targetScore;
    public final int defaultMinutes;
    public final boolean teamBased;
    public final boolean freeForAll;

    GameMode(String title, String description, int targetScore, int defaultMinutes, boolean teamBased, boolean freeForAll) {
        this.title = title;
        this.description = description;
        this.targetScore = targetScore;
        this.defaultMinutes = defaultMinutes;
        this.teamBased = teamBased;
        this.freeForAll = freeForAll;
    }

    public static GameMode fromOrdinalSafe(int idx) {
        GameMode[] vals = values();
        if (idx < 0 || idx >= vals.length) return TEAM_ELIMINATION;
        return vals[idx];
    }
}
