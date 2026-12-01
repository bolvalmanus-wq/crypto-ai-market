# Pocket Candle AI — floating signal companion MVP

This Android app is a **signal display**, not the market-analysis engine. A separate analyzer publishes LONG / SHORT / WAIT via `SignalBridge.publish(context, direction, asset, signalTimeMillis, note)`. The overlay displays the latest decision while Pocket Option remains foregrounded.

## Current limitations
- The repository does not yet provide a verified Pocket Option one-minute/OTC market feed or a completed signal engine.
- Therefore the initial overlay is WAIT until a trusted analyzer publishes a signal. It never invents a LONG/SHORT decision.
- Signal records are stored locally. Outcomes remain unresolved until a separately validated candle-close evaluator is connected; accuracy is not fabricated.
- No automatic trade placement or Pocket Option button clicking.
- Android overlay permission must be granted by the user in system settings.

## Build
GitHub Actions workflow `.github/workflows/pocket-candle-apk.yml` builds a debug APK on pushes to this branch and uploads it as an artifact.
