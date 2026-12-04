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

class ExpoLinphoneModule extends NativeModule<ExpoLinphoneModuleEvents> {
  // Core
  async initialize(_options?: InitializeOptions): Promise<CoreInfo> {
    throw new Error('expo-linphone is not supported on web.');
  }

  configureNotifications(_options: NotificationOptions): void {}

  async terminate(): Promise<void> {}

  isInitialized(): boolean {
    return false;
  }

  async setCertificateVerification(
    _verifyServerCertificates: boolean,
    _verifyServerCn: boolean
  ): Promise<void> {}

  // Account
  async register(_options: RegisterOptions): Promise<void> {
    throw new Error('expo-linphone is not supported on web.');
  }

  async unregister(): Promise<void> {}

  async clearAccounts(): Promise<void> {}

  getRegistrationState(): RegistrationState {
    return 'None';
  }

  // Call & Unified Snapshot
  async call(_sipUri: string): Promise<void> {
    throw new Error('expo-linphone is not supported on web.');
  }

  async answer(_callId?: string): Promise<void> {
    throw new Error('expo-linphone is not supported on web.');
  }

  async hangup(_callId?: string): Promise<void> {}

  async pauseCall(_callId: string): Promise<void> {}

  async resumeCall(_callId: string): Promise<void> {}

  getCallSnapshot(): CallSnapshot {
    return {
      hasCalls: false,
      currentCall: null,
      calls: [],
      conference: null,
      isMuted: false,
    };
  }

  // Audio & DTMF
  getAvailableAudioDevices(): AudioDeviceInfo[] {
    return [];
  }

  async setAudioDevice(_deviceId: string): Promise<void> {}

  async setMuted(_muted: boolean): Promise<void> {}

  async sendDtmf(_digit: DtmfDigit): Promise<void> {}

  // Conference
  async mergeCallsIntoConference(): Promise<void> {}

  async removeFromConference(_callId: string): Promise<void> {}

  async leaveConference(): Promise<void> {}

  async enterConference(): Promise<void> {}

  async terminateConference(): Promise<void> {}

  // Transfer
  async transferCall(_callId: string, _targetSipUri: string): Promise<void> {}

  async attendedTransfer(_callIdToTransfer: string, _targetCallId: string): Promise<void> {}
}

export default registerWebModule(ExpoLinphoneModule, 'ExpoLinphone');
