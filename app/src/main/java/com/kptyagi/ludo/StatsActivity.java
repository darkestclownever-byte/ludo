package com.kptyagi.ludo;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.kptyagi.ludo.game.GameTypes;
import com.kptyagi.ludo.game.GameTypes.LifetimeStats;
import com.kptyagi.ludo.game.GameTypes.MatchRecord;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.GameTypes.TableTheme;
import com.kptyagi.ludo.game.GameTypes.UserPreferences;
import com.kptyagi.ludo.game.StorageManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Read-only lifetime stats screen: totals, win share, wins by color, and recent matches.
 * Data comes from the same local {@link LifetimeStats} that the Guide dialog summarises.
 */
public class StatsActivity extends AppCompatActivity {

    private static final int MAX_RECENT = 10;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_stats);

        StorageManager storage = new StorageManager(this);
        UserPreferences prefs = storage.loadPreferences();
        LifetimeStats st = storage.loadStats();

        boolean emerald = prefs.theme == TableTheme.EMERALD;
        int ink = emerald ? 0xFFF6F0E1 : 0xFFF5E6C4;
        int muted = emerald ? 0xFFBFD0C6 : 0xFFC9A96A;
        int cardRes = emerald ? R.drawable.bg_card_3d_emerald : R.drawable.bg_card_3d_daylight;
        findViewById(R.id.stats_root).setBackgroundResource(
                emerald ? R.drawable.bg_table_emerald : R.drawable.bg_table_daylight);
        for (int id : new int[]{R.id.card_tiles_a, R.id.card_tiles_b, R.id.card_tiles_c,
                R.id.card_share, R.id.card_colors, R.id.card_recent}) {
            findViewById(id).setBackgroundResource(cardRes);
        }
        ((TextView) findViewById(R.id.tv_stats_title)).setTextColor(ink);
        ((TextView) findViewById(R.id.tv_colors_heading)).setTextColor(ink);
        ((TextView) findViewById(R.id.tv_recent_heading)).setTextColor(ink);
        ((TextView) findViewById(R.id.tv_share_label)).setTextColor(muted);
        ((Button) findViewById(R.id.btn_stats_back)).setTextColor(ink);
        ((Button) findViewById(R.id.btn_stats_back)).setBackgroundResource(cardRes);

        findViewById(R.id.btn_stats_back).setOnClickListener(v -> finish());
        Button top = findViewById(R.id.btn_stats_leaderboard);
        top.setTextColor(ink);
        top.setBackgroundResource(cardRes);
        top.setOnClickListener(v -> startActivity(new android.content.Intent(this, LeaderboardActivity.class)));

        // Totals
        setTile(R.id.tv_matches, st.gamesPlayed, ink);
        setTile(R.id.tv_human_wins, st.humanWins, ink);
        setTile(R.id.tv_ai_wins, st.aiWins, ink);
        setTile(R.id.tv_captures, st.totalCaptures, ink);
        setTile(R.id.tv_sixes, st.totalSixes, ink);
        setTile(R.id.tv_turns, st.totalTurns, ink);

        // Human win share (share of finished matches won by a human player)
        TextView share = findViewById(R.id.tv_win_share);
        share.setTextColor(0xFFE5A50A);
        if (st.gamesPlayed == 0) {
            share.setText("—");
        } else {
            int pct = Math.round(st.humanWins * 100f / st.gamesPlayed);
            share.setText(pct + "%");
        }

        // Wins by color
        LinearLayout colors = findViewById(R.id.colors_container);
        int maxWins = Math.max(1, st.gamesPlayed);
        for (PlayerColor c : PlayerColor.ORDER) {
            int wins = st.winsByColor.containsKey(c) ? st.winsByColor.get(c) : 0;
            colors.addView(colorRow(c, wins, maxWins, ink));
        }

        // Recent matches
        LinearLayout recent = findViewById(R.id.recent_container);
        TextView empty = findViewById(R.id.tv_recent_empty);
        if (st.recentMatches.isEmpty()) {
            empty.setVisibility(View.VISIBLE);
            empty.setTextColor(muted);
        } else {
            SimpleDateFormat fmt = new SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault());
            int shown = Math.min(MAX_RECENT, st.recentMatches.size());
            for (int i = 0; i < shown; i++) {
                recent.addView(recentRow(st.recentMatches.get(i), fmt, ink, muted));
            }
        }
    }

    private void setTile(int id, int value, int ink) {
        TextView tv = findViewById(id);
        tv.setText(String.valueOf(value));
        tv.setTextColor(ink);
    }

    private View colorRow(PlayerColor c, int wins, int max, int ink) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        TextView label = new TextView(this);
        label.setText(c.label);
        label.setTextColor(ink);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        label.setTypeface(null, Typeface.BOLD);
        label.setLayoutParams(new LinearLayout.LayoutParams(dp(72), LinearLayout.LayoutParams.WRAP_CONTENT));
        row.addView(label);

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(max);
        bar.setProgress(wins);
        int tint = GameTypes.getPalette(c).primary;
        bar.setProgressTintList(ColorStateList.valueOf(tint));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x33FFFFFF));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(0, dp(12), 1f);
        bar.setLayoutParams(barLp);
        row.addView(bar);

        TextView count = new TextView(this);
        count.setText(String.valueOf(wins));
        count.setTextColor(ink);
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        count.setTypeface(null, Typeface.BOLD);
        count.setGravity(Gravity.END);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(dp(36), LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.setMarginStart(dp(10));
        count.setLayoutParams(cLp);
        row.addView(count);
        return row;
    }

    private View recentRow(MatchRecord rec, SimpleDateFormat fmt, int ink, int muted) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        TextView title = new TextView(this);
        String winner = rec.winnerName == null ? "Winner" : rec.winnerName;
        String colorLabel = rec.winnerColor == null ? "" : " (" + rec.winnerColor.label + ")";
        title.setText("🏆 " + winner + colorLabel);
        title.setTextColor(ink);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        title.setTypeface(null, Typeface.BOLD);
        row.addView(title);

        TextView meta = new TextView(this);
        int mins = rec.durationSec / 60;
        int secs = rec.durationSec % 60;
        String when = rec.date > 0 ? fmt.format(new Date(rec.date)) : "";
        meta.setText(when + "  ·  " + rec.turns + " turns  ·  "
                + mins + ":" + String.format(Locale.US, "%02d", secs));
        meta.setTextColor(muted);
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        row.addView(meta);
        return row;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
