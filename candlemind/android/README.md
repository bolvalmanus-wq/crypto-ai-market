# CANDLEMIND AI Helper (Android)

Open this directory as an Android Studio project.

## Build configuration
The Android client reads the API token from a Gradle project property; no credential is committed to source control.

Add the property to your user-level Gradle file (`~/.gradle/gradle.properties` on macOS/Linux, or `%USERPROFILE%\\.gradle\\gradle.properties` on Windows), not to a committed project file:

```properties
CANDLEMIND_APP_TOKEN=the_value_of_your_cloudflare_APP_TOKEN
```

The token embedded in an APK can be extracted. This shared-token approach is suitable only for controlled testing. Before public distribution, replace it with per-install authentication or a short-lived token exchange and add server-side rate limiting.

## Setup
1. Deploy the Worker in `../website` and configure its KV binding and secrets.
2. Set `ADMIN_HOST` and `API_HOST` in the Worker configuration.
3. Protect the admin hostname with Cloudflare Access.
4. Open this directory in Android Studio and sync Gradle.
5. On the device, grant Overlay permission, then grant the system Screen Capture permission.

## Candle timer
The scanner uses on-device ML Kit text recognition to look for an MM:SS-style countdown and triggers one analysis when the observed timer crosses 20 seconds. This is a best-effort visual OCR heuristic: chart layouts, localization, overlays, or unrelated timers can cause missed or incorrect detection. Validate it on the target device and chart layout before relying on it. The floating SCAN CHART control also allows a manual test scan.

The app never places trades. BUY/SELL/WAIT are model outputs from screenshots, not guaranteed predictions.
