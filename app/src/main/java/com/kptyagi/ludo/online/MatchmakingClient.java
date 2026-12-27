package com.kptyagi.ludo.online;

import android.os.Handler;
import android.os.Looper;

import com.kptyagi.ludo.game.GameTypes;
import com.kptyagi.ludo.game.GameTypes.AIDifficulty;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.GameTypes.PlayerConfig;
import com.kptyagi.ludo.game.GameTypes.PlayerKind;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Client for finding online Ludo matches.
 *
 * This build ships a LOCAL matchmaking simulation so the full online flow
 * (lobby -> searching -> game) is demoable without a backend. To go live,
 * replace {@link #findMatch} with a real WebSocket / REST call to your
 * matchmaking server and feed the returned {@link GameTypes.PlayerConfig}
 * roster into {@link com.kptyagi.ludo.GameActivity} exactly as done here.
 */
public final class MatchmakingClient {

    public enum Mode { ONE_V_ONE, TWO_V_TWO, FOUR_PLAYER, QUICK }

    public static class MatchResult {
        public final Mode mode;
        public final String roomId;
        public final List<PlayerConfig> players; // players.get(0) is always the local human

        public MatchResult(Mode mode, String roomId, List<PlayerConfig> players) {
            this.mode = mode;
            this.roomId = roomId;
            this.players = players;
        }
    }

    public interface MatchCallback {
        void onFound(MatchResult result);

        void onCancelled();
    }

    private final Random rng = new Random();
    private final String localName;
    private boolean searching = false;

    public MatchmakingClient(String localName) {
        this.localName = (localName != null && !localName.isEmpty()) ? localName : "You";
    }

    public boolean isSearching() {
        return searching;
    }

    public void cancel() {
        searching = false;
    }

    public void findMatch(final Mode mode, final long searchMs, final MatchCallback cb) {
        searching = true;
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (!searching) {
                cb.onCancelled();
                return;
            }
            searching = false;
            cb.onFound(buildMatch(mode, generateCode()));
        }, searchMs);
    }

    public MatchResult createRoom(Mode mode) {
        return buildMatch(mode, generateCode());
    }

    public MatchResult joinRoom(Mode mode, String code) {
        String safe = (code == null ? "" : code.trim().toUpperCase());
        if (safe.isEmpty()) safe = generateCode();
        return buildMatch(mode, safe);
    }

    private MatchResult buildMatch(Mode mode, String code) {
        List<PlayerConfig> players = new ArrayList<>();
        int count = (mode == Mode.ONE_V_ONE) ? 2 : 4;

        PlayerColor[] order = PlayerColor.ORDER;
        String[] botNames = {"Ravi", "Sara", "Kabir", "Meera", "Dev", "Anya", "Ishaan", "Noor"};

        players.add(new PlayerConfig(order[0], localName, PlayerKind.HUMAN, AIDifficulty.MEDIUM, true));

        int nameIdx = 0;
        for (int i = 1; i < count; i++) {
            AIDifficulty diff = (mode == Mode.QUICK)
                    ? AIDifficulty.EASY
                    : (rng.nextBoolean() ? AIDifficulty.MEDIUM : AIDifficulty.HARD);
            String name = botNames[nameIdx % botNames.length] + " (Online)";
            players.add(new PlayerConfig(order[i % order.length], name, PlayerKind.AI, diff, true));
            nameIdx++;
        }
        return new MatchResult(mode, code, players);
    }

    private String generateCode() {
        final String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            sb.append(chars.charAt(rng.nextInt(chars.length())));
        }
        return sb.toString();
    }
}
