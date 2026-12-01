import { NativeModule, requireNativeModule } from 'expo';

import { ExpoLinphoneModuleEvents } from './ExpoLinphone.types';

declare class ExpoLinphoneModule extends NativeModule<ExpoLinphoneModuleEvents> {
  hello(): string;
  setValueAsync(value: string): Promise<void>;
}

export default requireNativeModule<ExpoLinphoneModule>('ExpoLinphone');
