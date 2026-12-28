package com.tap.fps.network;

import com.tap.fps.entities.Combatant;
import com.tap.fps.game.GameMode;
import com.tap.fps.game.GameSimulation;
import com.tap.fps.maps.MapId;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Pure-Java HTTP/JSON client for the self-hosted Frontline Node.js dedicated server.
 * Handles status checks, player/admin join, waiting room state polling, chat, host controls,
 * and live in-match player transform/score sync with zero external dependencies.
 */
public class DedicatedServerClient {

    public static final class RemotePlayer {
        public final String id;
        public final String name;
        public final int team;
        public final boolean ready;
        public final boolean isAdmin;
        public final String characterId;
        public final String weaponId;
        public final int kills;
        public final int deaths;
        public final int score;
        public final float x, y, z, yaw, pitch;

        RemotePlayer(JSONObject o) {
            this.id = o.optString("id", "");
            this.name = o.optString("name", "Operator");
            this.team = o.optInt("team", 0);
            this.ready = o.optBoolean("ready", false);
            this.isAdmin = o.optBoolean("isAdmin", false);
            this.characterId = o.optString("characterId", "VANGUARD");
            this.weaponId = o.optString("weaponId", "AR_KESTREL");
            this.kills = o.optInt("kills", 0);
            this.deaths = o.optInt("deaths", 0);
            this.score = o.optInt("score", 0);
            this.x = (float) o.optDouble("x", 0.0);
            this.y = (float) o.optDouble("y", 0.0);
            this.z = (float) o.optDouble("z", 0.0);
            this.yaw = (float) o.optDouble("yaw", 0.0);
            this.pitch = (float) o.optDouble("pitch", 0.0);
        }
    }

    public static final class ChatLine {
        public final String sender;
        public final String role;
        public final String text;
        public final String time;

        ChatLine(JSONObject o) {
            this.sender = o.optString("sender", "SERVER");
            this.role = o.optString("role", "PLAYER");
            this.text = o.optString("text", "");
            this.time = o.optString("time", "");
        }
    }

    public static final class ServerState {
        public final boolean online;
        public final String serverName;
        public final int port;
        public final int uptimeSec;
        public final String phase; // WAITING | COUNTDOWN | IN_MATCH
        public final int matchSeq;
        public final int countdownSec;
        public final int playerCount;
        public final int maxPlayers;
        public final MapId mapId;
        public final GameMode mode;
        public final int matchMinutes;
        public final int targetScore;
        public final int botCount;
        public final String motd;
        public final String announcement;
        public final List<RemotePlayer> players;
        public final List<ChatLine> chat;

        ServerState(JSONObject o) {
            this.online = o.optBoolean("online", true);
            this.serverName = o.optString("serverName", "Dedicated Server");
            this.port = o.optInt("port", 7777);
            this.uptimeSec = o.optInt("uptimeSec", 0);
            this.phase = o.optString("phase", "WAITING");
            this.matchSeq = o.optInt("matchSeq", 1);
            this.countdownSec = o.optInt("countdownSec", 0);
            this.playerCount = o.optInt("playerCount", 0);
            this.maxPlayers = o.optInt("maxPlayers", 12);
            this.mapId = parseMap(o.optString("mapId", "COASTAL_TOWN"));
            this.mode = parseMode(o.optString("mode", "TEAM_ELIMINATION"));
            this.matchMinutes = Math.max(1, o.optInt("matchMinutes", 3));
            this.targetScore = Math.max(5, o.optInt("targetScore", 25));
            this.botCount = Math.max(0, o.optInt("botCount", 4));
            this.motd = o.optString("motd", "");
            this.announcement = o.optString("announcement", "");

            List<RemotePlayer> ps = new ArrayList<>();
            JSONArray pa = o.optJSONArray("players");
            if (pa != null) {
                for (int i = 0; i < pa.length(); i++) {
                    JSONObject item = pa.optJSONObject(i);
                    if (item != null) ps.add(new RemotePlayer(item));
                }
            }
            this.players = Collections.unmodifiableList(ps);

            List<ChatLine> cs = new ArrayList<>();
            JSONArray ca = o.optJSONArray("chat");
            if (ca != null) {
                for (int i = 0; i < ca.length(); i++) {
                    JSONObject item = ca.optJSONObject(i);
                    if (item != null) cs.add(new ChatLine(item));
                }
            }
            this.chat = Collections.unmodifiableList(cs);
        }
    }

