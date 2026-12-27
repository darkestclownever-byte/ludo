package com.kptyagi.ludo.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import com.kptyagi.ludo.game.GameTypes;
import com.kptyagi.ludo.game.GameTypes.ColorPalette;
import com.kptyagi.ludo.game.GameTypes.GamePhase;
import com.kptyagi.ludo.game.GameTypes.GameState;
import com.kptyagi.ludo.game.GameTypes.LifetimeStats;
import com.kptyagi.ludo.game.GameTypes.MatchRecord;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.GameTypes.PlayerState;
import com.kptyagi.ludo.game.GameTypes.TableTheme;
import com.kptyagi.ludo.game.GameTypes.UserPreferences;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Clean native dialogs for Rules, Settings, Lifetime Stats, and Victory Standings.
 */
public final class DialogHelper {

    public interface SettingsCallback {
        void onPrefsChanged(UserPreferences prefs);
        void onResetStats();
    }

    public interface StandingsCallback {
        void onPlayAgain();
        void onOpenSetup();
    }

    private DialogHelper() {}

    private static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    public static void showGuideDialog(Context ctx, UserPreferences prefs, LifetimeStats stats, SettingsCallback cb) {
        ScrollView scroll = new ScrollView(ctx);
        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(ctx, 20), dp(ctx, 14), dp(ctx, 20), dp(ctx, 10));
        scroll.addView(body);

        // Rules section
        addHeading(ctx, body, "How to Play");
        addRule(ctx, body, "6 — Leaving Base", "Roll a 6 to launch a pawn onto your start arrow. Rolling a 6 also grants an extra roll!");
        addRule(ctx, body, "Triple-6 Rule", "When enabled, three consecutive 6s forfeit the third roll and pass your turn.");
        addRule(ctx, body, "Safe Squares", "The 4 colored start squares and 4 golden star cells are safe zones — no captures allowed.");
        addRule(ctx, body, "Captures", "Landing on an unprotected opponent sends them back to base and awards a bonus roll.");
        addRule(ctx, body, "Blockade Walls", "Optional house rule: 2+ same-color pawns on one square cannot be passed or captured.");
        addRule(ctx, body, "Exact Roll to Home", "Roll the exact number needed to enter the center triangle sanctuary.");

        // Settings section
        addHeading(ctx, body, "Settings");
        addSwitch(ctx, body, "Sound Effects", prefs.soundEnabled, (btn, checked) -> {
            prefs.soundEnabled = checked;
            cb.onPrefsChanged(prefs);
        });
        addSwitch(ctx, body, "Auto-Move Single Choice", prefs.autoMoveSingle, (btn, checked) -> {
            prefs.autoMoveSingle = checked;
            cb.onPrefsChanged(prefs);
        });
        addSwitch(ctx, body, "Fast Animations", prefs.fastAnimations, (btn, checked) -> {
            prefs.fastAnimations = checked;
            cb.onPrefsChanged(prefs);
        });
        addSwitch(ctx, body, "Royal Emerald Table Theme", prefs.theme == TableTheme.EMERALD, (btn, checked) -> {
            prefs.theme = checked ? TableTheme.EMERALD : TableTheme.DAYLIGHT;
            cb.onPrefsChanged(prefs);
        });

        // Lifetime stats section
        addHeading(ctx, body, "Lifetime Stats");
        TextView summary = new TextView(ctx);
        summary.setTextSize(13f);
        summary.setTextColor(0xFF4A3525);
        summary.setPadding(0, dp(ctx, 2), 0, dp(ctx, 8));
        if (stats.gamesPlayed == 0) {
            summary.setText("No finished matches yet. Play a game to record stats!");
        } else {
            summary.setText("Matches: " + stats.gamesPlayed
                    + "   ·   Human Wins: " + stats.humanWins
                    + "   ·   AI Wins: " + stats.aiWins
                    + "\nCaptures: " + stats.totalCaptures
                    + "   ·   Sixes Rolled: " + stats.totalSixes);
        }
        body.addView(summary);

