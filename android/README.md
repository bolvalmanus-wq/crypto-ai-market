# CandlePilot AI — Android experimental companion

Native Kotlin Android companion app. The new primary floating control is a draggable AccessibilityService overlay bubble. Android PiP remains available as a fallback. The bubble uses Android's TYPE_ACCESSIBILITY_OVERLAY window type, so it does not depend on the often-disabled "Display over other apps" toggle.

## New floating-bubble architecture
- A dedicated user-enabled Android AccessibilityService draws a compact draggable "CP • SCAN" pill above other apps.
- The bubble can be dragged vertically and horizontally and updates to NO DATA, LONG, SHORT, or LOW CONFIDENCE using the existing capture service's latest analysis state.
- Tapping the bubble sends a one-shot SCAN request to the capture/analysis service.
- The accessibility service is deliberately limited: it does not retrieve accessibility window contents, inspect Pocket Option UI nodes, click broker controls, or place trades. It only renders CandlePilot's own floating control.
- The user must explicitly enable "CandlePilot Floating Button" in Android Settings → Accessibility → Installed apps / Downloaded apps. Android/OEM wording varies. Disabling the service removes the bubble.
- MediaProjection screen-capture consent is still required separately each capture session. Accessibility permission does not grant screen capture.

## Existing analysis and journal
- Kotlin Android application scaffold with Compose, Android SDK 35 and JDK 17.
- User-approved Android MediaProjection capture and foreground service.
- 1-minute and 2-minute analysis timeframe selection.
- On-device signal journal storing date/time, user-entered instrument, timeframe, indicator agreement count, pixel-derived estimated chart coordinate, user-entered USD stake, and manually confirmed CORRECT/WRONG/DRAW/PENDING outcome.
- Daily, current-week and current-month decision totals and confirmed-outcome accuracy, plus recent signal history.
- Historical performance review grouped by instrument, timeframe and direction; a group is marked mature only after at least 30 CORRECT/WRONG outcomes. This is evidence reporting, not self-training or automatic strategy mutation.
- Journal retains the newest 5,000 signals; outcome confirmation applies to the newest pending signal across dates.
- Automatic periodic screen sampling plus manual SCAN request from the floating control.
- Screen pixel parser that estimates candle-like OHLC geometry from red/green candle columns, omitting the right-most (forming) column.
- Conservative indicator engine: EMA 9/21/50, RSI 14, MACD, Bollinger Bands, ADX/DMI, Stochastic %K, support/resistance, engulfing/hammer/shooting-star patterns and breakout confirmation.
- Accepts as few as 3 sequential visible estimated candles for a LOW CONFIDENCE price-action bias. Full EMA/RSI/MACD/ADX and multi-factor analysis is enabled only with at least 30 sequential samples; EMA50 remains provisional before 50 samples.
- Rejects malformed prices, non-positive values, duplicate timestamps and timestamp gaps.
- No automatic trade execution or credential collection.

## Important limitations — read before use
- The instrument name and USD stake are entered by the user; the app does not reliably identify the Pocket Option asset or actual executed trade. The displayed estimated price is a synthetic pixel coordinate, not a quoted USD market price or valid entry price.
- Outcomes must be manually confirmed in the journal. The app does not independently verify whether a real trade won or lost, and its journal is a signal log rather than a broker trade statement.
- The accessibility bubble is a system overlay and can be disabled by the user or OEM policy. Android accessibility settings must be enabled manually; the app cannot grant this permission silently.
- The screen parser estimates relative candle prices from pixel positions. It does NOT read the Pocket Option instrument, exact price scale, chart timeframe label, or platform OHLC feed. UI overlays, chart themes, zoom, candle spacing, colors, indicators and device layout can cause incorrect candle extraction.
- The parser assumes the selected 1m/2m timeframe matches the chart currently shown. The user must select the same timeframe in CandlePilot and Pocket Option.
- This is not a trusted exchange-price feed. It is not suitable for real-money trading. A direction displayed by the experimental pixel parser is not a verified forecast; no 70–80% accuracy is claimed.
- Pocket Option OTC prices are platform-specific. Public-market feeds must not be substituted for OTC candles. No official Pocket Option OHLC integration is included.
- Before any use beyond experimentation, test with a demo account and record at least 100 paper signals for each instrument/timeframe; compare each signal against the next completed candle and calculate accuracy, false-signal rate and coverage. The app does not perform model training: the adaptive review only summarizes confirmed historical outcomes, and needs at least 30 resolved non-draw results per instrument/timeframe/direction before displaying a mature sample. Stop if extraction is unstable.
- Android MediaProjection consent is required each capture session. Screen capture may be blocked by protected app content or system policy.

## Use
1. Open CandlePilot and choose 1 minute or 2 minutes.
2. Open Android Settings → Accessibility → Installed/Downloaded apps, select "CandlePilot Floating Button", and enable it. The draggable CP bubble should appear.
3. Return to CandlePilot and tap "ভাসমান উইন্ডো চালু করুন"; approve Android's screen-capture consent.
4. Switch to Pocket Option. The floating bubble shows the current status. Tap it for a manual SCAN; automatic sampling continues while capture is active.
5. Confirm each result in the journal after the next candle closes; refresh the report to see daily, weekly, monthly counts and historical performance.
6. Treat all output as experimental and verify on demo only.

## Build
Open the android directory in Android Studio with JDK 17 and Android SDK 35. GitHub Actions runs unit tests and assembles app-debug.apk.
