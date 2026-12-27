package com.kptyagi.ludo.voice;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;

import com.kptyagi.ludo.R;
import com.kptyagi.ludo.game.GameTypes.PlayerColor;

import java.util.EnumMap;
import java.util.Map;

/**
 * Puts small mic / speaker controls inside each player's seat card.
 *  - Every player gets a speaker button: tap to silence ONLY that player for you.
 *  - The local human additionally gets a mic button (toggles your microphone).
 *
 * Each control row is added to the seat slot container given for that color.
 */
public final class VoiceOverlayController {

    private final Context context;
    private final Map<PlayerColor, ViewGroup> slots;
    private final VoiceChatManager voice;
    private final Map<PlayerColor, LinearLayout> pills = new EnumMap<>(PlayerColor.class);
    private final Map<PlayerColor, ImageButton> speakerButtons = new EnumMap<>(PlayerColor.class);
    private ImageButton micButton;
    private final VoiceChatManager.Listener stateListener = this::refreshIcons;
    private final Runnable onMicTap;

    /**
     * @param slots    seat container per color; the controls for that player are added here
     * @param onMicTap called when the mic button is tapped while permission is missing,
     *                 so the Activity can request RECORD_AUDIO.
     */
    public VoiceOverlayController(@NonNull Context context, @NonNull Map<PlayerColor, ViewGroup> slots,
                                  @NonNull VoiceChatManager voice, @NonNull Runnable onMicTap) {
        this.context = context;
        this.slots = slots;
        this.voice = voice;
        this.onMicTap = onMicTap;
    }

    /** Build controls for the given players. Call once after the roster is known. */
    public void attach(@NonNull Iterable<PlayerColor> colors, PlayerColor localColor) {
        for (PlayerColor c : colors) {
            ViewGroup slot = slots.get(c);
            if (slot == null) continue;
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
            }

            pills.put(c, pill);
            slot.addView(pill, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        voice.addListener(stateListener);
        refreshIcons();
    }

    public void detach() {
        voice.removeListener(stateListener);
        for (Map.Entry<PlayerColor, LinearLayout> e : pills.entrySet()) {
            ViewGroup parent = (ViewGroup) e.getValue().getParent();
            if (parent != null) parent.removeView(e.getValue());
        }
        pills.clear();
        speakerButtons.clear();
        micButton = null;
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