        if (!stats.recentMatches.isEmpty()) {
            for (int i = 0; i < Math.min(5, stats.recentMatches.size()); i++) {
                MatchRecord rec = stats.recentMatches.get(i);
                TextView row = new TextView(ctx);
                row.setTextSize(12f);
                row.setTextColor(0xFF6E5844);
                int mins = rec.durationSec / 60;
                int secs = rec.durationSec % 60;
                row.setText("• " + rec.winnerName + " (" + rec.winnerColor.label + ") — "
                        + rec.turns + " turns · " + mins + ":" + String.format("%02d", secs));
                row.setPadding(0, dp(ctx, 2), 0, dp(ctx, 2));
                body.addView(row);
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(ctx)
                .setTitle("Ludo with friendzzz — Guide")
                .setView(scroll)
                .setPositiveButton("Close", null);
        if (stats.gamesPlayed > 0) {
            builder.setNeutralButton("Clear Stats", (d, w) -> cb.onResetStats());
        }
        builder.show();
    }

    public static void showStandingsDialog(Context ctx, GameState state, StandingsCallback cb) {
        boolean gameOver = state.phase == GamePhase.FINISHED;
        List<PlayerState> sorted = new ArrayList<>(state.players);
        sorted.sort(Comparator.comparingInt(p -> p.rank != null ? p.rank : 99));

        PlayerState champion = sorted.get(0);
        ColorPalette champPal = GameTypes.getPalette(champion.color);

        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(ctx, 18), dp(ctx, 16), dp(ctx, 18), dp(ctx, 10));

        // Banner
        TextView banner = new TextView(ctx);
        banner.setText((gameOver ? "CHAMPION: " : "LEADER: ") + champion.name);
        banner.setTextSize(18f);
        banner.setTypeface(null, Typeface.BOLD);
        banner.setTextColor(champPal.badgeText);
        banner.setGravity(Gravity.CENTER);
        banner.setPadding(dp(ctx, 12), dp(ctx, 14), dp(ctx, 12), dp(ctx, 14));
        GradientDrawable bannerBg = new GradientDrawable();
        bannerBg.setColor(champPal.primary);
        bannerBg.setCornerRadius(dp(ctx, 12));
        banner.setBackground(bannerBg);
        container.addView(banner);

        long endMs = state.endedAt != null ? state.endedAt : System.currentTimeMillis();
        int durSec = Math.max(1, (int) Math.round((endMs - state.startedAt) / 1000.0));
        TextView meta = new TextView(ctx);
        meta.setGravity(Gravity.CENTER);
        meta.setTextSize(12f);
        meta.setTextColor(0xFF6E5844);
        meta.setPadding(0, dp(ctx, 8), 0, dp(ctx, 10));
        meta.setText(state.turnNumber + " turns  ·  " + (durSec / 60) + "m " + (durSec % 60) + "s");
        container.addView(meta);

        // Table rows
        for (PlayerState p : sorted) {
            ColorPalette pal = GameTypes.getPalette(p.color);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8));
            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setColor(pal.soft);
            rowBg.setCornerRadius(dp(ctx, 10));
            rowBg.setStroke(dp(ctx, 1), pal.softBorder);
            row.setBackground(rowBg);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(ctx, 6);
            row.setLayoutParams(rlp);

            String rankTxt = p.rank == null ? "—" : (p.rank == 1 ? "#1" : p.rank == 2 ? "#2" : p.rank == 3 ? "#3" : "#4");
            TextView rankView = new TextView(ctx);
            rankView.setText(rankTxt);
            rankView.setTypeface(null, Typeface.BOLD);
            rankView.setTextSize(14f);
            rankView.setTextColor(pal.deep);
            rankView.setWidth(dp(ctx, 34));
            row.addView(rankView);

            TextView nameView = new TextView(ctx);
            nameView.setText(p.name);
            nameView.setTypeface(null, Typeface.BOLD);
            nameView.setTextSize(14f);
            nameView.setTextColor(Color.parseColor("#2B1D12"));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            nameView.setLayoutParams(nlp);
            row.addView(nameView);

            TextView statView = new TextView(ctx);
            statView.setTextSize(11.5f);
            statView.setTextColor(0xFF4A3525);
            statView.setText("6s:" + p.stats.sixesRolled + "  Cap:" + p.stats.captures + "  Lost:" + p.stats.timesCaptured);
            row.addView(statView);

            container.addView(row);
        }

        AlertDialog.Builder b = new AlertDialog.Builder(ctx)
                .setTitle(gameOver ? "Final Standings" : "Live Standings")
                .setView(container)
                .setCancelable(!gameOver);

        if (gameOver) {
            b.setPositiveButton("Play Again", (d, w) -> cb.onPlayAgain());
            b.setNeutralButton("Setup", (d, w) -> cb.onOpenSetup());
        } else {
            b.setPositiveButton("Continue Playing", null);
            b.setNeutralButton("Setup", (d, w) -> cb.onOpenSetup());
        }
        b.show();
    }

    private static void addHeading(Context ctx, LinearLayout parent, String title) {
        TextView tv = new TextView(ctx);
        tv.setText(title.toUpperCase());
        tv.setTextSize(12f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(0xFF5C341E);
        tv.setPadding(0, dp(ctx, 12), 0, dp(ctx, 4));
        parent.addView(tv);
    }

    private static void addRule(Context ctx, LinearLayout parent, String label, String desc) {
        TextView tv = new TextView(ctx);
        tv.setText(label + ": " + desc);
        tv.setTextSize(12.5f);
        tv.setTextColor(0xFF3E2D20);
        tv.setPadding(0, dp(ctx, 2), 0, dp(ctx, 4));
        parent.addView(tv);
    }

    private static void addSwitch(Context ctx, LinearLayout parent, String label, boolean initial,
                                  CompoundButton.OnCheckedChangeListener listener) {
        Switch sw = new Switch(ctx);
        sw.setText(label);
        sw.setChecked(initial);
        sw.setTextSize(13.5f);
        sw.setPadding(0, dp(ctx, 6), 0, dp(ctx, 6));
        sw.setOnCheckedChangeListener(listener);
        parent.addView(sw);
    }
}
