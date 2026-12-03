# CANDLEMIND AI — product and engineering plan

CANDLEMIND AI is a research-focused web/PWA product. The website remains the analysis engine; a small Android companion is being scaffolded only for user-consented screen capture and a floating status surface.

## Product contract
- The user wants automatic observation of the Pocket Option chart without manually uploading screenshots.
- Visible directional trade signals are BUY and SELL only. The previous WAIT action is replaced with ANALYZING, a non-trading state used during warm-up, weak evidence, stale data or recognition uncertainty.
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
- `android-helper/` is a new Android Studio project scaffold.
- It requests explicit MediaProjection screen-capture consent and overlay permission, starts a foreground capture service, and shows a floating ANALYZING status surface.
- This is only the Phase B permission/capture scaffold. It does NOT yet recognize chart candles, extract OHLC, connect to the website, or emit live BUY/SELL.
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
1. Add on-device chart-region and price-scale calibration and candle extraction to the Android helper.
2. Connect validated screen-derived OHLC observations to the website signal engine and floating overlay.
3. Validate against representative Pocket Option chart captures and compare timestamps/prices with an independent source where appropriate.
4. Test on the target Android device, including capture consent, overlay permission, battery use, process death and recovery.
5. Keep PR draft/unmerged until review; no production Worker deployment or new paid cloud resource is authorized by this work.

## Optional OTC source adapter
The server-side adapter reads the OTCharts key only from the Cloudflare Pages secret `OTCHARTS_API_KEY`, validates supported symbols/timeframes, converts provider-documented UTC+2 candle timestamps to UTC milliseconds, excludes forming bars, validates OHLC and preserves gap metadata. The provider is independent/unofficial; compare its candles with the broker chart before relying on them. Free-tier request limits and lack of live stream mean it does not satisfy the automatic screen-observation requirement by itself.
