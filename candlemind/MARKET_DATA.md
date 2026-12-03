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


## Optional third-party OTC adapter
The Cloudflare Pages Function at `functions/api/candlemind/otc.js` reads Pocket Option OTC candles from OTCharts when the Pages secret `OTCHARTS_API_KEY` is configured. This is an independent, unofficial feed, not a Pocket Option-supported API. It maps documented UTC+2 candle times to UTC milliseconds, excludes unclosed bars, validates OHLC bounds and returns provider gap metadata. The key is server-side only.

No live stream is implemented in this phase. The free provider tier has limited requests and no stream; do not poll candle history on a timer. See `LOCAL_LAB.md` for setup and limitations.
