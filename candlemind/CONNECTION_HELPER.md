# CANDLEMIND AI Connection Helper — implementation plan

## Goal
Keep the existing Candle Lab website as the analysis product. A small, one-time-installed Android companion is only a bridge to the Pocket Option screen and the floating signal surface; it must not become a second trading application.

## Intended runtime
1. The user opens the helper and explicitly grants Android screen-capture consent and overlay permission.
2. A foreground capture session observes the selected Pocket Option chart while the user keeps the broker app visible.
3. On-device vision extracts candle geometry and chart-axis/time information. It must attach confidence, screen bounds, symbol, timeframe, capture timestamp and candle-closed/forming status.
4. Only validated OHLC-like observations are sent to the Candle Lab analysis layer. Raw screenshots should remain on-device by default.
5. The website's existing indicator and signal modules compute the directional bias. The floating view displays BUY or SELL only when the data and signal pass validation.
6. If chart recognition is uncertain, stale, blocked, or missing, show ANALYZING or DATA ERROR. Never manufacture a direction.

## Important Android constraints
- This is not achievable as a pure PWA overlay over another app. Android requires a native companion for MediaProjection and the special overlay permission.
- MediaProjection requires a user-consented capture session. On recent Android versions the session is foreground-service based and may need to be re-authorized after stopping or process death.
- The overlay permission is separately granted in Android Settings.
- Android can stop background work, and some secure/protected screens may not be capturable. Reliability and battery use must be tested on the target phone.
- Do not use Accessibility to scrape broker credentials, click trade controls, or place orders.
- No broker login, passwords, session cookies, SSIDs, or automated order placement.

## Data bridge contract (version 1)
The helper should send structured candle observations, not a stream of screenshots:
- schema: `candlemind-screen-candle-v1`
- symbol, timeframe, market, source = `pocket-option-screen`
- capturedAt, candleTimestamp, candleState = `FORMING | CLOSED`
- open, high, low, close
- recognitionConfidence (0..1)
- chartRegion and priceScale metadata
- device/session identifier is ephemeral and non-identifying

Reject the observation if values violate OHLC bounds, timestamps go backwards, the chart region changes unexpectedly, the price scale cannot be calibrated, or confidence is below the validated threshold. Screen-derived data must remain distinct from the independent OTCharts OTC feed.

## Delivery phases
- Phase A (current): make the web signal contract directional-only (BUY/SELL); replace the old WAIT action with a non-trading ANALYZING state; add tests and document the Android bridge.
- Phase B: implemented Android Studio companion with foreground MediaProjection consent, overlay permission flow, timer OCR and lifecycle handling.
- Phase C: experimental on-device chart-region calibration and pixel-derived M1 OHLC extraction are implemented; manual-label validation against the target Pocket Option app/version remains open.
- Phase D: HTTPS structured OHLC bridge, server validation and floating signal display are implemented in code; Pages deployment, end-to-end live latency and stale-data verification remain open.
- Phase E: target-device testing, battery/thermal tests, permission recovery and chronological paper-trading validation remain open.

## Release gates
No live signal rollout until chart extraction is validated on representative Pocket Option charts for the user's symbols, themes, zoom levels, timeframes and OTC/regular markets. A 70–80% hit rate is not promised; it must be measured on a separate chronological holdout set. The overlay is advisory only.
