package com.guardian.core.call

import android.content.Context
import android.media.AudioManager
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
 * (calls/{callId} offer/answer + ICE candidate subcollections) and Google
 * STUN. The microphone only turns on after the callee explicitly accepts.
 * State shows CONNECTED only when ICE actually connects — never faked.
 * Networks that need a TURN relay may fail to connect; that is reported
 * honestly as FAILED with a message.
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
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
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
                            "ownerUid" to (firebase.currentUid() ?: "")
                        )
                    )
                }
            }
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
        })
        if (pc != null) {
            val source = ensureFactory().createAudioSource(MediaConstraints())
            val track = ensureFactory().createAudioTrack("guardian-audio", source)
            track.setEnabled(true)
            pc.addTrack(track, listOf("guardian-stream"))
            audioSource = source
            audioTrack = track
        }
        peerConnection = pc
        return pc
    }

    private fun setAudioMode(inCall: Boolean) {
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audioManager?.mode = if (inCall) {
                AudioManager.MODE_IN_COMMUNICATION
            } else {
                AudioManager.MODE_NORMAL
            }
            if (inCall) audioManager?.isSpeakerphoneOn = true
        } catch (e: Exception) {
            // Audio routing is best-effort.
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
        isCaller = true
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
                    "ownerUid" to (firebase.currentUid() ?: "")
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
                                "ownerUid" to (firebase.currentUid() ?: "")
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
            }, MediaConstraints())
            listenForAnswerAndCandidates(callId)
        }
    }

    /** Callee side: only called after the user taps Accept. Mic turns on here. */
    fun acceptCall(callId: String) {
        isCaller = false
        _state.value = CallUiState(
            phase = CallPhase.CONNECTING, callId = callId, message = "Connecting…"
        )
        val pc = createPeerConnection(callId) ?: run {
            _state.value = _state.value.copy(phase = CallPhase.FAILED, message = "Could not start WebRTC.")
            return
        }
        val regs = mutableListOf<ListenerRegistration>()
        firebase.listenDocument("calls", callId) { data ->
            val offer = data?.get("offer") as? String ?: ""
            if (offer.isNotBlank() && !remoteDescriptionSet) {
                remoteDescriptionSet = true
                pc.setRemoteDescription(
                    SimpleSdpObserver(),
                    SessionDescription(SessionDescription.Type.OFFER, offer)
                )
                drainPendingCandidates()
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
                                    "ownerUid" to (firebase.currentUid() ?: "")
                                )
                            )
                        }
                    }
                    override fun onCreateFailure(error: String?) {
                        _state.value = _state.value.copy(
                            phase = CallPhase.FAILED, message = "Could not answer call: $error"
                        )
                    }
                    override fun onSetSuccess() {}
                    override fun onSetFailure(error: String?) {}
                }, MediaConstraints())
            }
            if ((data?.get("status") as? String) == "ended") {
                _state.value = _state.value.copy(phase = CallPhase.ENDED, message = "Call ended")
                cleanupPeer()
            }
        }?.let { regs += it }
        firebase.listenSubcollection("calls", callId, "callerCandidates") { docs ->
            docs.forEach { (_, data) -> addRemoteCandidate(data) }
        }?.let { regs += it }
        registrations = regs
    }

    private fun listenForAnswerAndCandidates(callId: String) {
        val regs = mutableListOf<ListenerRegistration>()
        firebase.listenDocument("calls", callId) { data ->
            val status = data?.get("status") as? String ?: ""
            val answer = data?.get("answer") as? String ?: ""
            if (answer.isNotBlank() && !remoteDescriptionSet) {
                remoteDescriptionSet = true
                _state.value = _state.value.copy(phase = CallPhase.CONNECTING, message = "Connecting…")
                peerConnection?.setRemoteDescription(
                    SimpleSdpObserver(),
                    SessionDescription(SessionDescription.Type.ANSWER, answer)
                )
                drainPendingCandidates()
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
        val candidate = IceCandidate(
            data["sdpMid"] as? String ?: "",
            (data["sdpMLineIndex"] as? Number)?.toInt() ?: 0,
            data["candidate"] as? String ?: return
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
                mapOf("status" to "rejected", "ownerUid" to (firebase.currentUid() ?: ""))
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
                    mapOf("status" to "ended", "ownerUid" to (firebase.currentUid() ?: ""))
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
        try { audioTrack?.dispose() } catch (e: Exception) { }
        try { audioSource?.dispose() } catch (e: Exception) { }
        try { peerConnection?.close() } catch (e: Exception) { }
        audioTrack = null
        audioSource = null
        peerConnection = null
        remoteDescriptionSet = false
        pendingCandidates.clear()
        setAudioMode(inCall = false)
    }

    private class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(description: SessionDescription?) {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetSuccess() {}
        override fun onSetFailure(error: String?) {}
    }
}
