# CandlePilot AI — Android prototype

Native Kotlin Android companion app. The floating mini-window now uses Android Picture-in-Picture (PiP), not the restricted "Display over other apps" permission. This avoids the sideloaded-overlay permission block encountered on some Android 15 / HONOR devices.

## Implemented
- Kotlin Android application scaffold with Compose.
- One system-managed PiP mini-window showing WAIT.
- User-approved Android MediaProjection capture consent and foreground service.
- Conservative indicator engine accepting validated OHLC candles.
- EMA 9/21/50, RSI 14, MACD histogram, Bollinger Bands and previous-candle breakout checks.
- Engine rejects malformed prices, non-positive values, duplicate timestamps and candle-time gaps.
- Unit tests cover insufficient history and invalid/gapped OHLC input.

## Critical integration work still required
- Screen frames are received but are not parsed into OHLC candles.
- No Pocket Option API/feed integration exists in this branch.
- OTC prices are platform-specific; a public-market feed must not be substituted for Pocket Option OTC candles.
- Therefore the PiP window currently displays WAIT; it cannot yet issue verified live UP/DOWN signals.
- The indicator rules are experimental, not a trained or validated forecasting model. No 70–80% accuracy is claimed.
- Historical out-of-sample tests and at least 100 demo/paper signals per instrument/timeframe are required before considering directional signals fit for use.

## Permissions and use
- The PiP mini-window does not require SYSTEM_ALERT_WINDOW / Display over other apps.
- The user must approve Android MediaProjection screen-capture consent when starting a capture session.
- Android displays a foreground-service notification during capture.
- PiP availability and appearance are controlled by Android and may vary by device firmware.
- No Pocket Option login credentials are requested. The app does not click trade buttons or place trades.

## Build
Open the android directory in Android Studio with JDK 17 and Android SDK 35. GitHub Actions runs unit tests and builds app-debug.apk. A Gradle wrapper is not included in this scaffold.
