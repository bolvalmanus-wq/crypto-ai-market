# CandlePilot AI — Android prototype

Native Kotlin Android companion app for one floating signal pill over a trading app. Android 15 (SDK 35) is the initial target.

## Implemented
- Kotlin Android application scaffold with Compose.
- One floating overlay pill (not separate UP and DOWN controls).
- User-approved Android MediaProjection capture consent and foreground service.
- Conservative indicator engine accepting validated OHLC candles.
- EMA 9/21/50, RSI 14, MACD histogram, Bollinger Bands and previous-candle breakout checks.
- Engine rejects malformed prices, non-positive values, duplicate timestamps and candle-time gaps.
- Unit tests cover insufficient history and invalid/gapped OHLC input.
- Default output remains WAIT until a trusted candle feed/parser is connected.

## Critical integration work still required
- The current capture service receives screen frames but deliberately does not parse chart pixels into OHLC.
- No Pocket Option API/feed integration exists in this branch.
- OTC prices are platform-specific; a public-market feed must not be substituted for Pocket Option OTC candles.
- Therefore the floating pill cannot yet issue verified live UP/DOWN signals. It must remain WAIT until a lawful, stable source of exact instrument/timeframe candle data is integrated.
- The current indicator rules are experimental, not a trained or validated forecasting model. No 70–80% accuracy is claimed.
- Historical out-of-sample tests and at least 100 demo/paper signals per instrument/timeframe are required before considering directional signals fit for use.

## Build
Open the android directory in Android Studio with JDK 17 and Android SDK 35. The GitHub Actions workflow runs unit tests and builds app-debug.apk. A Gradle wrapper is not included in this scaffold.

## Permissions
- Android "Display over other apps" for the floating pill.
- Android system MediaProjection consent for screen capture.
- Android displays a persistent foreground-service notification during capture.

No Pocket Option login credentials are requested. The app does not click trade buttons or place trades.
