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
            val callId = getCallId(call)
            val remoteAddress = call.remoteAddress?.asStringUriOnly() ?: ""
            val direction = if (call.dir == Call.Dir.Incoming) "Incoming" else "Outgoing"
            Log.d("ExpoLinphone", "CallListener id=$callId state=${state.name} dir=$direction remote=$remoteAddress msg=$message")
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
    }

    private fun requireCore(): Core {
        return core ?: throw CodedException(
            "ERR_NOT_INITIALIZED",
            "Linphone Core is not initialized. Call initialize() first.",
            null
        )
    }

    private fun getCallId(call: Call): String {
        return call.callLog?.callId?.takeIf { it.isNotBlank() }
            ?: "${call.remoteAddress?.asStringUriOnly() ?: "unknown"}-${System.identityHashCode(call)}"
    }

    private fun findCallById(activeCore: Core, callId: String): Call? {
        return activeCore.calls.firstOrNull { getCallId(it) == callId }
    }

    private fun serializeCall(call: Call): Map<String, Any> {
        return mapOf(
            "callId" to getCallId(call),
            "remoteAddress" to (call.remoteAddress?.asStringUriOnly() ?: ""),
            "direction" to if (call.dir == Call.Dir.Incoming) "Incoming" else "Outgoing",
            "state" to call.state.name,
            "duration" to call.duration,
            "isInConference" to (call.conference != null)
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
                val latch = java.util.concurrent.CountDownLatch(1)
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
                val latch = java.util.concurrent.CountDownLatch(1)
                var actionError: CodedException? = null

                mainHandler.post {
                    if (!callId.isNullOrBlank()) {
                        val targetCall = findCallById(activeCore, callId)
                        if (targetCall == null) {
                            actionError = CodedException("ERR_CALL_NOT_FOUND", "No call found for callId '$callId'.", null)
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

        AsyncFunction("pauseCall") { callId: String ->
            synchronized(coreLock) {
                val activeCore = requireCore()
                val latch = java.util.concurrent.CountDownLatch(1)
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
                val latch = java.util.concurrent.CountDownLatch(1)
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
