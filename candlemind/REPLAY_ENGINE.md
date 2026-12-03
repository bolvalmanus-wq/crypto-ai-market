# CANDLEMIND AI — Historical Replay & Learning Dataset

## Purpose
Replay timestamp-ordered OHLCV candles, extract causal per-candle features, label the next candle outcome, and report descriptive pattern statistics.

## No-lookahead contract
- Features for candle index i are calculated from the history ending at i.
- Candle i+1 is read only for outcome labeling.
- Unclosed candles should be excluded by the upstream data adapter.
- Regular and OTC feeds must be replayed and reported separately; the result carries source, market and timeframe metadata.
- A hit rate is not a calibrated probability and does not guarantee future performance.

## Modules
- `candlemind/replay.js`: chronological replay, next-candle labels, flat-move threshold, pattern-level descriptive statistics and chronological dataset splitting.
- `candlemind/replay.test.js`: deterministic tests including future-data invariance and split-order preservation.
- `maxBars` defaults to 2,000 to bound the initial replay workload.

## Outcome labels
The next candle is UP or DOWN by its open-to-close body. It is FLAT when the absolute body is no greater than the larger of `minMoveAbs` and the decision candle's ATR multiplied by `flatAtrFraction` (default 0.05). The threshold is based on information available at decision time.

## Chronological partitions
The optional split creates ordered train, validation and test segments (defaults 70% / 15% / 15%). No shuffling is performed. This is a dataset partition helper, not model training; overlapping feature windows and temporal embargoes should be considered before production research.

## Current limitations
This is an offline evaluation foundation, not a trained machine-learning model. It does not fetch market data, persist a journal, connect to a broker, or produce BUY/SELL instructions. Before model training, add source-aware datasets, walk-forward evaluation, fees/payout assumptions, and calibration reports.
