# Pocket Option Helper — Android local chart-assistant prototype

## Included in this branch
- Native Android dashboard with explicit screen-capture permission flow.
- Floating overlay permission flow; after granting access, it returns to the app and starts the overlay.
- MediaProjection frame capture on a background worker.
- Offline pixel-based detection of red/green candle-like regions in the central screen area.
- Experimental EMA(5), EMA(12), RSI(14), short momentum and conservative CALL/PUT/WAIT rule output.
- Manual Normal/OTC mode selector (the app does not automatically identify the market type).
- One-minute observation label and a local win/loss journal, recorded manually after the one-minute wait.
- Floating overlay displays the latest rule output and opens the dashboard when tapped.
- No automatic trading and no network calls for chart analysis.

## Important limitations — read before using
This is **not a trained AI model**. It is an experimental image-pixel heuristic. It estimates candle-like columns from red/green pixels and calculates approximate indicators from their screen positions; it does not recover true OHLC prices. It may fail on different chart themes, zoom levels, overlays, OTC styling, or platform layouts. Normal/OTC selection is manual and is not inferred from the screenshot. The 1-minute timeframe must be selected manually in Pocket Option; the app does not change the broker chart or execute/verify expiry.

CALL/PUT are experimental hints, not a probability of winning. Confidence is a heuristic score, not measured accuracy. WAIT is expected whenever the chart cannot be read or conditions disagree. The win/loss journal is manually entered and is not independently verified.

## Build
Pushes to this branch or manual workflow dispatch run **Build Android APK**. Download the APK from the successful Actions run's Artifacts section.

## Device validation still required
The project can be compiled in CI, but overlay placement, permission behavior, capture frame quality, memory use, and chart detection must be tested on the actual Honor BRC-NX1 / Android 15 device before practical use. Do not trade real money based on this prototype.
