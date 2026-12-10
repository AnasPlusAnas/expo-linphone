package expo.modules.linphone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import expo.modules.kotlin.exception.CodedException
import org.linphone.core.Account
import org.linphone.core.AccountListenerStub
import org.linphone.core.AudioDevice
import org.linphone.core.Call
import org.linphone.core.CallParams
import org.linphone.core.Conference
import org.linphone.core.Core
import org.linphone.core.CoreListenerStub
import org.linphone.core.Factory
import org.linphone.core.LogLevel
import org.linphone.core.MediaDirection
import org.linphone.core.MediaEncryption
import org.linphone.core.NatPolicy
import org.linphone.core.RegistrationState
import org.linphone.core.TransportType
import java.util.IdentityHashMap

/**
 * Manages the Linphone Core instance and call/conference/audio lifecycle.
 *
 * All public methods mutating or reading Linphone Core are expected to execute on
 * Android's Main thread (enforced via Expo's `Queues.MAIN` in [ExpoLinphoneModule]),
 * matching Linphone Core's auto-iterate looper thread and avoiding lock/latch deadlocks.
 */
class LinphoneCoreManager(
    private val contextProvider: () -> Context?,
    private val onEvent: (eventName: String, payload: Map<String, Any>) -> Unit
) {
    @Volatile
    private var core: Core? = null

    @Volatile
    private var isDebugEnabled: Boolean = false

    @Volatile
    private var cachedRegistrationState: String = RegistrationState.None.name

    @Volatile
    private var activeConference: Conference? = null

    private val callIds = IdentityHashMap<Call, String>()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val audioFocusManager = LinphoneAudioFocusManager(
        contextProvider = contextProvider,
        onAudioFocusLost = { handleAudioFocusLost() }
    )

    private fun logDebug(message: String, tag: String = "ExpoLinphone") {
        if (isDebugEnabled) {
            Log.d(tag, message)
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun handleAudioFocusLost() {
        val activeCore = core ?: return
        activeCore.calls
            .filter { it.state == Call.State.StreamsRunning && it.conference == null }
            .forEach { call ->
                logDebug("Pausing call ${getCallId(call)} due to permanent audio focus loss")
                call.pause()
            }
    }

    private val accountListener = object : AccountListenerStub() {
        override fun onRegistrationStateChanged(
            account: Account,
            state: RegistrationState,
            message: String
        ) {
            cachedRegistrationState = state.name
            val identity = account.params.identityAddress?.asStringUriOnly() ?: ""
            logDebug("AccountListener state=${state.name} msg=$message id=$identity")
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

    private fun startCallServiceForCall(context: Context, call: Call) {
        val callId = getCallId(call)
        val remoteAddress = call.remoteAddress?.asStringUriOnly() ?: ""
        val displayName = call.remoteAddress?.displayName?.takeIf { it.isNotBlank() }
        val isIncomingRinging =
            call.state == Call.State.IncomingReceived || call.state == Call.State.IncomingEarlyMedia

        LinphoneCallService.start(
            context = context,
            callId = callId,
            remoteAddress = remoteAddress,
            displayName = displayName,
            callState = call.state.name,
            isIncomingRinging = isIncomingRinging
        )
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
            val displayName = call.remoteAddress?.displayName ?: ""
            val direction = if (call.dir == Call.Dir.Incoming) "Incoming" else "Outgoing"
            logDebug("CallListener id=$callId state=${state.name} dir=$direction remote=$remoteAddress msg=$message")

            contextProvider()?.let { ctx ->
                when (state) {
                    Call.State.IncomingReceived,
                    Call.State.IncomingEarlyMedia,
                    Call.State.OutgoingInit,
                    Call.State.Connected,
                    Call.State.StreamsRunning -> {
                        audioFocusManager.request()
                        startCallServiceForCall(ctx, call)
                    }
                    Call.State.End,
                    Call.State.Released,
                    Call.State.Error -> {
                        if (core.callsNb == 0) {
                            audioFocusManager.abandon()
                            LinphoneCallService.stop(ctx)
                        } else {
                            val remainingCall = core.currentCall ?: core.calls.firstOrNull()
                            if (remainingCall != null) {
                                startCallServiceForCall(ctx, remainingCall)
                            }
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
                    "displayName" to displayName,
                    "direction" to direction
                )
            )

            if (state == Call.State.Released) {
                callIds.remove(call)
            }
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
            logDebug("ConferenceListener state=${state.name} participants=${conference.participantCount} isIn=${conference.isIn}")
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
            val remoteAddress = transfered.remoteAddress?.asStringUriOnly() ?: ""
            logDebug("TransferListener id=$callId remote=$remoteAddress state=${newCallState.name}")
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
            val devices = core.extendedAudioDevices.map { serializeAudioDevice(core, it) }
            logDebug("AudioDevicesListUpdated count=${devices.size}")
            onEvent("onAudioDevicesChanged", mapOf("devices" to devices))
        }

        override fun onCallEncryptionChanged(
            core: Core,
            call: Call,
            mediaEncryptionEnabled: Boolean,
            authenticationToken: String?
        ) {
            val callId = getCallId(call)
            logDebug("EncryptionListener id=$callId encrypted=$mediaEncryptionEnabled token=${authenticationToken ?: ""}")
            onEvent(
                "onCallEncryptionChanged",
                mapOf(
                    "callId" to callId,
                    "encrypted" to mediaEncryptionEnabled,
                    "authenticationToken" to (authenticationToken ?: "")
                )
            )
        }
    }

    private fun requireCore(): Core {
        return core ?: throw CodedException(
            "ERR_NOT_INITIALIZED",
            "Linphone Core is not initialized. Call initialize() first.",
            null
        )
    }

    private fun ensureRecordAudioPermission() {
        val context = contextProvider()
            ?: throw CodedException("ERR_NO_CONTEXT", "Android React context is unavailable.", null)
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            throw CodedException(
                "ERR_PERMISSION_DENIED",
                "RECORD_AUDIO permission is required to place or answer a call.",
                null
            )
        }
    }

    private fun parseMediaEncryption(activeCore: Core, value: String): MediaEncryption {
        val encryption = MediaEncryption.values().firstOrNull {
            it.name.equals(value.trim(), ignoreCase = true)
        } ?: throw CodedException(
            "ERR_INVALID_ARGS",
            "Unsupported media encryption '$value'. Expected None, SRTP, ZRTP, or DTLS.",
            null
        )
        if (!activeCore.isMediaEncryptionSupported(encryption)) {
            throw CodedException(
                "ERR_INVALID_ARGS",
                "Media encryption '${encryption.name}' is not supported by this Linphone build.",
                null
            )
        }
        return encryption
    }

    private fun applyCallOptions(activeCore: Core, params: CallParams?, options: CallOptionsRecord?) {
        if (params == null || options == null) return
        options.encryption?.let { value ->
            params.mediaEncryption = parseMediaEncryption(activeCore, value)
        }
    }

    private fun getAudioDeviceId(device: AudioDevice): String {
        return "${device.driverName}:${device.deviceName}:${device.type.name}"
    }

    private fun getCallId(call: Call): String {
        callIds[call]?.let { return it }
        val resolved = call.callLog.callId?.takeIf { it.isNotBlank() }
            ?: "call-${System.identityHashCode(call)}"
        callIds[call] = resolved
        return resolved
    }

    private fun findCallById(activeCore: Core, callId: String): Call? {
        return activeCore.calls.firstOrNull { call ->
            callIds[call] == callId || call.callLog.callId == callId || getCallId(call) == callId
        }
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
            "isInConference" to (call.conference != null),
            "iceState" to (call.audioStats?.iceState?.name ?: "NotActivated")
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

    private fun applyNatPolicyOptions(
        activeCore: Core,
        targetPolicy: NatPolicy,
        options: NatPolicyOptionsRecord,
        applyCoreRelayFlag: Boolean
    ) {
        options.iceEnabled?.let { targetPolicy.isIceEnabled = it }
        options.stunEnabled?.let { targetPolicy.isStunEnabled = it }
        options.turnEnabled?.let { targetPolicy.isTurnEnabled = it }
        options.upnpEnabled?.let { targetPolicy.isUpnpEnabled = it }

        options.stunServer?.let {
            targetPolicy.stunServer = it.trim().ifEmpty { null }
        }
        options.stunServerUsername?.let {
            targetPolicy.stunServerUsername = it.trim().ifEmpty { null }
        }
        options.turnConfigurationEndpoint?.let {
            targetPolicy.turnConfigurationEndpoint = it.trim().ifEmpty { null }
        }
        options.natV4Address?.let {
            targetPolicy.natV4Address = it.trim().ifEmpty { null }
        }
        options.natV6Address?.let {
            targetPolicy.natV6Address = it.trim().ifEmpty { null }
        }

        if (options.turnTransports != null) {
            options.turnTransports.udp?.let { targetPolicy.isUdpTurnTransportEnabled = it }
            options.turnTransports.tcp?.let { targetPolicy.isTcpTurnTransportEnabled = it }
            options.turnTransports.tls?.let { targetPolicy.isTlsTurnTransportEnabled = it }
        } else if (options.turnEnabled == true &&
            !targetPolicy.isUdpTurnTransportEnabled &&
            !targetPolicy.isTcpTurnTransportEnabled &&
            !targetPolicy.isTlsTurnTransportEnabled
        ) {
            targetPolicy.isUdpTurnTransportEnabled = true
        }

        val needsStunServer = targetPolicy.isStunEnabled || targetPolicy.isTurnEnabled
        if (needsStunServer &&
            targetPolicy.stunServer.isNullOrBlank() &&
            targetPolicy.turnConfigurationEndpoint.isNullOrBlank()
        ) {
            throw CodedException(
                "ERR_INVALID_ARGS",
                "stunServer (or turnConfigurationEndpoint) is required when STUN or TURN is enabled.",
                null
            )
        }

        val turnPassword = options.turnPassword
        if (!turnPassword.isNullOrEmpty()) {
            val turnUsername = targetPolicy.stunServerUsername?.takeIf { it.isNotBlank() }
                ?: throw CodedException(
                    "ERR_INVALID_ARGS",
                    "stunServerUsername is required when turnPassword is provided.",
                    null
                )
            val factory = Factory.instance()
            activeCore.findAuthInfo(null, turnUsername, null)?.let { existing ->
                activeCore.removeAuthInfo(existing)
            }
            val turnAuth = factory.createAuthInfo(
                turnUsername,
                turnUsername,
                turnPassword,
                null,
                null,
                null,
                null
            )
            activeCore.addAuthInfo(turnAuth)
        }

        if (applyCoreRelayFlag) {
            options.forcedIceRelay?.let { activeCore.isForcedIceRelayEnabled = it }
        }

        if (!targetPolicy.stunServer.isNullOrBlank() && needsStunServer) {
            targetPolicy.resolveStunServer()
        }
    }

    private fun serializeNatPolicy(activeCore: Core, policy: NatPolicy?): Map<String, Any> {
        return mapOf(
            "iceEnabled" to (policy?.isIceEnabled ?: false),
            "stunEnabled" to (policy?.isStunEnabled ?: false),
            "stunServer" to (policy?.stunServer ?: ""),
            "stunServerUsername" to (policy?.stunServerUsername ?: ""),
            "turnEnabled" to (policy?.isTurnEnabled ?: false),
            "turnTransports" to mapOf(
                "udp" to (policy?.isUdpTurnTransportEnabled ?: false),
                "tcp" to (policy?.isTcpTurnTransportEnabled ?: false),
                "tls" to (policy?.isTlsTurnTransportEnabled ?: false)
            ),
            "turnConfigurationEndpoint" to (policy?.turnConfigurationEndpoint ?: ""),
            "upnpEnabled" to (policy?.isUpnpEnabled ?: false),
            "natV4Address" to (policy?.natV4Address ?: ""),
            "natV6Address" to (policy?.natV6Address ?: ""),
            "forcedIceRelay" to activeCore.isForcedIceRelayEnabled
        )
    }

    fun initialize(
        debug: Boolean,
        verifyServerCertificates: Boolean = true,
        verifyServerCN: Boolean = true,
        natPolicy: NatPolicyOptionsRecord? = null,
        mediaEncryption: String? = null,
        mediaEncryptionMandatory: Boolean? = null
    ): Map<String, Any> {
        core?.let { existingCore ->
            return mapOf(
                "version" to existingCore.version,
                "alreadyInitialized" to true
            )
        }

        val context = contextProvider()
            ?: throw CodedException("ERR_NO_CONTEXT", "Android React context is unavailable.", null)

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
        logDebug("TLS config: verifyServerCertificates=$verifyServerCertificates verifyServerCN=$verifyServerCN")
        newCore.verifyServerCertificates(verifyServerCertificates)
        newCore.verifyServerCn(verifyServerCN)
        newCore.isKeepAliveEnabled = true

        if (natPolicy != null) {
            val policy = newCore.natPolicy ?: newCore.createNatPolicy()
            applyNatPolicyOptions(newCore, policy, natPolicy, applyCoreRelayFlag = true)
            newCore.natPolicy = policy
        }

        mediaEncryption?.let { value ->
            val result = newCore.setMediaEncryption(parseMediaEncryption(newCore, value))
            if (result != 0) {
                throw CodedException(
                    "ERR_INVALID_ARGS",
                    "Failed to apply media encryption '$value' (SDK error code $result).",
                    null
                )
            }
        }
        mediaEncryptionMandatory?.let { newCore.setMediaEncryptionMandatory(it) }

        newCore.start()

        core = newCore
        cachedRegistrationState = (newCore.defaultAccount?.state ?: RegistrationState.None).name

        return mapOf(
            "version" to newCore.version,
            "alreadyInitialized" to false
        )
    }

    fun setCertificateVerification(verifyServerCertificates: Boolean, verifyServerCN: Boolean) {
        val activeCore = requireCore()
        logDebug("Updating TLS config: verifyServerCertificates=$verifyServerCertificates verifyServerCN=$verifyServerCN")
        activeCore.verifyServerCertificates(verifyServerCertificates)
        activeCore.verifyServerCn(verifyServerCN)
    }

    fun setNatPolicy(options: NatPolicyOptionsRecord): Map<String, Any> {
        val activeCore = requireCore()
        val policy = activeCore.natPolicy ?: activeCore.createNatPolicy()
        applyNatPolicyOptions(activeCore, policy, options, applyCoreRelayFlag = true)
        activeCore.natPolicy = policy
        logDebug(
            "NAT policy updated: ice=${policy.isIceEnabled} stun=${policy.isStunEnabled} " +
                "turn=${policy.isTurnEnabled} server=${policy.stunServer ?: ""} forcedRelay=${activeCore.isForcedIceRelayEnabled}"
        )
        return serializeNatPolicy(activeCore, activeCore.natPolicy)
    }

    fun getNatPolicy(): Map<String, Any> {
        val activeCore = requireCore()
        return serializeNatPolicy(activeCore, activeCore.natPolicy)
    }

    fun clearNatPolicy() {
        val activeCore = requireCore()
        activeCore.natPolicy?.clear()
        activeCore.isForcedIceRelayEnabled = false
        logDebug("NAT policy cleared")
    }

    fun setMediaEncryption(encryption: String) {
        val activeCore = requireCore()
        val result = activeCore.setMediaEncryption(parseMediaEncryption(activeCore, encryption))
        if (result != 0) {
            throw CodedException(
                "ERR_INVALID_ARGS",
                "Failed to set media encryption '$encryption' (SDK error code $result).",
                null
            )
        }
        logDebug("MediaEncryption set to $encryption")
    }

    fun setMediaEncryptionMandatory(mandatory: Boolean) {
        val activeCore = requireCore()
        activeCore.setMediaEncryptionMandatory(mandatory)
        logDebug("MediaEncryption mandatory=$mandatory")
    }

    fun getMediaEncryption(): Map<String, Any> {
        val activeCore = requireCore()
        return mapOf(
            "encryption" to activeCore.mediaEncryption.name,
            "mandatory" to activeCore.isMediaEncryptionMandatory
        )
    }

    fun terminate() {
        core?.let { existingCore ->
            existingCore.accountList.forEach { it.removeListener(accountListener) }
            existingCore.removeListener(coreListener)
            existingCore.stop()
        }
        audioFocusManager.abandon()
        contextProvider()?.let { LinphoneCallService.stop(it) }
        callIds.clear()
        activeConference = null
        cachedRegistrationState = RegistrationState.None.name
        core = null
    }

    fun terminateAsyncOnMain() {
        runOnMain {
            try {
                terminate()
            } catch (_: Exception) {}
        }
    }

    fun isInitialized(): Boolean = core != null

    fun getRegistrationState(): String = cachedRegistrationState

    fun register(options: RegisterOptionsRecord) {
        val activeCore = requireCore()
        if (options.username.isBlank() || options.domain.isBlank()) {
            throw CodedException("ERR_INVALID_ARGS", "username and domain are required.", null)
        }

        options.port?.let { port ->
            if (port !in 1..65535) {
                throw CodedException(
                    "ERR_INVALID_ARGS",
                    "Invalid SIP port '$port'. Expected an integer between 1 and 65535.",
                    null
                )
            }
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

        if (options.natPolicy != null) {
            val accountNatPolicy = activeCore.createNatPolicy()
            applyNatPolicyOptions(activeCore, accountNatPolicy, options.natPolicy, applyCoreRelayFlag = false)
            accountParams.natPolicy = accountNatPolicy
        }

        val account = activeCore.createAccount(accountParams)
        account.addListener(accountListener)
        activeCore.addAuthInfo(authInfo)
        activeCore.addAccount(account)
        activeCore.defaultAccount = account
    }

    fun unregister() {
        val activeCore = requireCore()
        activeCore.defaultAccount?.let { account ->
            val clonedParams = account.params.clone()
            clonedParams.isRegisterEnabled = false
            account.params = clonedParams
        }
    }

    fun clearAccounts() {
        val activeCore = requireCore()
        activeCore.accountList.forEach { it.removeListener(accountListener) }
        activeCore.clearAccounts()
        activeCore.clearAllAuthInfo()
        cachedRegistrationState = RegistrationState.None.name
    }

    fun call(sipUri: String, options: CallOptionsRecord? = null) {
        val activeCore = requireCore()
        if (sipUri.isBlank()) {
            throw CodedException("ERR_INVALID_ARGS", "Destination SIP URI or extension is required.", null)
        }
        ensureRecordAudioPermission()

        val address = activeCore.interpretUrl(sipUri.trim(), false)
            ?: throw CodedException("ERR_INVALID_URI", "Invalid destination SIP URI: $sipUri", null)
        val params = activeCore.createCallParams(null)
        params?.isAudioEnabled = true
        params?.isVideoEnabled = false
        params?.audioDirection = MediaDirection.SendRecv
        applyCallOptions(activeCore, params, options)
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

    fun answer(callId: String?, options: CallOptionsRecord? = null) {
        val activeCore = requireCore()
        ensureRecordAudioPermission()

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
        applyCallOptions(activeCore, params, options)
        if (params != null) {
            targetCall.acceptWithParams(params)
        } else {
            targetCall.accept()
        }
    }

    fun answerFromNotification(callId: String?) {
        runOnMain {
            try {
                answer(callId)
            } catch (e: Exception) {
                logDebug("Failed to answer call from notification: ${e.message}")
            }
        }
    }

    fun hangup(callId: String?) {
        val activeCore = requireCore()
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

    fun hangupFromNotification(callId: String?) {
        runOnMain {
            try {
                hangup(callId)
            } catch (e: Exception) {
                logDebug("Failed to hangup call from notification: ${e.message}")
            }
        }
    }

    fun pauseCall(callId: String) {
        val activeCore = requireCore()
        val targetCall = findCallById(activeCore, callId)
            ?: throw CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
        targetCall.pause()
    }

    fun resumeCall(callId: String) {
        val activeCore = requireCore()
        val targetCall = findCallById(activeCore, callId)
            ?: throw CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
        targetCall.resume()
    }

    fun getAuthenticationToken(callId: String?): String {
        val activeCore = requireCore()
        val targetCall = if (!callId.isNullOrBlank()) {
            findCallById(activeCore, callId)
                ?: throw CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
        } else {
            activeCore.currentCall ?: activeCore.calls.firstOrNull()
        } ?: return ""
        return targetCall.authenticationToken ?: ""
    }

    fun setAuthenticationTokenVerified(callId: String, verified: Boolean) {
        val activeCore = requireCore()
        val targetCall = findCallById(activeCore, callId)
            ?: throw CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
        targetCall.setAuthenticationTokenVerified(verified)
        logDebug("ZRTP SAS verification for $callId set to $verified")
    }

    fun getCallSnapshot(): Map<String, Any?> {
        val activeCore = core ?: return emptyCallSnapshot()
        val legs = activeCore.calls.map { serializeCallLeg(it) }
        val current = activeCore.currentCall?.let { serializeCallLeg(it) }
        val conf = getActiveConference(activeCore)?.let { serializeConference(it) }

        return mapOf(
            "hasCalls" to legs.isNotEmpty(),
            "currentCall" to current,
            "calls" to legs,
            "conference" to conf,
            "isMuted" to !activeCore.isMicEnabled
        )
    }

    fun mergeCallsIntoConference() {
        val activeCore = requireCore()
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
        logDebug(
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

    fun removeFromConference(callId: String) {
        val activeCore = requireCore()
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

    fun leaveConference() {
        val activeCore = requireCore()
        val conference = getActiveConference(activeCore)
            ?: throw CodedException("ERR_NO_CONFERENCE", "No active conference found.", null)
        val status = conference.leave()
        if (status < 0) {
            throw CodedException("ERR_LEAVE_CONFERENCE_FAILED", "Failed to leave conference (code: $status).", null)
        }
    }

    fun enterConference() {
        val activeCore = requireCore()
        val conference = getActiveConference(activeCore)
            ?: throw CodedException("ERR_NO_CONFERENCE", "No active conference found.", null)
        val status = conference.enter()
        if (status < 0) {
            throw CodedException("ERR_ENTER_CONFERENCE_FAILED", "Failed to enter conference (code: $status).", null)
        }
    }

    fun terminateConference() {
        val activeCore = requireCore()
        val conference = getActiveConference(activeCore)
            ?: throw CodedException("ERR_NO_CONFERENCE", "No active conference found.", null)
        val status = conference.terminate()
        if (status < 0) {
            throw CodedException("ERR_TERMINATE_CONFERENCE_FAILED", "Failed to terminate conference (code: $status).", null)
        }
        activeConference = null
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
        val activeCore = requireCore()
        activeCore.isMicEnabled = !muted
        logDebug("AudioControl setMuted=$muted (isMicEnabled=${activeCore.isMicEnabled})")
    }

    fun getAvailableAudioDevices(): List<Map<String, Any>> {
        val activeCore = core ?: return emptyList()
        return activeCore.extendedAudioDevices.map { serializeAudioDevice(activeCore, it) }
    }

    fun setAudioDevice(deviceId: String) {
        val activeCore = requireCore()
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
        val activeCore = requireCore()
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

    fun transferCall(callId: String, targetSipUri: String) {
        val activeCore = requireCore()
        if (targetSipUri.isBlank()) {
            throw CodedException("ERR_INVALID_ARGS", "Target SIP URI or extension is required.", null)
        }
        val targetCall = findCallById(activeCore, callId)
            ?: throw CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
        val destinationAddress = activeCore.interpretUrl(targetSipUri.trim(), false)
            ?: throw CodedException("ERR_INVALID_URI", "Invalid transfer destination: '$targetSipUri'.", null)
        val result = targetCall.transferTo(destinationAddress)
        if (result != 0) {
            throw CodedException("ERR_TRANSFER_FAILED", "Failed to initiate blind transfer (code $result).", null)
        }
    }

    fun attendedTransfer(callIdToTransfer: String, targetCallId: String) {
        val activeCore = requireCore()
        if (callIdToTransfer == targetCallId) {
            throw CodedException("ERR_INVALID_ARGS", "Cannot transfer a call to itself.", null)
        }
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