    public interface PingCallback {
        void onResult(boolean online, String summary, ServerState state, int pingMs);
    }

    public interface Listener {
        void onJoined(ServerState state, boolean isAdmin);
        void onStateUpdated(ServerState state);
        void onMatchStart(ServerState state);
        void onReturnToWaitingRoom(ServerState state);
        void onError(String message);
        void onDisconnected(String reason);
    }

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService poller = Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> pollTask;
    private volatile Listener listener;

    private volatile boolean connected = false;
    private volatile boolean inMatch = false;
    private volatile String baseUrl = "";
    private volatile String hostIp = "";
    private volatile int hostPort = 7777;
    private volatile String playerId = "";
    private volatile String token = "";
    private volatile boolean isAdmin = false;
    private volatile int pingMs = 0;
    private volatile int activeMatchSeq = -1;
    private volatile ServerState lastState;
    private volatile GameSimulation boundSim;

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public boolean isConnected() { return connected; }
    public boolean isAdmin() { return isAdmin; }
    public boolean isInMatch() { return inMatch; }
    public int getPingMs() { return pingMs; }
    public String getHostIp() { return hostIp; }
    public int getHostPort() { return hostPort; }
    public String getPlayerId() { return playerId; }
    public ServerState getLastState() { return lastState; }

    public boolean isLocalReady() {
        ServerState st = lastState;
        if (st == null || playerId.isEmpty()) return false;
        for (RemotePlayer p : st.players) {
            if (playerId.equals(p.id)) return p.ready;
        }
        return false;
    }

    public void pingServer(String rawIp, int port, PingCallback cb) {
        String ip = normalizeHost(rawIp);
        if (ip.isEmpty() || port < 1 || port > 65535) {
            if (cb != null) cb.onResult(false, "Enter a valid server IP and port (1-65535).", null, -1);
            return;
        }
        String url = "http://" + ip + ":" + port;
        io.execute(() -> {
            long t0 = System.currentTimeMillis();
            try {
                JSONObject obj = httpGet(url + "/api/status", 2500);
                int rtt = (int) Math.max(1, System.currentTimeMillis() - t0);
                ServerState st = new ServerState(obj);
                String msg = "SERVER ONLINE • " + st.serverName + " (" + st.playerCount + "/" + st.maxPlayers
                        + " • " + st.phase + " • " + rtt + "ms)";
                if (cb != null) cb.onResult(true, msg, st, rtt);
            } catch (Exception e) {
                if (cb != null) cb.onResult(false, "OFFLINE — Cannot reach " + ip + ":" + port, null, -1);
            }
        });
    }

    public void joinServer(String rawIp, int port, String playerName, String characterId,
                           String weaponId, String adminPass, GameSimulation sim) {
        String ip = normalizeHost(rawIp);
        if (ip.isEmpty() || port < 1 || port > 65535) {
            if (listener != null) listener.onError("Enter a valid server IP and port.");
            return;
        }
        disconnect();
        this.hostIp = ip;
        this.hostPort = port;
        this.baseUrl = "http://" + ip + ":" + port;
        this.boundSim = sim;

        io.execute(() -> {
            try {
                long t0 = System.currentTimeMillis();
                JSONObject req = new JSONObject();
                req.put("name", playerName == null || playerName.trim().isEmpty() ? "Operator" : playerName.trim());
                req.put("characterId", characterId);
                req.put("weaponId", weaponId);
                if (adminPass != null && !adminPass.trim().isEmpty()) {
                    req.put("adminPass", adminPass.trim());
                }
                JSONObject res = httpPost(baseUrl + "/api/room/join", req, 4000);
                pingMs = (int) Math.max(1, System.currentTimeMillis() - t0);
                if (!res.optBoolean("ok", false)) {
                    if (listener != null) listener.onError(res.optString("error", "Join failed"));
                    return;
                }
                playerId = res.optString("playerId", "");
                token = res.optString("token", "");
                isAdmin = res.optBoolean("isAdmin", false);
                connected = true;
                inMatch = false;
                ServerState st = new ServerState(res.getJSONObject("state"));
                activeMatchSeq = st.matchSeq;
                lastState = st;
                startPolling();
                if (listener != null) listener.onJoined(st, isAdmin);
            } catch (Exception e) {
                if (listener != null) listener.onError("Could not connect to " + ip + ":" + port + " (" + e.getMessage() + ")");
            }
        });
    }

