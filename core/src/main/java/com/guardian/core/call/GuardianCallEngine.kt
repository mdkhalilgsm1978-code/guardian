package com.guardian.core.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import com.google.firebase.firestore.ListenerRegistration
import com.guardian.core.firebase.FirebaseGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.UUID

enum class CallPhase { IDLE, RINGING_OUT, RINGING_IN, CONNECTING, CONNECTED, ENDED, FAILED }

data class CallUiState(
    val phase: CallPhase = CallPhase.IDLE,
    val callId: String = "",
    val message: String = "",
    val muted: Boolean = false,
    val startedAtMillis: Long = 0L
)

/**
 * Real Guardian voice calls: WebRTC audio with Firestore signaling
 * (calls/{callId} offer/answer + ICE candidate subcollections), Google
 * STUN and a public TURN relay fallback for CGNAT/symmetric-NAT
 * networks (replace with a private TURN server for production). The
 * microphone only turns on after the callee explicitly accepts.
 * State shows CONNECTED only when ICE actually connects — never faked.
 *
 * v1.5.0 no-audio fixes: communication audio mode + speaker routing +
 * audio focus are set BEFORE the peer connection/audio source are
 * created (previously only on ICE CONNECTED, so on many OEMs the
 * track recorded/played through the wrong route, inaudibly);
 * offer/answer and ICE candidates are applied from the
 * setRemoteDescription success callback instead of racing it;
 * duplicate ICE candidates from full-snapshot listeners are deduped;
 * a missing RECORD_AUDIO permission fails loudly instead of sending
 * silence; stale peer state is cleaned before every new call; the
 * remote audio track is explicitly enabled on arrival.
 */
