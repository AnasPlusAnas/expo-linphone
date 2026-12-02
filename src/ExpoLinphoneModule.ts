import { NativeModule, requireNativeModule } from 'expo';
import {
  CallInfo,
  CoreInfo,
  DtmfDigit,
  ExpoLinphoneModuleEvents,
  InitializeOptions,
  RegisterOptions,
  RegistrationState,
} from './ExpoLinphone.types';

declare class ExpoLinphoneModule extends NativeModule<ExpoLinphoneModuleEvents> {
  // core
  initialize(options?: InitializeOptions): Promise<CoreInfo>;
  terminate(): Promise<void>;
  isInitialized(): boolean;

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
}

export default requireNativeModule<ExpoLinphoneModule>('ExpoLinphone');
