package com.kptyagi.ludo;

import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.kptyagi.ludo.cloud.CloudSync;
import com.kptyagi.ludo.game.GameTypes.TableTheme;
import com.kptyagi.ludo.game.GameTypes.UserPreferences;
import com.kptyagi.ludo.game.StorageManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Top players by human wins, read from the cloud. Requires a Google-linked account. */
public class LeaderboardActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_leaderboard);

        UserPreferences prefs = new StorageManager(this).loadPreferences();
        boolean emerald = prefs.theme == TableTheme.EMERALD;
        int ink = emerald ? 0xFFF6F0E1 : 0xFFF5E6C4;
        int muted = emerald ? 0xFFBFD0C6 : 0xFFC9A96A;
        int cardRes = emerald ? R.drawable.bg_card_3d_emerald : R.drawable.bg_card_3d_daylight;
        findViewById(R.id.leaderboard_root).setBackgroundResource(
                emerald ? R.drawable.bg_table_emerald : R.drawable.bg_table_daylight);
        findViewById(R.id.card_leaderboard).setBackgroundResource(cardRes);
        ((TextView) findViewById(R.id.tv_leaderboard_title)).setTextColor(ink);
        Button back = findViewById(R.id.btn_leaderboard_back);
        back.setTextColor(ink);
        back.setBackgroundResource(cardRes);
        back.setOnClickListener(v -> finish());

        TextView status = findViewById(R.id.tv_leaderboard_status);
        status.setTextColor(muted);
        LinearLayout list = findViewById(R.id.leaderboard_list);

        if (!CloudSync.isLinked()) {
            status.setText("Sign in with Google to see the leaderboard and sync your stats.");
            status.setVisibility(View.VISIBLE);
            return;
        }

        status.setText("Loading…");
        status.setVisibility(View.VISIBLE);
        CloudSync.fetchLeaderboard((rows, ok) -> CloudSync.fetchBotLeaderboard((bots, bok) -> runOnUiThread(() -> {
            if (!ok) {
                status.setText("Could not load the leaderboard. Check your connection and try again.");
                return;
            }
            // Players and bots share one ranking: same rows and stats, no separate label.
            List<Map<String, Object>> all = new ArrayList<>(rows);
            all.addAll(bots);
            for (Map<String, Object> r : all) {
                r.put("name", String.valueOf(r.get("name")).replace(" (Bot)", "").trim());
            }
            all.sort((a, b) -> {
                int byWins = Integer.compare(num(b.get("humanWins")), num(a.get("humanWins")));
                return byWins != 0 ? byWins : Integer.compare(num(b.get("gamesPlayed")), num(a.get("gamesPlayed")));
            });
            if (all.isEmpty()) {
                status.setText("No players yet. Finish a match to get on the board!");
                return;
            }
            status.setVisibility(View.GONE);
            int rank = 1;
            for (Map<String, Object> r : all) {
                if (rank > 20) break;
                list.addView(row(rank++, r, cardRes, ink, muted));
            }
        })));
    }

    private static int num(Object o) {
        return o instanceof Number ? ((Number) o).intValue() : 0;
    }

    private View row(int rank, Map<String, Object> r, int cardRes, int ink, int muted) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(cardRes);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);

        TextView rankTv = new TextView(this);
        rankTv.setText("#" + rank);
        rankTv.setTextColor(rank <= 3 ? 0xFFE5A50A : muted);
        rankTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        rankTv.setTypeface(null, Typeface.BOLD);
        rankTv.setLayoutParams(new LinearLayout.LayoutParams(dp(48), LinearLayout.LayoutParams.WRAP_CONTENT));
        row.addView(rankTv);

        TextView nameTv = new TextView(this);
        nameTv.setText(String.valueOf(r.get("name")));
        nameTv.setTextColor(ink);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        nameTv.setTypeface(null, Typeface.BOLD);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        nameTv.setLayoutParams(nLp);
        row.addView(nameTv);

        TextView winsTv = new TextView(this);
        winsTv.setText(r.get("humanWins") + " wins · " + r.get("gamesPlayed") + " matches");
        winsTv.setTextColor(muted);
        winsTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        row.addView(winsTv);
        return row;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
