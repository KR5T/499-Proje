package edu.baskent.lanlink.common;

/** Portlar ve süreler yalnızca burada tanımlanır; kodun başka yerinde elle yazılmaz. */
public final class Constants {
    private Constants() {}

    public static final int TCP_PORT = 5050;
    public static final int UDP_PORT = 5051;
    public static final String UDP_PREFIX = "LANLINK/1";
    public static final int MAX_LINE_BYTES = 4096;

    public static final int HEARTBEAT_INTERVAL_MS = 5_000;
    public static final int OFFLINE_AFTER_MS = 15_000;   // 3 kaçırılmış heartbeat

    public static final int DISCOVER_RETRIES = 3;
    public static final int DISCOVER_TIMEOUT_MS = 1_000;

    public static final int FILE_BLOCK_BYTES = 8 * 1024;
    public static final String NICK_REGEX = "[A-Za-z0-9_]{3,16}";
}
