import {
  AndroidConfig,
  ConfigPlugin,
  createRunOncePlugin,
  withAndroidManifest,
  withGradleProperties,
  withProjectBuildGradle,
  withSettingsGradle,
} from 'expo/config-plugins';

const DEFAULT_MAVEN_REPO = 'https://download.linphone.org/maven_repository';

export type ExpoLinphonePluginProps = {
  /**
   * Allow Android 14+ full-screen incoming call notifications on lock screen.
   * Note: Google Play requires a policy declaration for USE_FULL_SCREEN_INTENT.
   * @default false
   */
  enableFullScreenIntent?: boolean;
  /**
   * Include BLUETOOTH_CONNECT permission for Android 12+ Bluetooth audio routing.
   * @default true
   */
  enableBluetooth?: boolean;
  /**
   * Override the Linphone Maven repository URL.
   * @default "https://download.linphone.org/maven_repository"
   */
  mavenRepositoryUrl?: string;
  /**
   * Pin or override the Linphone Android SDK version in gradle.properties.
   */
  linphoneSdkVersion?: string;
};

export function addMavenRepoToBuildGradle(contents: string, repoUrl: string): string {
  if (contents.includes(repoUrl)) {
    return contents;
  }

  const allProjectsRepoPattern = /(allprojects\s*\{[\s\S]*?repositories\s*\{)/;
  if (allProjectsRepoPattern.test(contents)) {
    return contents.replace(allProjectsRepoPattern, `$1\n    maven { url '${repoUrl}' }`);
  }

  return `${contents}\nallprojects {\n  repositories {\n    maven { url '${repoUrl}' }\n  }\n}\n`;
}

export function addMavenRepoToSettingsGradle(contents: string, repoUrl: string): string {
  if (contents.includes(repoUrl)) {
    return contents;
  }

  const depResRepoPattern = /(dependencyResolutionManagement\s*\{[\s\S]*?repositories\s*\{)/;
  if (depResRepoPattern.test(contents)) {
    return contents.replace(depResRepoPattern, `$1\n    maven { url '${repoUrl}' }`);
  }

  return contents;
}

const withLinphone: ConfigPlugin<ExpoLinphonePluginProps | void> = (config, props) => {
  const {
    enableFullScreenIntent = false,
    enableBluetooth = true,
    mavenRepositoryUrl = DEFAULT_MAVEN_REPO,
    linphoneSdkVersion,
  } = props ?? {};

  config = withProjectBuildGradle(config, (modConfig) => {
    if (modConfig.modResults.language === 'groovy') {
      modConfig.modResults.contents = addMavenRepoToBuildGradle(
        modConfig.modResults.contents,
        mavenRepositoryUrl
      );
    }
    return modConfig;
  });

  config = withSettingsGradle(config, (modConfig) => {
    if (modConfig.modResults.language === 'groovy') {
      modConfig.modResults.contents = addMavenRepoToSettingsGradle(
        modConfig.modResults.contents,
        mavenRepositoryUrl
      );
    }
    return modConfig;
  });

  config = withAndroidManifest(config, (modConfig) => {
    if (enableFullScreenIntent) {
      AndroidConfig.Permissions.ensurePermissions(modConfig.modResults, [
        'android.permission.USE_FULL_SCREEN_INTENT',
      ]);
    }
    if (enableBluetooth) {
      AndroidConfig.Permissions.ensurePermissions(modConfig.modResults, [
        'android.permission.BLUETOOTH_CONNECT',
      ]);
    }
    return modConfig;
  });

  if (!enableBluetooth) {
    config = AndroidConfig.Permissions.withBlockedPermissions(config, [
      'android.permission.BLUETOOTH_CONNECT',
    ]);
  }

  if (linphoneSdkVersion) {
    config = withGradleProperties(config, (modConfig) => {
      const existing = modConfig.modResults.find(
        (item) => item.type === 'property' && item.key === 'linphoneSdkVersion'
      );
      if (existing && existing.type === 'property') {
        existing.value = linphoneSdkVersion;
      } else {
        modConfig.modResults.push({
          type: 'property',
          key: 'linphoneSdkVersion',
          value: linphoneSdkVersion,
        });
      }
      return modConfig;
    });
  }

  return config;
};

declare const require: (id: string) => { name: string; version: string };

const pkg = require('../../package.json');

export default createRunOncePlugin(withLinphone, pkg.name, pkg.version);
