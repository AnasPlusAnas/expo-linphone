import { NativeModule, registerWebModule } from 'expo';

import {
  AudioDeviceInfo,
  CallSnapshot,
  CoreInfo,
  DtmfDigit,
  ExpoLinphoneModuleEvents,
  InitializeOptions,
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
  async call(_sipUri: string): Promise<void> {
    return unsupportedOnWeb();
  }

  async answer(_callId?: string): Promise<void> {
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
