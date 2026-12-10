export type ExpoLinphoneErrorCode =
  | 'ERR_NOT_INITIALIZED'
  | 'ERR_NO_CONTEXT'
  | 'ERR_PERMISSION_DENIED'
  | 'ERR_INVALID_ARGS'
  | 'ERR_INVALID_TRANSPORT'
  | 'ERR_INVALID_URI'
  | 'ERR_INVALID_DTMF'
  | 'ERR_CALL_NOT_FOUND'
  | 'ERR_NO_ACTIVE_CALL'
  | 'ERR_INSUFFICIENT_CALLS'
  | 'ERR_CONFERENCE_CREATE_FAILED'
  | 'ERR_CONFERENCE_ADD_PARTICIPANTS'
  | 'ERR_NO_CONFERENCE'
  | 'ERR_PARTICIPANT_NOT_FOUND'
  | 'ERR_REMOVE_PARTICIPANT_FAILED'
  | 'ERR_LEAVE_CONFERENCE_FAILED'
  | 'ERR_ENTER_CONFERENCE_FAILED'
  | 'ERR_TERMINATE_CONFERENCE_FAILED'
  | 'ERR_AUDIO_DEVICE_NOT_FOUND'
  | 'ERR_TRANSFER_FAILED'
  | 'ERR_FOREGROUND_SERVICE_FAILED';

export type IceState =
  | 'NotActivated'
  | 'Failed'
  | 'InProgress'
  | 'HostConnection'
  | 'ReflexiveConnection'
  | 'RelayConnection';

export type MediaEncryption = 'None' | 'SRTP' | 'ZRTP' | 'DTLS';

export type TurnTransports = {
  /** Allow UDP transport to the TURN server. */
  udp?: boolean;
  /** Allow TCP transport to the TURN server. */
  tcp?: boolean;
  /** Allow TLS transport to the TURN server. */
  tls?: boolean;
};

export type NatPolicyOptions = {
  /** Enable ICE (Interactive Connectivity Establishment) for media NAT traversal. @default false */
  iceEnabled?: boolean;
  /** Enable STUN server candidate discovery. @default false */
  stunEnabled?: boolean;
  /** STUN/TURN server hostname or host:port (e.g. "stun.linphone.org" or "turn.example.com:3478"). */
  stunServer?: string;
  /** Username used for STUN/TURN authentication. */
  stunServerUsername?: string;
  /** Password for TURN authentication (stored in Core AuthInfo for the given stunServerUsername). */
  turnPassword?: string;
  /** Enable TURN relay fallback for symmetric NATs / strict firewalls. @default false */
  turnEnabled?: boolean;
  /** Allowed TURN transport protocols. Defaults to `{ udp: true }` when `turnEnabled` is first enabled. */
  turnTransports?: TurnTransports;
  /** Optional TURN configuration endpoint URL. */
  turnConfigurationEndpoint?: string;
  /** Enable UPnP NAT traversal. @default false */
  upnpEnabled?: boolean;
  /** Static public IPv4 NAT address override. */
  natV4Address?: string;
  /** Static public IPv6 NAT address override. */
  natV6Address?: string;
  /** Force all media streams through a TURN relay. @default false */
  forcedIceRelay?: boolean;
};

export type NatPolicyInfo = {
  iceEnabled: boolean;
  stunEnabled: boolean;
  stunServer: string;
  stunServerUsername: string;
  turnEnabled: boolean;
  turnTransports: {
    udp: boolean;
    tcp: boolean;
    tls: boolean;
  };
  turnConfigurationEndpoint: string;
  upnpEnabled: boolean;
  natV4Address: string;
  natV6Address: string;
  forcedIceRelay: boolean;
};

export type InitializeOptions = {
  /**
   * Enables verbose native Linphone SDK logging in Android Logcat / Xcode console.
   * @default false
   */
  debug?: boolean;
  /**
   * Optional Android call notification branding, localization, and ringtone settings.
   */
  notifications?: NotificationOptions;
  /**
   * Optional enable or disable verifyServerCertificates for TLS connections. Default is true (verify certificates).
   * @default true
   */
  verifyServerCertificates?: boolean;
  /**
   * Optional enable or disable verifyServerCN for TLS connections. Default is true (verify CN).
   * @default true
   */
  verifyServerCN?: boolean;
  /**
   * Optional Core-level NAT traversal (ICE / STUN / TURN) configuration applied on startup.
   */
  natPolicy?: NatPolicyOptions;
  /**
   * Optional Core-level default media encryption (SRTP / ZRTP / DTLS) applied on startup.
   */
  mediaEncryption?: MediaEncryption;
  /**
   * Optional flag that fails calls which cannot negotiate the configured media encryption.
   * @default false
   */
  mediaEncryptionMandatory?: boolean;
};

