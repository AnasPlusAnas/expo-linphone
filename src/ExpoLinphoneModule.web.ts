import { NativeModule, registerWebModule } from 'expo';
import {
  CoreInfo,
  ExpoLinphoneModuleEvents,
  InitializeOptions,
  RegisterOptions,
  RegistrationState,
} from './ExpoLinphone.types';

class ExpoLinphoneModule extends NativeModule<ExpoLinphoneModuleEvents> {
  async initialize(_options?: InitializeOptions): Promise<CoreInfo> {
    throw new Error('expo-linphone is not supported on web.');
  }

  async terminate(): Promise<void> {}

  isInitialized(): boolean {
    return false;
  }

  async register(_options: RegisterOptions): Promise<void> {
    throw new Error('expo-linphone is not supported on web.');
  }

  async unregister(): Promise<void> {}

  async clearAccounts(): Promise<void> {}

  getRegistrationState(): RegistrationState {
    return 'None';
  }

  async call(_sipUri: string): Promise<void> {
    throw new Error('expo-linphone is not supported on web.');
  }

  async answer(): Promise<void> {
    throw new Error('expo-linphone is not supported on web.');
  }

  async hangup(): Promise<void> {}

  async setMuted(_muted: boolean): Promise<void> {}

  isMuted(): boolean {
    return false;
  }

  async setSpeakerEnabled(_enabled: boolean): Promise<void> {}
}

export default registerWebModule(ExpoLinphoneModule, 'ExpoLinphone');
