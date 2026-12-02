# CandlePilot Floating AI

Standalone Android app, package `com.candlepilot.floatingai`.

## Included in this experimental build
- Draggable accessibility-overlay button (must be enabled by the user in Android Accessibility settings).
- Explicit Android MediaProjection screen-capture consent flow.
- Best-effort red/green pixel-column extraction from the visible screen.
- A conservative EMA/RSI heuristic evaluated at most once per wall-clock minute, plus manual scan.
- WAIT / LOW DATA output when too few candle-like pixel groups are found.
- No broker login, no trading automation, and no interaction with broker controls.

## Critical limitations
This is **not a validated trading product** and must not be used with real money. Pixel-derived candle values are approximate screen-coordinate proxies, not actual OHLC market data. The parser cannot reliably identify the Pocket Option chart plot area, candle boundaries, theme, zoom, or price scale across devices. The minute trigger follows the phone's wall clock, not the broker's exact candle-close event. LONG?/SHORT? is only an experimental heuristic, not an AI prediction or an accuracy claim. Prefer WAIT when the screen is unclear.

HONOR / MagicOS may restrict accessibility overlays or background capture; device-level testing is required. The user must approve screen capture each session and can stop it from Android's system controls.

## Build
JDK 17, Android SDK 35, Gradle 8.9:
```sh
gradle :app:assembleDebug
```
