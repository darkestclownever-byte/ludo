package com.kptyagi.ludo.online;

/** Where the Ludo online server lives. Caddy/nginx terminates TLS on 443 and proxies to the Node app. */
public final class OnlineConfig {

    public static final String SERVER_URL = "wss://api.kptyagi.store";

    /** Maps the lobby mode enum to the server's mode keys. */
    public static String modeKey(MatchmakingClient.Mode mode) {
        switch (mode) {
            case ONE_V_ONE:
                return "1v1";
            case TWO_V_TWO:
                return "2v2";
            case FOUR_PLAYER:
                return "4p";
            case QUICK:
            default:
                return "quick";
        }
    }

    private OnlineConfig() {
    }
}
