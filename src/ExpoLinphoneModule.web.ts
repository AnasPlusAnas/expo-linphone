import { registerWebModule, NativeModule } from 'expo';

// ExpoLinphoneModule is not available on the web platform.
class ExpoLinphoneModule extends NativeModule<Record<string, any>> {}

export default registerWebModule(ExpoLinphoneModule, 'ExpoLinphoneModule');
