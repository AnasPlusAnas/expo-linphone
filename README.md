# expo-linphone

Expo native module wrapping the [Linphone SDK](https://www.linphone.org/) (`org.linphone:linphone-sdk-android`) for SIP registration, voice calling, multi-call management, local audio conferencing, call transfer, DTMF, and audio device routing.

> **Platform Support (v0.1.0):** **Android only** (Expo SDK 53+ / New Architecture). iOS support is planned for a future release; a web stub is included so universal apps bundle cleanly without native errors at import time.

## Features

- **Core Lifecycle & TLS Configuration:** Initialize/terminate Linphone Core, toggle TLS certificate and Common Name verification at runtime without restarting active calls.
- **NAT Traversal (ICE / STUN / TURN):** Configure Core-level or per-account ICE, STUN, TURN relays (with UDP/TCP/TLS and TURN auth), UPnP, static NAT IP overrides, and forced TURN relay mode.
- **Media Encryption (SRTP / ZRTP / DTLS):** Core-level default encryption with mandatory mode, per-call encryption overrides on `call()` / `answer()`, live `onCallEncryptionChanged` events, and ZRTP SAS (Short Authentication String) verification.
- **SIP Registration:** Register/unregister/clear accounts with `UDP`, `TCP`, or `TLS`, custom port, display name, and Digest `authId`.
- **Voice Calling & Multi-Leg Snapshot:** Place, answer, hang up, pause, and resume calls with live `CallSnapshot` state.
- **Foreground Call Notification Service (Android):** Incoming/ongoing call notifications (`Notification.CallStyle` on Android 12+), customizable labels, ringtone, and notification actions (`Answer` / `Decline` / `Hangup`).
- **Audio Routing & Mute:** List input/output devices (`Earpiece`, `Speaker`, `Bluetooth`, `Headset`, etc.), switch active audio route, handle Android audio focus, and mute/unmute microphone.
- **Local Audio Conference:** Merge 2+ calls into a local conference, enter/leave, remove participants, or terminate the conference.
- **Call Transfer & DTMF:** Blind transfer (`REFER`), attended transfer, and RFC2833 DTMF tones with local sidetone feedback.
- **React Hooks:** `useRegistrationState`, `useCallSnapshot`, and `useAudioDevices`.

---

## Installation

```bash
npx expo install expo-linphone
```

Add the config plugin to your `app.json` or `app.config.js`:

```json
{
  "expo": {
    "plugins": ["expo-linphone"]
  }
}
```

Then rebuild your native Android project:

```bash
npx expo prebuild --clean
npx expo run:android
```

---

## Config Plugin Options

You can pass options to `expo-linphone` in `app.json`:

```json
{
  "expo": {
    "plugins": [
      [
        "expo-linphone",
        {
          "enableFullScreenIntent": false,
          "enableBluetooth": true,
          "linphoneSdkVersion": "5.4.129"
        }
      ]
    ]
  }
}
```

| Option | Type | Default | Description |
| --- | --- | --- | --- |
| `enableFullScreenIntent` | `boolean` | `false` | Adds `android.permission.USE_FULL_SCREEN_INTENT` for lock-screen incoming call UI. Google Play requires a policy declaration for this permission. |
| `enableBluetooth` | `boolean` | `true` | Includes `android.permission.BLUETOOTH_CONNECT` for Android 12+ Bluetooth headset routing. Set `false` to block it via manifest merger. |
| `mavenRepositoryUrl` | `string` | `"https://download.linphone.org/maven_repository"` | Overrides the Linphone Maven repository URL injected into Gradle. |
| `linphoneSdkVersion` | `string` | `"5.4.129"` | Overrides the `org.linphone:linphone-sdk-android` version via `gradle.properties`. |

---

## Android Permissions

Before placing or answering calls (`call()` / `answer()`), your app must request `RECORD_AUDIO` at runtime (otherwise the module rejects with `ERR_PERMISSION_DENIED`). For Android 12+ Bluetooth routing and Android 13+ call notifications, also request `BLUETOOTH_CONNECT` and `POST_NOTIFICATIONS`:

```ts
import { PermissionsAndroid, Platform } from 'react-native';

async function requestCallPermissions(): Promise<boolean> {
  if (Platform.OS !== 'android') return true;

  const permissions = [PermissionsAndroid.PERMISSIONS.RECORD_AUDIO];
  if (Platform.Version >= 31) {
    permissions.push(PermissionsAndroid.PERMISSIONS.BLUETOOTH_CONNECT);
  }
  if (Platform.Version >= 33) {
    permissions.push(PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS);
  }

  const results = await PermissionsAndroid.requestMultiple(permissions);
  return results[PermissionsAndroid.PERMISSIONS.RECORD_AUDIO] === PermissionsAndroid.RESULTS.GRANTED;
}
```

> **Google Play Note:** `org.linphone:linphone-sdk-android` declares `FOREGROUND_SERVICE_PHONE_CALL` in its AAR manifest. Be prepared to document voice/VoIP calling in your Play Console foreground service declaration.

---

## Quick Start

```tsx
import { useEffect } from 'react';
import { Button, Text, View } from 'react-native';
import ExpoLinphone, { useCallSnapshot, useRegistrationState } from 'expo-linphone';

export function PhoneScreen() {
  const { state: regState } = useRegistrationState();
  const { snapshot } = useCallSnapshot();

  useEffect(() => {
    ExpoLinphone.initialize({
      debug: __DEV__,
      notifications: {
        incomingTitle: 'Incoming Call',
        ongoingTitle: 'Voice Call',
        ringtoneEnabled: true,
      },
    });

    return () => {
      ExpoLinphone.terminate();
    };
  }, []);

  const registerSip = () =>
    ExpoLinphone.register({
      username: '1001',
      password: 'your-password',
      domain: 'sip.example.org',
      transport: 'TLS',
      port: 5061,
    });

  return (
    <View>
      <Text>Registration: {regState}</Text>
      <Text>Active calls: {snapshot.calls.length}</Text>
      <Button title="Register" onPress={registerSip} />
      <Button title="Call 1002" onPress={() => ExpoLinphone.call('1002')} />
      <Button title="Hangup" onPress={() => ExpoLinphone.hangup()} />
    </View>
  );
}
```

---

## API Reference

### Core & Configuration
- `initialize(options?: InitializeOptions): Promise<CoreInfo>`
- `configureNotifications(options: NotificationOptions): void`
- `setCertificateVerification(verifyServerCertificates: boolean, verifyServerCN: boolean): Promise<void>`
- `terminate(): Promise<void>`
- `isInitialized(): boolean`

### NAT Traversal (ICE / STUN / TURN)
- `setNatPolicy(options: NatPolicyOptions): Promise<NatPolicyInfo>`
- `getNatPolicy(): Promise<NatPolicyInfo>`
- `clearNatPolicy(): Promise<void>`

```ts
await ExpoLinphone.setNatPolicy({
  iceEnabled: true,
  stunEnabled: true,
  turnEnabled: true,
  stunServer: 'turn.example.com:3478',
  stunServerUsername: 'turn-user',
  turnPassword: 'turn-password',
  turnTransports: { udp: true, tcp: true },
});
```

### Media Encryption (SRTP / ZRTP / DTLS)
- `setMediaEncryption(encryption: MediaEncryption): Promise<void>`
- `setMediaEncryptionMandatory(mandatory: boolean): Promise<void>`
- `getMediaEncryption(): Promise<MediaEncryptionInfo>`
- `getAuthenticationToken(callId?: string): Promise<string>`
- `setAuthenticationTokenVerified(callId: string, verified: boolean): Promise<void>`

`MediaEncryption` is `'None' | 'SRTP' | 'ZRTP' | 'DTLS'`. The Core-level setting applies to new calls; individual calls can override it via the `options` argument of `call()` / `answer()`. When `mandatory` is true, calls that cannot negotiate the configured encryption fail instead of continuing unencrypted.

```ts
await ExpoLinphone.setMediaEncryption('SRTP');
await ExpoLinphone.setMediaEncryptionMandatory(true);

// Per-call override
await ExpoLinphone.call('1002', { encryption: 'ZRTP' });
```

For ZRTP, subscribe to `onCallEncryptionChanged`, display the `authenticationToken` (SAS) to the user, and call `setAuthenticationTokenVerified()` once both parties confirm the codes match.

### SIP Accounts
- `register(options: RegisterOptions): Promise<void>`
- `unregister(): Promise<void>`
- `clearAccounts(): Promise<void>`
- `getRegistrationState(): RegistrationState`

### Calls & Snapshot
- `call(sipUri: string, options?: CallOptions): Promise<void>`
- `answer(callId?: string, options?: CallOptions): Promise<void>`
- `hangup(callId?: string): Promise<void>`
- `pauseCall(callId: string): Promise<void>`
- `resumeCall(callId: string): Promise<void>`
- `getCallSnapshot(): Promise<CallSnapshot>`

### Audio & DTMF
- `getAvailableAudioDevices(): Promise<AudioDeviceInfo[]>`
- `setAudioDevice(deviceId: string): Promise<void>`
- `setMuted(muted: boolean): Promise<void>`
- `sendDtmf(digit: DtmfDigit): Promise<void>`

### Conference & Transfer
- `mergeCallsIntoConference(): Promise<void>`
- `removeFromConference(callId: string): Promise<void>`
- `leaveConference(): Promise<void>`
- `enterConference(): Promise<void>`
- `terminateConference(): Promise<void>`
- `transferCall(callId: string, targetSipUri: string): Promise<void>`
- `attendedTransfer(callIdToTransfer: string, targetCallId: string): Promise<void>`

### React Hooks
- `useRegistrationState()` — returns `{ state, lastEvent }`
- `useCallSnapshot()` — returns `{ snapshot, refresh }`
- `useAudioDevices()` — returns `{ devices, refresh }`

### Events
Subscribe via `ExpoLinphone.addListener(eventName, callback)`:
- `onRegistrationStateChanged`: `RegistrationStateEvent`
- `onCallStateChanged`: `CallStateEvent`
- `onConferenceStateChanged`: `ConferenceStateEvent`
- `onCallTransferStateChanged`: `CallTransferStateEvent`
- `onAudioDevicesChanged`: `AudioDevicesChangedEvent` (`{ devices: AudioDeviceInfo[] }`)
- `onCallEncryptionChanged`: `CallEncryptionChangedEvent` (`{ callId, encrypted, authenticationToken }`)

---

## Release Builds (R8 / ProGuard)

`expo-linphone` ships `consumer-rules.pro` automatically alongside `linphone-sdk-android`'s bundled rules, so R8 minification (`android.enableMinifyInReleaseBuilds=true`) preserves native JNI callbacks and Expo record fields without extra manual ProGuard rules.

---

## License

MIT © [Anas](https://github.com/AnasPlusAnas)
