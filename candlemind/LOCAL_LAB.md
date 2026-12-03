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


## Read-only Pocket Option OTC feed (optional)
- The Candle Lab has an optional same-origin endpoint at `/api/candlemind/otc`. It reads only candles from the independent OTCharts service; Pocket Option does not publish an official developer API.
- Create an OTCharts key yourself and add it to the Cloudflare Pages project as a **secret** named `OTCHARTS_API_KEY` for Preview (and Production only if separately approved). Never paste the key into GitHub, source code, this chat, or browser storage. Redeploy the Pages project after adding the secret.
- The free OTCharts tier is limited (the provider currently documents 200 requests in the first month and no live stream). No paid plan is activated by this project. A paid plan is not required for one-off candle retrieval if the free key has OTC access to the selected instrument.
- In Candle Lab, set Symbol to a broker-style id such as `EURUSD_otc`, choose a supported timeframe, then press **OTC থেকে closed candles আনুন**. The server proxy keeps the API key out of the browser and only returns closed bars.
- OTCharts documents Pocket Option OTC timestamps as UTC+2; the adapter converts them to UTC milliseconds and excludes a candle that has not closed. It carries provider gap metadata into the analysis context.
- This is an independent, unofficial third-party feed. Compare its symbol, candle times and OHLC values with the Pocket Option chart before relying on any analysis. It may not be identical to your broker's displayed chart and has no service guarantee.
- Live streaming, 20-second-before-close updates, full-market coverage and long historical downloads are **not** enabled by the free tier. Do not buy a subscription unless you explicitly choose to do so.

## Screenshot input
- Screenshot/OCR is not enabled yet. Reliable extraction requires at least one original screenshot per chart layout, visible price-axis labels and time-axis labels, and calibration against a known candle interval. A screenshot cannot be treated as authoritative OHLC until the extracted values pass those checks.
