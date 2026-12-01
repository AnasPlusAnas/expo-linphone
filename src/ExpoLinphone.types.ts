export type InitializeOptions = {
  /**
   * Enables verbose native Linphone SDK logging in Android Logcat / Xcode console.
   * @default false
   */
  debug?: boolean;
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
};

export type RegistrationStateEvent = {
  /** Current registration state reported by Linphone Core */
  state: RegistrationState;
  /** SIP status message from the server (e.g. "Registration successful" or "Forbidden") */
  message: string;
  /** Full SIP identity URI of the account that changed state (e.g. "sip:1001@192.168.1.50") */
  identity: string;
};

export type ExpoLinphoneModuleEvents = {
  onRegistrationStateChanged: (event: RegistrationStateEvent) => void;
};
