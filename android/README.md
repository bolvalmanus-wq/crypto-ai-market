# Pocket Candle AI — Android foundation

A separate native Android app module. It does not replace or alter the existing web trading engine.

## Milestone 1
- Native Android launcher app scaffold.
- User-initiated Android MediaProjection permission.
- Foreground service with persistent notification.
- Receives screen frames only while the user has explicitly approved capture.
- No screen upload, no Pocket Option AI integration, no automated trades or button clicks.

## Not implemented yet
- Chart-region selection/calibration.
- EUR/USD M1 candle extraction and OHLC reconstruction.
- Candle pattern / next-candle probability model.
- Outcome journal and out-of-sample accuracy evaluation.

## Build
Open this `android/` directory in Android Studio, use JDK 17 and Android SDK 35, then build the `app` module. This is a capture foundation, not a trading-signal release.
