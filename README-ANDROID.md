# Pocket Option Helper — Android build prototype

This branch adds an Android native project and a GitHub Actions APK build.

## Build
Pushes to this branch or manual workflow dispatch run **Build Android APK**. Download the APK from the successful Actions run's Artifacts section.

## Current prototype scope
- Android app shell, screen-capture permission flow and MediaProjection foreground service.
- Floating overlay button after the user grants Android's overlay permission.
- No automatic trading.

## Important limitations
This is **not yet the requested finished AI chart analyzer**. The floating button currently displays WAIT; the capture service only confirms capture frames and records a timestamp. No Gemma model, candle recognition, indicator calculations, OTC/normal classification, one-minute expiry evaluation, or persistent performance ledger has been implemented. Do not use it to make trades. The UI intentionally does not invent signals or accuracy.

Further work requires implementing and validating chart-region detection, candle/OHLC extraction, indicators, a compatible on-device model/runtime, outcome tracking and device testing.
