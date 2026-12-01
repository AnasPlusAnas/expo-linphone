import { NativeModule, requireNativeModule } from 'expo';
import { CoreInfo, InitializeOptions } from './ExpoLinphone.types';

declare class ExpoLinphoneModule extends NativeModule {
  initialize(options?: InitializeOptions): Promise<CoreInfo>;
  terminate(): Promise<void>;
  isInitialized(): boolean;
}

export default requireNativeModule<ExpoLinphoneModule>('ExpoLinphone');
