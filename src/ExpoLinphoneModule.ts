import { NativeModule, requireNativeModule } from 'expo';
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

declare class ExpoLinphoneModule extends NativeModule<ExpoLinphoneModuleEvents> {
  // Core
  initialize(options?: InitializeOptions): Promise<CoreInfo>;
  configureNotifications(options: NotificationOptions): void;
  terminate(): Promise<void>;
  isInitialized(): boolean;
  setCertificateVerification(
    verifyServerCertificates: boolean,
    verifyServerCn: boolean
  ): Promise<void>;

  // Account
  register(options: RegisterOptions): Promise<void>;
  unregister(): Promise<void>;
  clearAccounts(): Promise<void>;
  getRegistrationState(): RegistrationState;

  // Call & Unified Snapshot
  call(sipUri: string): Promise<void>;
  answer(callId?: string): Promise<void>;
  hangup(callId?: string): Promise<void>;
  pauseCall(callId: string): Promise<void>;
  resumeCall(callId: string): Promise<void>;
  getCallSnapshot(): CallSnapshot;

  // Audio & DTMF
  getAvailableAudioDevices(): AudioDeviceInfo[];
  setAudioDevice(deviceId: string): Promise<void>;
  setMuted(muted: boolean): Promise<void>;
  sendDtmf(digit: DtmfDigit): Promise<void>;

  // Conference
  mergeCallsIntoConference(): Promise<void>;
  removeFromConference(callId: string): Promise<void>;
  leaveConference(): Promise<void>;
  enterConference(): Promise<void>;
  terminateConference(): Promise<void>;

  // Transfer
  transferCall(callId: string, targetSipUri: string): Promise<void>;
  attendedTransfer(callIdToTransfer: string, targetCallId: string): Promise<void>;
}

export default requireNativeModule<ExpoLinphoneModule>('ExpoLinphone');
