# CANDLEMIND AI Android Helper

Native Android companion for CANDLEMIND AI. It provides user-approved MediaProjection capture, on-device timer OCR, experimental pixel-based candle extraction after manual chart calibration, an HTTPS bridge, and a floating status overlay. It does not automate trades or access Pocket Option credentials/session data.

## Target handset
- Pocket Option Android app
- Honor BRC-NX1, 8 GB RAM
- Android 15 / MagicOS 9 (reported by user)
- compile/target SDK 35; min SDK 26

Honor/MagicOS battery management may constrain background operation. Overlay permission, MediaProjection consent, notification visibility and background/battery settings require real-device verification.

## Implemented
- Permission-gated MediaProjection screen capture in a foreground service.
- ML Kit on-device timer OCR.
- In-app calibration for chart plot rectangle (normalized screen coordinates) and top/bottom price anchors.
- Experimental green-up/red-down pixel segmentation to estimate up to 80 visible 1-minute OHLC candles.
- Sends calibrated OHLC payloads only when at least 35 candles are detected, timer OCR reads T-30..T-20, and pixel-detection yield is at least 80%.
- HTTPS POST to `/api/candlemind/helper`; server validates freshness, calibration flag, detector yield, OHLC bounds, chronological 60-second spacing and candle count.
- OCR-only, stale, uncalibrated or low-quality frames return WAIT.
- Floating overlay reports timer, detected bar count, extraction yield, connection and decision.
- No broker login, cookies, credentials, Accessibility-based broker action, or trade-click automation.

## Calibration
1. In Pocket Option, manually select the intended asset/market and set the chart timeframe to 1 minute (M1). Keep that chart visible while capture is running.
2. Open the Helper and enter the deployed HTTPS web-app root URL (not the API path).
3. Set chart left/top/right/bottom as fractions of the full screen (0.0–1.0), tightly around the candle plot area. Exclude menus, price labels and other overlays.
4. Enter the price at the top and bottom edges of that plot area. The top price must be greater than the bottom price.
5. Save, grant overlay permission, then approve Android screen capture.
6. The parser assumes green bullish candles and red bearish candles. If the broker theme differs, it should remain WAIT rather than be treated as calibrated.
7. Confirm the overlay reports at least 35 bars and stable extraction before interpreting any research signal.

## Important limitations / release blockers
- Pixel-derived OHLC is experimental and has not been validated against Pocket Option's exact chart rendering, zoom, colors, anti-aliasing, grid lines, or device scaling.
- The displayed extraction yield is the fraction of detected color spans that pass geometry checks; it is NOT a statistical accuracy or win probability.
- Timer/OCR diagnostics are throttled separately from calibrated OHLC requests so an OCR-only request cannot consume the directional-analysis rate limit.
- The overlay retains a confirmed result only within the same valid T-30..T-20 window and clears it when timer or chart-quality gates fail.
- No real-device test has been performed on Honor BRC-NX1 / MagicOS 9. Background restrictions, capture latency, OCR timer accuracy and calibration must be checked on the handset.
- The Pages Function must be deployed to the configured HTTPS site. The branch code alone does not deploy production.
- Rule strength is a research heuristic, not a calibrated probability or guaranteed profitable signal. No out-of-sample performance guarantee exists.

## Safety
If the source frame is stale, chart calibration is missing, candle extraction is weak, or OHLC checks fail, the server must return WAIT. Do not treat a research signal as a guaranteed trading instruction. The app does not place trades.
