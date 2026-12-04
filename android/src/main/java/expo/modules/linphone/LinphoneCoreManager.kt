package expo.modules.linphone

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import expo.modules.kotlin.exception.CodedException
import org.linphone.core.Account
import org.linphone.core.AccountListenerStub
import org.linphone.core.AudioDevice
import org.linphone.core.Call
import org.linphone.core.Conference
import org.linphone.core.Core
import org.linphone.core.CoreListenerStub
import org.linphone.core.Factory
import org.linphone.core.LogLevel
import org.linphone.core.MediaDirection
import org.linphone.core.RegistrationState
import org.linphone.core.TransportType
import java.util.concurrent.CountDownLatch

class LinphoneCoreManager(
    private val contextProvider: () -> Context?,
    private val audioFocusManager: LinphoneAudioFocusManager,
    private val onEvent: (eventName: String, payload: Map<String, Any>) -> Unit
) {
    @Volatile
    private var core: Core? = null

    @Volatile
    private var isDebugEnabled: Boolean = false

    private fun logDebug( message: String, tag: String? = "ExpoLinphone") {
        if (isDebugEnabled) {
            Log.d(tag, message)
        }
    }

    @Volatile
    private var activeConference: Conference? = null

    private val coreLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val accountListener = object : AccountListenerStub() {
        override fun onRegistrationStateChanged(
            account: Account,
            state: RegistrationState,
            message: String
        ) {
            val identity = account.params.identityAddress?.asStringUriOnly() ?: ""
            Log.d("ExpoLinphone", "AccountListener state=${state.name} msg=$message id=$identity")
            onEvent(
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
            val remoteAddress = call.remoteAddress?.asStringUriOnly() ?: ""
            val direction = if (call.dir == Call.Dir.Incoming) "Incoming" else "Outgoing"
            Log.d("ExpoLinphone", "CallListener id=$callId state=${state.name} dir=$direction remote=$remoteAddress msg=$message")

            contextProvider()?.let { ctx ->
                when (state) {
                    Call.State.IncomingReceived,
                    Call.State.IncomingEarlyMedia -> {
                        audioFocusManager.request()
                        LinphoneCallService.start(ctx, callId, remoteAddress, state.name, isIncomingRinging = true)
                    }
                    Call.State.OutgoingInit,
                    Call.State.Connected,
                    Call.State.StreamsRunning -> {
                        audioFocusManager.request()
                        LinphoneCallService.start(ctx, callId, remoteAddress, state.name, isIncomingRinging = false)
                    }
                    Call.State.End,
                    Call.State.Released,
                    Call.State.Error -> {
                        if (core.callsNb == 0) {
                            audioFocusManager.abandon()
                            LinphoneCallService.stop(ctx)
                        }
                    }
                    else -> {}
                }
            }

            onEvent(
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
            Log.d("ExpoLinphone", "ConferenceListener state=${state.name} participants=${conference.participantCount} isIn=${conference.isIn}")
            onEvent(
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
            val remoteAddress = transfered.remoteAddress.asStringUriOnly() ?: ""
            Log.d("ExpoLinphone", "TransferListener id=$callId remote=$remoteAddress state=${newCallState.name}")
            onEvent(
                "onCallTransferStateChanged",
                mapOf(
                    "callId" to callId,
                    "remoteAddress" to remoteAddress,
                    "state" to newCallState.name
                )
            )
        }

        override fun onAudioDevicesListUpdated(core: Core) {
            logDebug("AudioDevicesListUpdated count=${core.extendedAudioDevices.size}")
            onEvent("onAudioDevicesChanged", emptyMap())
        }
    }

    private fun requireCore(): Core {
        return core ?: throw CodedException(
            "ERR_NOT_INITIALIZED",
            "Linphone Core is not initialized. Call initialize() first.",
            null
        )
    }

    private fun getAudioDeviceId(device: AudioDevice): String {
        return "${device.driverName}:${device.deviceName}:${device.type.name}"
    }

    private fun getCallId(call: Call): String {
        return call.callLog.callId?.takeIf { it.isNotBlank() }
            ?: "${call.remoteAddress.asStringUriOnly() ?: "unknown"}-${System.identityHashCode(call)}"
    }

    private fun findCallById(activeCore: Core, callId: String): Call? {
        return activeCore.calls.firstOrNull { getCallId(it) == callId }
    }

    private fun serializeCallLeg(call: Call): Map<String, Any> {
        val state = call.state
        return mapOf(
            "callId" to getCallId(call),
            "remoteAddress" to (call.remoteAddress?.asStringUriOnly() ?: ""),
            "displayName" to (call.remoteAddress?.displayName ?: ""),
            "direction" to if (call.dir == Call.Dir.Incoming) "Incoming" else "Outgoing",
            "state" to state.name,
            "duration" to call.duration,
            "isActive" to (state == Call.State.StreamsRunning || state == Call.State.Connected),
            "isPaused" to (state == Call.State.Paused || state == Call.State.PausedByRemote),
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

    private fun serializeAudioDevice(activeCore: Core, device: AudioDevice): Map<String, Any> {
        val currentOut = activeCore.outputAudioDevice
        val currentIn = activeCore.inputAudioDevice
        val deviceId = getAudioDeviceId(device)

        return mapOf(
            "id" to deviceId,
            "name" to device.deviceName,
            "driverName" to device.driverName,
            "type" to device.type.name,
            "hasOutput" to device.hasCapability(AudioDevice.Capabilities.CapabilityPlay),
            "hasInput" to device.hasCapability(AudioDevice.Capabilities.CapabilityRecord),
            "isCurrentOutput" to (currentOut != null && getAudioDeviceId(currentOut) == deviceId),
            "isCurrentInput" to (currentIn != null && getAudioDeviceId(currentIn) == deviceId)
        )
    }

    private fun emptyCallSnapshot(): Map<String, Any?> {
        return mapOf(
            "hasCalls" to false,
            "currentCall" to null,
            "calls" to emptyList<Map<String, Any>>(),
            "conference" to null,
            "isMuted" to false
        )
    }

    /** Helper that executes a block synchronously on Android's Main Looper and propagates CodedExceptions. */
    private fun <T> runOnMainSync(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return block()
        }
        val latch = CountDownLatch(1)
        var result: T? = null
        var error: Throwable? = null

        mainHandler.post {
            try {
                result = block()
            } catch (t: Throwable) {
                error = t
            } finally {
                latch.countDown()
            }
        }

        latch.await()
        error?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    fun initialize(
        debug: Boolean,
        verifyServerCertificates: Boolean = true,
        verifyServerCn: Boolean = true
    ): Map<String, Any> {
        synchronized(coreLock) {
            core?.let { existingCore ->
                return mapOf(
                    "version" to existingCore.version,
                    "alreadyInitialized" to true
                )
            }

            val context = contextProvider()
                ?: throw CodedException("ERR_NO_CONTEXT", "Android React context is unavailable.", null)

            val version = runOnMainSync {
                val factory = Factory.instance()
                factory.enableLogcatLogs(debug)
                factory.setLoggerDomain("ExpoLinphone")
                factory.loggingService.setLogLevel(
                    if (debug) LogLevel.Message else LogLevel.Error
                )
                isDebugEnabled = debug

                val newCore = factory.createCore(null, null, context)
                newCore.addListener(coreListener)
                newCore.isAutoIterateEnabled = true
                Log.d("CERT", "verifyServerCertificates : $verifyServerCertificates")
                Log.d("CERT", "verifyServerCn : $verifyServerCn")
                newCore.verifyServerCertificates(verifyServerCertificates)
                newCore.verifyServerCn(verifyServerCn)
                newCore.isKeepAliveEnabled = true
                newCore.start()

                core = newCore
                newCore.version
            }

            return mapOf(
                "version" to version,
                "alreadyInitialized" to false
            )
        }
    }

    fun setCertificateVerification(verifyServerCertificates: Boolean, verifyServerCn: Boolean) {
        synchronized(coreLock) {
            terminate()
            initialize(true, verifyServerCertificates, verifyServerCn)
        }
    }


    fun terminate() {
        synchronized(coreLock) {
            core?.let { existingCore ->
                runOnMainSync {
                    existingCore.accountList.forEach { it.removeListener(accountListener) }
                    existingCore.removeListener(coreListener)
                    existingCore.stop()
                }
            }
            audioFocusManager.abandon()
            contextProvider()?.let { LinphoneCallService.stop(it) }
            activeConference = null
            core = null
        }
    }

    fun isInitialized(): Boolean = core != null
    fun register(options: RegisterOptionsRecord) {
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

            runOnMainSync {
                val account = activeCore.createAccount(accountParams)
                account.addListener(accountListener)
                activeCore.addAuthInfo(authInfo)
                activeCore.addAccount(account)
                activeCore.defaultAccount = account
            }
        }
    }
    fun unregister() {
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                activeCore.defaultAccount?.let { account ->
                    val clonedParams = account.params.clone()
                    clonedParams.isRegisterEnabled = false
                    account.params = clonedParams
                }
            }
        }
    }
    fun clearAccounts() {
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                activeCore.accountList.forEach { it.removeListener(accountListener) }
                activeCore.clearAccounts()
                activeCore.clearAllAuthInfo()
            }
        }
    }
    fun getRegistrationState(): String {
        return (core?.defaultAccount?.state ?: RegistrationState.None).name
    }
    fun call(sipUri: String) {
        synchronized(coreLock) {
            val activeCore = requireCore()
            if (sipUri.isBlank()) {
                throw CodedException("ERR_INVALID_ARGS", "Destination SIP URI or extension is required.", null)
            }
            runOnMainSync {
                val address = activeCore.interpretUrl(sipUri.trim(), false)
                    ?: throw CodedException("ERR_INVALID_URI", "Invalid destination SIP URI: $sipUri", null)
                val params = activeCore.createCallParams(null)
                params?.isAudioEnabled = true
                params?.isVideoEnabled = false
                params?.audioDirection = MediaDirection.SendRecv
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
    fun answer(callId: String?) {
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                val targetCall = if (!callId.isNullOrBlank()) {
                    findCallById(activeCore, callId)
                } else {
                    activeCore.calls.firstOrNull {
                        it.state == Call.State.IncomingReceived || it.state == Call.State.IncomingEarlyMedia
                    } ?: activeCore.currentCall
                } ?: throw CodedException(
                    "ERR_CALL_NOT_FOUND",
                    "No incoming call found${if (callId != null) " for callId '$callId'" else ""}.",
                    null
                )
                val params = activeCore.createCallParams(targetCall)
                params?.isAudioEnabled = true
                params?.isVideoEnabled = false
                if (params != null) {
                    targetCall.acceptWithParams(params)
                } else {
                    targetCall.accept()
                }
            }
        }
    }
    fun hangup(callId: String?) {
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                if (!callId.isNullOrBlank()) {
                    val targetCall = findCallById(activeCore, callId)
                        ?: throw CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
                    targetCall.terminate()
                } else {
                    val targetCall = activeCore.currentCall ?: activeCore.calls.firstOrNull()
                    if (targetCall != null) {
                        targetCall.terminate()
                    } else {
                        activeCore.terminateAllCalls()
                    }
                }
            }
        }
    }
    fun pauseCall(callId: String) {
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                val targetCall = findCallById(activeCore, callId)
                    ?: throw CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
                targetCall.pause()
            }
        }
    }
    fun resumeCall(callId: String) {
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                val targetCall = findCallById(activeCore, callId)
                    ?: throw CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
                targetCall.resume()
            }
        }
    }
    fun getCallSnapshot(): Map<String, Any?> {
        synchronized(coreLock) {
            val activeCore = core ?: return emptyCallSnapshot()
            return runOnMainSync {
                val legs = activeCore.calls.map { serializeCallLeg(it) }
                val current = activeCore.currentCall?.let { serializeCallLeg(it) }
                val conf = getActiveConference(activeCore)?.let { serializeConference(it) }

                mapOf(
                    "hasCalls" to legs.isNotEmpty(),
                    "currentCall" to current,
                    "calls" to legs,
                    "conference" to conf,
                    "isMuted" to !activeCore.isMicEnabled
                )
            }
        }
    }

    fun mergeCallsIntoConference() {
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                val callsToMerge = activeCore.calls
                    .filter { call -> call.state in setOf(Call.State.StreamsRunning, Call.State.Paused) }

                if (callsToMerge.size < 2) {
                    throw CodedException(
                        "ERR_INSUFFICIENT_CALLS",
                        "At least 2 active or paused calls are required to start a conference.",
                        null
                    )
                }

                val confParams = activeCore.createConferenceParams(null)
                confParams.isLocalParticipantEnabled = true
                confParams.isAudioEnabled = true
                confParams.isVideoEnabled = false

                val conference = getActiveConference(activeCore)
                    ?: activeCore.createConferenceWithParams(confParams)
                    ?: throw CodedException(
                        "ERR_CONFERENCE_CREATE_FAILED",
                        "Failed to instantiate local conference.",
                        null
                    )

                activeConference = conference

                val status = conference.addParticipants(callsToMerge.toTypedArray())
                Log.d(
                    "ExpoLinphone",
                    "addParticipants status=$status mergedCount=${callsToMerge.size} confParticipants=${conference.participantCount} isIn=${conference.isIn}"
                )
                if (status < 0) {
                    throw CodedException(
                        "ERR_CONFERENCE_ADD_PARTICIPANTS",
                        "Failed to add existing calls to conference (code: $status).",
                        null
                    )
                }

                if (!conference.isIn) {
                    conference.enter()
                }
            }
        }
    }
    fun removeFromConference(callId: String) {
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                val conference = getActiveConference(activeCore)
                    ?: throw CodedException("ERR_NO_CONFERENCE", "No active conference found.", null)
                val targetCall = findCallById(activeCore, callId)
                val remoteAddress = targetCall?.remoteAddress
                    ?: throw CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
                val participant = conference.findParticipant(remoteAddress)
                    ?: throw CodedException("ERR_PARTICIPANT_NOT_FOUND", "callId '$callId' is not in the conference.", null)
                val status = conference.removeParticipant(participant)
                if (status < 0) {
                    throw CodedException(
                        "ERR_REMOVE_PARTICIPANT_FAILED",
                        "Failed to remove participant '$callId' from conference (code: $status).",
                        null
                    )
                }
            }
        }
    }

    fun leaveConference() {
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                val conference = getActiveConference(activeCore)
                    ?: throw CodedException("ERR_NO_CONFERENCE", "No active conference found.", null)
                val status = conference.leave()
                if (status < 0) {
                    throw CodedException("ERR_LEAVE_CONFERENCE_FAILED", "Failed to leave conference (code: $status).", null)
                }
            }
        }
    }
    fun enterConference() {
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                val conference = getActiveConference(activeCore)
                    ?: throw CodedException("ERR_NO_CONFERENCE", "No active conference found.", null)
                val status = conference.enter()
                if (status < 0) {
                    throw CodedException("ERR_ENTER_CONFERENCE_FAILED", "Failed to enter conference (code: $status).", null)
                }
            }
        }
    }

    fun terminateConference() {
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                val conference = getActiveConference(activeCore)
                    ?: throw CodedException("ERR_NO_CONFERENCE", "No active conference found.", null)
                val status = conference.terminate()
                if (status < 0) {
                    throw CodedException("ERR_TERMINATE_CONFERENCE_FAILED", "Failed to terminate conference (code: $status).", null)
                }
                activeConference = null
            }
        }
    }

    private fun getActiveConference(activeCore: Core): Conference? {
        val existing = activeConference ?: activeCore.calls.firstNotNullOfOrNull { it.conference }
        if (existing != null && existing.state == Conference.State.Terminated) {
            if (activeConference == existing) {
                activeConference = null
            }
            return null
        }
        return existing
    }

    fun setMuted(muted: Boolean) {
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                activeCore.isMicEnabled = !muted
                logDebug(
                    "AudioControl setMuted=$muted (isMicEnabled=${activeCore.isMicEnabled})"                )
            }
        }
    }
    fun getAvailableAudioDevices(): List<Map<String, Any>> {
        synchronized(coreLock) {
            val activeCore = core ?: return emptyList()
            return runOnMainSync {
                activeCore.extendedAudioDevices.map { serializeAudioDevice(activeCore, it) }
            }
        }
    }

    fun setAudioDevice(deviceId: String) {
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                val matchingDevice = activeCore.extendedAudioDevices.firstOrNull {
                    getAudioDeviceId(it) == deviceId
                } ?: throw CodedException(
                    "ERR_AUDIO_DEVICE_NOT_FOUND",
                    "No audio device found matching id '$deviceId'.",
                    null
                )

                if (matchingDevice.hasCapability(AudioDevice.Capabilities.CapabilityPlay)) {
                    activeCore.outputAudioDevice = matchingDevice
                }
                if (matchingDevice.hasCapability(AudioDevice.Capabilities.CapabilityRecord)) {
                    activeCore.inputAudioDevice = matchingDevice
                }

                logDebug(
                    "AudioControl setAudioDevice -> ${matchingDevice.deviceName} (${matchingDevice.type.name}) " +
                            "[play=${matchingDevice.hasCapability(AudioDevice.Capabilities.CapabilityPlay)}, " +
                            "record=${matchingDevice.hasCapability(AudioDevice.Capabilities.CapabilityRecord)}]"
                )
            }
        }
    }

    fun sendDtmf(digit: String) {
        val normalized = digit.trim().uppercase()
        val validDigits = setOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "#")
        if (normalized !in validDigits) {
            throw CodedException(
                "ERR_INVALID_DTMF",
                "Invalid DTMF digit '$digit'. Expected a single character: 0-9, *, #",
                null
            )
        }
        val dtmfChar = normalized[0]
        synchronized(coreLock) {
            val activeCore = requireCore()
            runOnMainSync {
                val targetCall = activeCore.currentCall ?: activeCore.calls.firstOrNull {
                    it.state == Call.State.StreamsRunning || it.state == Call.State.Connected
                } ?: throw CodedException(
                    "ERR_NO_ACTIVE_CALL",
                    "Cannot send DTMF '$dtmfChar': no active call is currently connected.",
                    null
                )
                activeCore.useRfc2833ForDtmf = true
                targetCall.sendDtmf(dtmfChar)
                activeCore.playDtmf(dtmfChar, 180)
            }
        }
    }

    fun transferCall(callId: String, targetSipUri: String) {
        synchronized(coreLock) {
            val activeCore = requireCore()
            if (targetSipUri.isBlank()) {
                throw CodedException("ERR_INVALID_ARGS", "Target SIP URI or extension is required.", null)
            }
            runOnMainSync {
                val targetCall = findCallById(activeCore, callId)
                    ?: throw CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
                val destinationAddress = activeCore.interpretUrl(targetSipUri.trim(), false)
                    ?: throw CodedException("ERR_INVALID_URI", "Invalid transfer destination: '$targetSipUri'.", null)
                val result = targetCall.transferTo(destinationAddress)
                if (result != 0) {
                    throw CodedException("ERR_TRANSFER_FAILED", "Failed to initiate blind transfer (code $result).", null)
                }
            }
        }
    }
    fun attendedTransfer(callIdToTransfer: String, targetCallId: String) {
        synchronized(coreLock) {
            val activeCore = requireCore()
            if (callIdToTransfer == targetCallId) {
                throw CodedException("ERR_INVALID_ARGS", "Cannot transfer a call to itself.", null)
            }
            runOnMainSync {
                val sourceCall = findCallById(activeCore, callIdToTransfer)
                    ?: throw CodedException("ERR_CALL_NOT_FOUND", "No call found for callIdToTransfer '$callIdToTransfer'.", null)
                val destinationCall = findCallById(activeCore, targetCallId)
                    ?: throw CodedException("ERR_CALL_NOT_FOUND", "No call found for targetCallId '$targetCallId'.", null)
                val result = sourceCall.transferToAnother(destinationCall)
                if (result != 0) {
                    throw CodedException("ERR_TRANSFER_FAILED", "Failed to initiate attended transfer (code $result).", null)
                }
            }
        }
    }

}