class GuardianCallEngine(
    private val context: Context,
    private val firebase: FirebaseGateway,
    private val myRole: String // PARENT or CHILD
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(CallUiState())
    val state: StateFlow<CallUiState> = _state.asStateFlow()

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var registrations: List<ListenerRegistration> = emptyList()
    private var remoteDescriptionSet = false
    private val pendingCandidates = mutableListOf<IceCandidate>()
    private val seenCandidates = mutableSetOf<String>()
    private var audioFocusRequest: AudioFocusRequest? = null
    private var isCaller = false

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions()
        )
        val audioModule = JavaAudioDeviceModule.builder(context)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
        val created = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioModule)
            .createPeerConnectionFactory()
        factory = created
        return created
    }

    private fun createPeerConnection(callId: String): PeerConnection? {
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            // Public OpenRelay TURN fallback: STUN alone cannot connect
            // two phones behind CGNAT/symmetric NAT (typical mobile
            // data), which presented as a call with no audio / never
            // connecting. ICE only uses the relay when direct paths fail.
            PeerConnection.IceServer.builder(
                listOf(
                    "turn:openrelay.metered.ca:80",
                    "turn:openrelay.metered.ca:443",
                    "turn:openrelay.metered.ca:443?transport=tcp"
                )
            ).setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer()
        )
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportPolicy = PeerConnection.IceTransportPolicy.ALL
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            continualGatheringPolicy =
                PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val pc = ensureFactory().createPeerConnection(config, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        setAudioMode(inCall = true)
                        _state.value = _state.value.copy(
                            phase = CallPhase.CONNECTED,
                            message = "Connected",
                            startedAtMillis = if (_state.value.startedAtMillis == 0L) {
                                System.currentTimeMillis()
                            } else {
                                _state.value.startedAtMillis
                            }
                        )
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        _state.value = _state.value.copy(
                            phase = CallPhase.FAILED,
                            message = "Call could not connect on this network (a TURN relay may be needed). " +
                                "Try voice messages instead."
                        )
                        cleanupPeer()
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        if (_state.value.phase == CallPhase.CONNECTED) {
                            _state.value = _state.value.copy(message = "Connection interrupted…")
                        }
                    }
                    else -> {}
                }
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null) return
                val subcollection = if (isCaller) "callerCandidates" else "calleeCandidates"
                scope.launch {
                    firebase.pushSubDocument(
                        "calls", callId, subcollection,
                        mapOf(
                            "sdpMid" to (candidate.sdpMid ?: ""),
                            "sdpMLineIndex" to candidate.sdpMLineIndex,
                            "candidate" to candidate.sdp,
                            "ownerUid" to (firebase.currentOwnerUid() ?: "")
                        )
                    )
                }
            }
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                // Remote audio must be explicitly enabled; a disabled
                // receiver track is a connected call with no sound.
                try { receiver?.track()?.setEnabled(true) } catch (e: Exception) { }
                setAudioMode(inCall = true)
            }
        })
        if (pc != null) {
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            val source = ensureFactory().createAudioSource(audioConstraints)
            val track = ensureFactory().createAudioTrack("guardian-audio", source)
            track.setEnabled(!_state.value.muted)
            pc.addTrack(track, listOf("guardian-stream"))
            audioSource = source
            audioTrack = track
        }
        peerConnection = pc
        return pc
    }

    private fun hasMicPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Communication-mode audio with speaker routing and audio focus.
     * Must run BEFORE the audio source/track are created and again
     * when ICE connects; restoring happens in [cleanupPeer].
     */
    @Suppress("DEPRECATION") // isSpeakerphoneOn fallback pre-API 31
    private fun setAudioMode(inCall: Boolean) {
        try {
            val audioManager =
                context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    ?: return
            if (inCall) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                if (audioManager.isMicrophoneMute) {
                    audioManager.isMicrophoneMute = false
                }
                // A voice-call stream left at zero is a silent call.
                val maxVolume = audioManager
                    .getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
                if (audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL) == 0 &&
                    maxVolume > 0
                ) {
                    audioManager.setStreamVolume(
                        AudioManager.STREAM_VOICE_CALL,
                        (maxVolume * 3 / 4).coerceAtLeast(1), 0
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val speaker = audioManager.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speaker != null) {
                        audioManager.setCommunicationDevice(speaker)
                    } else {
                        audioManager.isSpeakerphoneOn = true
                    }
                } else {
                    audioManager.isSpeakerphoneOn = true
                }
                if (audioFocusRequest == null) {
                    val request = AudioFocusRequest.Builder(
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                    ).setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    ).setOnAudioFocusChangeListener { }
                        .build()
                    audioFocusRequest = request
                    audioManager.requestAudioFocus(request)
                }
            } else {
                audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    audioManager.clearCommunicationDevice()
                }
                audioManager.isSpeakerphoneOn = false
                audioManager.mode = AudioManager.MODE_NORMAL
            }
        } catch (e: Exception) {
            // Audio routing is best-effort; the call itself continues.
        }
    }

    /** Caller side: creates the call doc (ringing) and publishes the offer. */
    fun startCall() {
        if (!firebase.isConfigured || firebase.currentUid() == null) {
            _state.value = CallUiState(
                phase = CallPhase.FAILED,
                message = "Sign in with the parent account first — calls need Firebase."
            )
            return
        }
        if (!hasMicPermission()) {
            _state.value = CallUiState(
                phase = CallPhase.FAILED,
                message = "Microphone permission is needed for a voice call. " +
                    "Allow it, then call again."
            )
            return
        }
        cleanupPeer() // stale peer/flags from a previous call poison the next
        isCaller = true
        setAudioMode(inCall = true)
        val callId = "call-" + UUID.randomUUID().toString().take(12)
        _state.value = CallUiState(
            phase = CallPhase.RINGING_OUT, callId = callId,
            message = "Calling… waiting for the other device to accept"
        )
        val pc = createPeerConnection(callId) ?: run {
            _state.value = _state.value.copy(phase = CallPhase.FAILED, message = "Could not start WebRTC.")
            return
        }
        scope.launch {
            firebase.pushDocument(
                "calls", callId,
                mapOf(
                    "callerRole" to myRole,
                    "status" to "ringing",
                    "offer" to "",
                    "answer" to "",
                    "createdAtMillis" to System.currentTimeMillis(),
                    "ownerUid" to (firebase.currentOwnerUid() ?: "")
                )
            )
            pc.createOffer(object : SdpObserver {
                override fun onCreateSuccess(description: SessionDescription?) {
                    if (description == null) return
                    pc.setLocalDescription(SimpleSdpObserver(), description)
                    scope.launch {
                        firebase.updateDocument(
                            "calls", callId,
                            mapOf(
                                "offer" to description.description,
                                "ownerUid" to (firebase.currentOwnerUid() ?: "")
                            )
                        )
                    }
                }
                override fun onCreateFailure(error: String?) {
                    _state.value = _state.value.copy(
                        phase = CallPhase.FAILED, message = "Could not create call offer: $error"
                    )
                }
                override fun onSetSuccess() {}
                override fun onSetFailure(error: String?) {}
            }, offerAnswerConstraints())
            listenForAnswerAndCandidates(callId)
        }
    }

    /** Callee side: only called after the user taps Accept. Mic turns on here. */
    fun acceptCall(callId: String) {
        if (!hasMicPermission()) {
            _state.value = CallUiState(
                phase = CallPhase.FAILED, callId = callId,
                message = "Microphone permission is needed to answer. " +
                    "Allow it, then accept again."
            )
            return
        }
        cleanupPeer()
        isCaller = false
        setAudioMode(inCall = true)
        _state.value = CallUiState(
            phase = CallPhase.CONNECTING, callId = callId, message = "Connecting…"
        )
        val pc = createPeerConnection(callId) ?: run {
            _state.value = _state.value.copy(
                phase = CallPhase.FAILED, message = "Could not start WebRTC."
            )
            return
        }
        val regs = mutableListOf<ListenerRegistration>()
        firebase.listenDocument("calls", callId) { data ->
            val offer = data?.get("offer") as? String ?: ""
            if (offer.isNotBlank() && !remoteDescriptionSet) {
                remoteDescriptionSet = true
                // Answer + queued ICE only after the remote offer is
                // actually applied; racing it dropped candidates and
                // could produce an answer with no audio section.
                pc.setRemoteDescription(
                    object : SdpObserver {
                        override fun onCreateSuccess(d: SessionDescription?) {}
                        override fun onCreateFailure(error: String?) {}
                        override fun onSetSuccess() {
                            drainPendingCandidates()
                            createAnswer(pc, callId)
                        }
                        override fun onSetFailure(error: String?) {
                            remoteDescriptionSet = false
                            _state.value = _state.value.copy(
                                phase = CallPhase.FAILED,
                                message = "Could not set up call audio: $error"
                            )
                        }
                    },
                    SessionDescription(SessionDescription.Type.OFFER, offer)
                )
            }
            if ((data?.get("status") as? String) == "ended") {
                _state.value = _state.value.copy(
                    phase = CallPhase.ENDED, message = "Call ended"
                )
                cleanupPeer()
            }
        }?.let { regs += it }
        firebase.listenSubcollection("calls", callId, "callerCandidates") { docs ->
            docs.forEach { (_, data) -> addRemoteCandidate(data) }
        }?.let { regs += it }
        registrations = regs
    }

    private fun offerAnswerConstraints(): MediaConstraints =
        MediaConstraints().apply {
            mandatory.add(
                MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true")
            )
            mandatory.add(
                MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false")
            )
        }

    private fun createAnswer(pc: PeerConnection, callId: String) {
        pc.createAnswer(object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription?) {
                if (description == null) return
                pc.setLocalDescription(SimpleSdpObserver(), description)
                scope.launch {
                    firebase.updateDocument(
                        "calls", callId,
                        mapOf(
                            "answer" to description.description,
                            "status" to "accepted",
                            "ownerUid" to (firebase.currentOwnerUid() ?: "")
                        )
                    )
                }
            }
            override fun onCreateFailure(error: String?) {
                _state.value = _state.value.copy(
                    phase = CallPhase.FAILED,
                    message = "Could not answer call: $error"
                )
            }
            override fun onSetSuccess() {}
            override fun onSetFailure(error: String?) {}
        }, offerAnswerConstraints())
    }

    private fun listenForAnswerAndCandidates(callId: String) {
        val regs = mutableListOf<ListenerRegistration>()
        firebase.listenDocument("calls", callId) { data ->
            val status = data?.get("status") as? String ?: ""
            val answer = data?.get("answer") as? String ?: ""
            if (answer.isNotBlank() && !remoteDescriptionSet) {
                remoteDescriptionSet = true
                _state.value = _state.value.copy(
                    phase = CallPhase.CONNECTING, message = "Connecting…"
                )
                peerConnection?.setRemoteDescription(
                    object : SdpObserver {
                        override fun onCreateSuccess(d: SessionDescription?) {}
                        override fun onCreateFailure(error: String?) {}
                        override fun onSetSuccess() { drainPendingCandidates() }
                        override fun onSetFailure(error: String?) {
                            remoteDescriptionSet = false
                            _state.value = _state.value.copy(
                                phase = CallPhase.FAILED,
                                message = "Could not set up call audio: $error"
                            )
                        }
                    },
                    SessionDescription(SessionDescription.Type.ANSWER, answer)
                )
            }
            if (status == "rejected") {
                _state.value = _state.value.copy(phase = CallPhase.ENDED, message = "Call rejected")
                cleanupPeer()
            }
            if (status == "ended" && _state.value.phase != CallPhase.IDLE) {
                _state.value = _state.value.copy(phase = CallPhase.ENDED, message = "Call ended")
                cleanupPeer()
            }
        }?.let { regs += it }
        firebase.listenSubcollection("calls", callId, "calleeCandidates") { docs ->
            docs.forEach { (_, data) -> addRemoteCandidate(data) }
        }?.let { regs += it }
        registrations = regs
    }

    private fun addRemoteCandidate(data: Map<String, Any?>) {
        val sdp = data["candidate"] as? String ?: return
        if (sdp.isBlank() || !seenCandidates.add(sdp)) return
        val candidate = IceCandidate(
            data["sdpMid"] as? String ?: "",
            (data["sdpMLineIndex"] as? Number)?.toInt() ?: 0,
            sdp
        )
        if (remoteDescriptionSet) {
            peerConnection?.addIceCandidate(candidate)
        } else {
            pendingCandidates += candidate
        }
    }

    private fun drainPendingCandidates() {
        pendingCandidates.forEach { peerConnection?.addIceCandidate(it) }
        pendingCandidates.clear()
    }

    fun rejectCall(callId: String) {
        scope.launch {
            firebase.updateDocument(
                "calls", callId,
                mapOf("status" to "rejected", "ownerUid" to (firebase.currentOwnerUid() ?: ""))
            )
        }
        _state.value = CallUiState(phase = CallPhase.ENDED, callId = callId, message = "Call rejected")
    }

    fun endCall() {
        val callId = _state.value.callId
        if (callId.isNotBlank()) {
            scope.launch {
                firebase.updateDocument(
                    "calls", callId,
                    mapOf("status" to "ended", "ownerUid" to (firebase.currentOwnerUid() ?: ""))
                )
            }
        }
        _state.value = _state.value.copy(phase = CallPhase.ENDED, message = "Call ended")
        cleanupPeer()
    }

    fun setMuted(muted: Boolean) {
        audioTrack?.setEnabled(!muted)
        _state.value = _state.value.copy(muted = muted)
    }

    fun reset() {
        cleanupPeer()
        _state.value = CallUiState()
    }

    private fun cleanupPeer() {
        registrations.forEach { try { it.remove() } catch (e: Exception) { } }
        registrations = emptyList()
        // Close the peer connection before disposing its track/source.
        try { peerConnection?.close() } catch (e: Exception) { }
        try { audioTrack?.dispose() } catch (e: Exception) { }
        try { audioSource?.dispose() } catch (e: Exception) { }
        audioTrack = null
        audioSource = null
        peerConnection = null
        remoteDescriptionSet = false
        pendingCandidates.clear()
        seenCandidates.clear()
        setAudioMode(inCall = false)
    }

    private class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(description: SessionDescription?) {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetSuccess() {}
        override fun onSetFailure(error: String?) {}
    }
}
