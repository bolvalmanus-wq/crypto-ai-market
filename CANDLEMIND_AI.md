# CANDLEMIND AI — product and engineering plan

CANDLEMIND AI is the next research-focused web/PWA product built on top of the existing crypto-ai-market repository. The existing production application is preserved; this branch adds an isolated candle-study foundation.

## Product principle
"Study every candle; react to price, do not claim to predict with certainty."

## Initial engineering foundation
- `candlemind/study-catalog.js`: curated registry of 40+ studies, grouped by price action, candle patterns, trend, trend strength, momentum, volatility, volume, levels and multi-timeframe context. Each entry declares whether it is already calculated by the existing engine or still planned.
- `candlemind/candle-lab.js`: deterministic per-candle OHLC metrics and descriptive pattern candidates.
- `candlemind/candle-lab.test.js`: tests for candle metrics, pattern candidate detection, invalid bars and registry status.\n- `candlemind/import.js` and `import.test.js`: browser-local CSV/JSON import, ISO/Unix-seconds/Unix-milliseconds timestamp normalization and malformed-input tests.\n- `candlemind/signal.js` and `signal.test.js`: deterministic research-only BUY/SELL/WAIT score using EMA, RSI, MACD, Stochastic, Bollinger and candle candidates. The strength score is not a probability.\n- `candlemind/replay.js`: attaches each candle’s rule signal to its next-candle outcome and calculates separate chronological train/validation/test summaries.\n- `candlemind/lab.html` and `lab.js`: on-device import dashboard, data quality, current research signal, holdout metrics, indicator snapshot and JSON export.
- Existing `trader-intelligence.js` and `trading-v2.js` are reused as research foundations; no production signal behavior is changed by this branch.

## Study catalogue policy
"All studies" means a broad, curated catalogue—not enabling every indicator as an independent vote. Correlated studies (e.g. RSI and Stoch RSI) are grouped to avoid double counting. Studies that need unavailable inputs (true volume profile, exchange order flow, options flow) must remain unavailable rather than fabricating data. Registry status is explicit: available vs planned.

## Candle-by-candle record
For each candle, retain OHLCV, source, timestamp, confirmation status, body/range, upper/lower wick ratios, close location, detected pattern candidates, market structure context, indicator snapshot, data quality and eventual next-candle outcome. Do not label an unclosed candle as final.

## Data architecture
1. Market adapters provide timestamped OHLCV with source and market type (regular/OTC).
2. Screen-image ingestion is a separate, user-consented input path; image-derived values carry confidence and are not silently mixed with API bars.
3. Reconciliation checks symbol, venue, candle boundary, timezone, price precision and freshness.
4. Analysis engine calculates indicators and price-action features on confirmed candles.
5. Decision engine emits BUY/SELL/WAIT with evidence, data provenance and calibrated probability only after validation.
6. Outcome evaluator records next-candle results and produces walk-forward metrics.

## Safety and validation gates
- No guaranteed 70–80% accuracy claims. Require out-of-sample walk-forward tests, per-market/timeframe reports, adequate sample size and calibration.
- Keep OTC separate from regular FX/crypto; do not substitute a public exchange price for a broker's OTC feed.
- If API and screen values conflict, data is stale, or candle boundary is ambiguous, mark the sample invalid and do not emit a directional signal.
- No automated trade placement in this phase.
- Never store broker passwords or session cookies.

## Next milestones
1. Wire the candle lab into a read-only analysis panel.
2. Add/verify missing indicator calculations and parity tests against reference implementations.
3. Build market-source adapters and candle reconciliation.
4. Add screenshot upload analysis with explicit user selection/crop and confidence.
5. Build candle outcome lab, replay/backtest, and paper journal.
6. Add PWA release workflow after deployment target and secrets are verified.
