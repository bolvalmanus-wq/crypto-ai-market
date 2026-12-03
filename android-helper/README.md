# CANDLEMIND AI Android Connection Helper

Native Android companion for CANDLEMIND AI. It provides user-approved MediaProjection capture and a floating status overlay; it does not automate trades or access Pocket Option credentials/session data.

## Target handset
- Pocket Option Android app
- Honor BRC-NX1, 8 GB RAM
- Android 15 / MagicOS 9 (reported by user)
- compile/target SDK 35; min SDK 26

Honor/MagicOS battery management may constrain background operation. User may need to allow overlay, capture consent, notification visibility and background operation in device settings. Settings vary by MagicOS build.

## Implemented prototype
- Permission-gated MediaProjection screen capture in a foreground service.
- ML Kit on-device Latin text recognition dependency.
- Heuristic OCR parser for visible minute timer formats (MM:SS/seconds); OCR updates are sent as app-scoped broadcasts.
- Draggable floating overlay displays recognized timer when parser returns a plausible value, otherwise TIMER NOT READ; status remains ANALYZING.
- Tap overlay to reopen helper controls; stop control ends capture and overlay.
- The capture code throttles OCR to roughly once per 900 ms and closes acquired frames.
- Overlay only consumes this app's explicit package-scoped broadcasts.

## Not yet implemented / release blocker
- Pocket Option chart-specific region calibration, candle color/pixel interpretation, price scale calibration, OHLC reconstruction and validation.
- Reliable timer detection accuracy on this Honor handset and Pocket Option chart theme/zoom.
- Structured candle feed adapter into the web research engine, synchronized candle close and T-30/T-20 trigger.
- Actual validated BUY/SELL output. This helper currently does NOT produce trade-direction signals.
- Gradle build, APK signing, handset install and real-device QA. Gradle wrapper is not checked in.

Timer OCR is a prototype heuristic: visible MM:SS text could be mistaken for another clock in the UI. Do not treat it as a dependable candle timer until the chart region is calibrated and the handset test confirms it.

## Build
Open this directory in Android Studio (Giraffe or newer), install Android SDK 35 and sync Gradle. Project not yet compiled on the target device.

## Permissions & safety
- MediaProjection user consent required; OS may revoke it.
- SYSTEM_ALERT_WINDOW overlay permission required.
- Foreground service mediaProjection type and notification used.
- No broker login, cookies, credentials, Accessibility-based broker action, or trade-click automation.
- If source data is unreadable/stale or not calibrated, keep ANALYZING / DATA ERROR; never force a direction.

## Remaining milestones
1. Add explicit on-screen chart region calibration and timer ROI.
2. Implement candle contour/color tracking with confidence, timestamps and stale-frame guards.
3. Build/validate OHLC extraction against broker-observed candle values.
4. Integrate with research engine via typed local bridge and trigger analysis near T-30..T-20 only when timer quality is confirmed.
5. Produce APK, compile, install and test on Honor BRC-NX1/MagicOS 9 with the exact app version, chart symbol, theme and zoom.
