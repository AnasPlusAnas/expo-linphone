# Changelog

## 0.1.0

Initial release (Android, audio-only, Expo SDK 53+).

- Linphone SDK (`5.4.129`) core lifecycle, TLS verification toggles, NAT traversal (`NatPolicy` ICE / STUN / TURN / UPnP), and SIP account registration (`UDP`, `TCP`, `TLS`).
- Outgoing/incoming voice calls, multi-call snapshot, pause/resume, mute, audio device routing, DTMF, local audio conferencing, and blind/attended call transfer.
- Media Encryption (SRTP / ZRTP / DTLS): Core-level `setMediaEncryption` / `setMediaEncryptionMandatory` / `getMediaEncryption`, per-call `encryption` option on `call()` / `answer()`, `onCallEncryptionChanged` event, and ZRTP SAS verification (`getAuthenticationToken` / `setAuthenticationTokenVerified`).
- Android foreground call service (`Notification.CallStyle`) with customizable labels, ringtone, and audio focus management.
- TypeScript config plugin (`app.plugin.js` / `plugin/`), React hooks (`useRegistrationState`, `useCallSnapshot`, `useAudioDevices`), and ProGuard consumer rules.
