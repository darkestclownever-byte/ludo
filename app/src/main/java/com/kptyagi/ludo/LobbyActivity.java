package com.kptyagi.ludo;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.kptyagi.ludo.auth.AuthManager;
import com.kptyagi.ludo.game.StorageManager;
import com.kptyagi.ludo.online.MatchmakingClient;
import com.kptyagi.ludo.online.MatchmakingClient.MatchResult;
import com.kptyagi.ludo.online.MatchmakingClient.Mode;

/**
 * Online Battle lobby: pick a mode, then Find Match, or create / join a private room.
 * Matchmaking is currently a local simulation (see {@link MatchmakingClient}).
 */
public class LobbyActivity extends AppCompatActivity {

    private MatchmakingClient matchmaking;
    private StorageManager storage;
    private Mode selectedMode = Mode.ONE_V_ONE;

    private TextView tvStatus;
    private Button btnFind;
    private Button btnCancel;
    private EditText etRoom;
    private final Button[] modeButtons = new Button[4];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        storage = new StorageManager(this);
        AuthManager auth = new AuthManager(this);
        AuthManager.Account acct = auth.getCurrentAccount();
        String name = acct != null ? acct.greetingName() : "You";
        matchmaking = new MatchmakingClient(name);
        buildUi();
        selectMode(Mode.ONE_V_ONE);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundResource(R.drawable.bg_luxury_root);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(40), dp(20), dp(32));
        scroll.addView(root);

        Button back = chip(getString(R.string.close));
        back.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        root.addView(back, backLp);

        TextView title = text(getString(R.string.online_battle), 30, R.color.gold_1, Typeface.BOLD);
        title.setPadding(0, dp(12), 0, 0);
        root.addView(title);

        TextView sub = text(getString(R.string.online_battle_desc), 14, R.color.muted_lux, Typeface.NORMAL);
        sub.setPadding(0, dp(4), 0, dp(18));
        root.addView(sub);

        LinearLayout card = panel();
        root.addView(card, matchWrap());

        TextView modesLabel = text(getString(R.string.online_battle), 13, R.color.gold_2, Typeface.BOLD);
        card.addView(modesLabel);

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

        LinearLayout roomCard = panel();
        LinearLayout.LayoutParams rcLp = matchWrap();
        rcLp.topMargin = dp(18);
        root.addView(roomCard, rcLp);

        TextView roomLabel = text(getString(R.string.create_room), 13, R.color.gold_2, Typeface.BOLD);
        roomCard.addView(roomLabel);

        Button create = gold(getString(R.string.create_room));
        LinearLayout.LayoutParams crLp = matchWrap();
        crLp.topMargin = dp(10);
        create.setOnClickListener(v -> {
            MatchResult m = matchmaking.createRoom(selectedMode);
            Toast.makeText(this, getString(R.string.room_code) + ": " + m.roomId, Toast.LENGTH_LONG).show();
            launchMatch(m);
        });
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
        join.setOnClickListener(v -> {
            String code = etRoom.getText().toString().trim();
            if (code.isEmpty()) {
                Toast.makeText(this, R.string.room_code, Toast.LENGTH_SHORT).show();
                return;
            }
            launchMatch(matchmaking.joinRoom(selectedMode, code));
        });
        roomCard.addView(join, jLp);

        setContentView(scroll);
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

    private void startSearch() {
        tvStatus.setText(R.string.searching);
        tvStatus.setVisibility(View.VISIBLE);
        btnCancel.setVisibility(View.VISIBLE);
        btnFind.setEnabled(false);
        matchmaking.findMatch(selectedMode, 2500, new MatchmakingClient.MatchCallback() {
            @Override
            public void onFound(MatchResult result) {
                if (isFinishing()) return;
                tvStatus.setText(R.string.match_found);
                launchMatch(result);
            }

            @Override
            public void onCancelled() {
                resetSearchUi();
            }
        });
    }

    private void cancelSearch() {
        matchmaking.cancel();
        resetSearchUi();
    }

    private void resetSearchUi() {
        tvStatus.setVisibility(View.GONE);
        btnCancel.setVisibility(View.GONE);
        btnFind.setEnabled(true);
    }

    private void launchMatch(MatchResult result) {
        storage.saveSetupPlayers(result.players);
        Intent intent = new Intent(this, GameActivity.class);
        intent.putExtra(GameActivity.EXTRA_RESUME, false);
        startActivity(intent);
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

    @Override
    protected void onDestroy() {
        matchmaking.cancel();
        super.onDestroy();
    }
}
