package com.kptyagi.ludo.voice;

import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import android.util.Log;
import android.os.Looper;

import com.kptyagi.ludo.game.GameTypes.PlayerColor;

import org.json.JSONObject;
import org.webrtc.AudioSource;
import org.webrtc.AudioTrack;
import org.webrtc.DataChannel;
import org.webrtc.IceCandidate;
import org.webrtc.MediaConstraints;
import org.webrtc.MediaStream;
import org.webrtc.MediaStreamTrack;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.RtpReceiver;
import org.webrtc.RtpTransceiver;
import org.webrtc.SdpObserver;
import org.webrtc.SessionDescription;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Live voice between online phones over WebRTC audio: one peer connection per other human.
 * Offer / answer / ICE travel through the game server as {type:"voice", to, payload}.
 * The lower player id makes the offer, so the two phones never negotiate at the same time.
 * Mic and per-player speaker state from VoiceChatManager drive the real audio tracks.
 */
public final class VoiceRtc implements VoiceChatManager.Transport {

    public interface Signaler {
        void send(int toPeerId, JSONObject payload);
    }

    private static final String TAG = "LudoVoice";
    private static final String STUN_URL = "stun:stun.l.google.com:19302";
    private static boolean factoryInitialized = false;

    private final Context appContext;
    private final VoiceChatManager voice;
    private final Signaler signaler;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AudioManager audioManager;
    private final Map<Integer, PlayerColor> colorOf = new HashMap<>();
    private final Map<Integer, Peer> peers = new HashMap<>();
    private int myId = -1;
    private boolean running = false;
    private int savedAudioMode = AudioManager.MODE_NORMAL;
    private PeerConnectionFactory factory;
    private AudioSource localSource;
    private AudioTrack localTrack;

    private static final class Peer {
        final int id;
        PeerConnection pc;
        RtpTransceiver transceiver;
        AudioTrack remoteAudio;
        boolean remoteSet = false;
        boolean offered = false;
        boolean helloReplied = false;
        final List<IceCandidate> pendingIce = new ArrayList<>();

        Peer(int id) {
            this.id = id;
        }
    }

    public VoiceRtc(Context context, VoiceChatManager voice, Signaler signaler) {
        this.appContext = context.getApplicationContext();
        this.voice = voice;
        this.signaler = signaler;
        this.audioManager = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
    }

    /** Connects to every other human in the match. seats maps player id to seat color. */
    public void start(Map<Integer, PlayerColor> seats, int localPlayerId) {
        if (running) return;
        running = true;
        myId = localPlayerId;
        colorOf.clear();
        for (Map.Entry<Integer, PlayerColor> e : seats.entrySet()) {
            if (e.getKey() != myId) colorOf.put(e.getKey(), e.getValue());
        }
        savedAudioMode = audioManager.getMode();
        audioManager.setMode(AudioManager.MODE_IN_COMMUNICATION);
        audioManager.setSpeakerphoneOn(true);
        initFactory();
        if (factory == null) return;
        // One local mic track for the whole match, created while the permission is known. Mic on/off only enables it.
        if (voice.hasMicPermission()) ensureLocalTrack();
        // The other phone may not have opened its game screen yet, so each side announces itself.
        // The lower id always makes the offer once the other side answers the hello.
        Log.d(TAG, "start: me=" + myId + " others=" + colorOf.keySet());
        for (int id : colorOf.keySet()) {
            sendSignal(id, "hello", null, null);
        }
    }

    public void stop() {
        if (!running) return;
        running = false;
        for (Peer p : peers.values()) {
            if (p.pc != null) {
                p.pc.close();
                p.pc.dispose();
            }
        }
        peers.clear();
        if (localTrack != null) {
            localTrack.dispose();
            localTrack = null;
        }
        if (localSource != null) {
            localSource.dispose();
            localSource = null;
        }
        if (factory != null) {
            factory.dispose();
            factory = null;
        }
        audioManager.setSpeakerphoneOn(false);
        audioManager.setMode(savedAudioMode);
    }

    // ---- mic and speaker, driven by VoiceChatManager ----------------------

    @Override
    public void onMicChanged(boolean micOn) {
        Log.d(TAG, "mic " + (micOn ? "ON" : "OFF") + " running=" + running
                + " localTrack=" + (localTrack != null) + " peers=" + peers.size());
        if (!running) return;
        if (micOn) ensureLocalTrack();
        if (localTrack != null) localTrack.setEnabled(micOn);
    }

    @Override
    public void onRemoteSpeakerChanged(PlayerColor color, boolean audible) {
        for (Peer p : peers.values()) {
            if (colorOf.get(p.id) == color && p.remoteAudio != null) p.remoteAudio.setEnabled(audible);
        }
    }

    // ---- signaling in ------------------------------------------------------

