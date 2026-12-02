# CandlePilot AI — Android experimental companion

Native Kotlin Android companion app. The floating mini-window uses Android Picture-in-Picture (PiP), not the restricted "Display over other apps" permission.

## Implemented
- Kotlin Android application scaffold with Compose, Android SDK 35 and JDK 17.
- One compact system-managed PiP mini-window with LONG ↑ / SHORT ↓ / LOW DATA display and a one-tap SCAN control (subject to Android PiP interaction support).
- User-approved Android MediaProjection capture and foreground service.
- 1-minute and 2-minute analysis timeframe selection.
- On-device signal journal storing date/time, user-entered instrument, timeframe, indicator agreement count, pixel-derived estimated chart coordinate, user-entered USD stake, and manually confirmed CORRECT/WRONG/DRAW/PENDING outcome.
- Daily, current-week and current-month decision totals and confirmed-outcome accuracy, plus recent signal history.
- Historical performance review grouped by instrument, timeframe and direction; a group is marked mature only after at least 30 CORRECT/WRONG outcomes. This is evidence reporting, not self-training or automatic strategy mutation.
- Journal retains the newest 5,000 signals; outcome confirmation applies to the newest pending signal across dates.
- One-tap SCAN request from the PiP window; automatic periodic screen sampling continues while capture is active.
- Screen pixel parser that estimates candle-like OHLC geometry from red/green candle columns, omitting the right-most (forming) column.
- Conservative indicator engine: EMA 9/21/50, RSI 14, MACD, Bollinger Bands, ADX/DMI, Stochastic %K, support/resistance, engulfing/hammer/shooting-star patterns and breakout confirmation.
- Accepts as few as 3 sequential visible estimated candles for a LOW CONFIDENCE price-action bias, so chart zoom does not force a 30-candle wait. Full EMA/RSI/MACD/ADX and multi-factor analysis is enabled only with at least 30 sequential samples; EMA50 remains provisional before 50 samples. The small-window mode does not invent unavailable indicator values.
- Rejects malformed prices, non-positive values, duplicate timestamps and timestamp gaps.
- No automatic trade execution or credential collection.

## Important limitations — read before use
- The instrument name and USD stake are entered by the user; the app does not reliably identify the Pocket Option asset or actual executed trade. The displayed estimated price is a synthetic pixel coordinate, not a quoted USD market price or valid entry price.
- Outcomes must be manually confirmed in the journal. The app does not independently verify whether a real trade won or lost, and its journal is a signal log rather than a broker trade statement.
- Android PiP is system-managed and not a fully draggable custom overlay bubble. The SCAN tap action may vary by device/OS and must be verified on the target HONOR Android 15 phone.
- The screen parser estimates relative candle prices from pixel positions. It does NOT read the Pocket Option instrument, exact price scale, chart timeframe label, or platform OHLC feed. UI overlays, chart themes, zoom, candle spacing, colors, indicators and device layout can cause incorrect candle extraction.
- The parser assumes the selected 1m/2m timeframe matches the chart currently shown. The user must select the same timeframe in CandlePilot and Pocket Option.
- This is not a trusted exchange-price feed. It is not suitable for real-money trading. A direction displayed by the experimental pixel parser is not a verified forecast; no 70–80% accuracy is claimed.
- The visible chart may contain only a few candles when zoomed in. The parser now accepts 3+ detected candles and uses a clearly labelled LOW CONFIDENCE price-action mode below 30 samples. This is not equivalent to a fully warmed-up long-period indicator history or verified historical data.
- Pocket Option OTC prices are platform-specific. Public-market feeds must not be substituted for OTC candles. No official Pocket Option OHLC integration is included.
- Before any use beyond experimentation, test with a demo account and record at least 100 paper signals for each instrument/timeframe; compare each signal against the next completed candle and calculate accuracy, false-signal rate and coverage. The app does not perform model training: the adaptive review only summarizes confirmed historical outcomes, and needs at least 30 resolved non-draw results per instrument/timeframe/direction before displaying a mature sample. Stop if extraction is unstable.
- Android MediaProjection consent is required each capture session. Android controls PiP behavior. Screen capture may be blocked by protected app content or system policy.

## Use
1. Open CandlePilot and choose 1 minute or 2 minutes.
2. Open the same timeframe chart in Pocket Option.
3. Enter the asset label and intended stake amount, then return to CandlePilot and tap "ভাসমান উইন্ডো চালু করুন"; approve screen capture.
4. Switch to Pocket Option. The PiP pill displays a direction only when the parser detects enough candle-like columns and the indicator engine passes its filters. Otherwise it displays LOW DATA or LOW CONFIDENCE.
5. Tap SCAN in the PiP pill for an on-demand scan. Confirm each result in the journal after the next candle closes; refresh the report to see daily, weekly, monthly counts, grouped historical performance and signal history.
6. Treat all output as experimental and verify on demo only.

## Build
Open the android directory in Android Studio with JDK 17 and Android SDK 35. GitHub Actions runs unit tests and assembles app-debug.apk.


The foreground capture service uses an ongoing notification and is configured to remain active when the launcher task is dismissed. Android/OEM battery policies and MediaProjection session revocation can still stop capture; restart requires fresh user consent.


### Parser reliability work (2026-12-02)
- Candle color classification now uses hue/saturation rather than fixed RGB brightness cutoffs, so common red/green palettes with different brightness are handled more consistently.
- Horizontal sampling uses narrower bins to preserve small gaps between adjacent same-colour candles; the right-most forming candle is still excluded.
- A manual SCAN now re-evaluates the current captured frame even if that candle bucket was already analyzed. Manual rescans do not create duplicate journal records.
- These are parser robustness improvements, not a trusted OHLC feed. Pocket Option theme/zoom/layout calibration and physical HONOR Android 15 validation are still required.

- If the first captured frame is blank or not yet recognized as a chart, automatic analysis retries on subsequent frames instead of locking the whole candle minute in LOW DATA. The bucket locks only after a valid directional result; manual SCAN can still re-run it.