    public void disconnect() {
        stopPolling();
        final String url = baseUrl;
        final String pid = playerId;
        final String tok = token;
        boolean wasConnected = connected;
        connected = false;
        inMatch = false;
        isAdmin = false;
        playerId = "";
        token = "";
        lastState = null;
        if (wasConnected && !url.isEmpty() && !pid.isEmpty()) {
            io.execute(() -> {
                try {
                    JSONObject req = new JSONObject();
                    req.put("playerId", pid);
                    req.put("token", tok);
                    httpPost(url + "/api/room/leave", req, 1500);
                } catch (Exception ignored) {
                }
            });
        }
    }

    public void setReady(boolean ready) {
        sendRoomAction("/api/room/ready", o -> o.put("ready", ready));
    }

    public void swapTeam() {
        sendRoomAction("/api/room/team", o -> {});
    }

    public void sendChat(String text) {
        if (text == null || text.trim().isEmpty()) return;
        sendRoomAction("/api/room/chat", o -> o.put("text", text.trim()));
    }

    public void adminUpdateConfig(String serverName, MapId mapId, GameMode mode,
                                  int matchMinutes, int botCount, int targetScore) {
        sendRoomAction("/api/admin/config", o -> {
            if (serverName != null && !serverName.trim().isEmpty()) o.put("serverName", serverName.trim());
            if (mapId != null) o.put("mapId", mapId.name());
            if (mode != null) o.put("mode", mode.name());
            o.put("matchDurationSec", Math.max(60, Math.min(1200, matchMinutes * 60)));
            o.put("botCount", Math.max(0, Math.min(10, botCount)));
            o.put("targetScore", Math.max(5, Math.min(100, targetScore)));
        });
    }

    public void adminStart(boolean immediate) {
        sendRoomAction("/api/admin/start", o -> o.put("immediate", immediate));
    }

    public void adminReturnLobby() {
        sendRoomAction("/api/admin/return_lobby", o -> {});
    }

    public void adminKick(String targetId) {
        sendRoomAction("/api/admin/kick", o -> o.put("targetId", targetId));
    }

    public void adminBalance() {
        sendRoomAction("/api/admin/balance", o -> {});
    }

    public void adminBroadcast(String message) {
        if (message == null || message.trim().isEmpty()) return;
        sendRoomAction("/api/admin/broadcast", o -> o.put("message", message.trim()));
    }

    public void markMatchExited() {
        inMatch = false;
    }

    private interface JsonWriter {
        void write(JSONObject obj) throws Exception;
    }

    private void sendRoomAction(String path, JsonWriter writer) {
        if (!connected) return;
        final String url = baseUrl + path;
        final String pid = playerId;
        final String tok = token;
        io.execute(() -> {
            try {
                JSONObject req = new JSONObject();
                req.put("playerId", pid);
                req.put("token", tok);
                writer.write(req);
                JSONObject res = httpPost(url, req, 3000);
                if (!res.optBoolean("ok", false)) {
                    if (listener != null) listener.onError(res.optString("error", "Action failed"));
                    return;
                }
                JSONObject stObj = res.optJSONObject("state");
                if (stObj != null) {
                    applyIncomingState(new ServerState(stObj));
                }
            } catch (Exception e) {
                if (listener != null) listener.onError("Server error: " + e.getMessage());
            }
        });
    }

    private void startPolling() {
        stopPolling();
        pollTask = poller.scheduleWithFixedDelay(this::pollTick, 250, 900, TimeUnit.MILLISECONDS);
    }

    private void stopPolling() {
        if (pollTask != null) {
            pollTask.cancel(false);
            pollTask = null;
        }
    }

