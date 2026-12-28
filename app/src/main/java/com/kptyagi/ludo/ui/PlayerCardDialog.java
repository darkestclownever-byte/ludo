package com.kptyagi.ludo.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.kptyagi.ludo.R;
import com.kptyagi.ludo.cloud.CloudSync;
import com.kptyagi.ludo.cloud.Friends;
import com.kptyagi.ludo.game.GameTypes.LifetimeStats;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.game.GameTypes.PlayerState;

/**
 * Small player card opened by tapping a seat. Shows avatar, name, W/L/D, leaderboard rank,
 * rating and this match's numbers. Career numbers are only known for this phone's player.
 */
public final class PlayerCardDialog {

    private PlayerCardDialog() {
    }

    /**
     * @param career      this phone's lifetime stats, or null for opponents
     * @param myName      this phone's leaderboard name (Google display name), or null
     * @param friendCode  opponent's friend code if the server shared it, or null (hides Add friend)
     */
    public static void show(Context ctx, PlayerState p, boolean isMe, LifetimeStats career,
                            String myName, String friendCode) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = dp(ctx, 18);
        card.setPadding(pad, pad, pad, pad);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF03241A, 0xFF065F46, 0xFF0B3D2E});
        bg.setCornerRadius(dp(ctx, 18));
        bg.setStroke(dp(ctx, 2), 0xFFD4AF37);
        card.setBackground(bg);

        // Avatar ring
        ImageView avatar = new ImageView(ctx);
        avatar.setImageResource(avatarFor(p.color));
        avatar.setScaleType(ImageView.ScaleType.FIT_CENTER);
        avatar.setPadding(dp(ctx, 4), dp(ctx, 4), dp(ctx, 4), dp(ctx, 4));
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(0xFF0B3D2E);
        ring.setStroke(dp(ctx, 3), 0xFFD4AF37);
        avatar.setBackground(ring);
        card.addView(avatar, new LinearLayout.LayoutParams(dp(ctx, 76), dp(ctx, 76)));

        TextView name = text(ctx, displayName(p.name), 20f, 0xFFF5D27A, true);
        name.setTypeface(Typeface.SERIF, Typeface.BOLD);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(ctx, 10), 0, 0);
        card.addView(name);

        String tag = (isMe ? "You" : "Opponent") + " · " + p.color.label
                + (p.kind == com.kptyagi.ludo.game.GameTypes.PlayerKind.AI ? " · Bot" : "");
        TextView tagView = text(ctx, tag, 12f, 0xFFE9D8A6, false);
        tagView.setGravity(Gravity.CENTER);
        card.addView(tagView);

        // Career row: Win / Loss / Draw / Rank / Rating
        LinearLayout career5 = new LinearLayout(ctx);
        career5.setOrientation(LinearLayout.HORIZONTAL);
        career5.setPadding(0, dp(ctx, 14), 0, dp(ctx, 6));
        String wins = isMe && career != null ? String.valueOf(career.humanWins) : "—";
        String losses = isMe && career != null
                ? String.valueOf(Math.max(0, career.gamesPlayed - career.humanWins)) : "—";
        String draws = isMe ? "0" : "—"; // Ludo has no draws; kept so the card reads W/L/D
        LinearLayout rankCell = statCell(ctx, "Rank", isMe && CloudSync.isLinked() ? "…" : "—");
        LinearLayout ratingCell = statCell(ctx, "Rating", "—");
        career5.addView(statCell(ctx, "Win", wins));
        career5.addView(statCell(ctx, "Loss", losses));
        career5.addView(statCell(ctx, "Draw", draws));
        career5.addView(rankCell);
        career5.addView(ratingCell);
        card.addView(career5);

        // This match
        TextView matchLine = text(ctx,
                "Captures " + p.stats.captures + "  ·  Sixes " + p.stats.sixesRolled
                        + "  ·  Captured " + p.stats.timesCaptured, 12f, 0xFFE9D8A6, false);
        matchLine.setGravity(Gravity.CENTER);
        matchLine.setPadding(0, dp(ctx, 4), 0, dp(ctx, 4));
        card.addView(matchLine);

        AlertDialog.Builder b = new AlertDialog.Builder(ctx).setView(card);
        AlertDialog dialog = b.create();

        if (!isMe && friendCode != null && Friends.isLinked()) {
            Button add = new Button(ctx);
            add.setText("Add friend");
            add.setAllCaps(false);
            add.setTextColor(0xFF03241A);
            GradientDrawable btnBg = new GradientDrawable();
            btnBg.setColor(0xFFF5D27A);
            btnBg.setCornerRadius(dp(ctx, 12));
            add.setBackground(btnBg);
            add.setOnClickListener(v -> Friends.addByCode(friendCode, (ok, message) ->
                    Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show()));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(ctx, 12);
            card.addView(add, lp);
        }

        dialog.show();

        // Leaderboard rank for this phone's player, looked up once the card is open.
        if (isMe && CloudSync.isLinked() && myName != null) {
            CloudSync.fetchLeaderboard((rows, ok) -> {
                String rank = "—";
                if (ok) {
                    for (int i = 0; i < rows.size(); i++) {
                        if (myName.equals(String.valueOf(rows.get(i).get("name")))) {
                            rank = "#" + (i + 1);
                            break;
                        }
                    }
                }
                setStatValue(rankCell, rank);
            });
        }
    }

    private static String displayName(String raw) {
        return raw == null ? "Player" : raw.replace(" (Bot)", "").trim();
    }

    private static int avatarFor(PlayerColor c) {
        switch (c) {
            case GREEN: return R.drawable.avatar_green;
            case YELLOW: return R.drawable.avatar_yellow;
            case BLUE: return R.drawable.avatar_blue;
            default: return R.drawable.avatar_red;
        }
    }

    /** One W/L/D-style cell: big value over a small gold label. Value is child 0. */
    private static LinearLayout statCell(Context ctx, String label, String value) {
        LinearLayout cell = new LinearLayout(ctx);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        TextView v = text(ctx, value, 16f, 0xFFFFFFFF, true);
        v.setGravity(Gravity.CENTER);
        TextView l = text(ctx, label.toUpperCase(), 9.5f, 0xFFD4AF37, true);
        l.setGravity(Gravity.CENTER);
        cell.addView(v);
        cell.addView(l);
        cell.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return cell;
    }

    private static void setStatValue(LinearLayout cell, String value) {
        View v = cell.getChildAt(0);
        if (v instanceof TextView) ((TextView) v).setText(value);
    }

    private static TextView text(Context ctx, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    private static int dp(Context ctx, int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }
}
