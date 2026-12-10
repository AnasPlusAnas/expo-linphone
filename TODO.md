# Roadmap & Audio SDK TODO

Checklist of remaining **Linphone SDK audio & voice-calling features** (and future platform milestones) to implement in `expo-linphone`.

---

## High-Priority Audio & VoIP Features (v0.2.x / v1.0)

- [x] **NAT Traversal (`NatPolicy`: ICE / STUN / TURN)**
  - Exposed via `setNatPolicy`, `getNatPolicy`, `clearNatPolicy`, `InitializeOptions.natPolicy`, `RegisterOptions.natPolicy`, and `CallLeg.iceState` (`IceState`).

- [x] **Media Encryption (`MediaEncryption`: SRTP / ZRTP / DTLS)**
  - Expose `Core.setMediaEncryption(...)`, `Core.setMediaEncryptionMandatory(...)`, and `CallParams.setMediaEncryption(...)` via the `options` argument of `call()` / `answer()`.
  - Emit `onCallEncryptionChanged` and support ZRTP SAS verification (`Call.getAuthenticationToken()`, `Call.setAuthenticationTokenVerified(...)`).
  - Skipped (intentionally): `CallParams.setSrtpSuites(...)` — niche SRTP crypto-suite selection, deferred until actually needed.

- [ ] **Audio Route Change Events & Per-Call Routing**
  - Listen to `CoreListener.onAudioDeviceChanged(core, device)` so JS receives OS-triggered route switches (e.g., Bluetooth disconnect or wired headset plug-in).
  - Optionally expose `Core.setDefaultOutputAudioDevice(...)` / `setDefaultInputAudioDevice(...)` and per-call `Call.setOutputAudioDevice(...)` / `setInputAudioDevice(...)`.

- [ ] **Audio Codecs & Bandwidth Tuning (`PayloadType`)**
  - Expose `Core.getAudioPayloadTypes()`, `Core.setAudioPayloadTypes(...)`, and `PayloadType.enable(boolean)` / `setNormalBitrate(...)` (Opus, G.722, PCMU, PCMA, etc.).
  - Expose `CallParams.setAudioBandwidthLimit(int)` and `CallParams.setLowBandwidthEnabled(boolean)`.

- [ ] **Call Decline Reasons & Call Redirect**
  - Support `Call.decline(Reason)` (`Busy`, `Declined`, `DoNotDisturb`, etc.) instead of only `terminate()`.
  - Support `Call.redirect(sipUri)` to forward an incoming ringing call before answering.

- [ ] **Incoming DTMF & SIP INFO DTMF**
  - Emit `onDtmfReceived` from `CoreListener.onDtmfReceived(core, call, dtmf)`.
  - Support `Core.setUseInfoForDtmf(boolean)`, `Call.sendDtmfs(String)` (digit sequences), `Call.cancelDtmfs()`, and `Core.stopDtmf()`.

- [ ] **Structured SIP Error Details (`ErrorInfo` & `Reason`)**
  - Include SIP status code / reason (`Call.getErrorInfo()`, `Call.getReason()`) in `CallStateEvent` and `CallLeg` when calls fail or end.

---

## Call Quality, Metering & History

- [ ] **Live Audio Stats & Quality (`CallStats`)**
  - Expose `Call.getAudioStats()`, `Call.getCurrentQuality()`, `Call.getAverageQuality()`, `CallParams.getUsedAudioPayloadType()`, and `CoreListener.onCallStatsUpdated`.
  - Include packet loss (`getReceiverLossRate`, `getSenderLossRate`), `getRoundTripDelay`, `getJitterBufferSizeMs`, `getReceiverInterarrivalJitter`, upload/download bandwidth, and `getIceState`.

- [ ] **Live Volume / VU Metering**
  - Expose `Call.getPlayVolume()`, `Call.getRecordVolume()`, and `Conference.getInputVolume()` for audio level indicators in call UIs.

- [ ] **Call Logs / Call History (`CallLog`)**
  - Expose `Core.getCallLogs()`, `Core.getMissedCallsCount()`, `Core.resetMissedCallsCount()`, `Core.clearCallLogs()`, `Core.removeCallLog(...)`, and `CoreListener.onCallLogUpdated`.

