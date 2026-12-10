import { NativeModule, requireNativeModule } from 'expo';

import {
  AudioDeviceInfo,
  CallOptions,
  CallSnapshot,
  CoreInfo,
  DtmfDigit,
  ExpoLinphoneModuleEvents,
  InitializeOptions,
  MediaEncryption,
  MediaEncryptionInfo,
  NatPolicyInfo,
  NatPolicyOptions,
  NotificationOptions,
  RegisterOptions,
  RegistrationState,
} from './ExpoLinphone.types';

declare class ExpoLinphoneModule extends NativeModule<ExpoLinphoneModuleEvents> {
  // Core
  /** Initializes the underlying Linphone Core instance (idempotent if already running). */
  initialize(options?: InitializeOptions): Promise<CoreInfo>;
  /** Updates Android call notification labels, channels, icon, and ringtone behavior. */
  configureNotifications(options: NotificationOptions): void;
  /** Stops Linphone Core and releases active calls, listeners, and foreground service. */
  terminate(): Promise<void>;
  /** Returns true if Linphone Core has been initialized and not terminated. */
  isInitialized(): boolean;
  /** Updates TLS certificate and Common Name verification on the active Core. */
  setCertificateVerification(
    verifyServerCertificates: boolean,
    verifyServerCN: boolean
  ): Promise<void>;

  // NAT Traversal (ICE / STUN / TURN)
  /** Configures Core-level ICE, STUN, TURN, UPnP, or static NAT traversal settings. */
  setNatPolicy(options: NatPolicyOptions): Promise<NatPolicyInfo>;
  /** Returns the current Core-level NAT traversal configuration. */
  getNatPolicy(): Promise<NatPolicyInfo>;
  /** Resets Core-level NAT traversal settings (disables ICE, STUN, TURN, and UPnP). */
  clearNatPolicy(): Promise<void>;

  // Media Encryption (SRTP / ZRTP / DTLS)
  /** Sets the Core-level default media encryption used for new calls. */
  setMediaEncryption(encryption: MediaEncryption): Promise<void>;
  /** When true, calls that cannot negotiate the configured media encryption fail instead of continuing unencrypted. */
  setMediaEncryptionMandatory(mandatory: boolean): Promise<void>;
  /** Returns the Core-level media encryption policy. */
  getMediaEncryption(): Promise<MediaEncryptionInfo>;
  /** Returns the ZRTP Short Authentication String (SAS) of a call, or an empty string when ZRTP is not active. */
  getAuthenticationToken(callId?: string): Promise<string>;
  /** Marks the ZRTP SAS of a call as verified (or unverified) after the user compares it with the remote party. */
  setAuthenticationTokenVerified(callId: string, verified: boolean): Promise<void>;

  // Account
  /** Creates and registers a SIP account as the active default account. */
  register(options: RegisterOptions): Promise<void>;
  /** Disables SIP registration on the default account (sends REGISTER Expires=0). */
  unregister(): Promise<void>;
  /** Removes all SIP accounts and authentication info from Linphone Core. */
  clearAccounts(): Promise<void>;
  /** Returns the latest registration state of the default account. */
  getRegistrationState(): RegistrationState;

  // Call & Unified Snapshot
  /** Places an outgoing audio SIP call to a SIP URI or extension. */
  call(sipUri: string, options?: CallOptions): Promise<void>;
  /** Answers an incoming call (by callId, or the active ringing call if omitted). */
  answer(callId?: string, options?: CallOptions): Promise<void>;
  /** Hangs up a call (by callId, or the current/first active call if omitted). */
  hangup(callId?: string): Promise<void>;
  /** Places an active call leg on hold. */
  pauseCall(callId: string): Promise<void>;
  /** Resumes a paused call leg. */
  resumeCall(callId: string): Promise<void>;
  /** Returns a snapshot of all call legs, active conference, and mute state. */
  getCallSnapshot(): Promise<CallSnapshot>;

  // Audio & DTMF
  /** Returns all available audio input/output devices known to Linphone Core. */
  getAvailableAudioDevices(): Promise<AudioDeviceInfo[]>;
  /** Routes call audio output/input to the given device ID. */
  setAudioDevice(deviceId: string): Promise<void>;
  /** Mutes or unmutes the local microphone. */
  setMuted(muted: boolean): Promise<void>;
  /** Sends an RFC2833 DTMF digit and plays local sidetone feedback. */
  sendDtmf(digit: DtmfDigit): Promise<void>;

  // Conference
  /** Merges 2+ active or paused calls into a local audio conference. */
  mergeCallsIntoConference(): Promise<void>;
  /** Removes a specific call leg from the active conference. */
  removeFromConference(callId: string): Promise<void>;
  /** Temporarily removes the local user from the conference audio bridge. */
  leaveConference(): Promise<void>;
  /** Re-joins the local user into the active conference audio bridge. */
  enterConference(): Promise<void>;
  /** Terminates the active conference and ends participating legs. */
  terminateConference(): Promise<void>;

  // Transfer
  /** Initiates a blind (unattended) SIP REFER transfer for a call leg. */
  transferCall(callId: string, targetSipUri: string): Promise<void>;
  /** Initiates an attended transfer bridging one call leg to another. */
  attendedTransfer(callIdToTransfer: string, targetCallId: string): Promise<void>;
}

export default requireNativeModule<ExpoLinphoneModule>('ExpoLinphone');