    private void pollTick() {
        if (!connected) return;
        try {
            long t0 = System.currentTimeMillis();
            if (inMatch && boundSim != null && boundSim.localPlayer != null) {
                Combatant lp = boundSim.localPlayer;
                JSONObject req = new JSONObject();
                req.put("playerId", playerId);
                req.put("token", token);
                req.put("x", lp.x);
                req.put("y", lp.y);
                req.put("z", lp.z);
                req.put("yaw", lp.yawDeg);
                req.put("pitch", lp.pitchDeg);
                req.put("kills", lp.kills);
                req.put("deaths", lp.deaths);
                req.put("score", lp.score);
                req.put("weaponId", lp.primaryWeaponId);
                JSONObject res = httpPost(baseUrl + "/api/room/sync", req, 2200);
                pingMs = (int) Math.max(1, System.currentTimeMillis() - t0);
                String phase = res.optString("phase", "WAITING");
                if ("WAITING".equals(phase)) {
                    JSONObject full = httpGet(baseUrl + "/api/room/state", 2200);
                    applyIncomingState(new ServerState(full));
                } else {
                    syncRemoteCombatants(res.optJSONArray("players"));
                }
            } else {
                JSONObject obj = httpGet(baseUrl + "/api/room/state", 2500);
                pingMs = (int) Math.max(1, System.currentTimeMillis() - t0);
                applyIncomingState(new ServerState(obj));
            }
        } catch (Exception e) {
            // Keep brief transient hiccups silent unless disconnected explicitly
        }
    }

    private void applyIncomingState(ServerState st) {
        lastState = st;
        if ("IN_MATCH".equals(st.phase) && (!inMatch || st.matchSeq != activeMatchSeq)) {
            activeMatchSeq = st.matchSeq;
            inMatch = true;
            if (listener != null) listener.onMatchStart(st);
            return;
        }
        if ("WAITING".equals(st.phase) && inMatch) {
            inMatch = false;
            if (listener != null) listener.onReturnToWaitingRoom(st);
            return;
        }
        if (listener != null) listener.onStateUpdated(st);
    }

    private void syncRemoteCombatants(JSONArray arr) {
        GameSimulation sim = boundSim;
        if (sim == null || arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("id", "");
            if (id.isEmpty() || id.equals(playerId)) continue;
            int hashId = 5000 + Math.abs(id.hashCode() % 10000);
            synchronized (sim) {
                Combatant found = null;
                for (Combatant c : sim.combatants) {
                    if (c.isRemoteHuman && c.id == hashId) { found = c; break; }
                }
                if (found == null) {
                    found = new Combatant(hashId, o.optString("name", "Player"), o.optInt("team", 1), false, false);
                    found.isRemoteHuman = true;
                    found.characterId = o.optString("characterId", "VANGUARD");
                    found.primaryWeaponId = o.optString("weaponId", "AR_KESTREL");
                    found.alive = true;
                    sim.combatants.add(found);
                }
                found.team = o.optInt("team", found.team);
                found.x = (float) o.optDouble("x", found.x);
                found.y = (float) o.optDouble("y", found.y);
                found.z = (float) o.optDouble("z", found.z);
                found.yawDeg = (float) o.optDouble("yaw", found.yawDeg);
                found.pitchDeg = (float) o.optDouble("pitch", found.pitchDeg);
                found.kills = o.optInt("kills", found.kills);
                found.deaths = o.optInt("deaths", found.deaths);
                found.score = o.optInt("score", found.score);
            }
        }
    }

    public void release() {
        disconnect();
        poller.shutdownNow();
        io.shutdownNow();
    }

    public static String normalizeHost(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.startsWith("http://")) s = s.substring(7);
        if (s.startsWith("https://")) s = s.substring(8);
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        return s.trim();
    }

    private static MapId parseMap(String name) {
        try { return MapId.valueOf(name); } catch (Exception ignored) { return MapId.COASTAL_TOWN; }
    }

    private static GameMode parseMode(String name) {
        try { return GameMode.valueOf(name); } catch (Exception ignored) { return GameMode.TEAM_ELIMINATION; }
    }

    private static JSONObject httpGet(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        try {
            return readResponse(conn);
        } finally {
            conn.disconnect();
        }
    }

    private static JSONObject httpPost(String urlStr, JSONObject body, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        conn.setFixedLengthStreamingMode(bytes.length);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(bytes);
        }
        try {
            return readResponse(conn);
        } finally {
            conn.disconnect();
        }
    }

    private static JSONObject readResponse(HttpURLConnection conn) throws Exception {
        int code = conn.getResponseCode();
        InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
        if (is == null) return new JSONObject().put("ok", code >= 200 && code < 300);
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        }
        JSONObject obj = sb.length() > 0 ? new JSONObject(sb.toString()) : new JSONObject();
        if (code >= 400 && !obj.has("ok")) obj.put("ok", false);
        return obj;
    }
}
