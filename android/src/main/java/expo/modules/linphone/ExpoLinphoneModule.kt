package expo.modules.linphone

import org.linphone.core.Conference
import android.os.Handler
import android.os.Looper
import android.util.Log
import expo.modules.kotlin.exception.CodedException
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import expo.modules.kotlin.records.Field
import expo.modules.kotlin.records.Record
import org.linphone.core.Account
import org.linphone.core.AccountListenerStub
import org.linphone.core.AudioDevice
import org.linphone.core.Call
import org.linphone.core.Core
import org.linphone.core.CoreListenerStub
import org.linphone.core.Factory
import org.linphone.core.MediaDirection
import org.linphone.core.RegistrationState
import org.linphone.core.TransportType
import java.util.concurrent.CountDownLatch
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build


class NotificationOptionsRecord : Record {
    @Field
    val incomingTitle: String? = null

    @Field
    val ongoingTitle: String? = null

    @Field
    val answerButtonText: String? = null

    @Field
    val declineButtonText: String? = null

    @Field
    val hangupButtonText: String? = null

    @Field
    val incomingChannelName: String? = null

    @Field
    val ongoingChannelName: String? = null

    @Field
    val ringtoneEnabled: Boolean? = null

    @Field
    val smallIconName: String? = null
}

class InitializeOptionsRecord : Record {
    @Field
    val debug: Boolean = false

    @Field
    val notifications: NotificationOptionsRecord? = null
}


class RegisterOptionsRecord : Record {
    @Field
    val username: String = ""

    @Field
    val password: String = ""

    @Field
    val domain: String = ""

    @Field
    val transport: String = "UDP"

    @Field
    val port: Int? = null

    @Field
    val authId: String? = null

    @Field
    val displayName: String? = null
}

