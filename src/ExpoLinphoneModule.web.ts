import { NativeModule, registerWebModule } from 'expo';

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

function unsupportedOnWeb(): never {
  throw new Error('expo-linphone is not supported on web.');
}

class ExpoLinphoneModule extends NativeModule<ExpoLinphoneModuleEvents> {
  // Core
  async initialize(_options?: InitializeOptions): Promise<CoreInfo> {
    return unsupportedOnWeb();
  }

  configureNotifications(_options: NotificationOptions): void {}

  async terminate(): Promise<void> {}

  isInitialized(): boolean {
    return false;
  }

  async setCertificateVerification(
    _verifyServerCertificates: boolean,
    _verifyServerCN: boolean
  ): Promise<void> {
    return unsupportedOnWeb();
  }

  // NAT Traversal (ICE / STUN / TURN)
  async setNatPolicy(_options: NatPolicyOptions): Promise<NatPolicyInfo> {
    return unsupportedOnWeb();
  }

  async getNatPolicy(): Promise<NatPolicyInfo> {
    return {
      iceEnabled: false,
      stunEnabled: false,
      stunServer: '',
      stunServerUsername: '',
      turnEnabled: false,
      turnTransports: {
        udp: false,
        tcp: false,
        tls: false,
      },
      turnConfigurationEndpoint: '',
      upnpEnabled: false,
      natV4Address: '',
      natV6Address: '',
      forcedIceRelay: false,
    };
  }

  async clearNatPolicy(): Promise<void> {}

  // Media Encryption (SRTP / ZRTP / DTLS)
  async setMediaEncryption(_encryption: MediaEncryption): Promise<void> {
    return unsupportedOnWeb();
  }

  async setMediaEncryptionMandatory(_mandatory: boolean): Promise<void> {
    return unsupportedOnWeb();
  }

  async getMediaEncryption(): Promise<MediaEncryptionInfo> {
    return {
      encryption: 'None',
      mandatory: false,
    };
  }

  async getAuthenticationToken(_callId?: string): Promise<string> {
    return '';
  }

  async setAuthenticationTokenVerified(_callId: string, _verified: boolean): Promise<void> {
    return unsupportedOnWeb();
  }

  // Account
  async register(_options: RegisterOptions): Promise<void> {
    return unsupportedOnWeb();
  }

  async unregister(): Promise<void> {}

  async clearAccounts(): Promise<void> {}

  getRegistrationState(): RegistrationState {
    return 'None';
  }

  // Call & Unified Snapshot
  async call(_sipUri: string, _options?: CallOptions): Promise<void> {
    return unsupportedOnWeb();
  }

  async answer(_callId?: string, _options?: CallOptions): Promise<void> {
    return unsupportedOnWeb();
  }

  async hangup(_callId?: string): Promise<void> {
    return unsupportedOnWeb();
  }

  async pauseCall(_callId: string): Promise<void> {
    return unsupportedOnWeb();
  }

  async resumeCall(_callId: string): Promise<void> {
    return unsupportedOnWeb();
  }

  async getCallSnapshot(): Promise<CallSnapshot> {
    return {
      hasCalls: false,
      currentCall: null,
      calls: [],
      conference: null,
      isMuted: false,
    };
  }

  // Audio & DTMF
  async getAvailableAudioDevices(): Promise<AudioDeviceInfo[]> {
    return [];
  }

  async setAudioDevice(_deviceId: string): Promise<void> {
    return unsupportedOnWeb();
  }

  async setMuted(_muted: boolean): Promise<void> {
    return unsupportedOnWeb();
  }

  async sendDtmf(_digit: DtmfDigit): Promise<void> {
    return unsupportedOnWeb();
  }

  // Conference
  async mergeCallsIntoConference(): Promise<void> {
    return unsupportedOnWeb();
  }

  async removeFromConference(_callId: string): Promise<void> {
    return unsupportedOnWeb();
  }

  async leaveConference(): Promise<void> {
    return unsupportedOnWeb();
  }

  async enterConference(): Promise<void> {
    return unsupportedOnWeb();
  }

  async terminateConference(): Promise<void> {
    return unsupportedOnWeb();
  }

  // Transfer
  async transferCall(_callId: string, _targetSipUri: string): Promise<void> {
    return unsupportedOnWeb();
  }

  async attendedTransfer(_callIdToTransfer: string, _targetCallId: string): Promise<void> {
    return unsupportedOnWeb();
  }
}

export default registerWebModule(ExpoLinphoneModule, 'ExpoLinphone');
