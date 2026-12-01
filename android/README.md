# CandlePilot AI — Android prototype

Native Kotlin Android project for one floating signal pill over a trading app. Android 15 is the initial target.

## Implemented in this milestone
- Android project scaffold (Kotlin, Compose, SDK 35).
- One floating overlay pill; it is not separate UP and DOWN buttons.
- User-approved Android MediaProjection screen-capture setup.
- A deterministic indicator engine that accepts validated OHLC candles.
- Safe default: WAIT until a trustworthy candle feed or chart parser is connected.

## Not implemented yet
This commit does not extract accurate OHLC values from Pocket Option screenshots, connect to a Pocket Option API, or generate live UP/DOWN signals. Pixels alone are not reliable OHLC data. The next milestone is to validate an allowed data source or robust on-device chart parser, then run historical and demo forward tests before enabling directional output.

No login credentials or trading keys are requested. The app does not place trades.

## Build
Open the android directory in Android Studio with JDK 17 and Android SDK 35, then build the app debug variant. A Gradle wrapper is not included in this initial scaffold.

## Permissions
- Display over other apps, for the single floating signal pill.
- Screen capture through Android's system MediaProjection consent dialog.
Android shows a persistent foreground-service notification while capture is active.

## Experimental signal policy
The engine requires at least 60 validated candles. It emits UP or DOWN only when EMA trend, RSI, MACD momentum, and a candle breakout all agree; otherwise it emits WAIT. This is not a measured 70–80% accuracy claim. Accuracy must be measured per instrument and timeframe with out-of-sample tests and at least 100 paper/demo signals.
