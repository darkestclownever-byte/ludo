package com.kptyagi.ludo;

import com.kptyagi.ludo.cloud.Friends;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.kptyagi.ludo.auth.AuthManager;
import com.kptyagi.ludo.game.GameTypes;
import com.kptyagi.ludo.game.GameTypes.BoardMode;
import com.kptyagi.ludo.game.GameTypes.GameRules;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.GameTypes.PlayerConfig;
import com.kptyagi.ludo.game.StorageManager;
import com.kptyagi.ludo.online.MatchmakingClient.Mode;
import com.kptyagi.ludo.online.OnlineConfig;
import com.kptyagi.ludo.online.OnlineSession;

import java.util.List;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Online Battle lobby backed by the Ludo WebSocket server.
 * Supports Find Match (quick queue), Create Private Room and Join Room.
 *
 * When a match starts, the lobby hands the shared socket to GameActivity, which
 * syncs dice rolls and token moves through the server (see OnlineSession).
 */
public class LobbyActivity extends AppCompatActivity implements OnlineSession.Sink {

    private String localName;
    private Mode selectedMode = Mode.ONE_V_ONE;
    private boolean searching = false;
    // If no real opponent is found in time, the search is cancelled and a match starts against bots.
    private static final long BOT_FALLBACK_MS = 5_000L;
    private final Handler botHandler = new Handler(Looper.getMainLooper());
    private final Runnable botFallback = this::onBotFallbackTimeout;
    private boolean botFallbackPending = false;
    private Mode searchMode = Mode.ONE_V_ONE;

    private TextView tvStatus;
    private TextView tvConnection;
    private Button btnFind;
    private Button btnCancel;
    private EditText etRoom;
    private final Button[] modeButtons = new Button[4];