export type CoreInfo = {
  /** Native Linphone SDK version string (e.g. "5.4.129") */
  version: string;
  /** True if a Core was already running and returned without recreating it */
  alreadyInitialized: boolean;
};

export type SipTransport = 'UDP' | 'TCP' | 'TLS';

export type RegistrationState = 'None' | 'Progress' | 'Ok' | 'Cleared' | 'Failed' | 'Refreshing';

export type RegisterOptions = {
  /** SIP extension or username (e.g. "1001" or "anas") */
  username: string;
  /** SIP password / secret */
  password: string;
  /** SIP server domain or IP address (e.g. "sip.linphone.org" or "192.168.1.50") */
  domain: string;
  /** Transport protocol. Defaults to 'UDP' */
  transport?: SipTransport;
  /** Optional custom SIP server port (e.g. 5060 or 5061) */
  port?: number;
  /** Optional separate Digest Auth ID (used by some enterprise PBXs like Alcatel) */
  authId?: string;
  /** Optional human-readable caller display name */
  displayName?: string;
  /** Optional account-specific NAT traversal policy overriding the Core default */
  natPolicy?: NatPolicyOptions;
};

export type RegistrationStateEvent = {
  /** Current registration state reported by Linphone Core */
  state: RegistrationState;
  /** SIP status message from the server (e.g. "Registration successful" or "Forbidden") */
  message: string;
  /** Full SIP identity URI of the account that changed state (e.g. "sip:1001@192.168.1.50") */
  identity: string;
};

export type CallDirection = 'Incoming' | 'Outgoing';

export type CallOptions = {
  /** Media encryption to request for this call, overriding the Core-level default. */
  encryption?: MediaEncryption;
};

export type MediaEncryptionInfo = {
  /** Core-level default media encryption used for new calls */
  encryption: MediaEncryption;
  /** True when calls that cannot negotiate the configured encryption must fail */
  mandatory: boolean;
};

export type CallState =
  | 'Idle'
  | 'IncomingReceived'
  | 'PushIncomingReceived'
  | 'OutgoingInit'
  | 'OutgoingProgress'
  | 'OutgoingRinging'
  | 'OutgoingEarlyMedia'
  | 'Connected'
  | 'StreamsRunning'
  | 'Pausing'
  | 'Paused'
  | 'Resuming'
  | 'Referred'
  | 'Error'
  | 'End'
  | 'PausedByRemote'
  | 'UpdatedByRemote'
  | 'IncomingEarlyMedia'
  | 'Updating'
  | 'Released'
  | 'EarlyUpdatedByRemote'
  | 'EarlyUpdating';

export type CallLeg = {
  /** Unique SIP Call-ID identifying this call leg */
  callId: string;
  /** Remote party SIP URI (e.g. "sip:6039@172.30.103.50") */
  remoteAddress: string;
  /** Remote caller display name if provided by SIP headers */
  displayName: string;
  /** Whether this leg is "Incoming" or "Outgoing" */
  direction: CallDirection;
  /** Current Linphone CallState */
  state: CallState;
  /** Elapsed call duration in seconds */
  duration: number;
  /** True if this leg is currently active (StreamsRunning / Connected) */
  isActive: boolean;
  /** True if this leg is currently on hold (Paused / PausedByRemote) */
  isPaused: boolean;
  /** True if this leg is bridged into a local conference */
  isInConference: boolean;
  /** Current audio ICE connectivity state */
  iceState?: IceState;
};

export type CallSnapshot = {
  /** True when at least one call leg exists */
  hasCalls: boolean;
  /** The currently active (unpaused) call leg, or null if all calls are paused/idle */
  currentCall: CallLeg | null;
  /** All active, ringing, or paused call legs */
  calls: CallLeg[];
  /** Local conference info if a conference is active, otherwise null */
  conference: ConferenceInfo | null;
  /** Current microphone mute state */
  isMuted: boolean;
};

