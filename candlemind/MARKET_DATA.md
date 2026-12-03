# CANDLEMIND AI — Market Data Contract

## Source adapter
`candlemind/market-data.js` normalizes already-provided OHLCV rows. It does not fetch network data and does not imply a Pocket Option API exists.

Required metadata: symbol, timeframe, market (`REGULAR` or `OTC`), and source label. Timestamps are normalized to Unix milliseconds. Rows must be chronological, unique, OHLC-consistent and closed. Missing volume is reported, not fabricated.

## Reconciliation
Two feeds can be compared only when symbol, timeframe, market type and exact candle timestamps align. The helper does not merge conflicting sources. OTC and regular-market records must remain separate.

## Quality report
Reports row count, missing volume count and detected time gaps. A gap does not automatically repair the data; downstream evaluation should segment or reject affected windows.

## Privacy and infrastructure
No data is uploaded or persisted by this module. No cloud service, secret, API key or broker credential is required.
