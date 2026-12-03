# CANDLEMIND AI — Frontend and API contract

All routes are same-origin Cloudflare Pages Functions. The Candle Lab imports and analyzes CSV/JSON in the browser; imported candle files are not posted to the server.

## Routes

### `GET /api/candlemind/health`
Returns `candlemind-health-v1`, current service status and static capability flags. It does not expose secrets or claim that a broker connection exists.

### `GET /api/candlemind/otc?symbol=EURUSD_otc&tf=60&limit=300`
Optional read-only market-data adapter. Supported timeframe seconds: 60, 300, 900, 1800, 3600, 14400. Symbol must be a Pocket Option-style OTC instrument id ending in `_otc`. Limit: 2–1500. Requires the Cloudflare Pages secret `OTCHARTS_API_KEY`. Returns only closed, OHLC-validated bars and provider gap metadata. The provider is independent and unofficial; reconcile the returned candles against the broker chart before research use.

### `POST /api/candlemind/helper`
HTTPS bridge for the native Android companion. Requires `Content-Type: application/json`, a payload no larger than 48 KB, and a fresh `capturedAt` timestamp (maximum age 5 seconds).

OCR-only payloads always return WAIT. A directional research result is considered only when all gates pass:
- `kind: "calibrated_ohlc"` and `chartCalibrated: true`
- 35–100 chronologically consecutive M1 bars, each exactly 60 seconds apart
- valid positive OHLC values and non-negative volume
- chart confidence at least 0.80
- 20–30 seconds remaining in the current M1 candle
- the final bar timestamp aligns with the expected forming candle within 5 seconds

A response may be `BUY`, `SELL`, or `WAIT`. BUY/SELL means a rule-based research signal only, not a trade instruction or calibrated probability. Invalid, stale, uncalibrated, weak or mismatched data returns WAIT. The endpoint never places orders.

## Security and operations
- Never put OTCharts keys, broker passwords, cookies or session tokens in frontend code, Git or this chat.
- Set `OTCHARTS_API_KEY` as a Cloudflare Pages Secret for the intended environment and redeploy after adding it.
- No broker login, order placement, credential collection or Accessibility-based trade clicking is implemented.
- Browser candle-file analysis is local-only; only the optional OTC request and Android structured OHLC bridge use the backend.
- Health status confirms that the API route responds; it does not verify OTCharts entitlement, Pocket Option chart parity, device capture quality or signal performance.
