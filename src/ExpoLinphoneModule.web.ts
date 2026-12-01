import { NativeModule, registerWebModule } from 'expo';

class ExpoLinphoneModule extends NativeModule {
  getCoreVersion(): string {
    return 'web-unsupported';
  }
}

export default registerWebModule(ExpoLinphoneModule, 'ExpoLinphone');
