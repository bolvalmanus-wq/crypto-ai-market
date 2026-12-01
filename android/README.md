# CandlePilot AI — Android experimental companion

Native Kotlin Android companion app. The floating mini-window uses Android Picture-in-Picture (PiP), not the restricted "Display over other apps" permission.

## Implemented
- Kotlin Android application scaffold with Compose, Android SDK 35 and JDK 17.
- One system-managed PiP mini-window with UP ↑ / DOWN ↓ / WAIT display.
- User-approved Android MediaProjection capture and foreground service.
- 1-minute and 2-minute analysis timeframe selection.
- Screen pixel parser that estimates candle-like OHLC geometry from red/green candle columns, omitting the right-most (forming) column.
- Conservative indicator engine: EMA 9/21/50, RSI 14, MACD, Bollinger Bands, ADX/DMI, ATR volatility guard, Stochastic %K, support/resistance, engulfing/hammer/shooting-star patterns and breakout confirmation.
- Requires at least 80 sequential estimated candles and multi-factor confluence; otherwise WAIT.
- Rejects malformed prices, non-positive values, duplicate timestamps and timestamp gaps.
- No automatic trade execution or credential collection.

## Important limitations — read before use
- The screen parser estimates relative candle prices from pixel positions. It does NOT read the Pocket Option instrument, exact price scale, chart timeframe label, or platform OHLC feed. UI overlays, chart themes, zoom, candle spacing, colors, indicators and device layout can cause incorrect candle extraction.
- The parser assumes the selected 1m/2m timeframe matches the chart currently shown. The user must select the same timeframe in CandlePilot and Pocket Option.
- This is not a trusted exchange-price feed. It is not suitable for real-money trading. A direction displayed by the experimental pixel parser is not a verified forecast; no 70–80% accuracy is claimed.
- The visible chart usually contains far fewer than 4,000 candles. The engine now uses 80 sequential estimated candles to make on-screen analysis technically possible; this does not equal 4,000 candles of verified historical data.
- Pocket Option OTC prices are platform-specific. Public-market feeds must not be substituted for OTC candles. No official Pocket Option OHLC integration is included.
- Before any real use, test with a demo account and record at least 100 paper signals for each instrument/timeframe; compare each signal against the next completed candle and calculate accuracy, false-signal rate and coverage. Stop if extraction is unstable.
- Android MediaProjection consent is required each capture session. Android controls PiP behavior. Screen capture may be blocked by protected app content or system policy.

## Use
1. Open CandlePilot and choose 1 minute or 2 minutes.
2. Open the same timeframe chart in Pocket Option.
3. Return to CandlePilot and tap "ভাসমান উইন্ডো চালু করুন"; approve screen capture.
4. Switch to Pocket Option. The PiP pill displays a direction only when the parser detects enough candle-like columns and the indicator engine passes its filters. Otherwise it displays WAIT.
5. Treat all output as experimental and verify on demo only.

## Build
Open the android directory in Android Studio with JDK 17 and Android SDK 35. GitHub Actions runs unit tests and assembles app-debug.apk.
