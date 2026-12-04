package expo.modules.linphone

import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition

class ExpoLinphoneModule : Module() {
    private val audioFocusManager = LinphoneAudioFocusManager { appContext.reactContext }

    private val coreManager = LinphoneCoreManager(
        contextProvider = { appContext.reactContext },
        audioFocusManager = audioFocusManager,
        onEvent = { eventName, payload -> sendEvent(eventName, payload) }
    )

    companion object {
        @Volatile
        private var activeInstance: ExpoLinphoneModule? = null

        fun handleNotificationAnswer(callId: String?) {
            try {
                activeInstance?.coreManager?.answer(callId)
            } catch (_: Exception) {}
        }

        fun handleNotificationDecline(callId: String?) {
            try {
                activeInstance?.coreManager?.hangup(callId)
            } catch (_: Exception) {}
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
            "onConferenceStateChanged"
        )

        // Core Lifecycle & Configuration
        AsyncFunction("initialize") { options: InitializeOptionsRecord? ->
            activeInstance = this@ExpoLinphoneModule
            applyNotificationOptions(options?.notifications)
            return@AsyncFunction coreManager.initialize(
                options?.debug ?: false,
                options?.verifyServerCertificates ?: true,
                options?.verifyServerCn ?: true
            )
        }

        Function("configureNotifications") { options: NotificationOptionsRecord ->
            applyNotificationOptions(options)
        }

        AsyncFunction("setCertificateVerification") { verifyServerCertificates: Boolean, verifyServerCn: Boolean ->
            coreManager.setCertificateVerification(verifyServerCertificates, verifyServerCn)
        }

        AsyncFunction("terminate") {
            coreManager.terminate()
        }

        Function("isInitialized") {
            return@Function coreManager.isInitialized()
        }

        // SIP Account Registration
        AsyncFunction("register") { options: RegisterOptionsRecord ->
            coreManager.register(options)
        }

        AsyncFunction("unregister") {
            coreManager.unregister()
        }

        AsyncFunction("clearAccounts") {
            coreManager.clearAccounts()
        }

        Function("getRegistrationState") {
            return@Function coreManager.getRegistrationState()
        }

        // Audio Calls & Multi-Leg Controls
        AsyncFunction("call") { sipUri: String ->
            coreManager.call(sipUri)
        }

        AsyncFunction("answer") { callId: String? ->
            coreManager.answer(callId)
        }

        AsyncFunction("hangup") { callId: String? ->
            coreManager.hangup(callId)
        }

        AsyncFunction("pauseCall") { callId: String ->
            coreManager.pauseCall(callId)
        }

        AsyncFunction("resumeCall") { callId: String ->
            coreManager.resumeCall(callId)
        }

        Function("getCalls") {
            return@Function coreManager.getCalls()
        }

        Function("getCurrentCall") {
            return@Function coreManager.getCurrentCall()
        }

        // Local Conference Bridging
        AsyncFunction("mergeCallsIntoConference") {
            coreManager.mergeCallsIntoConference()
        }

        AsyncFunction("removeFromConference") { callId: String ->
            coreManager.removeFromConference(callId)
        }

        AsyncFunction("leaveConference") {
            coreManager.leaveConference()
        }

        AsyncFunction("enterConference") {
            coreManager.enterConference()
        }

        AsyncFunction("terminateConference") {
            coreManager.terminateConference()
        }

        Function("getConferenceInfo") {
            return@Function coreManager.getConferenceInfo()
        }

        // Audio Routing & DTMF
        AsyncFunction("setMuted") { muted: Boolean ->
            coreManager.setMuted(muted)
        }

        Function("isMuted") {
            return@Function coreManager.isMuted()
        }

        AsyncFunction("setSpeakerEnabled") { enabled: Boolean ->
            coreManager.setSpeakerEnabled(enabled)
        }

        AsyncFunction("sendDtmf") { digit: String ->
            coreManager.sendDtmf(digit)
        }

        // Call Transfer
        AsyncFunction("transferCall") { callId: String, targetSipUri: String ->
            coreManager.transferCall(callId, targetSipUri)
        }

        AsyncFunction("attendedTransfer") { callIdToTransfer: String, targetCallId: String ->
            coreManager.attendedTransfer(callIdToTransfer, targetCallId)
        }

        OnDestroy {
            activeInstance = null
            coreManager.terminate()
        }
    }
}