    /** Handles an offer, answer or ICE candidate relayed from another player. Runs on the main thread. */
    public void onSignal(int from, JSONObject payload) {
        if (!running || payload == null || !colorOf.containsKey(from)) return;
        String kind = payload.optString("kind");
        Log.d(TAG, "recv " + kind + " from " + from);
        if ("hello".equals(kind)) {
            Peer hp = peerFor(from);
            if (myId < from) {
                if (!hp.offered) makeOffer(hp);
            } else if (!hp.helloReplied) {
                hp.helloReplied = true;
                sendSignal(from, "hello", null, null);
            }
            return;
        }
        Peer p = peerFor(from);
        if ("offer".equals(kind)) {
            String sdp = payload.optString("sdp", "");
            p.pc.setRemoteDescription(new NoopSdp() {
                @Override
                public void onSetSuccess() {
                    p.remoteSet = true;
                    flushIce(p);
                    makeAnswer(p);
                }
            }, new SessionDescription(SessionDescription.Type.OFFER, sdp));
        } else if ("answer".equals(kind)) {
            String sdp = payload.optString("sdp", "");
            p.pc.setRemoteDescription(new NoopSdp() {
                @Override
                public void onSetSuccess() {
                    p.remoteSet = true;
                    flushIce(p);
                }
            }, new SessionDescription(SessionDescription.Type.ANSWER, sdp));
        } else if ("ice".equals(kind)) {
            IceCandidate c = new IceCandidate(
                    payload.optString("sdpMid", ""),
                    payload.optInt("sdpMLineIndex", 0),
                    payload.optString("candidate", ""));
            if (p.remoteSet) {
                p.pc.addIceCandidate(c);
            } else {
                p.pendingIce.add(c);
            }
        }
    }

    // ---- internals ----------------------------------------------------------

