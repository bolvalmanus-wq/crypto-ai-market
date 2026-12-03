# CANDLEMIND AI — Local Candle Lab

Open `/candlemind/lab.html` on the deployed static site or serve the repository locally. The lab runs entirely in the browser and does not upload candle files.

## Import
- CSV headers: `timestamp,open,high,low,close,volume` (volume optional).
- JSON: an array of candle objects, or an object containing a `bars` array.
- Timestamps: ISO-8601 strings, Unix seconds, or Unix milliseconds. Numeric timestamps below 1e12 are treated as Unix seconds and normalized to milliseconds.
- Rows must be oldest-first, unique, strictly increasing, internally consistent OHLC, and represent closed candles.
- Select the correct symbol, timeframe, market class (`REGULAR`, `OTC` or `DEMO`), and source label before analysis. Never label regular-market data as OTC.
- Use **Demo Data** to test the dashboard without uploading a file. Demo candles are synthetic and are explicitly marked `DEMO`; they are not market data and must never be used for trading.
- Download the JSON template button to see the required input shape. Replace its example bars with actual exported candles before analysis.

## Results
The lab reports data quality, UP/DOWN/FLAT next-candle labels, historical pattern sample statistics, a research-only BUY/SELL/WAIT rule score, chronological train/validation/test hit-rate summaries, and the latest supported indicator values. It can export the replay result as JSON.

The replay uses current-and-prior candle features and reads the next candle only for outcome labeling. Pattern and rule-signal hit rates are descriptive sample statistics, not calibrated probabilities, live forecasts, or guarantees. The current signal strength score is not a win probability. Small samples and regime changes can make rates misleading. Use chronological out-of-sample evaluation before considering any model deployment.

## Scope and limitations
- No external market API is called.
- No Pocket Option session, credentials, DOM, or screen is accessed.
- OTC is a user-selected provenance label, not verification that the file came from Pocket Option.
- No trades are placed and no broker integration is included.
- This is a local research/import dashboard, not yet a live signal product.