    // Waiting room for private rooms (Create / Join). Shown until the match starts.
    private LinearLayout roomPanel;
    private TextView tvRoomInfo;
    private TextView tvRoomPlayers;
    private TextView tvRoomHint;
    private LinearLayout roomModeRow;
    private final Button[] roomModeButtons = new Button[4];
    private Button btnStartRoom;
    private boolean inRoom = false;
    private String roomCode = "";
    private String roomMode = "1v1";
    private int roomHost = -1;
    private JSONArray roomPlayers;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AuthManager.Account acct = new AuthManager(this).getCurrentAccount();
        localName = acct != null ? acct.greetingName() : "Player";
        buildUi();
        Friends.ensureProfile(null); // refreshes presence for friends
        selectMode(Mode.ONE_V_ONE);
        setConnectionText(getString(R.string.online_connecting));
    }

    @Override
    protected void onResume() {
        super.onResume();
        OnlineSession.attachLobby(this, localName);
        setConnectionText(getString(OnlineSession.isConnected()
                ? R.string.online_connected : R.string.online_connecting));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ---- OnlineSession.Sink (background thread) ----------------------------

    @Override
    public void onConnected() {
        runOnUiThread(() -> setConnectionText(getString(R.string.online_connected)));
    }

    @Override
    public void onMessage(@NonNull JSONObject msg) {
        runOnUiThread(() -> handleServerMessage(msg));
    }

    @Override
    public void onDisconnected(String reason) {
        runOnUiThread(() -> {
            boolean fallback = botFallbackPending;
            cancelBotFallback();
            searching = false;
            resetSearchUi();
            setConnectionText(getString(R.string.online_offline));
            if (fallback) startBotMatch();
        });
    }

    // ---- server messages (UI thread) ---------------------------------------

    private void handleServerMessage(JSONObject msg) {
        String type = msg.optString("type");
        switch (type) {
            case "searching":
                tvStatus.setText(R.string.searching);
                showStatus();
                break;
            case "search_cancelled":
                searching = false;
                resetSearchUi();
                if (botFallbackPending) {
                    botFallbackPending = false;
                    startBotMatch();
                }
                break;
            case "room_created":
                showStatus("Room code: " + msg.optString("code") + "  (share this with friends)");
                applyRoom(msg);
                break;
            case "room_joined":
                searching = false;
                cancelBotFallback(); // a real match was formed; no bots
                resetSearchUi();
                showStatus("Joined room " + msg.optString("code") + " - " + playerNames(msg.optJSONArray("players")));
                applyRoom(msg);
                break;
            case "room_update":
                applyRoom(msg);
                break;
            case "left_room":
                inRoom = false;
                refreshRoomPanel();
                break;
            case "player_joined":
                showStatus(msg.optString("name") + " joined the room");
                break;
            case "player_left":
                showStatus("A player left the room");
                break;
            case "match_start":
                searching = false;
                cancelBotFallback();
                resetSearchUi();
                inRoom = false;
                refreshRoomPanel();
                OnlineSession.onMatchStart(msg);
                Intent game = new Intent(this, GameActivity.class);
                game.putExtra(GameActivity.EXTRA_ONLINE, true);
                startActivity(game);
                break;
            case "room_expired":
                inRoom = false;
                refreshRoomPanel();
                showStatus("Room expired due to inactivity");
                break;
            case "error":
                searching = false;
                resetSearchUi();
                Toast.makeText(this, errorText(msg.optString("message")), Toast.LENGTH_LONG).show();
                break;
            default:
                break;
        }
    }

    private void cancelBotFallback() {
        botHandler.removeCallbacks(botFallback);
        botFallbackPending = false;
    }

    private void onBotFallbackTimeout() {
        if (!searching) return;
        botFallbackPending = true;
        JSONObject m = new JSONObject();
        put(m, "type", "cancel_search");
        OnlineSession.send(m); // the reply to cancel_search starts the bot match
    }

    /** Local match against bots, using the seat layout of the mode the player searched for. */
    private void startBotMatch() {
        List<PlayerConfig> players = GameTypes.defaultPlayerConfigs();
        players.get(0).name = localName;
        if (searchMode == Mode.ONE_V_ONE || searchMode == Mode.QUICK) {
            // 1v1 and Quick Blitz use two opposite seats: Red vs Blue
            for (PlayerConfig p : players) {
                if (p.color == PlayerColor.GREEN || p.color == PlayerColor.YELLOW) p.enabled = false;
            }
        }
        GameRules rules = new GameRules();
        rules.mode = searchMode == Mode.QUICK ? BoardMode.QUICK : BoardMode.CLASSIC;
        rules.teamMode = searchMode == Mode.TWO_V_TWO;
        StorageManager storage = new StorageManager(this);
        storage.saveSetupPlayers(players);
        storage.saveSetupRules(rules);
        Intent game = new Intent(this, GameActivity.class);
        game.putExtra(GameActivity.EXTRA_RESUME, false);
        game.putExtra(GameActivity.EXTRA_BOT_FALLBACK, true);
        startActivity(game);
    }

    private String errorText(String code) {
        switch (code) {
            case "room_not_found":
                return "Room not found. Check the code.";
            case "room_full":
                return "Room is full.";
            case "room_started":
                return "This match has already started.";
            case "not_host":
                return "Only the host can do that.";
            case "need_two_players":
                return "Need at least 2 players to start.";
            case "team_needs_four":
                return "Team mode needs 4 players. Pick another mode or wait.";
            case "too_many_for_mode":
                return "Too many players for that mode.";
            case "server_busy":
                return "Server is busy, try again.";
            default:
                return "Error: " + code;
        }
    }

    private String playerNames(JSONArray players) {
        if (players == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            if (p == null) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(p.optString("name"));
        }
        return sb.toString();
    }

    // ---- UI actions --------------------------------------------------------

    private void startSearch() {
        if (!isOnline()) {
            Toast.makeText(this, R.string.online_offline, Toast.LENGTH_SHORT).show();
            return;
        }
        searching = true;
        searchMode = selectedMode;
        botHandler.postDelayed(botFallback, BOT_FALLBACK_MS);
        btnFind.setEnabled(false);
        btnCancel.setVisibility(View.VISIBLE);
        JSONObject m = new JSONObject();
        put(m, "type", "find_match");
        put(m, "mode", OnlineConfig.modeKey(selectedMode));
        OnlineSession.send(m);
    }

    private void cancelSearch() {
        cancelBotFallback();
        searching = false;
        JSONObject m = new JSONObject();
        put(m, "type", "cancel_search");
        OnlineSession.send(m);
        resetSearchUi();
    }

    private void createRoom() {
        if (!isOnline()) {
            Toast.makeText(this, R.string.online_offline, Toast.LENGTH_SHORT).show();
            return;
        }
        JSONObject m = new JSONObject();
        put(m, "type", "create_room");
        put(m, "mode", OnlineConfig.modeKey(selectedMode));
        OnlineSession.send(m);
    }

    private void joinRoom() {
        String code = etRoom.getText().toString().trim().toUpperCase();
        if (code.isEmpty()) {
            Toast.makeText(this, R.string.room_code, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!isOnline()) {
            Toast.makeText(this, R.string.online_offline, Toast.LENGTH_SHORT).show();
            return;
        }
        JSONObject m = new JSONObject();
        put(m, "type", "join_room");
        put(m, "code", code);
        OnlineSession.send(m);
    }

    private boolean isOnline() {
        return OnlineSession.isConnected();
    }

    private void selectMode(Mode m) {
        selectedMode = m;
        int idx = m == Mode.ONE_V_ONE ? 0 : m == Mode.TWO_V_TWO ? 1 : m == Mode.FOUR_PLAYER ? 2 : 3;
        for (int i = 0; i < modeButtons.length; i++) {
            boolean on = i == idx;
            modeButtons[i].setTextColor(Color.parseColor(on ? "#241405" : "#F5E6C4"));
            modeButtons[i].setBackgroundResource(on ? R.drawable.bg_gold_button : R.drawable.bg_luxury_chip);
        }
    }

    private void resetSearchUi() {
        btnCancel.setVisibility(View.GONE);
        btnFind.setEnabled(true);
    }

    private void showStatus() {
        tvStatus.setVisibility(View.VISIBLE);
    }

    private void showStatus(String text) {
        tvStatus.setText(text);
        tvStatus.setVisibility(View.VISIBLE);
    }

    private void setConnectionText(String text) {
        tvConnection.setText(text);
    }

    @Override
    protected void onDestroy() {
        OnlineSession.detachLobby(this);
        botHandler.removeCallbacks(botFallback);
        if (searching) {
            JSONObject m = new JSONObject();
            put(m, "type", "cancel_search");
            OnlineSession.send(m);
        }
        if (isFinishing() && !OnlineSession.inMatch()) {
            OnlineSession.shutdown();
        }
        super.onDestroy();
    }

    // ---- building the UI ---------------------------------------------------

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundResource(R.drawable.bg_luxury_root);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(40), dp(20), dp(32));
        scroll.addView(root);

        Button back = chip(getString(R.string.menu));
        back.setOnClickListener(v -> finish());
        root.addView(back, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView title = text(getString(R.string.online_battle), 30, R.color.gold_1, Typeface.BOLD);
        title.setPadding(0, dp(12), 0, 0);
        root.addView(title);

        tvConnection = text("", 13, R.color.muted_lux, Typeface.NORMAL);
        tvConnection.setPadding(0, dp(4), 0, dp(14));
        root.addView(tvConnection);

        LinearLayout card = panel();
        root.addView(card, matchWrap());

        card.addView(text(getString(R.string.online_battle), 13, R.color.gold_2, Typeface.BOLD));

        String[] labels = {
                getString(R.string.mode_1v1),
                getString(R.string.mode_2v2),
                getString(R.string.mode_4p),
                getString(R.string.mode_quick)
        };
        final Mode[] modes = {Mode.ONE_V_ONE, Mode.TWO_V_TWO, Mode.FOUR_PLAYER, Mode.QUICK};
        for (int row = 0; row < 2; row++) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = matchWrap();
            rLp.topMargin = dp(10);
            card.addView(r, rLp);
            for (int col = 0; col < 2; col++) {
                int i = row * 2 + col;
                Button b = chip(labels[i]);
                modeButtons[i] = b;
                final Mode m = modes[i];
                b.setOnClickListener(v -> selectMode(m));
                LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (col == 0) bLp.setMarginEnd(dp(8));
                r.addView(b, bLp);
            }
        }

        btnFind = gold(getString(R.string.find_match));
        LinearLayout.LayoutParams fLp = matchWrap();
        fLp.topMargin = dp(18);
        btnFind.setOnClickListener(v -> startSearch());
        card.addView(btnFind, fLp);

        tvStatus = text("", 14, R.color.gold_1, Typeface.NORMAL);
        tvStatus.setGravity(Gravity.CENTER);
        tvStatus.setPadding(0, dp(12), 0, 0);
        tvStatus.setVisibility(View.GONE);
        card.addView(tvStatus, matchWrap());

        btnCancel = chip(getString(R.string.cancel));
        btnCancel.setVisibility(View.GONE);
        btnCancel.setOnClickListener(v -> cancelSearch());
        LinearLayout.LayoutParams cLp = matchWrap();
        cLp.topMargin = dp(10);
        card.addView(btnCancel, cLp);

        buildRoomPanel(root);

        LinearLayout roomCard = panel();
        LinearLayout.LayoutParams rcLp = matchWrap();
        rcLp.topMargin = dp(18);
        root.addView(roomCard, rcLp);

        roomCard.addView(text(getString(R.string.create_room), 13, R.color.gold_2, Typeface.BOLD));

        Button create = gold(getString(R.string.create_room));
        LinearLayout.LayoutParams crLp = matchWrap();
        crLp.topMargin = dp(10);
        create.setOnClickListener(v -> createRoom());
        roomCard.addView(create, crLp);

        etRoom = new EditText(this);
        etRoom.setHint(R.string.room_code);
        etRoom.setSingleLine(true);
        etRoom.setTextColor(Color.parseColor("#F5E6C4"));
        etRoom.setHintTextColor(Color.parseColor("#8A703A"));
        etRoom.setBackgroundResource(R.drawable.bg_luxury_input);
        etRoom.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams etLp = matchWrap();
        etLp.topMargin = dp(12);
        roomCard.addView(etRoom, etLp);

        Button join = chip(getString(R.string.join_room));
        LinearLayout.LayoutParams jLp = matchWrap();
        jLp.topMargin = dp(10);
        join.setOnClickListener(v -> joinRoom());
        roomCard.addView(join, jLp);

        Button friendsBtn = chip("Friends");
        LinearLayout.LayoutParams fbLp = matchWrap();
        fbLp.topMargin = dp(18);
        friendsBtn.setOnClickListener(v -> startActivity(new Intent(this, FriendsActivity.class)));
        root.addView(friendsBtn, fbLp);

        setContentView(scroll);
    }

    private void buildRoomPanel(LinearLayout root) {
        roomPanel = panel();
        LinearLayout.LayoutParams pLp = matchWrap();
        pLp.topMargin = dp(18);
        root.addView(roomPanel, pLp);
        roomPanel.setVisibility(View.GONE);

        roomPanel.addView(text("Waiting room", 13, R.color.gold_2, Typeface.BOLD));
        tvRoomInfo = text("", 15, R.color.gold_1, Typeface.BOLD);
        tvRoomInfo.setPadding(0, dp(8), 0, 0);
        roomPanel.addView(tvRoomInfo, matchWrap());
        tvRoomPlayers = text("", 14, R.color.muted_lux, Typeface.NORMAL);
        tvRoomPlayers.setPadding(0, dp(8), 0, 0);
        roomPanel.addView(tvRoomPlayers, matchWrap());
        tvRoomHint = text("", 13, R.color.muted_lux, Typeface.NORMAL);
        tvRoomHint.setPadding(0, dp(8), 0, 0);
        roomPanel.addView(tvRoomHint, matchWrap());

        // Host only: change the mode while waiting.
        roomModeRow = new LinearLayout(this);
        roomModeRow.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mLp = matchWrap();
        mLp.topMargin = dp(12);
        roomPanel.addView(roomModeRow, mLp);
        String[] labels = {
                getString(R.string.mode_1v1), getString(R.string.mode_2v2),
                getString(R.string.mode_4p), getString(R.string.mode_quick)
        };
        final Mode[] modes = {Mode.ONE_V_ONE, Mode.TWO_V_TWO, Mode.FOUR_PLAYER, Mode.QUICK};
        for (int row = 0; row < 2; row++) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = matchWrap();
            rLp.topMargin = dp(8);
            roomModeRow.addView(r, rLp);
            for (int col = 0; col < 2; col++) {
                int i = row * 2 + col;
                Button b = chip(labels[i]);
                roomModeButtons[i] = b;
                final Mode m = modes[i];
                b.setOnClickListener(v -> sendRoomMode(m));
                LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (col == 0) bLp.setMarginEnd(dp(8));
                r.addView(b, bLp);
            }
        }

        btnStartRoom = gold("Start game");
        LinearLayout.LayoutParams sLp = matchWrap();
        sLp.topMargin = dp(14);
        btnStartRoom.setOnClickListener(v -> {
            JSONObject m = new JSONObject();
            put(m, "type", "start_room");
            OnlineSession.send(m);
        });
        roomPanel.addView(btnStartRoom, sLp);

        Button leave = chip("Leave room");
        LinearLayout.LayoutParams lvLp = matchWrap();
        lvLp.topMargin = dp(10);
        leave.setOnClickListener(v -> {
            JSONObject m = new JSONObject();
            put(m, "type", "leave_room");
            OnlineSession.send(m);
            inRoom = false;
            refreshRoomPanel();
        });
        roomPanel.addView(leave, lvLp);
    }

    /** Stores the room state sent by the server (room_created / room_joined / room_update). */
    private void applyRoom(JSONObject msg) {
        if (msg.has("code")) roomCode = msg.optString("code", roomCode);
        if (msg.has("mode")) roomMode = msg.optString("mode", roomMode);
        if (msg.has("host")) roomHost = msg.optInt("host", -1);
        if (msg.has("players")) roomPlayers = msg.optJSONArray("players");
        inRoom = true;
        refreshRoomPanel();
    }

    private int roomSizeFor(String mode) {
        return "2v2".equals(mode) || "4p".equals(mode) ? 4 : 2;
    }

    private void refreshRoomPanel() {
        if (roomPanel == null) return;
        roomPanel.setVisibility(inRoom ? View.VISIBLE : View.GONE);
        if (!inRoom) return;

        int n = roomPlayers == null ? 0 : roomPlayers.length();
        int size = roomSizeFor(roomMode);
        boolean host = OnlineSession.myId() == roomHost;
        boolean teamNeedsFour = "2v2".equals(roomMode) && n != 4;
        boolean canStart = n >= 2 && !teamNeedsFour;

        tvRoomInfo.setText("Room " + roomCode + " · " + modeLabel(roomMode) + " · " + n + "/" + size);

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            JSONObject p = roomPlayers.optJSONObject(i);
            if (p == null) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append("\u2022 ").append(p.optString("name"));
            if (p.optInt("id", -1) == roomHost) sb.append("  (host)");
            if (p.optInt("id", -1) == OnlineSession.myId()) sb.append("  (you)");
        }
        tvRoomPlayers.setText(sb.toString());

        if (host) {
            if (n < 2) tvRoomHint.setText("Waiting for players. Start game 2 players ke baad active hoga.");
            else if (teamNeedsFour) tvRoomHint.setText("Team mode mein 4 players chahiye. Mode badlo ya wait karo.");
            else tvRoomHint.setText("Start game dabao, ya " + (size - n) + " aur player ka wait karo. " + size + " players par match apne aap start hoga.");
        } else {
            tvRoomHint.setText("Host ke start karne ka ya " + size + " players complete hone ka wait karein.");
        }

        roomModeRow.setVisibility(host ? View.VISIBLE : View.GONE);
        btnStartRoom.setVisibility(host ? View.VISIBLE : View.GONE);
        btnStartRoom.setEnabled(canStart);
        btnStartRoom.setAlpha(canStart ? 1f : 0.5f);

        Mode[] modes = {Mode.ONE_V_ONE, Mode.TWO_V_TWO, Mode.FOUR_PLAYER, Mode.QUICK};
        for (int i = 0; i < roomModeButtons.length; i++) {
            boolean on = OnlineConfig.modeKey(modes[i]).equals(roomMode);
            roomModeButtons[i].setTextColor(Color.parseColor(on ? "#241405" : "#F5E6C4"));
            roomModeButtons[i].setBackgroundResource(on ? R.drawable.bg_gold_button : R.drawable.bg_luxury_chip);
        }
    }

    private String modeLabel(String key) {
        switch (key) {
            case "2v2": return getString(R.string.mode_2v2);
            case "4p": return getString(R.string.mode_4p);
            case "quick": return getString(R.string.mode_quick);
            default: return getString(R.string.mode_1v1);
        }
    }

    private void sendRoomMode(Mode m) {
        JSONObject msg = new JSONObject();
        put(msg, "type", "set_room_mode");
        put(msg, "mode", OnlineConfig.modeKey(m));
        OnlineSession.send(msg);
    }

    private TextView text(String value, int sp, int colorRes, int style) {
        TextView tv = new TextView(this);
        tv.setText(value);
        tv.setTextSize(sp);
        tv.setTextColor(getColor(colorRes));
        tv.setTypeface(null, style);
        return tv;
    }

    private Button chip(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(Color.parseColor("#F5E6C4"));
        b.setBackgroundResource(R.drawable.bg_luxury_chip);
        return b;
    }

    private Button gold(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(Color.parseColor("#241405"));
        b.setBackgroundResource(R.drawable.bg_gold_button);
        return b;
    }

    private LinearLayout panel() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundResource(R.drawable.bg_luxury_panel);
        l.setPadding(dp(18), dp(18), dp(18), dp(18));
        return l;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private static void put(JSONObject o, String key, Object value) {
        try {
            o.put(key, value);
        } catch (JSONException ignored) {
            // Keys are constants; this cannot fail for String values.
        }
    }
}
