export type InitializeOptions = {
  /**
   * Enables verbose native Linphone SDK logging in Android Logcat / Xcode console.
   * @default false
   */
  debug?: boolean;
};

export type CoreInfo = {
  /** Native Linphone SDK version string (e.g. "5.4.129") */
  version: string;
  /** True if a Core was already running and returned without recreating it */
  alreadyInitialized: boolean;
};

export type ExpoLinphoneModuleEvents = Record<string, never>;