export type CallStateEvent = {
  /** Unique SIP Call-ID identifying this call leg */
  callId: string;
  /** Current call state (e.g. "IncomingReceived", "OutgoingRinging", "StreamsRunning", "End") */
  state: CallState;
  /** Status or error message from Linphone Core */
  message: string;
  /** Remote party SIP URI (e.g. "sip:6039@172.30.103.50") */
  remoteAddress: string;
  /** Remote caller display name if provided by SIP headers */
  displayName: string;
  /** Whether this is an "Incoming" or "Outgoing" call */
  direction: CallDirection;
};

export type CallEncryptionChangedEvent = {
  /** Unique SIP Call-ID identifying this call leg */
  callId: string;
  /** True when media encryption is active on this call */
  encrypted: boolean;
  /** ZRTP Short Authentication String (SAS) to display and verify; empty for non-ZRTP encryption */
  authenticationToken: string;
};

export type DtmfDigit = '0' | '1' | '2' | '3' | '4' | '5' | '6' | '7' | '8' | '9' | '*' | '#';

export type ConferenceState =
  | 'None'
  | 'Instantiated'
  | 'CreationPending'
  | 'Created'
  | 'CreationFailed'
  | 'TerminationPending'
  | 'Terminated'
  | 'TerminationFailed'
  | 'Deleted';

export type ConferenceInfo = {
  /** Current conference lifecycle state */
  state: ConferenceState;
  /** Number of remote participants currently in the conference */
  participantCount: number;
  /** True if the local user is actively joined in the conference audio bridge */
  isInConference: boolean;
};

export type ConferenceStateEvent = ConferenceInfo;

export type NotificationOptions = {
  /** Notification title for incoming calls (Android < 12 fallback). @default "Incoming Voice Call" */
  incomingTitle?: string;
  /** Notification title prefix for ongoing calls (Android < 12 fallback). @default "Voice Call" */
  ongoingTitle?: string;
  /** Label for the Answer action button. @default "Answer" */
  answerButtonText?: string;
  /** Label for the Decline action button on incoming calls. @default "Decline" */
  declineButtonText?: string;
  /** Label for the Hangup action button on ongoing calls. @default "Hangup" */
  hangupButtonText?: string;
  /** Android notification channel name for incoming call alerts. @default "Incoming Voice Calls" */
  incomingChannelName?: string;
  /** Android notification channel name for active call status. @default "Active Voice Calls" */
  ongoingChannelName?: string;
  /** Whether to play the default system ringtone on incoming calls. @default true */
  ringtoneEnabled?: boolean;
  /** Optional drawable resource name from the host app (e.g. "notification_icon") */
  smallIconName?: string;
};

export type CallTransferStateEvent = {
  /** Call-ID of the call leg being transferred */
  callId: string;
  /** Remote party SIP URI of the transferred call */
  remoteAddress: string;
  /** Current transfer progress state (e.g. "OutgoingProgress", "Connected", "Error") */
  state: CallState;
};

export type AudioDeviceType =
  | 'Unknown'
  | 'Microphone'
  | 'Earpiece'
  | 'Speaker'
  | 'Bluetooth'
  | 'BluetoothA2DP'
  | 'Telephony'
  | 'AuxLine'
  | 'GenericUsb'
  | 'Headset'
  | 'Headphones'
  | 'HearingAid';

export type AudioDeviceInfo = {
  /** Unique identifier used when calling setAudioDevice(id) */
  id: string;
  /** Human-readable device name (e.g. "Speaker", "Earpiece", "AirPods Pro") */
  name: string;
  /** Underlying Android audio driver name (e.g. "AAudio", "OpenSLES") */
  driverName: string;
  /** Categorized device hardware type */
  type: AudioDeviceType;
  /** True if this device can play call audio (output) */
  hasOutput: boolean;
  /** True if this device can capture microphone audio (input) */
  hasInput: boolean;
  /** True if this is currently the active output route */
  isCurrentOutput: boolean;
  /** True if this is currently the active input route */
  isCurrentInput: boolean;
};

export type AudioDevicesChangedEvent = {
  /** Updated list of audio devices reported by Linphone Core */
  devices: AudioDeviceInfo[];
};

export type ExpoLinphoneModuleEvents = {
  onRegistrationStateChanged: (event: RegistrationStateEvent) => void;
  onCallStateChanged: (event: CallStateEvent) => void;
  onConferenceStateChanged: (event: ConferenceStateEvent) => void;
  onCallTransferStateChanged: (event: CallTransferStateEvent) => void;
  onAudioDevicesChanged: (event: AudioDevicesChangedEvent) => void;
  onCallEncryptionChanged: (event: CallEncryptionChangedEvent) => void;
};
