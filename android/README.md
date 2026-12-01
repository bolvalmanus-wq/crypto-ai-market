# CandlePilot AI — Android prototype

Native Kotlin Android companion app. The floating mini-window uses Android Picture-in-Picture (PiP), not the restricted "Display over other apps" permission.

## Implemented
- Kotlin Android application scaffold with Compose.
- One system-managed PiP mini-window.
- User-approved Android MediaProjection capture consent and foreground service.
- Conservative technical-analysis engine accepting validated OHLC candles.
- EMA 9/21/50 trend alignment, RSI 14, MACD line/signal histogram, Bollinger Bands.
- Directional movement / trend-strength filter, ATR volatility guard and Stochastic %K.
- Recent swing support/resistance proximity filter.
- Candle confirmation: bullish/bearish engulfing, hammer and shooting star; previous-candle breakout.
- Multi-factor confluence: at least 6 of 9 checks plus directional agreement are required; otherwise WAIT.
- Rejects malformed prices, non-positive values, duplicate timestamps and candle-time gaps.

## Critical integration work still required
- Screen frames are received but are not parsed into OHLC candles.
- No Pocket Option API/feed integration exists in this branch. The current screen-capture callback still closes frames without extracting candles, so the 4,000-candle buffer is not yet populated from the screen.
- OTC prices are platform-specific; a public-market feed must not be substituted for Pocket Option OTC candles.
- Therefore the PiP window cannot yet issue verified live UP/DOWN signals. The analysis engine is not connected to a live chart source.
- Indicator thresholds are experimental heuristics, not a proven profitable strategy or a trained forecasting model. No accuracy percentage is claimed.
- Historical out-of-sample tests and at least 100 demo/paper signals per instrument/timeframe are required before considering directional signals fit for use.

## Permissions and use
- PiP does not require SYSTEM_ALERT_WINDOW / Display over other apps.
- The user must approve Android MediaProjection screen-capture consent for each capture session.
- Android displays a foreground-service notification during capture.
- PiP availability and appearance are controlled by Android and may vary by device firmware.
- No Pocket Option login credentials are requested. The app does not click trade buttons or place trades.

## Build
Open the android directory in Android Studio with JDK 17 and Android SDK 35. GitHub Actions is configured to run unit tests and build app-debug.apk.
