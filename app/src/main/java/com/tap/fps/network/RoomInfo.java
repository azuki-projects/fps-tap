package com.tap.fps.network;

import com.tap.fps.game.GameMode;
import com.tap.fps.maps.MapId;

public class RoomInfo {
    public String roomName;
    public String hostName;
    public String hostIp;
    public String roomCode;
    public MapId mapId;
    public GameMode mode;
    public int playerCount;
    public int maxPlayers;
    public int botCount;
    public int matchMinutes;
    public int pingMs;
    public long lastSeenMs;

    public RoomInfo(String roomName, String hostName, String hostIp, String roomCode,
                    MapId mapId, GameMode mode, int playerCount, int maxPlayers,
                    int botCount, int matchMinutes, int pingMs) {
        this.roomName = roomName;
        this.hostName = hostName;
        this.hostIp = hostIp;
        this.roomCode = roomCode;
        this.mapId = mapId;
        this.mode = mode;
        this.playerCount = playerCount;
        this.maxPlayers = maxPlayers;
        this.botCount = botCount;
        this.matchMinutes = matchMinutes;
        this.pingMs = pingMs;
        this.lastSeenMs = System.currentTimeMillis();
    }
}