    private static synchronized void initOnce(Context ctx) {
        if (factoryInitialized) return;
        PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(ctx).createInitializationOptions());
        factoryInitialized = true;
    }

    private void initFactory() {
        if (factory != null) return;
        initOnce(appContext);
        factory = PeerConnectionFactory.builder().createPeerConnectionFactory();
    }

    private Peer peerFor(int id) {
        Peer existing = peers.get(id);
        if (existing != null) return existing;
        Peer p = new Peer(id);
        List<PeerConnection.IceServer> ice = Collections.singletonList(
                PeerConnection.IceServer.builder(STUN_URL).createIceServer());
        PeerConnection.RTCConfiguration config = new PeerConnection.RTCConfiguration(ice);
        p.pc = factory.createPeerConnection(config, new PeerObserver(p));
        // One send/receive audio slot per peer. The mic track is attached later, so no renegotiation is needed.
        p.transceiver = p.pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO);
        if (localTrack != null) p.transceiver.getSender().setTrack(localTrack, false);
        peers.put(id, p);
        return p;
    }

    private void ensureLocalTrack() {
        if (localTrack != null) return;
        if (factory == null || !voice.hasMicPermission()) {
            Log.d(TAG, "no mic track: factory=" + (factory != null) + " permission=" + voice.hasMicPermission());
            return;
        }
        Log.d(TAG, "creating local mic track");
        localSource = factory.createAudioSource(new MediaConstraints());
        localTrack = factory.createAudioTrack("ludo_mic", localSource);
        localTrack.setEnabled(voice.isMicOn());
        for (Peer p : peers.values()) {
            if (p.transceiver != null) p.transceiver.getSender().setTrack(localTrack, false);
        }
    }

    private void makeOffer(Peer p) {
        p.offered = true;
        p.pc.createOffer(new NoopSdp() {
            @Override
            public void onCreateSuccess(SessionDescription sdp) {
                p.pc.setLocalDescription(new NoopSdp(), sdp);
                sendSignal(p.id, "offer", sdp.description, null);
            }
        }, new MediaConstraints());
    }

    private void makeAnswer(Peer p) {
        p.pc.createAnswer(new NoopSdp() {
            @Override
            public void onCreateSuccess(SessionDescription sdp) {
                p.pc.setLocalDescription(new NoopSdp(), sdp);
                // Logs showed the answering phone never started its mic recording, while the
                // offering phone did. Attach the mic track again once the answer is the local side.
                if (localTrack != null && p.transceiver != null) {
                    try {
                        p.transceiver.getSender().setTrack(localTrack, false);
                    } catch (IllegalStateException e) {
                        // The sender is gone; the answer still goes out, mic just stays silent.
                        Log.d(TAG, "re-attach mic failed: " + e.getMessage());
                    }
                }
                sendSignal(p.id, "answer", sdp.description, null);
            }
        }, new MediaConstraints());
    }

    /**
     * onTrack does not fire on every phone (the offering side never got it in the logs),
     * so once ICE is up we also read the remote audio track straight from the receivers.
     * The mic state does not affect this: it is about the negotiated transceivers only.
     */
    private void attachRemoteAudioFromReceivers(Peer p) {
        if (p.pc == null || p.remoteAudio != null) return;
        for (RtpTransceiver t : p.pc.getTransceivers()) {
            if (t.getMediaType() != MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO) continue;
            MediaStreamTrack track = t.getReceiver().track();
            if (track instanceof AudioTrack) {
                p.remoteAudio = (AudioTrack) track;
                p.remoteAudio.setEnabled(speakerOn(p.id));
                Log.d(TAG, "peer " + p.id + " remote audio track (from receiver)");
                return;
            }
        }
        Log.d(TAG, "peer " + p.id + " no remote audio receiver yet");
    }

    /** Debug: direction and sender track of the audio transceiver (tag LudoVoice). */
    private void logAudioState(Peer p) {
        if (p.transceiver == null) return;
        Log.d(TAG, "peer " + p.id + " audio dir=" + p.transceiver.getDirection()
                + " current=" + p.transceiver.getCurrentDirection()
                + " senderTrack=" + (p.transceiver.getSender().track() != null)
                + " micOn=" + voice.isMicOn());
    }

    private void flushIce(Peer p) {
        for (IceCandidate c : p.pendingIce) p.pc.addIceCandidate(c);
        p.pendingIce.clear();
    }

    private void sendSignal(int toId, String kind, String sdp, IceCandidate candidate) {
        JSONObject payload = new JSONObject();
        try {
            payload.put("kind", kind);
            if (sdp != null) payload.put("sdp", sdp);
            if (candidate != null) {
                payload.put("candidate", candidate.sdp);
                payload.put("sdpMid", candidate.sdpMid);
                payload.put("sdpMLineIndex", candidate.sdpMLineIndex);
            }
        } catch (Exception ignored) {
            return;
        }
        Log.d(TAG, "send " + kind + " to " + toId);
        main.post(() -> {
            if (running) signaler.send(toId, payload);
        });
    }

    private boolean speakerOn(int peerId) {
        PlayerColor c = colorOf.get(peerId);
        return c == null || voice.isSpeakerOn(c);
    }

    private void closePeer(Peer p) {
        if (p.pc != null) {
            p.pc.close();
            p.pc.dispose();
        }
    }

    /** Empty callbacks for the SDP steps we do not need to watch. */
    private static class NoopSdp implements SdpObserver {
        @Override
        public void onCreateSuccess(SessionDescription sdp) {
        }

        @Override
        public void onSetSuccess() {
        }

        @Override
        public void onCreateFailure(String error) {
        }

        @Override
        public void onSetFailure(String error) {
        }
    }

    private final class PeerObserver implements PeerConnection.Observer {
        private final Peer peer;

        PeerObserver(Peer peer) {
            this.peer = peer;
        }

        public void onSignalingChange(PeerConnection.SignalingState state) {
        }

        public void onIceConnectionChange(PeerConnection.IceConnectionState state) {
            Log.d(TAG, "peer " + peer.id + " ICE " + state);
            if (state == PeerConnection.IceConnectionState.CONNECTED
                    || state == PeerConnection.IceConnectionState.COMPLETED) {
                // Exceptions must not escape a WebRTC observer callback: the native
                // side aborts the whole process (JNI "ExceptionCheck" fatal).
                try {
                    logAudioState(peer);
                } catch (RuntimeException e) {
                    Log.w(TAG, "peer " + peer.id + " logAudioState failed: " + e);
                }
                try {
                    attachRemoteAudioFromReceivers(peer);
                } catch (RuntimeException e) {
                    Log.w(TAG, "peer " + peer.id + " attachRemoteAudio failed: " + e);
                }
            }
        }

        public void onIceConnectionReceivingChange(boolean receiving) {
        }

        public void onIceGatheringChange(PeerConnection.IceGatheringState state) {
        }

        public void onIceCandidate(IceCandidate candidate) {
            sendSignal(peer.id, "ice", null, candidate);
        }

        public void onIceCandidatesRemoved(IceCandidate[] candidates) {
        }

        public void onAddStream(MediaStream stream) {
        }

        public void onRemoveStream(MediaStream stream) {
        }

        public void onDataChannel(DataChannel channel) {
        }

        public void onRenegotiationNeeded() {
        }

        public void onAddTrack(RtpReceiver receiver, MediaStream[] streams) {
        }

        public void onTrack(RtpTransceiver transceiver) {
            MediaStreamTrack track = transceiver.getReceiver().track();
            Log.d(TAG, "peer " + peer.id + " remote audio track");
            if (track instanceof AudioTrack) {
                peer.remoteAudio = (AudioTrack) track;
                peer.remoteAudio.setEnabled(speakerOn(peer.id));
            }
        }
    }
}
