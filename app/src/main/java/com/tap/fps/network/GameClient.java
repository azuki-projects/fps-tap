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
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class GameClient {
    public interface Listener {
        void onConnected(int assignedId, int team, MapId mapId, GameMode mode, int minutes, int botCount);
        void onLobbyUpdated(List<GameHost.LobbyPlayer> players);
        void onMatchStart(MapId mapId, GameMode mode, int minutes);
        void onDisconnected(String reason);
        void onStatus(String msg);
    }

    private final RemoteInterpolator interpolator = new RemoteInterpolator();
    private volatile boolean connected = false;
    private volatile boolean intentionalLeave = false;
    private Socket tcpSocket;
    private BufferedWriter tcpWriter;
    private DatagramSocket udpSocket;
    private InetAddress hostAddr;
    private int assignedId = -1;
    private volatile int pingMs = 0;
    private long lastPingSentMs = 0L;

    private Thread rxThread, udpRxThread, pingThread;
    private GameSimulation sim;
    private Listener listener;

    public void setListener(Listener listener) { this.listener = listener; }
    public int getPingMs() { return pingMs; }
    public int getAssignedId() { return assignedId; }
    public boolean isConnected() { return connected; }

    public void connect(String hostIp, String roomCode, String playerName, String charId, String primaryId, GameSimulation sim) {
        disconnect();
        this.sim = sim;
        this.intentionalLeave = false;

        new Thread(() -> {
            int attempts = 0;
            while (attempts < 2 && !intentionalLeave) {
                attempts++;
                try {
                    hostAddr = InetAddress.getByName(hostIp);
                    tcpSocket = new Socket();
                    tcpSocket.connect(new InetSocketAddress(hostAddr, NetProtocol.TCP_CONTROL_PORT), 3500);
                    tcpSocket.setTcpNoDelay(true);
                    tcpWriter = new BufferedWriter(new OutputStreamWriter(tcpSocket.getOutputStream(), StandardCharsets.UTF_8));
                    BufferedReader br = new BufferedReader(new InputStreamReader(tcpSocket.getInputStream(), StandardCharsets.UTF_8));
                    udpSocket = new DatagramSocket();
                    connected = true;

                    sendTcp(NetProtocol.MAGIC + "|JOIN|" + NetProtocol.sanitizeText(roomCode, 8) + "|"
                            + NetProtocol.sanitizeText(playerName, 18) + "|" + charId + "|" + primaryId);

                    startUdpReceive();
                    startPingLoop();
                    runTcpReceive(br);
                    return;
                } catch (Exception e) {
                    if (attempts < 2 && !intentionalLeave) {
                        if (listener != null) listener.onStatus("Reconnecting to host...");
                        try { Thread.sleep(1000); } catch (InterruptedException ignored) {}
                    } else if (!intentionalLeave) {
                        if (listener != null) listener.onDisconnected("Unable to connect: " + e.getMessage());
                    }
                }
            }
        }, "ClientConnect").start();
    }

    private void runTcpReceive(BufferedReader br) {
        try {
            String line;
            while (connected && (line = br.readLine()) != null) {
                if (!NetProtocol.isValidLine(line)) continue;
                String[] p = line.split("\\|");
                String type = p[1];
                if ("WELCOME".equals(type) && p.length >= 8) {
                    assignedId = Integer.parseInt(p[2]);
                    int team = Integer.parseInt(p[3]);
                    MapId mapId = MapId.fromOrdinalSafe(Integer.parseInt(p[4]));
                    GameMode mode = GameMode.fromOrdinalSafe(Integer.parseInt(p[5]));
                    int minutes = Integer.parseInt(p[6]);
                    int bots = Integer.parseInt(p[7]);
                    if (listener != null) listener.onConnected(assignedId, team, mapId, mode, minutes, bots);
                } else if ("REJECT".equals(type) && p.length >= 3) {
                    if (listener != null) listener.onDisconnected("Rejected: " + p[2]);
                    disconnect();
                    return;
                } else if ("LOBBY".equals(type)) {
                    List<GameHost.LobbyPlayer> list = new ArrayList<>();
                    String[] entries = line.split(";");
                    for (int i = 1; i < entries.length; i++) {
                        String[] f = entries[i].split(",");
                        if (f.length >= 5) {
                            list.add(new GameHost.LobbyPlayer(
                                    Integer.parseInt(f[0]), f[1], "VANGUARD", "AR_KESTREL",
                                    Integer.parseInt(f[2]), "1".equals(f[3]), "1".equals(f[4])));
                        }
                    }
                    if (listener != null) listener.onLobbyUpdated(list);
                } else if ("START".equals(type) && p.length >= 5) {
                    MapId mapId = MapId.fromOrdinalSafe(Integer.parseInt(p[2]));
                    GameMode mode = GameMode.fromOrdinalSafe(Integer.parseInt(p[3]));
                    int minutes = Integer.parseInt(p[4]);
                    if (listener != null) listener.onMatchStart(mapId, mode, minutes);
                } else if ("PONG".equals(type) && p.length >= 3) {
                    long ts = Long.parseLong(p[2]);
                    pingMs = (int) Math.max(1, Math.min(999, System.currentTimeMillis() - ts));
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (!intentionalLeave && listener != null) {
                listener.onDisconnected("Host left or connection lost.");
            }
            connected = false;
        }
    }

    private void startUdpReceive() {
        udpRxThread = new Thread(() -> {
            byte[] buf = new byte[NetProtocol.MAX_UDP_BYTES];
            while (connected && udpSocket != null) {
                try {
                    DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                    udpSocket.receive(pkt);
                    String raw = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                    if (!NetProtocol.isValidLine(raw) || sim == null) continue;
                    applySnapshot(raw);
                } catch (Exception ignored) {
                }
            }
        }, "ClientUdpRx");
        udpRxThread.setDaemon(true);
        udpRxThread.start();
    }

    private void applySnapshot(String raw) {
        String[] sections = raw.split(";");
        String[] hdr = sections[0].split("\\|");
        if (hdr.length < 6 || !"SNAP".equals(hdr[1])) return;
        sim.alphaScore = Integer.parseInt(hdr[3]);
        sim.bravoScore = Integer.parseInt(hdr[4]);
        sim.timeRemainingSec = Float.parseFloat(hdr[5]);

        synchronized (sim) {
            for (int i = 1; i < sections.length; i++) {
                String[] f = sections[i].split(",");
                if (f.length < 15) continue;
                int id = Integer.parseInt(f[0]);
                float x = Float.parseFloat(f[1]);
                float y = Float.parseFloat(f[2]);
                float z = Float.parseFloat(f[3]);
                float yaw = Float.parseFloat(f[4]);
                float pitch = Float.parseFloat(f[5]);
                float hp = Float.parseFloat(f[6]);
                float armor = Float.parseFloat(f[7]);
                boolean alive = "1".equals(f[8]);
                boolean crouched = "1".equals(f[9]);
                int kills = Integer.parseInt(f[10]);
                int deaths = Integer.parseInt(f[11]);
                int score = Integer.parseInt(f[12]);
                int team = Integer.parseInt(f[13]);
                String name = f[14];

                Combatant target = null;
                for (Combatant c : sim.combatants) {
                    if (c.id == id) { target = c; break; }
                }
                if (target == null) {
                    target = new Combatant(id, name, team, id == assignedId, false);
                    target.isRemoteHuman = (id != assignedId);
                    target.x = x; target.y = y; target.z = z;
                    sim.combatants.add(target);
                    if (id == assignedId) sim.localPlayer = target;
                }
                target.kills = kills;
                target.deaths = deaths;
                target.score = score;
                interpolator.pushState(id, x, y, z, yaw, pitch, hp, armor, alive, crouched);
            }
        }
    }

    public void applyInterpolation(float dt) {
        if (!connected || sim == null) return;
        synchronized (sim) {
            for (Combatant c : sim.combatants) {
                interpolator.applySmooth(c, dt);
            }
        }
    }

    public void sendInput(InputState in) {
        if (!connected || udpSocket == null || hostAddr == null || assignedId < 0) return;
        String msg = NetProtocol.MAGIC + "|IN|" + assignedId + "|"
                + fmt(in.moveX) + "|" + fmt(in.moveY) + "|"
                + fmt(in.lookDeltaX) + "|" + fmt(in.lookDeltaY) + "|"
                + (in.fireHeld ? 1 : 0) + "|" + (in.aimHeld ? 1 : 0) + "|"
                + (in.jumpReq ? 1 : 0) + "|" + (in.reloadReq ? 1 : 0) + "|"
                + (in.crouchToggleReq ? 1 : 0) + "|" + (in.sprintHeld ? 1 : 0);
        byte[] data = msg.getBytes(StandardCharsets.UTF_8);
        try {
            udpSocket.send(new DatagramPacket(data, data.length, hostAddr, NetProtocol.UDP_STATE_PORT));
        } catch (Exception ignored) {
        }
    }

    public void setReady(boolean ready) {
        sendTcpAsync(NetProtocol.MAGIC + "|READY|" + (ready ? 1 : 0));
    }

    public void setTeam(int team) {
        sendTcpAsync(NetProtocol.MAGIC + "|TEAM|" + team);
    }

    private void startPingLoop() {
        pingThread = new Thread(() -> {
            while (connected) {
                try {
                    lastPingSentMs = System.currentTimeMillis();
                    sendTcp(NetProtocol.MAGIC + "|PING|" + lastPingSentMs);
                    Thread.sleep(2000);
                } catch (Exception e) {
                    break;
                }
            }
        }, "ClientPing");
        pingThread.setDaemon(true);
        pingThread.start();
    }

    private void sendTcpAsync(String line) {
        new Thread(() -> {
            try { sendTcp(line); } catch (Exception ignored) {}
        }).start();
    }

    private void sendTcp(String line) throws Exception {
        if (tcpWriter == null) return;
        synchronized (tcpWriter) {
            tcpWriter.write(line);
            tcpWriter.write('\n');
            tcpWriter.flush();
        }
    }

    public void disconnect() {
        intentionalLeave = true;
        connected = false;
        interpolator.clear();
        try { if (tcpSocket != null) tcpSocket.close(); } catch (Exception ignored) {}
        try { if (udpSocket != null) udpSocket.close(); } catch (Exception ignored) {}
        if (pingThread != null) pingThread.interrupt();
        if (udpRxThread != null) udpRxThread.interrupt();
    }

    private static String fmt(float v) { return String.format(java.util.Locale.US, "%.2f", v); }
}
