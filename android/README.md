# Pocket Candle AI — Floating Companion V1.1

This build improves Android overlay lifecycle and interaction:
- Version 1.1.0 / versionCode 2, so Android recognizes it as an upgrade over V1.
- The floating pill can be dragged and tapped.
- The overlay runs as a foreground service with a persistent low-importance notification.
- SignalBridge uses startForegroundService on Android 8+.
- Overlay permission is checked before starting the overlay.

## Permissions and installation
The user must explicitly grant Android's "Display over other apps" permission. Android does not allow an app to silently grant this special permission. A persistent notification is expected while the overlay is running. Notification permission can be denied on Android 13+, but Android may still show foreground-service notices in system UI.

For an in-place update, install the new APK over the existing app; keep the same application ID and signing certificate. If Android says the package conflicts or refuses the update, uninstalling first may remove locally stored signal history. The GitHub Actions artifact is a debug-signed APK and is not a production release.

## Important product limitation
This is still a display companion. The repository does not yet provide a verified Pocket Option one-minute/OTC feed or a completed signal engine, nor does it connect this Android app to the main analyzer/backend. It will show WAIT until a trusted analyzer publishes a signal. Outcomes remain unresolved until a validated candle-close evaluator is connected. No automated trades are placed.
