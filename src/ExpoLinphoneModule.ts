import { NativeModule, requireNativeModule } from 'expo';
import {
  CoreInfo,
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
}

export default requireNativeModule<ExpoLinphoneModule>('ExpoLinphone');
