# Pocket Option Helper — Android screenshot-analysis prototype

## Included in this branch
- Native Android dashboard with screen-capture permission flow.
- Floating overlay and MediaProjection screenshot capture.
- Internet-based Vision AI request to the Cloudflare Worker when the user taps the floating analysis button.
- Manual Normal/OTC selector; the app does not infer the market type.
- CALL / PUT / WAIT output with the model's qualitative confidence and written visual evidence.
- Manual win/loss journal.
- No automatic trading.

## Important limitations — read before using
- The Android app's Vision AI analyzes a chart screenshot. It does **not** receive Pocket Option's private OHLC feed and does not reliably recover exact candle prices from pixels.
- The one-minute label is an instruction for the user to select a one-minute chart/expiry in Pocket Option. The app does not yet automatically verify the broker's one-minute expiry result.
- RSI, EMA, candle counts and win-rate statistics are not presented as measured values by the screenshot model.
- OTC mode only labels the screenshot as OTC; it does not connect to an independently verified OTC price feed. Broker-generated OTC prices may not match public exchange data.
- The separate BTC/SOL exchange market-data engine supports one-minute exchange candles, but that is not Pocket Option broker data and is not an OTC substitute.
- The Cloudflare Worker must be deployed with the `OPENAI_API_KEY` secret for the Vision AI request to work. A successful Android build does not verify that server connection.
- CALL/PUT are experimental chart interpretations, not calibrated win probabilities or guarantees. Remain in WAIT when the screenshot is unclear or the service is unavailable.

## Build
Pushes to this branch or manual workflow dispatch run **Build Android APK**. A successful CI build verifies compilation only.

## Device and service validation still required
Overlay placement, Android 15 permission behavior, capture frame quality, memory use, Worker deployment, API connectivity and the AI response must be verified before practical use. Do not trade real money based on this prototype.