class ExpoLinphoneModule : Module() {
    @Volatile
    private var core: Core? = null
    private val coreLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())

    private fun applyNotificationOptions(options: NotificationOptionsRecord?) {
        if (options == null) return
        val current = LinphoneCallService.config
        LinphoneCallService.config = current.copy(
            incomingTitle = options.incomingTitle ?: current.incomingTitle,
            ongoingTitle = options.ongoingTitle ?: current.ongoingTitle,
            answerButtonText = options.answerButtonText ?: current.answerButtonText,
            declineButtonText = options.declineButtonText ?: current.declineButtonText,
            hangupButtonText = options.hangupButtonText ?: current.hangupButtonText,
            incomingChannelName = options.incomingChannelName ?: current.incomingChannelName,
            ongoingChannelName = options.ongoingChannelName ?: current.ongoingChannelName,
            ringtoneEnabled = options.ringtoneEnabled ?: current.ringtoneEnabled,
            smallIconName = options.smallIconName ?: current.smallIconName
        )
    }


    companion object {
        @Volatile
        private var activeInstance: ExpoLinphoneModule? = null

        fun handleNotificationAnswer(callId: String?) {
            activeInstance?.answerFromNotification(callId)
        }

        fun handleNotificationDecline(callId: String?) {
            activeInstance?.declineFromNotification(callId)
        }
    }

    private fun answerFromNotification(callId: String?) {
        val activeCore = core ?: return
        mainHandler.post {
            val targetCall = if (!callId.isNullOrBlank()) {
                findCallById(activeCore, callId)
            } else {
                activeCore.calls.firstOrNull {
                    it.state == Call.State.IncomingReceived || it.state == Call.State.IncomingEarlyMedia
                }
            }
            targetCall?.let { incoming ->
                val params = activeCore.createCallParams(incoming)
                params?.isAudioEnabled = true
                params?.isVideoEnabled = false
                if (params != null) incoming.acceptWithParams(params) else incoming.accept()
            }
        }
    }

    private fun declineFromNotification(callId: String?) {
        val activeCore = core ?: return
        mainHandler.post {
            val targetCall = if (!callId.isNullOrBlank()) {
                findCallById(activeCore, callId)
            } else {
                activeCore.currentCall ?: activeCore.calls.firstOrNull()
            }
            targetCall?.terminate()
        }
    }

    private var audioFocusRequest: AudioFocusRequest? = null

    private fun requestCallAudioFocus() {
        val context = appContext.reactContext ?: return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (audioFocusRequest != null) return
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(attrs)
                .build()
            if (audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                audioFocusRequest = req
            }
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                null,
                AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
            )
        }
    }

    private fun abandonCallAudioFocus() {
        val context = appContext.reactContext ?: return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { req ->
                audioManager.abandonAudioFocusRequest(req)
                audioFocusRequest = null
            }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(null)
        }
    }

    @Volatile
    private var activeConference: Conference? = null

    private val accountListener = object : AccountListenerStub() {
        override fun onRegistrationStateChanged(
            account: Account,
            state: RegistrationState,
            message: String
        ) {
            val identity = account.params.identityAddress?.asStringUriOnly() ?: ""
            Log.d("ExpoLinphone", ">>> AccountListener fired: state=${state.name}, msg=$message, id=$identity")
            sendEvent(
                "onRegistrationStateChanged",
                mapOf(
                    "state" to state.name,
                    "message" to message,
                    "identity" to identity
                )
            )
        }
    }

    private val coreListener = object : CoreListenerStub() {
        override fun onCallStateChanged(
            core: Core,
            call: Call,
            state: Call.State,
            message: String
        ) {
            val callId = getCallId(call)
            val remoteAddress = call.remoteAddress.asStringUriOnly() ?: ""
            val direction = if (call.dir == Call.Dir.Incoming) "Incoming" else "Outgoing"
            Log.d(
                "ExpoLinphone",
                "CallListener id=$callId state=${state.name} dir=$direction remote=$remoteAddress msg=$message"
            )

            appContext.reactContext?.let { ctx ->
                when (state) {
                    Call.State.IncomingReceived,
                    Call.State.IncomingEarlyMedia -> {
                        requestCallAudioFocus()
                        LinphoneCallService.start(ctx, callId, remoteAddress, state.name, isIncomingRinging = true)
                    }

                    Call.State.OutgoingInit,
                    Call.State.Connected,
                    Call.State.StreamsRunning -> {
                        requestCallAudioFocus()
                        LinphoneCallService.start(ctx, callId, remoteAddress, state.name, isIncomingRinging = false)
                    }

                    Call.State.End,
                    Call.State.Released,
                    Call.State.Error -> {
                        if (core.callsNb == 0) {
                            abandonCallAudioFocus()
                            LinphoneCallService.stop(ctx)
                        }
                    }

                    else -> {}
                }
            }


            sendEvent(
                "onCallStateChanged",
                mapOf(
                    "callId" to callId,
                    "state" to state.name,
                    "message" to message,
                    "remoteAddress" to remoteAddress,
                    "direction" to direction
                )
            )
        }


        override fun onConferenceStateChanged(
            core: Core,
            conference: Conference,
            state: Conference.State
        ) {
            activeConference = if (state == Conference.State.Deleted || state == Conference.State.Terminated) {
                null
            } else {
                conference
            }
            Log.d(
                "ExpoLinphone",
                "ConferenceListener state=${state.name} participants=${conference.participantCount} isIn=${conference.isIn}"
            )
            sendEvent(
                "onConferenceStateChanged",
                mapOf(
                    "state" to state.name,
                    "participantCount" to conference.participantCount,
                    "isInConference" to conference.isIn
                )
            )
        }

        override fun onTransferStateChanged(
            core: Core,
            transfered: Call,
            newCallState: Call.State
        ) {
            val callId = getCallId(transfered)
            val remoteAddress = transfered.remoteAddress?.asStringUriOnly() ?: ""
            Log.d("ExpoLinphone", "TransferListener id=$callId remote=$remoteAddress state=${newCallState.name}")
            sendEvent(
                "onCallTransferStateChanged",
                mapOf(
                    "callId" to callId,
                    "remoteAddress" to remoteAddress,
                    "state" to newCallState.name
                )
            )
        }

    }

    private fun getActiveConference(activeCore: Core): Conference? {
        return activeConference ?: activeCore.calls.firstNotNullOfOrNull { it.conference }
    }

    private fun requireCore(): Core {
        return core ?: throw CodedException(
            "ERR_NOT_INITIALIZED",
            "Linphone Core is not initialized. Call initialize() first.",
            null
        )
    }

    private fun getCallId(call: Call): String {
        return call.callLog.callId?.takeIf { it.isNotBlank() }
            ?: "${call.remoteAddress.asStringUriOnly() ?: "unknown"}-${System.identityHashCode(call)}"
    }

    private fun findCallById(activeCore: Core, callId: String): Call? {
        return activeCore.calls.firstOrNull { getCallId(it) == callId }
    }

    private fun serializeCall(call: Call): Map<String, Any> {
        return mapOf(
            "callId" to getCallId(call),
            "remoteAddress" to (call.remoteAddress.asStringUriOnly() ?: ""),
            "direction" to if (call.dir == Call.Dir.Incoming) "Incoming" else "Outgoing",
            "state" to call.state.name,
            "duration" to call.duration,
            "isInConference" to (call.conference != null)
        )
    }

    private fun serializeConference(conference: Conference): Map<String, Any> {
        return mapOf(
            "state" to conference.state.name,
            "participantCount" to conference.participantCount,
            "isInConference" to conference.isIn
        )
    }

    override fun definition() = ModuleDefinition {
        Name("ExpoLinphone")

        // Declare event names that Kotlin is allowed to emit to JavaScript
        Events(
            "onRegistrationStateChanged",
            "onCallStateChanged",
            "onConferenceStateChanged",
            "onCallTransferStateChanged"
        )

        //region -------- Linphone core lifecycle methods --------
        AsyncFunction("initialize") { options: InitializeOptionsRecord? ->
            activeInstance = this@ExpoLinphoneModule
            applyNotificationOptions(options?.notifications)

            synchronized(coreLock) {
                core?.let { existingCore ->
                    return@AsyncFunction mapOf(
                        "version" to existingCore.version,
                        "alreadyInitialized" to true
                    )
                }

                val context = appContext.reactContext
                    ?: throw CodedException("ERR_NO_CONTEXT", "Android React context is unavailable.", null)

                val enableDebug = options?.debug ?: false

                // Run createCore, addListener, AND start() together on the Main Looper thread
                val latch = CountDownLatch(1)
                var createdVersion = ""
                mainHandler.post {
                    val factory = Factory.instance()
                    factory.setDebugMode(enableDebug, "ExpoLinphone")

                    val newCore = factory.createCore(null, null, context)
                    newCore.addListener(coreListener)
                    newCore.isAutoIterateEnabled = true
                    newCore.start()

                    core = newCore
                    createdVersion = newCore.version
                    latch.countDown()
                }
                latch.await()

                return@AsyncFunction mapOf(
                    "version" to createdVersion,
                    "alreadyInitialized" to false
                )
            }
        }

        Function("configureNotifications") { options: NotificationOptionsRecord ->
            applyNotificationOptions(options)
        }

        AsyncFunction("terminate") {
            synchronized(coreLock) {
                core?.let { existingCore ->
                    abandonCallAudioFocus()
                    appContext.reactContext?.let { LinphoneCallService.stop(it) }
                    existingCore.stop()
                    core = null
                }
            }
        }

        Function("isInitialized") {
            return@Function core != null
        }
        //endregion -------- Linphone core lifecycle methods --------

        //region -------- Linphone registration methods --------
        AsyncFunction("register") { options: RegisterOptionsRecord ->
            synchronized(coreLock) {
                val activeCore = requireCore()

                if (options.username.isBlank() || options.domain.isBlank()) {
                    throw CodedException("ERR_INVALID_ARGS", "username and domain are required.", null)
                }

                val factory = Factory.instance()

                val transportType = when (options.transport.uppercase()) {
                    "TCP" -> TransportType.Tcp
                    "TLS" -> TransportType.Tls
                    "UDP" -> TransportType.Udp
                    else -> throw CodedException(
                        "ERR_INVALID_TRANSPORT",
                        "Unsupported transport '${options.transport}'. Expected UDP, TCP, or TLS.",
                        null
                    )
                }

                val identityAddress = factory.createAddress("sip:${options.username}@${options.domain}")
                    ?: throw CodedException("ERR_INVALID_URI", "Invalid SIP identity address.", null)

                options.displayName?.takeIf { it.isNotBlank() }?.let {
                    identityAddress.displayName = it
                }

                val serverUri = if (options.port != null) {
                    "sip:${options.domain}:${options.port}"
                } else {
                    "sip:${options.domain}"
                }
                val serverAddress = factory.createAddress(serverUri)
                    ?: throw CodedException("ERR_INVALID_URI", "Invalid SIP server address.", null)
                serverAddress.transport = transportType

                val effectiveAuthId = options.authId?.takeIf { it.isNotBlank() } ?: options.username
                val authInfo = factory.createAuthInfo(
                    options.username,
                    effectiveAuthId,
                    options.password,
                    null,
                    null,
                    options.domain,
                    null
                )

                val accountParams = activeCore.createAccountParams()
                accountParams.identityAddress = identityAddress
                accountParams.serverAddress = serverAddress
                accountParams.isRegisterEnabled = true

                mainHandler.post {
                    val account = activeCore.createAccount(accountParams)
                    account.addListener(accountListener)
                    activeCore.addAuthInfo(authInfo)
                    activeCore.addAccount(account)
                    activeCore.defaultAccount = account
                }
            }
        }

        AsyncFunction("unregister") {
            synchronized(coreLock) {
                val activeCore = requireCore()
                mainHandler.post {
                    activeCore.defaultAccount?.let { account ->
                        val clonedParams = account.params.clone()
                        clonedParams.isRegisterEnabled = false
                        account.params = clonedParams
                    }
                }
            }
        }

        AsyncFunction("clearAccounts") {
            synchronized(coreLock) {
                val activeCore = requireCore()
                mainHandler.post {
                    activeCore.accountList.forEach { it.removeListener(accountListener) }
                    activeCore.clearAccounts()
                    activeCore.clearAllAuthInfo()
                }
            }
        }

        Function("getRegistrationState") {
            val state = core?.defaultAccount?.state ?: RegistrationState.None
            return@Function state.name
        }
        //endregion -------- Linphone registration methods --------

        //region -------- Linphone audio call --------
        AsyncFunction("call") { sipUri: String ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                if (sipUri.isBlank()) {
                    throw CodedException("ERR_INVALID_ARGS", "Destination SIP URI or extension is required.", null)
                }

                mainHandler.post {
                    val address = activeCore.interpretUrl(sipUri.trim(), false)
                    if (address == null) {
                        Log.e("ExpoLinphone", "Invalid destination SIP URI: $sipUri")
                        return@post
                    }

                    val params = activeCore.createCallParams(null)
                    params?.isAudioEnabled = true
                    params?.isVideoEnabled = false
                    params?.audioDirection = MediaDirection.SendRecv

                    // Match the registered account whose domain matches the target URI (e.g. sip.linphone.org)
                    val matchingAccount = activeCore.accountList.firstOrNull {
                        it.params.domain.equals(address.domain, ignoreCase = true)
                    }
                    if (matchingAccount != null) {
                        params?.account = matchingAccount
                    }

                    if (params != null) {
                        activeCore.inviteAddressWithParams(address, params)
                    } else {
                        activeCore.inviteAddress(address)
                    }
                }
            }
        }


        AsyncFunction("answer") { callId: String? ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                val latch = CountDownLatch(1)
                var actionError: CodedException? = null

                mainHandler.post {
                    val targetCall = if (!callId.isNullOrBlank()) {
                        findCallById(activeCore, callId)
                    } else {
                        activeCore.calls.firstOrNull {
                            it.state == Call.State.IncomingReceived || it.state == Call.State.IncomingEarlyMedia
                        } ?: activeCore.currentCall
                    }

                    if (targetCall == null) {
                        actionError = CodedException(
                            "ERR_CALL_NOT_FOUND",
                            "No incoming call found${if (callId != null) " for callId '$callId'" else ""}.",
                            null
                        )
                    } else {
                        val params = activeCore.createCallParams(targetCall)
                        params?.isAudioEnabled = true
                        params?.isVideoEnabled = false
                        if (params != null) {
                            targetCall.acceptWithParams(params)
                        } else {
                            targetCall.accept()
                        }
                    }
                    latch.countDown()
                }

                latch.await()
                actionError?.let { throw it }
            }
        }

        AsyncFunction("hangup") { callId: String? ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                val latch = CountDownLatch(1)
                var actionError: CodedException? = null

                mainHandler.post {
                    if (!callId.isNullOrBlank()) {
                        val targetCall = findCallById(activeCore, callId)
                        if (targetCall == null) {
                            actionError =
                                CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
                        } else {
                            targetCall.terminate()
                        }
                    } else {
                        val targetCall = activeCore.currentCall ?: activeCore.calls.firstOrNull()
                        if (targetCall != null) {
                            targetCall.terminate()
                        } else {
                            activeCore.terminateAllCalls()
                        }
                    }
                    latch.countDown()
                }

                latch.await()
                actionError?.let { throw it }
            }
        }

        AsyncFunction("setMuted") { muted: Boolean ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                val latch = CountDownLatch(1)
                mainHandler.post {
                    activeCore.isMicEnabled = !muted
                    latch.countDown()
                }
                latch.await()
            }
        }

        Function("isMuted") {
            val activeCore = core ?: return@Function false
            return@Function !activeCore.isMicEnabled
        }

        AsyncFunction("setSpeakerEnabled") { enabled: Boolean ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                val latch = CountDownLatch(1)
                mainHandler.post {
                    val targetType = if (enabled) AudioDevice.Type.Speaker else AudioDevice.Type.Earpiece
                    val matchingDevice = activeCore.audioDevices.firstOrNull { it.type == targetType }
                    if (matchingDevice != null) {
                        activeCore.outputAudioDevice = matchingDevice
                    }
                    latch.countDown()
                }
                latch.await()
            }
        }

        AsyncFunction("sendDtmf") { digit: String ->
            val normalized = digit.trim().uppercase()
            val validDigits = setOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "#")
            if (normalized !in validDigits) {
                throw CodedException(
                    "ERR_INVALID_DTMF",
                    "Invalid DTMF digit '$digit'. Expected a single character: 0-9, *",
                    null
                )
            }
            val dtmfChar = normalized[0]
            synchronized(coreLock) {
                val activeCore = requireCore()
                val latch = CountDownLatch(1)
                var callError: CodedException? = null
                mainHandler.post {
                    val targetCall = activeCore.currentCall ?: activeCore.calls.firstOrNull {
                        it.state == Call.State.StreamsRunning || it.state == Call.State.Connected
                    }
                    if (targetCall == null) {
                        callError = CodedException(
                            "ERR_NO_ACTIVE_CALL",
                            "Cannot send DTMF '$dtmfChar': no active call is currently connected.",
                            null
                        )
                    } else {
                        activeCore.useRfc2833ForDtmf = true
                        targetCall.sendDtmf(dtmfChar)
                        activeCore.playDtmf(dtmfChar, 180)
                    }
                    latch.countDown()
                }
                latch.await()
                callError?.let { throw it }
            }
        }

        AsyncFunction("pauseCall") { callId: String ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                val latch = CountDownLatch(1)
                var actionError: CodedException? = null

                mainHandler.post {
                    val targetCall = findCallById(activeCore, callId)
                    if (targetCall == null) {
                        actionError = CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
                    } else {
                        targetCall.pause()
                    }
                    latch.countDown()
                }

                latch.await()
                actionError?.let { throw it }
            }
        }

        AsyncFunction("resumeCall") { callId: String ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                val latch = CountDownLatch(1)
                var actionError: CodedException? = null

                mainHandler.post {
                    val targetCall = findCallById(activeCore, callId)
                    if (targetCall == null) {
                        actionError = CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
                    } else {
                        targetCall.resume()
                    }
                    latch.countDown()
                }

                latch.await()
                actionError?.let { throw it }
            }
        }

        Function("getCalls") {
            val activeCore = core ?: return@Function emptyList<Map<String, Any>>()
            return@Function activeCore.calls.map { serializeCall(it) }
        }

        Function("getCurrentCall") {
            val current = core?.currentCall ?: return@Function null
            return@Function serializeCall(current)
        }
        //endregion -------- Linphone audio call --------

        //region -------- Linphone conference call --------
        AsyncFunction("mergeCallsIntoConference") {
            synchronized(coreLock) {
                val activeCore = requireCore()
                val latch = CountDownLatch(1)
                var actionError: CodedException? = null

                mainHandler.post {
                    if (activeCore.callsNb < 2) {
                        actionError = CodedException(
                            "ERR_INSUFFICIENT_CALLS",
                            "At least 2 active or paused calls are required to start a conference.",
                            null
                        )
                    } else {
                        val confParams = activeCore.createConferenceParams(null)
                        confParams.isAudioEnabled = true
                        confParams.isVideoEnabled = false

                        val conference = getActiveConference(activeCore)
                            ?: activeCore.createConferenceWithParams(confParams)

                        if (conference == null) {
                            actionError = CodedException(
                                "ERR_CONFERENCE_CREATE_FAILED",
                                "Failed to instantiate local conference.",
                                null
                            )
                        } else {
                            activeConference = conference
                            val participantAddresses = activeCore.calls
                                .mapNotNull { it.remoteAddress }
                                .toTypedArray()

                            val callParams = activeCore.createCallParams(null)
                            callParams?.isAudioEnabled = true
                            callParams?.isVideoEnabled = false

                            conference.inviteParticipants(participantAddresses, callParams)
                        }
                    }
                    latch.countDown()
                }

                latch.await()
                actionError?.let { throw it }
            }
        }

        AsyncFunction("removeFromConference") { callId: String ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                val latch = CountDownLatch(1)
                var actionError: CodedException? = null

                mainHandler.post {
                    val conference = getActiveConference(activeCore)
                    val targetCall = findCallById(activeCore, callId)
                    val remoteAddress = targetCall?.remoteAddress
                    val participant = remoteAddress?.let { conference?.findParticipant(it) }

                    when {
                        conference == null -> {
                            actionError = CodedException("ERR_NO_CONFERENCE", "No active conference found.", null)
                        }

                        targetCall == null || remoteAddress == null -> {
                            actionError =
                                CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
                        }

                        participant == null -> {
                            actionError =
                                CodedException("ERR_PARTICIPANT_NOT_FOUND", "callId '$callId' not a participant.", null)
                        }

                        else -> {
                            conference.removeParticipant(participant)
                        }
                    }
                    latch.countDown()
                }

                latch.await()
                actionError?.let { throw it }
            }
        }

        AsyncFunction("leaveConference") {
            synchronized(coreLock) {
                val activeCore = requireCore()
                val latch = CountDownLatch(1)
                var actionError: CodedException? = null
                mainHandler.post {
                    val conference = getActiveConference(activeCore)
                    if (conference == null) {
                        actionError = CodedException("ERR_NO_CONFERENCE", "No active conference found.", null)
                    } else {
                        conference.leave()
                    }
                    latch.countDown()
                }
                latch.await()
                actionError?.let { throw it }
            }
        }

        AsyncFunction("enterConference") {
            synchronized(coreLock) {
                val activeCore = requireCore()
                val latch = CountDownLatch(1)
                var actionError: CodedException? = null
                mainHandler.post {
                    val conference = getActiveConference(activeCore)
                    if (conference == null) {
                        actionError = CodedException("ERR_NO_CONFERENCE", "No active conference found.", null)
                    } else {
                        conference.enter()
                    }
                    latch.countDown()
                }
                latch.await()
                actionError?.let { throw it }
            }
        }

        AsyncFunction("terminateConference") {
            synchronized(coreLock) {
                val activeCore = requireCore()
                val latch = CountDownLatch(1)
                var actionError: CodedException? = null
                mainHandler.post {
                    val conference = getActiveConference(activeCore)
                    if (conference == null) {
                        actionError = CodedException("ERR_NO_CONFERENCE", "No active conference found.", null)
                    } else {
                        conference.terminate()
                    }
                    latch.countDown()
                }
                latch.await()
                actionError?.let { throw it }
            }
        }

        Function("getConferenceInfo") {
            val activeCore = core ?: return@Function null
            val conference = getActiveConference(activeCore) ?: return@Function null
            return@Function serializeConference(conference)
        }


        /**
         * Sends an unattended SIP REFER message (targetCall.transferTo(destinationAddress)) instructing
         * the PBX to connect the remote caller directly to targetSipUri (e.g., "6039" or "sip:user@sip.linphone.org"),
         * and terminates your local leg once the transfer is accepted.
         */
        AsyncFunction("transferCall") { callId: String, targetSipUri: String ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                if (targetSipUri.isBlank()) {
                    throw CodedException("ERR_INVALID_ARGS", "Target SIP URI or extension is required.", null)
                }

                val latch = CountDownLatch(1)
                var actionError: CodedException? = null

                mainHandler.post {
                    val targetCall = findCallById(activeCore, callId)
                    val destinationAddress = activeCore.interpretUrl(targetSipUri.trim(), false)

                    when {
                        targetCall == null -> {
                            actionError =
                                CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
                        }

                        destinationAddress == null -> {
                            actionError = CodedException(
                                "ERR_INVALID_URI",
                                "Invalid transfer destination: '$targetSipUri'.",
                                null
                            )
                        }

                        else -> {
                            val result = targetCall.transferTo(destinationAddress)
                            if (result != 0) {
                                actionError = CodedException(
                                    "ERR_TRANSFER_FAILED",
                                    "Failed to initiate blind transfer (code $result).",
                                    null
                                )
                            }
                        }
                    }
                    latch.countDown()
                }

                latch.await()
                actionError?.let { throw it }
            }
        }

        /**
         * Used when you have two active/paused calls on your phone (e.g., you put Caller A on hold, called Colleague
         * B to announce the call, and now want to connect Caller A and Colleague B together and drop off).
         *
         * Uses callToTransfer.transferToAnother(targetCall)
         * (which sends a SIP REFER with a Replaces header so the PBX bridges the two legs seamlessly).
         *
         */
        AsyncFunction("attendedTransfer") { callIdToTransfer: String, targetCallId: String ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                if (callIdToTransfer == targetCallId) {
                    throw CodedException("ERR_INVALID_ARGS", "Cannot transfer a call to itself.", null)
                }

                val latch = CountDownLatch(1)
                var actionError: CodedException? = null

                mainHandler.post {
                    val sourceCall = findCallById(activeCore, callIdToTransfer)
                    val destinationCall = findCallById(activeCore, targetCallId)

                    when {
                        sourceCall == null -> {
                            actionError = CodedException(
                                "ERR_CALL_NOT_FOUND",
                                "No call found for callIdToTransfer '$callIdToTransfer'.",
                                null
                            )
                        }

                        destinationCall == null -> {
                            actionError = CodedException(
                                "ERR_CALL_NOT_FOUND",
                                "No call found for targetCallId '$targetCallId'.",
                                null
                            )
                        }

                        else -> {
                            val result = sourceCall.transferToAnother(destinationCall)
                            if (result != 0) {
                                actionError = CodedException(
                                    "ERR_TRANSFER_FAILED",
                                    "Failed to initiate attended transfer (code $result).",
                                    null
                                )
                            }
                        }
                    }
                    latch.countDown()
                }

                latch.await()
                actionError?.let { throw it }
            }
        }

        //endregion -------- Linphone conference call --------

        OnDestroy {
            synchronized(coreLock) {
                core?.let { existingCore ->
                    mainHandler.post {
                        existingCore.accountList.forEach { it.removeListener(accountListener) }
                        existingCore.removeListener(coreListener)
                        existingCore.stop()
                        abandonCallAudioFocus()
                        appContext.reactContext?.let { LinphoneCallService.stop(it) }
                    }
                }
                activeInstance = null
                activeConference = null
                core = null
            }
        }

    }
}
