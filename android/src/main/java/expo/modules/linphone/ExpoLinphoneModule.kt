package expo.modules.linphone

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

class InitializeOptionsRecord : Record {
    @Field
    val debug: Boolean = false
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
    // 2. Single engine instance for the entire module + lock object to prevent race conditions
    @Volatile
    private var core: Core? = null
    private val coreLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())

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
            val remoteAddress = call.remoteAddress?.asStringUriOnly() ?: ""
            val direction = if (call.dir == Call.Dir.Incoming) "Incoming" else "Outgoing"
            Log.d("ExpoLinphone", "CallListener state=${state.name} dir=$direction remote=$remoteAddress msg=$message")
            sendEvent(
                "onCallStateChanged",
                mapOf(
                    "state" to state.name,
                    "message" to message,
                    "remoteAddress" to remoteAddress,
                    "direction" to direction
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


    override fun definition() = ModuleDefinition {
        Name("ExpoLinphone")

        // Declare event names that Kotlin is allowed to emit to JavaScript
        Events("onRegistrationStateChanged", "onCallStateChanged")

        // -------- Linphone core lifecycle methods --------
        AsyncFunction("initialize") { options: InitializeOptionsRecord? ->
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
                val latch = java.util.concurrent.CountDownLatch(1)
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

        AsyncFunction("terminate") {
            synchronized(coreLock) {
                core?.let { existingCore ->
                    existingCore.stop()
                    core = null
                }
            }
        }

        Function("isInitialized") {
            return@Function core != null
        }

        // -------- Linphone registration methods --------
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

        // -------- Linphone audio call --------
        AsyncFunction("call") { sipUri: String ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                if (sipUri.isBlank()) {
                    throw CodedException("ERR_INVALID_ARGS", "Destination SIP URI or extension is required.", null)
                }

                mainHandler.post {
                    // interpretUrl accepts both "6039" (uses defaultAccount domain) and "sip:6039@172.30.103.50"
                    val address = activeCore.interpretUrl(sipUri.trim())
                    if (address == null) {
                        Log.e("ExpoLinphone", "Invalid destination SIP URI: $sipUri")
                        return@post
                    }

                    val params = activeCore.createCallParams(null)
                    params?.isAudioEnabled = true
                    params?.isVideoEnabled = false
                    params?.audioDirection = MediaDirection.SendRecv

                    if (params != null) {
                        activeCore.inviteAddressWithParams(address, params)
                    } else {
                        activeCore.inviteAddress(address)
                    }
                }
            }
        }

        AsyncFunction("answer") {
            synchronized(coreLock) {
                val activeCore = requireCore()
                mainHandler.post {
                    val targetCall = activeCore.currentCall
                        ?: activeCore.calls.firstOrNull {
                            it.state == Call.State.IncomingReceived || it.state == Call.State.IncomingEarlyMedia
                        }

                    targetCall?.let { incoming ->
                        val params = activeCore.createCallParams(incoming)
                        params?.isAudioEnabled = true
                        params?.isVideoEnabled = false
                        if (params != null) {
                            incoming.acceptWithParams(params)
                        } else {
                            incoming.accept()
                        }
                    }
                }
            }
        }

        AsyncFunction("hangup") {
            synchronized(coreLock) {
                val activeCore = requireCore()
                mainHandler.post {
                    val targetCall = activeCore.currentCall ?: activeCore.calls.firstOrNull()
                    if (targetCall != null) {
                        targetCall.terminate()
                    } else {
                        activeCore.terminateAllCalls()
                    }
                }
            }
        }

        AsyncFunction("setMuted") { muted: Boolean ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                mainHandler.post {
                    // Note: Linphone uses `isMicEnabled` (true = unmuted, false = muted)
                    activeCore.isMicEnabled = !muted
                }
            }
        }

        Function("isMuted") {
            val activeCore = core ?: return@Function false
            return@Function !activeCore.isMicEnabled
        }

        AsyncFunction("setSpeakerEnabled") { enabled: Boolean ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                mainHandler.post {
                    val targetType = if (enabled) AudioDevice.Type.Speaker else AudioDevice.Type.Earpiece
                    val matchingDevice = activeCore.audioDevices.firstOrNull { it.type == targetType }
                    if (matchingDevice != null) {
                        activeCore.outputAudioDevice = matchingDevice
                    }
                }
            }
        }

        AsyncFunction("sendDtmf") {digit: String ->
            val normalized = digit.trim()
            val validDigits = setOf<String>("0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "#")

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
                val latch = java.util.concurrent.CountDownLatch(1)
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


        OnDestroy {
            synchronized(coreLock) {
                core?.let { existingCore ->
                    mainHandler.post {
                        existingCore.accountList.forEach { it.removeListener(accountListener) }
                        existingCore.removeListener(coreListener)
                        existingCore.stop()
                    }
                }
                core = null
            }
        }

    }
}
