package com.tap.fps.network;

import com.tap.fps.game.GameMode;
import com.tap.fps.maps.MapId;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class LanDiscovery {
    public interface Listener {
        void onRoomsUpdated(List<RoomInfo> rooms);
    }

    private final Map<String, RoomInfo> discovered = new ConcurrentHashMap<>();
    private volatile boolean scanning = false;
    private volatile boolean advertising = false;
    private Thread scanThread;
    private Thread advThread;
    private Listener listener;

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void startAdvertising(RoomInfo hostRoom) {
        stopAdvertising();
        advertising = true;
        advThread = new Thread(() -> {
            try (DatagramSocket socket = new DatagramSocket()) {
                socket.setBroadcast(true);
                while (advertising) {
                    String msg = NetProtocol.MAGIC + "|ROOM|"
                            + NetProtocol.sanitizeText(hostRoom.roomName, 24) + "|"
                            + NetProtocol.sanitizeText(hostRoom.hostName, 18) + "|"
                            + NetProtocol.sanitizeText(hostRoom.roomCode, 8) + "|"
                            + hostRoom.mapId.ordinal() + "|"
                            + hostRoom.mode.ordinal() + "|"
                            + hostRoom.playerCount + "|"
                            + hostRoom.maxPlayers + "|"
                            + hostRoom.botCount + "|"
                            + hostRoom.matchMinutes + "|"
                            + System.currentTimeMillis();
                    byte[] data = msg.getBytes(StandardCharsets.UTF_8);
                    if (data.length <= NetProtocol.MAX_UDP_BYTES) {
                        for (InetAddress bcast : LanUtils.getBroadcastAddresses()) {
                            try {
                                socket.send(new DatagramPacket(data, data.length, bcast, NetProtocol.DISCOVERY_PORT));
                            } catch (Exception ignored) {
                            }
                        }
                    }
                    Thread.sleep(1100);
                }
            } catch (Exception ignored) {
            }
        }, "LanAdvertise");
        advThread.setDaemon(true);
        advThread.start();
    }

    public void stopAdvertising() {
        advertising = false;
        if (advThread != null) {
            advThread.interrupt();
            advThread = null;
        }
    }

    public void startScanning() {
        stopScanning();
        discovered.clear();
        scanning = true;
        scanThread = new Thread(() -> {
            try (DatagramSocket socket = new DatagramSocket(null)) {
                socket.setReuseAddress(true);
                socket.bind(new InetSocketAddress(NetProtocol.DISCOVERY_PORT));
                socket.setSoTimeout(700);
                byte[] buf = new byte[NetProtocol.MAX_UDP_BYTES];
                while (scanning) {
                    try {
                        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                        socket.receive(pkt);
                        String raw = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                        if (!NetProtocol.isValidLine(raw)) continue;
                        String[] p = raw.split("\\|");
                        if (p.length >= 12 && "ROOM".equals(p[1])) {
                            String hostIp = pkt.getAddress().getHostAddress();
                            if (!LanUtils.isValidIpv4(hostIp)) continue;
                            long sentTs = Long.parseLong(p[11]);
                            int estPing = (int) Math.max(1, Math.min(999, Math.abs(System.currentTimeMillis() - sentTs)));
                            RoomInfo info = new RoomInfo(
                                    NetProtocol.sanitizeText(p[2], 24),
                                    NetProtocol.sanitizeText(p[3], 18),
                                    hostIp,
                                    NetProtocol.sanitizeText(p[4], 8),
                                    MapId.fromOrdinalSafe(Integer.parseInt(p[5])),
                                    GameMode.fromOrdinalSafe(Integer.parseInt(p[6])),
                                    Integer.parseInt(p[7]),
                                    Integer.parseInt(p[8]),
                                    Integer.parseInt(p[9]),
                                    Integer.parseInt(p[10]),
                                    estPing);
                            discovered.put(hostIp, info);
                            emit();
                        }
                    } catch (java.net.SocketTimeoutException timeout) {
                        pruneStale();
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception ignored) {
            }
        }, "LanScan");
        scanThread.setDaemon(true);
        scanThread.start();
    }

    public void stopScanning() {
        scanning = false;
        if (scanThread != null) {
            scanThread.interrupt();
            scanThread = null;
        }
    }

    public List<RoomInfo> getRooms() {
        pruneStale();
        return new ArrayList<>(discovered.values());
    }

    private void pruneStale() {
        long now = System.currentTimeMillis();
        boolean changed = discovered.entrySet().removeIf(e -> now - e.getValue().lastSeenMs > 4500L);
        if (changed) emit();
    }

    private void emit() {
        if (listener != null) {
            listener.onRoomsUpdated(new ArrayList<>(discovered.values()));
        }
    }
}
