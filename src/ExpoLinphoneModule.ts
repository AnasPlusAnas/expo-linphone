import { NativeModule, requireNativeModule } from 'expo';

declare class ExpoLinphoneModule extends NativeModule {
  getCoreVersion(): string;
}

export default requireNativeModule<ExpoLinphoneModule>('ExpoLinphone');