---

## Audio Processing, Recording & Playback

- [ ] **In-Call & Conference Recording**
  - Expose `CallParams.setRecordFile(path)`, `Call.startRecording()`, `Call.stopRecording()`, `Call.isRecording()`, `Core.setDisableRecordOnMute(boolean)`, and `CoreListener.onRemoteRecording`.
  - Expose `Conference.startRecording(path)`, `Conference.stopRecording()`, and `Conference.isRecording()`.

- [ ] **Standalone Audio Recorder (`Recorder`)**
  - Wrap `Core.createRecorder(RecorderParams)` (`open`, `start`, `pause`, `close`, `getDuration`, `getCaptureVolume`) for voice memos / voicemail greetings.

- [ ] **Local Audio Player & Custom Tones (`Player`)**
  - Wrap `Core.createLocalPlayer(...)`, `Call.getPlayer()`, `Conference.getPlayer()` (`open`, `start`, `pause`, `seek`, `setVolumeGain`, `PlayerListener`), and `Core.playLocal(path)`.
  - Expose `Core.setTone(ToneID, path)`, `Core.setRingback(path)`, `Core.setRemoteRingbackTone(path)`, and `Core.setCallToneIndicationsEnabled(boolean)`.

- [ ] **Audio Gains, Speaker Mute & DSP Controls**
  - Expose `Core.getMicGainDb()` / `setMicGainDb(float)` and `Core.getPlaybackGainDb()` / `setPlaybackGainDb(float)`, plus per-call `Call.setSpeakerMuted(boolean)` and volume gains.
  - Expose `Core.setEchoCancellationEnabled(boolean)`, `Core.setEchoLimiterEnabled(boolean)`, `Core.setAgcEnabled(boolean)`, and `Core.setGenericComfortNoiseEnabled(boolean)`.
  - Expose echo calibration & loopback tester (`Core.isEchoCancellerCalibrationRequired()`, `startEchoCancellerCalibration()`, `onEcCalibrationResult`, `startEchoTester()` / `stopEchoTester()`).

- [ ] **Jitter Buffer & QoS Network Tuning**
  - Expose `Core.setAudioJittcomp(ms)`, `Core.setAudioAdaptiveJittcompEnabled(boolean)`, `Core.setAudioDscp(int)`, and `Core.setAudioPortRange(min, max)`.

---

## Multi-Account, SIP Extras & Conference Enhancements

- [ ] **Multi-Account Management**
  - Expose account list (`Core.accountList`), switching `defaultAccount`, and per-account `unregister(identity)` / `getRegistrationState(identity)`.

- [ ] **Early Media & Ringing Controls**
  - Expose `Call.acceptEarlyMedia()`, `CallParams.setEarlyMediaSendingEnabled(boolean)`, `Core.setRingDuringIncomingEarlyMedia(boolean)`, and `Core.setAutoSendRingingEnabled(boolean)`.

- [ ] **Custom SIP Headers**
  - Support `CallParams.addCustomHeader(name, value)` and `CallParams.getCustomHeader(name)` on outgoing/incoming calls.

- [ ] **Conference Audio Extras**
  - Expose `Conference.getActiveSpeakerParticipantDevice()`, `Conference.setMicrophoneMuted(boolean)`, `Conference.inviteParticipants(Address[], CallParams)`, and `Conference.addParticipant(Address)`.

- [ ] **Background Push Wakeups (`Core.processPushNotification`)**
  - Add FCM push notification integration and optional Android `ConnectionService` / Telecom integration for reliable killed-app incoming calls.

---

## Future Platform Milestones

- [ ] **iOS Implementation** (`ios/ExpoLinphoneModule.swift`, `ExpoLinphone.podspec`, `AVAudioSession`, `CallKit`, `PushKit`, and config plugin `withInfoPlist` updates).
- [ ] **Video Calling Support** (enable `isVideoEnabled`, camera switching, and a native Expo `View` for local preview and remote video).
