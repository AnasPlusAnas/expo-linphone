import { NativeModule, registerWebModule } from 'expo';
import { CoreInfo, ExpoLinphoneModuleEvents, InitializeOptions } from './ExpoLinphone.types';

class ExpoLinphoneModule extends NativeModule<ExpoLinphoneModuleEvents> {
  async initialize(_options?: InitializeOptions): Promise<CoreInfo> {
    throw new Error('expo-linphone is not supported on web.');
  }

  async terminate(): Promise<void> {}

  isInitialized(): boolean {
    return false;
  }
}

export default registerWebModule(ExpoLinphoneModule, 'ExpoLinphone');
