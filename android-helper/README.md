# CANDLEMIND AI Android Connection Helper

Native Android companion for CANDLEMIND AI. It provides user-approved MediaProjection capture, timer OCR, an HTTPS bridge to the web app, and a floating status overlay. It does not automate trades or access Pocket Option credentials/session data.

## Target handset
- Pocket Option Android app
- Honor BRC-NX1, 8 GB RAM
- Android 15 / MagicOS 9 (reported by user)
- compile/target SDK 35; min SDK 26

Honor/MagicOS battery management may constrain background operation. User may need to allow overlay, capture consent, notification visibility and background operation in device settings.

## Implemented
- Permission-gated MediaProjection screen capture in a foreground service.
- ML Kit on-device Latin text recognition and heuristic MM:SS timer OCR.
- Configurable HTTPS web-app base URL saved in app preferences.
- Every 5 seconds at most, sends OCR/timer diagnostics to `POST /api/candlemind/helper`.
- Floating overlay reports web connected/disconnected and server decision.
- Server explicitly returns WAIT for OCR-only input; timer text cannot produce BUY/SELL.
- Structured OHLC requests are accepted only after freshness, timestamp, 60-second timeframe, calibration flag, candle count and T-30..T-20 checks.
- No broker login, cookies, credentials, Accessibility-based broker action, or trade-click automation.

## Important limitations / release blockers
- Pocket Option chart-specific region calibration, candle pixel/color interpretation, price-scale calibration and OHLC reconstruction are NOT implemented.
- The Android app currently sends OCR diagnostics only, not validated OHLC candles. Therefore the expected response is WAIT even when web connectivity works.
- The web endpoint's rule score is a research heuristic, not a calibrated probability or guaranteed profitable signal.
- The Pages site must deploy this branch and the Android app must be configured with that exact HTTPS site URL.
- Real-device testing on Honor BRC-NX1 / MagicOS 9 is still required; battery/background policies and screen capture consent must be verified.

## Setup
1. Deploy the CANDLEMIND web app branch with the `functions/api/candlemind/helper.js` endpoint.
2. Install the Android APK and grant overlay and screen-capture permissions.
3. Enter the deployed HTTPS web-app root URL (without an API path) in the Helper and save it.
4. Start capture. The overlay should show WEB CONNECTED and WAIT when the server receives OCR-only data.

## Safety
If the source frame is stale, uncalibrated or lacks OHLC candles, the server must return WAIT. Do not treat timer OCR or rule strength as a win probability or guaranteed trading instruction.
