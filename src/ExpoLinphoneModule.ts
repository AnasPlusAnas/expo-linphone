import { NativeModule, requireNativeModule } from 'expo';
import {
  CoreInfo,
  DtmfDigit,
  ExpoLinphoneModuleEvents,
  InitializeOptions,
  RegisterOptions,
  RegistrationState,
} from './ExpoLinphone.types';

declare class ExpoLinphoneModule extends NativeModule<ExpoLinphoneModuleEvents> {
  initialize(options?: InitializeOptions): Promise<CoreInfo>;
  terminate(): Promise<void>;
  isInitialized(): boolean;

  register(options: RegisterOptions): Promise<void>;
  unregister(): Promise<void>;
  clearAccounts(): Promise<void>;
  getRegistrationState(): RegistrationState;

  call(sipUri: string): Promise<void>;
  answer(): Promise<void>;
  hangup(): Promise<void>;
  setMuted(muted: boolean): Promise<void>;
  isMuted(): boolean;
  setSpeakerEnabled(enabled: boolean): Promise<void>;
  sendDtmf(digit: DtmfDigit): Promise<void>;
}

export default requireNativeModule<ExpoLinphoneModule>('ExpoLinphone');
