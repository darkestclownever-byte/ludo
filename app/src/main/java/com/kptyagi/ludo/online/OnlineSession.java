package com.kptyagi.ludo.online;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayDeque;

/**
 * Owns the single WebSocket connection shared by the Lobby and the online game.
 *
 * The Lobby attaches as the "lobby sink" and receives room/match messages. When a
 * match starts, GameActivity attaches as the "game sink" and the same socket is
 * reused (no second connection). Game-relevant messages that arrive before the
 * game screen is attached are buffered so no dice roll or move is lost.
 */
public final class OnlineSession {

    public interface Sink {
        void onConnected();

        void onMessage(@NonNull JSONObject msg);

        void onDisconnected(@Nullable String reason);
    }

    private static OnlineClient client;
    private static String localName = "Player";
    private static Sink lobbySink;
    private static Sink gameSink;
    private static final ArrayDeque<JSONObject> pendingGame = new ArrayDeque<>();

    private static int myId = -1;
    private static boolean inMatch = false;
    private static String matchCode;
    private static String matchMode;
    private static JSONArray matchPlayers;

    private static final OnlineClient.Listener ROUTER = new OnlineClient.Listener() {
        @Override
        public void onConnected() {
            JSONObject hello = new JSONObject();
            try {
                hello.put("type", "hello");
                hello.put("name", localName);
                String code = com.kptyagi.ludo.cloud.Friends.cachedCode();
                if (code != null) hello.put("friendCode", code);
            } catch (Exception ignored) {
            }
            OnlineSession.send(hello);
            Sink s = lobbySink;
            if (s != null) s.onConnected();
        }

        @Override
        public void onMessage(@NonNull JSONObject msg) {
            String type = msg.optString("type");
            if ("welcome".equals(type)) {
                myId = msg.optInt("id", -1);
            }
            Sink game = gameSink;
            if (game != null) {
                game.onMessage(msg);
                return;
            }
            if ("roll".equals(type) || "move".equals(type) || "player_left".equals(type)
                    || "abort_scheduled".equals(type) || "match_aborted".equals(type)) {
                synchronized (pendingGame) {
                    pendingGame.add(msg);
                }
            }
            Sink lobby = lobbySink;
            if (lobby != null) lobby.onMessage(msg);
        }

        @Override
        public void onDisconnected(@Nullable String reason) {
            client = null;
            Sink game = gameSink;
            if (game != null) game.onDisconnected(reason);
            Sink lobby = lobbySink;
            if (lobby != null) lobby.onDisconnected(reason);
        }
    };

    private OnlineSession() {
    }

    /** Attaches the lobby and makes sure the socket is connecting or connected. */
    public static synchronized void attachLobby(@NonNull Sink sink, @NonNull String name) {
        lobbySink = sink;
        localName = (name == null || name.isEmpty()) ? "Player" : name;
        if (client == null) {
            client = new OnlineClient(OnlineConfig.SERVER_URL, ROUTER);
        }
        client.connect();
    }

    public static synchronized void detachLobby(@NonNull Sink sink) {
        if (lobbySink == sink) lobbySink = null;
    }

    public static synchronized boolean isConnected() {
        return client != null && client.isConnected();
    }

    public static synchronized boolean send(@NonNull JSONObject msg) {
        return client != null && client.send(msg);
    }

    /** Tells the server this phone's friend code (may be learned after connecting). */
    public static void setFriendCode(String code) {
        if (code == null) return;
        try {
            JSONObject m = new JSONObject();
            m.put("type", "set_friend_code");
            m.put("friendCode", code);
            send(m);
        } catch (Exception ignored) {
        }
    }

    public static synchronized int myId() {
        return myId;
    }

    public static synchronized boolean inMatch() {
        return inMatch;
    }

    public static synchronized String matchCode() {
        return matchCode;
    }

    public static synchronized String matchMode() {
        return matchMode;
    }

    @Nullable
    public static synchronized JSONArray matchPlayers() {
        return matchPlayers;
    }

    /** Called by the Lobby on match_start, before the game screen opens. */
    public static synchronized void onMatchStart(@NonNull JSONObject msg) {
        inMatch = true;
        matchCode = msg.optString("code");
        matchMode = msg.optString("mode", "1v1");
        matchPlayers = msg.optJSONArray("players");
        pendingGame.clear();
    }

    /** Called by GameActivity. Replays any buffered game messages into the new sink. */
    public static void attachGame(@NonNull Sink sink) {
        synchronized (OnlineSession.class) {
            gameSink = sink;
        }
        while (true) {
            JSONObject next;
            synchronized (pendingGame) {
                next = pendingGame.poll();
            }
            if (next == null) break;
            sink.onMessage(next);
        }
    }

    public static synchronized void detachGame(@NonNull Sink sink) {
        if (gameSink == sink) gameSink = null;
    }

    /** Leaves the started room and returns the session to the lobby state. Socket stays open. */
    public static synchronized void endMatch() {
        if (inMatch && client != null && client.isConnected()) {
            JSONObject leave = new JSONObject();
            try {
                leave.put("type", "leave_room");
            } catch (Exception ignored) {
            }
            client.send(leave);
        }
        inMatch = false;
        matchPlayers = null;
        matchCode = null;
        matchMode = null;
        synchronized (pendingGame) {
            pendingGame.clear();
        }
    }

    /** Closes the socket completely (used when the app leaves the lobby for good). */
    public static synchronized void shutdown() {
        if (client != null) {
            client.close();
            client = null;
        }
        lobbySink = null;
        gameSink = null;
        myId = -1;
        endMatch();
    }
}
