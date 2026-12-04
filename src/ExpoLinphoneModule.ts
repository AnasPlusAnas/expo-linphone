import { NativeModule, requireNativeModule } from 'expo';
import {
  CallInfo,
  ConferenceInfo,
  CoreInfo,
  DtmfDigit,
  ExpoLinphoneModuleEvents,
  InitializeOptions,
  NotificationOptions,
  RegisterOptions,
  RegistrationState,
} from './ExpoLinphone.types';

declare class ExpoLinphoneModule extends NativeModule<ExpoLinphoneModuleEvents> {
  // core
  initialize(options?: InitializeOptions): Promise<CoreInfo>;
  configureNotifications(options: NotificationOptions): void;
  terminate(): Promise<void>;
  isInitialized(): boolean;
  setCertificateVerification(
    verifyServerCertificates: boolean,
    verifyServerCn: boolean
  ): Promise<void>;

  // account
  register(options: RegisterOptions): Promise<void>;
  unregister(): Promise<void>;
  clearAccounts(): Promise<void>;
  getRegistrationState(): RegistrationState;

  // call
  call(sipUri: string): Promise<void>;
  answer(callId?: string): Promise<void>;
  hangup(callId?: string): Promise<void>;
  pauseCall(callId: string): Promise<void>;
  resumeCall(callId: string): Promise<void>;
  getCalls(): CallInfo[];
  getCurrentCall(): CallInfo | null;

  setMuted(muted: boolean): Promise<void>;
  isMuted(): boolean;
  setSpeakerEnabled(enabled: boolean): Promise<void>;
  sendDtmf(digit: DtmfDigit): Promise<void>;

  mergeCallsIntoConference(): Promise<void>;
  removeFromConference(callId: string): Promise<void>;
  leaveConference(): Promise<void>;
  enterConference(): Promise<void>;
  terminateConference(): Promise<void>;
  getConferenceInfo(): ConferenceInfo | null;
  transferCall(callId: string, targetSipUri: string): Promise<void>;
  attendedTransfer(callIdToTransfer: string, targetCallId: string): Promise<void>;
}

export default requireNativeModule<ExpoLinphoneModule>('ExpoLinphone');
