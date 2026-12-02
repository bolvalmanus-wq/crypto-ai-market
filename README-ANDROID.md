# Pocket Option Helper — Android screenshot-analysis prototype

## Included
- Native Android dashboard, MediaProjection screen capture and floating analysis button.
- Internet-based Vision AI screenshot analysis through the Cloudflare Worker.
- Manual Normal/OTC selector and CALL / PUT / WAIT output.
- Manual result journal; no automatic trading.

## OTC handling and strict screenshot validation
The AI analyzes the broker-rendered Pocket Option screenshot itself; it does not substitute BTC/SOL exchange prices or claim access to a private broker feed. Before allowing CALL/PUT, the server now requires the screenshot to visibly confirm:
- the selected instrument and market (OTC label must be visible in OTC mode);
- a 1-minute chart timeframe;
- a 1-minute trade expiry;
- a clear chart with at least 12 distinguishable candles.

If any check is missing, unclear, inconsistent or not returned by the vision model, the server forces WAIT. This is a fail-safe visual gate, not a way to obtain hidden OTC OHLC data. The broker's proprietary OTC feed is not independently accessible through this app.

## Remaining limits
- Screenshot-based candle interpretation is approximate; exact OHLC, RSI and EMA values are not reconstructed from pixels.
- The one-minute expiry outcome is not automatically read from Pocket Option; the user still records win/loss manually.
- The Worker must be deployed with the OPENAI_API_KEY secret. Repository code and CI cannot verify that secret or the user's live Worker deployment.
- A successful build/test does not prove device-level capture, network/API operation or trading accuracy. Validate on a demo account only.
