package com.kptyagi.ludo.voice;

import androidx.annotation.NonNull;

import com.kptyagi.ludo.game.GameTypes.PlayerColor;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Voice-chat state for a match.
 *
 *  - Local microphone on/off (one mic for the local human player).
 *  - Per-player speaker mute: tapping a player's speaker silences ONLY that player's audio
 *    for you. Others can still hear you unless you mute your own mic.
 *
 * Audio transport is pluggable via {@link Transport}. The default {@link Transport#NONE}
 * keeps state only, because real-time audio needs a signaling / WebRTC server that this
 * project does not have yet. Plug a real implementation in here to make voice live.
 */
public final class VoiceChatManager {

    public interface Transport {
        /** Called when the local mic state changes. */
        void onMicChanged(boolean micOn);

        /** Called when a remote player's speaker (playback for you) changes. */
        void onRemoteSpeakerChanged(@NonNull PlayerColor color, boolean audible);

        Transport NONE = new Transport() {
            @Override
            public void onMicChanged(boolean micOn) {
            }

            @Override
            public void onRemoteSpeakerChanged(@NonNull PlayerColor color, boolean audible) {
            }
        };
    }

    public interface Listener {
        void onVoiceStateChanged();
    }

    private final Set<PlayerColor> participants = EnumSet.noneOf(PlayerColor.class);
    private final Map<PlayerColor, Boolean> speakerAudible = new EnumMap<>(PlayerColor.class);
    private final List<Listener> listeners = new ArrayList<>();
    private Transport transport = Transport.NONE;
    private boolean micOn = false;
    private boolean micPermissionGranted = false;
    private PlayerColor localColor = null;

    public void setTransport(@NonNull Transport t) {
        this.transport = t;
    }

    public void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    /** Set the roster for this match. The local human is the one with {@code localColor}. */
    public void setParticipants(@NonNull List<PlayerColor> colors, PlayerColor localColor) {
        participants.clear();
        participants.addAll(colors);
        this.localColor = localColor;
        for (PlayerColor c : colors) {
            if (!speakerAudible.containsKey(c)) speakerAudible.put(c, true);
        }
        notifyListeners();
    }

    public PlayerColor getLocalColor() {
        return localColor;
    }

    // ---- mic --------------------------------------------------------------

    public void setMicPermissionGranted(boolean granted) {
        micPermissionGranted = granted;
        if (!granted && micOn) {
            micOn = false;
            transport.onMicChanged(false);
        }
        notifyListeners();
    }

    public boolean hasMicPermission() {
        return micPermissionGranted;
    }

    public boolean isMicOn() {
        return micOn;
    }

    /**
     * Toggle the mic. Returns false if permission has not been granted yet,
     * in which case the caller should request RECORD_AUDIO first.
     */
    public boolean toggleMic() {
        if (!micPermissionGranted) {
            android.util.Log.d("LudoVoice", "toggleMic refused: permission not granted in state");
            return false;
        }
        micOn = !micOn;
        transport.onMicChanged(micOn);
        notifyListeners();
        return true;
    }

    // ---- per-player speaker ------------------------------------------------

    public boolean isParticipant(PlayerColor c) {
        return participants.contains(c);
    }

    /** True if audio from this player should be heard by the local user. */
    public boolean isSpeakerOn(PlayerColor c) {
        Boolean v = speakerAudible.get(c);
        return v == null || v;
    }

    /** Mute or unmute ONLY this player's audio for the local user. */
    public void toggleSpeaker(PlayerColor c) {
        if (c == null || c == localColor) return; // you always hear yourself
        boolean next = !isSpeakerOn(c);
        speakerAudible.put(c, next);
        transport.onRemoteSpeakerChanged(c, next);
        notifyListeners();
    }

    private void notifyListeners() {
        for (Listener l : new ArrayList<>(listeners)) {
            l.onVoiceStateChanged();
        }
    }
}
