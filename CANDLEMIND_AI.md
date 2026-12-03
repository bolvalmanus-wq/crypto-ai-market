# CANDLEMIND AI — product and engineering plan

CANDLEMIND AI is a research-focused web/PWA product. The website remains the analysis engine; the Android companion now includes user-consented screen capture, on-device timer OCR, experimental pixel-based M1 OHLC estimation, an HTTPS analysis bridge and a floating status surface. The chart parser and signal path remain unvalidated on the target handset.

## Product contract
- The user wants automatic observation of the Pocket Option chart without manually uploading screenshots.
- Visible directional trade signals are BUY and SELL only. WAIT is the overlay's safe non-directional label; the API status is ANALYZING during warm-up, weak evidence, stale data or recognition uncertainty.
- Never force BUY or SELL when inputs are incomplete or unreliable.
- No guaranteed 70–80% accuracy claim. The current score is rule-based research, not a trained or calibrated AI probability.

## Web analysis foundation
- `candlemind/study-catalog.js`: curated registry of 40+ studies, with explicit available/planned status.
- `candlemind/candle-lab.js`: OHLC metrics and descriptive candlestick-pattern candidates.
- `candlemind/indicators.js`: SMA, EMA, WMA, RSI, ATR, MACD, Stochastic and Bollinger calculations.
- `candlemind/signal.js`: research-only BUY/SELL/ANALYZING output using EMA, RSI, MACD, Stochastic, Bollinger and candle candidates. Strength score is not a probability.
- `candlemind/replay.js`: chronological next-candle outcome evaluation; only BUY/SELL are counted as directional signals.
- `candlemind/lab.html` and `lab.js`: local CSV/JSON import, demo data, OTC batch import, indicator snapshot, replay and JSON export.
- `functions/api/candlemind/otc.js`: optional read-only OTCharts adapter; requires server-side Cloudflare secret `OTCHARTS_API_KEY`, is not an official Pocket Option API, and is not a live stream.

## Android connection helper
- `android-helper/` is a native Android Studio companion with explicit MediaProjection consent, overlay permission, foreground capture, ML Kit timer OCR and a draggable floating status surface.
- The user must manually select a 1-minute Pocket Option chart, choose the asset/market, configure the chart plot rectangle and top/bottom price anchors in-app, and zoom until at least 35 candles are visible. The experimental parser segments green-up/red-down pixels, estimates up to 80 visible M1 OHLC candles and submits structured data over HTTPS.
- The endpoint only returns BUY/SELL when the latest frame passes freshness, timer, candle count, OHLC, sequence and chart-confidence checks; otherwise it returns WAIT.
- The overlay retains a server-confirmed direction only while the same T-30..T-20 and chart-quality gates remain valid; it clears the direction outside that window.
- The helper does not yet identify the symbol or OTC/regular market automatically; the user must keep the intended asset and M1 chart selected. Pixel-derived OHLC, countdown OCR, endpoint deployment and the live signal path have not been validated on the Honor BRC-NX1 / MagicOS 9.
- `candlemind/CONNECTION_HELPER.md` documents the structured candle bridge, validation gates, lifecycle and phased delivery.
- Raw screenshots should remain on-device by default; the intended website bridge sends validated structured candle observations, not image uploads.
- Never access broker credentials/cookies, automate clicks on trade controls, or place trades.

## Data and validation principles
- Keep OTC separate from regular FX/crypto and DEMO. Do not substitute public exchange data for Pocket Option OTC.
- Screen-derived candles must include source, timestamp, forming/closed state, chart scale and recognition confidence.
- Reject stale, ambiguous, uncalibrated or low-confidence screen observations; show ANALYZING or DATA ERROR instead of inventing a direction.
- No live signal rollout until chart extraction is validated against manually labelled Pocket Option chart frames for the user's chart theme, zoom, symbol, timeframe and market.
- Validate latency from screen capture through signal display and measure directional performance on chronological holdout data.
- No broker login, passwords, SSIDs, session cookies or automated order placement.

## Current release gates
1. Deploy the Pages Function to a preview environment and configure the helper with its HTTPS root URL; no production deployment is authorized.
2. Validate the experimental parser against representative Pocket Option charts and manually labelled candles for the actual theme, zoom, symbol and device scale.
3. Validate countdown OCR, current-candle timestamps, end-to-end response latency and signal persistence.
4. Test on the Honor BRC-NX1 / Android 15 / MagicOS 9, including capture consent, overlay permission, battery use, process death and recovery.
5. Run chronological paper-trading holdout validation before considering any live use.
6. Keep PR draft/unmerged; no production deployment or paid cloud resource is authorized by this work.

## Optional OTC source adapter
The server-side adapter reads the OTCharts key only from the Cloudflare Pages secret `OTCHARTS_API_KEY`, validates supported symbols/timeframes, converts provider-documented UTC+2 candle timestamps to UTC milliseconds, excludes forming bars, validates OHLC and preserves gap metadata. The provider is independent/unofficial; compare its candles with the broker chart before relying on them. Free-tier request limits and lack of live stream mean it does not satisfy the automatic screen-observation requirement by itself.
