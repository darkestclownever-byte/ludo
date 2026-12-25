package com.kptyagi.ludo.voice;

import android.content.Context;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;

import com.kptyagi.ludo.R;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;
import com.kptyagi.ludo.ui.LudoBoardView;

import java.util.EnumMap;
import java.util.Map;

/**
 * Places small mic / speaker controls right next to each player's name on the board.
 *  - Every player gets a speaker button: tap to silence ONLY that player for you.
 *  - The local human additionally gets a mic button (toggles your microphone).
 *
 * Controls are children of {@code frame} (which wraps the board) and are repositioned
 * with translation after each board draw, so the board's own layout is never touched.
 */
public final class VoiceOverlayController {

    private final Context context;
    private final FrameLayout frame;
    private final LudoBoardView board;
    private final VoiceChatManager voice;
    private final Map<PlayerColor, LinearLayout> pills = new EnumMap<>(PlayerColor.class);
    private final Map<PlayerColor, ImageButton> speakerButtons = new EnumMap<>(PlayerColor.class);
    private ImageButton micButton;
    private PlayerColor micColor;
    private final ViewTreeObserver.OnDrawListener drawListener = this::reposition;
    private final VoiceChatManager.Listener stateListener = this::refreshIcons;
    private final Runnable onMicTap;

    /**
     * @param onMicTap called when the mic button is tapped while permission is missing,
     *                 so the Activity can request RECORD_AUDIO.
     */
    public VoiceOverlayController(@NonNull Context context, @NonNull FrameLayout frame,
                                  @NonNull LudoBoardView board, @NonNull VoiceChatManager voice,
                                  @NonNull Runnable onMicTap) {
        this.context = context;
        this.frame = frame;
        this.board = board;
        this.voice = voice;
        this.onMicTap = onMicTap;
    }

    /** Build controls for the given players. Call once after the roster is known. */
    public void attach(@NonNull Iterable<PlayerColor> colors, PlayerColor localColor) {
        for (PlayerColor c : colors) {
            LinearLayout pill = buildPill();
            if (c != localColor) {
                // You always hear yourself, so the speaker control is only for other players.
                ImageButton speaker = iconButton(R.drawable.ic_speaker);
                speaker.setContentDescription(context.getString(R.string.speaker_on));
                speaker.setOnClickListener(v -> voice.toggleSpeaker(c));
                pill.addView(speaker, iconLp());
                speakerButtons.put(c, speaker);
            }

            if (c == localColor) {
                ImageButton mic = iconButton(R.drawable.ic_mic);
                mic.setContentDescription(context.getString(R.string.mic_on));
                mic.setOnClickListener(v -> {
                    if (!voice.hasMicPermission()) {
                        onMicTap.run();
                    } else {
                        voice.toggleMic();
                    }
                });
                pill.addView(mic, 0, iconLp());
                micButton = mic;
                micColor = c;
            }

            pills.put(c, pill);
            frame.addView(pill, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.START));
        }
        voice.addListener(stateListener);
        board.getViewTreeObserver().addOnDrawListener(drawListener);
        refreshIcons();
    }

    public void detach() {
        voice.removeListener(stateListener);
        if (board.getViewTreeObserver().isAlive()) {
            board.getViewTreeObserver().removeOnDrawListener(drawListener);
        }
        for (LinearLayout p : pills.values()) frame.removeView(p);
        pills.clear();
        speakerButtons.clear();
    }

    /** Place each pill just after its player's name, in board coordinates. */
    private void reposition() {
        for (Map.Entry<PlayerColor, LinearLayout> e : pills.entrySet()) {
            RectF name = board.getHouseNameRect(e.getKey());
            LinearLayout pill = e.getValue();
            if (name.isEmpty()) {
                pill.setVisibility(View.INVISIBLE);
                continue;
            }
            pill.setVisibility(View.VISIBLE);
            float pillW = pill.getWidth();
            float pillH = pill.getHeight();
            if (pillW == 0 || pillH == 0) {
                // Not measured yet; measure once and try again on the next draw.
                pill.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
                pillW = pill.getMeasuredWidth();
                pillH = pill.getMeasuredHeight();
            }
            float x = name.right + dp(6);
            if (x + pillW > board.getWidth()) {
                x = board.getWidth() - pillW - dp(2);
            }
            float y = name.centerY() - pillH / 2f;
            pill.setTranslationX(x);
            pill.setTranslationY(y);
        }
    }

    private void refreshIcons() {
        for (Map.Entry<PlayerColor, ImageButton> e : speakerButtons.entrySet()) {
            boolean on = voice.isSpeakerOn(e.getKey());
            e.getValue().setImageResource(on ? R.drawable.ic_speaker : R.drawable.ic_speaker_off);
            e.getValue().setContentDescription(context.getString(on ? R.string.speaker_on : R.string.speaker_off));
            e.getValue().setAlpha(on ? 1f : 0.55f);
        }
        if (micButton != null) {
            boolean on = voice.isMicOn();
            micButton.setImageResource(on ? R.drawable.ic_mic : R.drawable.ic_mic_off);
            micButton.setContentDescription(context.getString(on ? R.string.mic_on : R.string.mic_off));
            micButton.setBackground(circle(on ? Color.parseColor("#1F8A4C") : Color.parseColor("#7A1F1F")));
        }
    }

    private LinearLayout buildPill() {
        LinearLayout l = new LinearLayout(context);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER);
        l.setPadding(dp(3), dp(3), dp(3), dp(3));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(999));
        bg.setColor(Color.parseColor("#CC160D04"));
        bg.setStroke(dp(1), Color.parseColor("#D4AF37"));
        l.setBackground(bg);
        return l;
    }

    private ImageButton iconButton(int drawableRes) {
        ImageButton b = new ImageButton(context);
        b.setImageResource(drawableRes);
        b.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        b.setPadding(dp(5), dp(5), dp(5), dp(5));
        b.setBackground(circle(Color.parseColor("#2A1A08")));
        b.setColorFilter(Color.parseColor("#FCE7A6"));
        return b;
    }

    private GradientDrawable circle(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        g.setStroke(dp(1), Color.parseColor("#E5A50A"));
        return g;
    }

    private LinearLayout.LayoutParams iconLp() {
        int s = dp(28);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
        lp.setMargins(dp(2), 0, dp(2), 0);
        return lp;
    }

    private int dp(int v) {
        return Math.round(v * context.getResources().getDisplayMetrics().density);
    }
}
