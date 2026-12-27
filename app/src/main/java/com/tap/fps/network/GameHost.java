package com.tap.fps.network;

import com.tap.fps.controls.InputState;
import com.tap.fps.entities.Combatant;
import com.tap.fps.game.GameMode;
import com.tap.fps.game.GameSimulation;
import com.tap.fps.maps.MapId;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class GameHost {
    public interface Listener {
        void onLobbyUpdated(List<LobbyPlayer> players);
        void onStatus(String message);
    }

    public static class LobbyPlayer {
        public final int id;
        public final String name;
        public final String charId;
        public final String primaryId;
        public int team;
        public boolean ready;
        public boolean isHost;

        public LobbyPlayer(int id, String name, String charId, String primaryId, int team, boolean ready, boolean isHost) {
            this.id = id; this.name = name; this.charId = charId; this.primaryId = primaryId;
            this.team = team; this.ready = ready; this.isHost = isHost;
        }
    }

    private static class ClientConn {
        final int id;
        final Socket socket;
        final BufferedWriter writer;
        InetAddress udpAddr;
        int udpPort = NetProtocol.UDP_STATE_PORT;
        volatile boolean alive = true;

        ClientConn(int id, Socket socket, BufferedWriter writer) {
            this.id = id; this.socket = socket; this.writer = writer;
        }
    }

    private final ConcurrentHashMap<Integer, ClientConn> clients = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, LobbyPlayer> lobbyPlayers = new ConcurrentHashMap<>();
    private final AtomicInteger idGen = new AtomicInteger(2);
    private final LanDiscovery discovery = new LanDiscovery();

    private volatile boolean running = false;
    private ServerSocket serverSocket;
    private DatagramSocket udpSocket;
    private Thread acceptThread, udpRxThread, snapshotThread;
    private RoomInfo roomInfo;
    private GameSimulation sim;
    private Listener listener;
    private long tickCounter = 0L;

    public void setListener(Listener listener) { this.listener = listener; }
    public RoomInfo getRoomInfo() { return roomInfo; }
    public List<LobbyPlayer> getLobbyPlayers() { return new ArrayList<>(lobbyPlayers.values()); }

    public void startHosting(RoomInfo info, String hostCharId, String hostPrimaryId, GameSimulation sim) {
        stop();
        this.roomInfo = info;
        this.sim = sim;
        this.running = true;
        lobbyPlayers.clear();
        lobbyPlayers.put(1, new LobbyPlayer(1, info.hostName, hostCharId, hostPrimaryId, 0, true, true));
        info.playerCount = 1;
        info.hostIp = LanUtils.getLocalIpv4();

        discovery.startAdvertising(info);
        emitLobby();
        emitStatus("Hosting on " + info.hostIp + " | Code: " + info.roomCode);

        acceptThread = new Thread(this::runTcpAccept, "HostTcpAccept");
        acceptThread.setDaemon(true);
        acceptThread.start();

        udpRxThread = new Thread(this::runUdpReceive, "HostUdpRx");
        udpRxThread.setDaemon(true);
        udpRxThread.start();
    }

    private void runTcpAccept() {
        try {
            serverSocket = new ServerSocket(NetProtocol.TCP_CONTROL_PORT);
            while (running) {
                Socket sock = serverSocket.accept();
                sock.setTcpNoDelay(true);
                Thread t = new Thread(() -> handleClient(sock), "HostClient");
                t.setDaemon(true);
                t.start();
            }
        } catch (Exception e) {
            if (running) emitStatus("Host socket closed: " + e.getMessage());
        }
    }

    private void handleClient(Socket sock) {
        ClientConn conn = null;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8))) {
            String line;
            while (running && (line = br.readLine()) != null) {
                if (!NetProtocol.isValidLine(line)) continue;
                String[] p = line.split("\\|");
                String type = p[1];
                if ("JOIN".equals(type) && p.length >= 6 && conn == null) {
                    String code = NetProtocol.sanitizeText(p[2], 8);
                    if (!roomInfo.roomCode.isEmpty() && !roomInfo.roomCode.equalsIgnoreCase(code)) {
                        sendLine(bw, NetProtocol.MAGIC + "|REJECT|Invalid room code");
                        return;
                    }
                    if (lobbyPlayers.size() >= roomInfo.maxPlayers) {
                        sendLine(bw, NetProtocol.MAGIC + "|REJECT|Room full");
                        return;
                    }
                    int cid = idGen.getAndIncrement();
                    String name = NetProtocol.sanitizeText(p[3], 18);
                    String charId = NetProtocol.sanitizeText(p[4], 16);
                    String primId = NetProtocol.sanitizeText(p[5], 20);
                    int team = lobbyPlayers.size() % 2;

                    conn = new ClientConn(cid, sock, bw);
                    conn.udpAddr = sock.getInetAddress();
                    clients.put(cid, conn);
                    lobbyPlayers.put(cid, new LobbyPlayer(cid, name, charId, primId, team, false, false));
                    roomInfo.playerCount = lobbyPlayers.size();

                    sendLine(bw, NetProtocol.MAGIC + "|WELCOME|" + cid + "|" + team + "|"
                            + roomInfo.mapId.ordinal() + "|" + roomInfo.mode.ordinal() + "|"
                            + roomInfo.matchMinutes + "|" + roomInfo.botCount);
                    broadcastLobbyState();
                    emitLobby();
                    emitStatus(name + " joined the lobby");
                } else if (conn != null) {
                    if ("READY".equals(type) && p.length >= 3) {
                        LobbyPlayer lp = lobbyPlayers.get(conn.id);
                        if (lp != null) lp.ready = "1".equals(p[2]);
                        broadcastLobbyState();
                        emitLobby();
                    } else if ("TEAM".equals(type) && p.length >= 3) {
                        LobbyPlayer lp = lobbyPlayers.get(conn.id);
                        if (lp != null) lp.team = "1".equals(p[2]) ? 1 : 0;
                        broadcastLobbyState();
                        emitLobby();
                    } else if ("PING".equals(type) && p.length >= 3) {
                        sendLine(bw, NetProtocol.MAGIC + "|PONG|" + p[2]);
                    } else if ("LEAVE".equals(type)) {
                        break;
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) {
                conn.alive = false;
                clients.remove(conn.id);
                LobbyPlayer removed = lobbyPlayers.remove(conn.id);
                roomInfo.playerCount = lobbyPlayers.size();
                if (sim != null) sim.removeCombatant(conn.id);
                broadcastLobbyState();
                emitLobby();
                if (removed != null) emitStatus(removed.name + " disconnected");
            }
            try { sock.close(); } catch (Exception ignored) {}
        }
    }

    private void runUdpReceive() {
        try {
            udpSocket = new DatagramSocket(NetProtocol.UDP_STATE_PORT);
            byte[] buf = new byte[NetProtocol.MAX_UDP_BYTES];
            while (running) {
                DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                udpSocket.receive(pkt);
                String raw = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                if (!NetProtocol.isValidLine(raw)) continue;
                String[] p = raw.split("\\|");
                if ("IN".equals(p[1]) && p.length >= 11 && sim != null) {
                    int cid = Integer.parseInt(p[2]);
                    ClientConn cc = clients.get(cid);
                    if (cc == null) continue;
                    cc.udpAddr = pkt.getAddress();
                    cc.udpPort = pkt.getPort();
                    InputState in = new InputState();
                    in.moveX = clamp(Float.parseFloat(p[3]), -1f, 1f);
                    in.moveY = clamp(Float.parseFloat(p[4]), -1f, 1f);
                    in.lookDeltaX = clamp(Float.parseFloat(p[5]), -35f, 35f);
                    in.lookDeltaY = clamp(Float.parseFloat(p[6]), -35f, 35f);
                    in.fireHeld = "1".equals(p[7]);
                    in.fireJustPressed = in.fireHeld;
                    in.aimHeld = "1".equals(p[8]);
                    in.jumpReq = "1".equals(p[9]);
                    in.reloadReq = "1".equals(p[10]);
                    if (p.length >= 12) in.crouchToggleReq = "1".equals(p[11]);
                    if (p.length >= 13) in.sprintHeld = "1".equals(p[12]);
                    sim.submitRemoteInput(cid, in);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public void startMatchBroadcast(MapId mapId, GameMode mode) {
        roomInfo.mapId = mapId;
        roomInfo.mode = mode;
        discovery.stopAdvertising();
        for (LobbyPlayer lp : lobbyPlayers.values()) {
            if (!lp.isHost && sim != null) {
                sim.addRemoteHuman(lp.id, lp.name, lp.team, lp.charId, lp.primaryId);
            }
        }
        broadcastTcp(NetProtocol.MAGIC + "|START|" + mapId.ordinal() + "|" + mode.ordinal() + "|" + roomInfo.matchMinutes);

        if (snapshotThread != null) snapshotThread.interrupt();
        snapshotThread = new Thread(this::runSnapshotLoop, "HostSnapshot");
        snapshotThread.setDaemon(true);
        snapshotThread.start();
    }

    private void runSnapshotLoop() {
        while (running && sim != null && sim.matchActive) {
            try {
                if (!clients.isEmpty() && udpSocket != null) {
                    StringBuilder sb = new StringBuilder(512);
                    sb.append(NetProtocol.MAGIC).append("|SNAP|").append(++tickCounter).append("|")
                            .append(sim.alphaScore).append("|").append(sim.bravoScore).append("|")
                            .append((int) sim.timeRemainingSec);
                    synchronized (sim) {
                        for (Combatant c : sim.combatants) {
                            sb.append(";").append(c.id).append(",")
                                    .append(fmt(c.x)).append(",").append(fmt(c.y)).append(",").append(fmt(c.z)).append(",")
                                    .append(fmt(c.yawDeg)).append(",").append(fmt(c.pitchDeg)).append(",")
                                    .append((int) c.health).append(",").append((int) c.armor).append(",")
                                    .append(c.alive ? 1 : 0).append(",").append(c.crouched ? 1 : 0).append(",")
                                    .append(c.kills).append(",").append(c.deaths).append(",")
                                    .append(c.score).append(",").append(c.team).append(",")
                                    .append(NetProtocol.sanitizeText(c.name, 12));
                        }
                    }
                    byte[] data = sb.toString().getBytes(StandardCharsets.UTF_8);
                    if (data.length <= NetProtocol.MAX_UDP_BYTES) {
                        for (ClientConn cc : clients.values()) {
                            if (cc.alive && cc.udpAddr != null) {
                                try {
                                    udpSocket.send(new DatagramPacket(data, data.length, cc.udpAddr, cc.udpPort));
                                } catch (Exception ignored) {
                                }
                            }
                        }
                    }
                }
                Thread.sleep(50); // 20 Hz snapshot rate
            } catch (InterruptedException e) {
                break;
            } catch (Exception ignored) {
            }
        }
    }

    public void broadcastEvent(String eventType, String payload) {
        broadcastTcp(NetProtocol.MAGIC + "|EV|" + eventType + "|" + payload);
    }

    private void broadcastLobbyState() {
        StringBuilder sb = new StringBuilder();
        sb.append(NetProtocol.MAGIC).append("|LOBBY");
        for (LobbyPlayer lp : lobbyPlayers.values()) {
            sb.append(";").append(lp.id).append(",").append(NetProtocol.sanitizeText(lp.name, 16))
                    .append(",").append(lp.team).append(",").append(lp.ready ? 1 : 0).append(",").append(lp.isHost ? 1 : 0);
        }
        broadcastTcp(sb.toString());
    }

    private void broadcastTcp(String msg) {
        for (ClientConn cc : clients.values()) {
            try {
                sendLine(cc.writer, msg);
            } catch (Exception e) {
                cc.alive = false;
            }
        }
    }

    private static void sendLine(BufferedWriter bw, String line) throws Exception {
        synchronized (bw) {
            bw.write(line);
            bw.write('\n');
            bw.flush();
        }
    }

    public void stop() {
        running = false;
        discovery.stopAdvertising();
        for (ClientConn cc : clients.values()) {
            try { cc.socket.close(); } catch (Exception ignored) {}
        }
        clients.clear();
        try { if (serverSocket != null) serverSocket.close(); } catch (Exception ignored) {}
        try { if (udpSocket != null) udpSocket.close(); } catch (Exception ignored) {}
        if (snapshotThread != null) snapshotThread.interrupt();
        if (acceptThread != null) acceptThread.interrupt();
        if (udpRxThread != null) udpRxThread.interrupt();
    }

    private void emitLobby() {
        if (listener != null) listener.onLobbyUpdated(new ArrayList<>(lobbyPlayers.values()));
    }

    private void emitStatus(String s) {
        if (listener != null) listener.onStatus(s);
    }

    private static float clamp(float v, float mn, float mx) { return Math.max(mn, Math.min(mx, v)); }
    private static String fmt(float v) { return String.format(java.util.Locale.US, "%.2f", v); }
}
