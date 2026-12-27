package com.tap.fps.network;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

public final class LanUtils {
    private LanUtils() {}

    public static String getLocalIpv4() {
        try {
            List<NetworkInterface> ifaces = Collections.list(NetworkInterface.getNetworkInterfaces());
            // Prioritize Wi-Fi and Android hotspot interfaces
            String fallback = null;
            for (NetworkInterface nif : ifaces) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                String name = nif.getName().toLowerCase();
                boolean preferred = name.contains("wlan") || name.contains("ap") || name.contains("swlan") || name.contains("rndis");
                Enumeration<InetAddress> addrs = nif.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        String ip = addr.getHostAddress();
                        if (preferred) return ip;
                        if (fallback == null) fallback = ip;
                    }
                }
            }
            return fallback != null ? fallback : "0.0.0.0";
        } catch (Exception e) {
            return "0.0.0.0";
        }
    }

    public static List<InetAddress> getBroadcastAddresses() {
        List<InetAddress> out = new ArrayList<>();
        try {
            List<NetworkInterface> ifaces = Collections.list(NetworkInterface.getNetworkInterfaces());
            for (NetworkInterface nif : ifaces) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                    InetAddress bcast = ia.getBroadcast();
                    if (bcast instanceof Inet4Address && !out.contains(bcast)) {
                        out.add(bcast);
                    }
                }
            }
            InetAddress global = InetAddress.getByName("255.255.255.255");
            if (!out.contains(global)) out.add(global);
        } catch (Exception ignored) {
        }
        return out;
    }

    public static boolean isValidIpv4(String ip) {
        if (ip == null) return false;
        String[] parts = ip.trim().split("\\.");
        if (parts.length != 4) return false;
        try {
            for (String p : parts) {
                int v = Integer.parseInt(p);
                if (v < 0 || v > 255) return false;
            }
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
