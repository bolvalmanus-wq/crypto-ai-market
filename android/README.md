# Pocket Candle AI — Floating Companion V2

## Installation compatibility fix
This build uses a new Android package ID (`com.pocketcandle.ai.v2`) so it can be installed alongside the previous V1 app even when the previous APK and this GitHub Actions debug APK were signed with different temporary debug certificates. This avoids Android's `INSTALL_FAILED_UPDATE_INCOMPATIBLE` signature-conflict error without requiring the user to uninstall V1 or erase V1's local data. Android will show this as a separate app; the old V1 app and its local history remain untouched.

The APK is a debug-signed test build, not a production release. Future seamless updates of V2 require a stable release signing key stored securely as GitHub Actions secrets; never share the keystore or passwords in chat.

## Overlay behavior
- Version 2.0.0; package `com.pocketcandle.ai.v2`.
- Small floating pill can be dragged and tapped.
- Overlay runs as a foreground service with a persistent low-importance notification.
- The user must explicitly grant Android's "Display over other apps" permission. Android does not allow an app to silently grant this special permission.
- Notification permission can be denied on Android 13+, but Android may still show foreground-service notices in system UI.

## Product limitations
This is still a display companion. The repository does not yet provide a verified Pocket Option one-minute/OTC feed or a completed signal engine, nor does it connect this Android app to the main analyzer/backend. It will show WAIT until a trusted analyzer publishes a signal. Outcomes remain unresolved until a validated candle-close evaluator is connected. No automated trades are placed.
