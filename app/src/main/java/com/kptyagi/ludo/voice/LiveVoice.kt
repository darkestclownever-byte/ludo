package com.kptyagi.ludo.voice

import android.content.Context
import android.util.Log
import com.kptyagi.ludo.game.GameTypes.PlayerColor
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import io.livekit.android.room.participant.RemoteParticipant
import io.livekit.android.room.track.RemoteAudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Live voice for an online match through the self-hosted LiveKit SFU.
 *
 * Each phone publishes only its own microphone to the room; the server forwards it to the others.
 * The token comes from the game server ({@code voice_token}); the LiveKit identity is the player id,
 * which [colorFor] maps back to a seat color.
 *
 * Mic on/off drives the local microphone track. Per-player speaker mute sets the volume of that
 * player's remote audio track for this phone only.
 */
class LiveVoice(
    context: Context,
    private val voice: VoiceChatManager,
    private val colorFor: (String) -> PlayerColor?,
) : VoiceChatManager.Transport {

    private val room: Room = LiveKit.create(context.applicationContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Volatile private var connected = false

    /** Connects to the LiveKit room. Call from the UI thread once the token arrives. */
    fun connect(url: String, token: String) {
        if (url.isEmpty() || token.isEmpty()) {
            Log.w(TAG, "connect skipped: empty url or token")
            return
        }
        // Listen first so no track-subscribed event is missed while connecting.
        scope.launch {
            room.events.collect { event -> onRoomEvent(event) }
        }
        scope.launch {
            try {
                room.connect(url, token)
                connected = true
                Log.d(TAG, "livekit connected")
                if (voice.isMicOn()) room.localParticipant.setMicrophoneEnabled(true)
            } catch (e: Exception) {
                Log.w(TAG, "livekit connect failed: " + e)
            }
        }
    }

    /** Disconnects from the room and releases the coroutine scope. */
    fun stop() {
        scope.launch {
            try {
                room.disconnect()
            } catch (e: Exception) {
                Log.w(TAG, "livekit disconnect failed: " + e)
            } finally {
                connected = false
                scope.cancel()
            }
        }
    }

    private fun onRoomEvent(event: RoomEvent) {
        if (event is RoomEvent.TrackSubscribed) {
            Log.d(TAG, "track subscribed from " + event.participant.identity?.value)
            applySpeaker(event.participant)
        }
    }

    override fun onMicChanged(micOn: Boolean) {
        scope.launch {
            if (!connected) return@launch
            try {
                room.localParticipant.setMicrophoneEnabled(micOn)
                Log.d(TAG, "mic " + (if (micOn) "on" else "off"))
            } catch (e: Exception) {
                Log.w(TAG, "mic change failed: " + e)
            }
        }
    }

    override fun onRemoteSpeakerChanged(color: PlayerColor, audible: Boolean) {
        for (p in room.remoteParticipants.values) {
            if (colorOf(p) == color) applySpeaker(p)
        }
    }

    private fun colorOf(p: RemoteParticipant): PlayerColor? {
        val identity = p.identity?.value ?: return null
        return colorFor(identity)
    }

    /** Sets this player's remote audio volume from the local speaker toggle. */
    private fun applySpeaker(p: RemoteParticipant) {
        val color = colorOf(p) ?: return
        val volume = if (voice.isSpeakerOn(color)) 1.0 else 0.0
        for (pair in p.audioTrackPublications) {
            val track = pair.second
            if (track is RemoteAudioTrack) track.setVolume(volume)
        }
    }

    companion object {
        private const val TAG = "LudoVoice"
    }
}
