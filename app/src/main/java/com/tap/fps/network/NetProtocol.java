package com.tap.fps.network;

public final class NetProtocol {
    public static final String MAGIC = "FLOPS1";
    public static final int DISCOVERY_PORT = 47510;
    public static final int TCP_CONTROL_PORT = 47511;
    public static final int UDP_STATE_PORT = 47512;
    public static final int MAX_UDP_BYTES = 1400;
    public static final int MAX_TCP_LINE = 8192;
    public static final int PROTOCOL_VERSION = 1;

    private NetProtocol() {}

    public static String sanitizeText(String raw, int maxLen) {
        if (raw == null) return "";
        String clean = raw.replace('|', ' ').replace('\n', ' ').replace('\r', ' ').replace(';', ' ').trim();
        if (clean.length() > maxLen) clean = clean.substring(0, maxLen);
        return clean;
    }

    public static boolean isValidLine(String line) {
        return line != null && !line.isEmpty() && line.length() <= MAX_TCP_LINE && line.startsWith(MAGIC + "|");
    }
}
