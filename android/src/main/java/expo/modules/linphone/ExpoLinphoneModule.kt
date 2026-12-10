package expo.modules.linphone

import expo.modules.kotlin.functions.Queues
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition

class ExpoLinphoneModule : Module() {
    private val coreManager = LinphoneCoreManager(
        contextProvider = { appContext.reactContext },
        onEvent = { eventName, payload -> sendEvent(eventName, payload) }
    )

    companion object {
        @Volatile
        private var activeInstance: ExpoLinphoneModule? = null

        fun handleNotificationAnswer(callId: String?) {
            activeInstance?.coreManager?.answerFromNotification(callId)
        }

        fun handleNotificationDecline(callId: String?) {
            activeInstance?.coreManager?.hangupFromNotification(callId)
        }
    }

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

    override fun definition() = ModuleDefinition {
        Name("ExpoLinphone")

        Events(
            "onRegistrationStateChanged",
            "onCallStateChanged",
            "onConferenceStateChanged",
            "onCallTransferStateChanged",
            "onAudioDevicesChanged",
            "onCallEncryptionChanged"
        )

        // Core Lifecycle & Configuration
        AsyncFunction("initialize") { options: InitializeOptionsRecord? ->
            activeInstance = this@ExpoLinphoneModule
            applyNotificationOptions(options?.notifications)
            return@AsyncFunction coreManager.initialize(
                options?.debug ?: false,
                options?.verifyServerCertificates ?: true,
                options?.verifyServerCN ?: true,
                options?.natPolicy,
                options?.mediaEncryption,
                options?.mediaEncryptionMandatory
            )
        }.runOnQueue(Queues.MAIN)

        Function("configureNotifications") { options: NotificationOptionsRecord ->
            applyNotificationOptions(options)
        }

        AsyncFunction("setCertificateVerification") { verifyServerCertificates: Boolean, verifyServerCN: Boolean ->
            coreManager.setCertificateVerification(verifyServerCertificates, verifyServerCN)
        }.runOnQueue(Queues.MAIN)

        // NAT Traversal (ICE / STUN / TURN)
        AsyncFunction("setNatPolicy") { options: NatPolicyOptionsRecord ->
            return@AsyncFunction coreManager.setNatPolicy(options)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("getNatPolicy") {
            return@AsyncFunction coreManager.getNatPolicy()
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("clearNatPolicy") {
            coreManager.clearNatPolicy()
        }.runOnQueue(Queues.MAIN)

        // Media Encryption (SRTP / ZRTP / DTLS) & ZRTP SAS Verification
        AsyncFunction("setMediaEncryption") { encryption: String ->
            coreManager.setMediaEncryption(encryption)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("setMediaEncryptionMandatory") { mandatory: Boolean ->
            coreManager.setMediaEncryptionMandatory(mandatory)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("getMediaEncryption") {
            return@AsyncFunction coreManager.getMediaEncryption()
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("getAuthenticationToken") { callId: String? ->
            return@AsyncFunction coreManager.getAuthenticationToken(callId)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("setAuthenticationTokenVerified") { callId: String, verified: Boolean ->
            coreManager.setAuthenticationTokenVerified(callId, verified)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("terminate") {
            coreManager.terminate()
        }.runOnQueue(Queues.MAIN)

        Function("isInitialized") {
            return@Function coreManager.isInitialized()
        }

        // SIP Account Registration
        AsyncFunction("register") { options: RegisterOptionsRecord ->
            coreManager.register(options)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("unregister") {
            coreManager.unregister()
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("clearAccounts") {
            coreManager.clearAccounts()
        }.runOnQueue(Queues.MAIN)

        Function("getRegistrationState") {
            return@Function coreManager.getRegistrationState()
        }

        // Audio Calls & Multi-Leg Controls
        AsyncFunction("call") { sipUri: String, options: CallOptionsRecord? ->
            coreManager.call(sipUri, options)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("answer") { callId: String?, options: CallOptionsRecord? ->
            coreManager.answer(callId, options)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("hangup") { callId: String? ->
            coreManager.hangup(callId)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("pauseCall") { callId: String ->
            coreManager.pauseCall(callId)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("resumeCall") { callId: String ->
            coreManager.resumeCall(callId)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("getAvailableAudioDevices") {
            return@AsyncFunction coreManager.getAvailableAudioDevices()
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("setAudioDevice") { deviceId: String ->
            coreManager.setAudioDevice(deviceId)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("getCallSnapshot") {
            return@AsyncFunction coreManager.getCallSnapshot()
        }.runOnQueue(Queues.MAIN)

        // Local Conference Bridging
        AsyncFunction("mergeCallsIntoConference") {
            coreManager.mergeCallsIntoConference()
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("removeFromConference") { callId: String ->
            coreManager.removeFromConference(callId)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("leaveConference") {
            coreManager.leaveConference()
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("enterConference") {
            coreManager.enterConference()
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("terminateConference") {
            coreManager.terminateConference()
        }.runOnQueue(Queues.MAIN)

        // Audio Routing & DTMF
        AsyncFunction("setMuted") { muted: Boolean ->
            coreManager.setMuted(muted)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("sendDtmf") { digit: String ->
            coreManager.sendDtmf(digit)
        }.runOnQueue(Queues.MAIN)

        // Call Transfer
        AsyncFunction("transferCall") { callId: String, targetSipUri: String ->
            coreManager.transferCall(callId, targetSipUri)
        }.runOnQueue(Queues.MAIN)

        AsyncFunction("attendedTransfer") { callIdToTransfer: String, targetCallId: String ->
            coreManager.attendedTransfer(callIdToTransfer, targetCallId)
        }.runOnQueue(Queues.MAIN)

        OnDestroy {
            if (activeInstance === this@ExpoLinphoneModule) {
                activeInstance = null
            }
            coreManager.terminateAsyncOnMain()
        }
    }
}
