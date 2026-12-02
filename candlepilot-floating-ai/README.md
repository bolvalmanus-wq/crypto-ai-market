# CandlePilot Floating AI

Standalone Android app, package `com.candlepilot.floatingai`.

## Current experimental build
- Uses Android Picture-in-Picture (PiP) as a movable floating window; it no longer declares or uses an AccessibilityService.
- Requests explicit Android MediaProjection screen-capture consent.
- Best-effort red/green pixel-column extraction from the visible screen.
- Conservative EMA/RSI heuristic evaluated at most once per wall-clock minute.
- WAIT / LOW DATA output when too few candle-like pixel groups are found.
- No broker login, no trading automation, and no interaction with broker controls.

## Important
Removing the AccessibilityService reduces the sensitive-permission surface associated with the previous Play Protect block. It does **not** guarantee that Google Play Protect will approve this APK; only Google's scan/classification can establish that. Do not disable Play Protect to install it.

This is not a validated trading product and must not be used with real money. Pixel-derived candle values are approximate screen-coordinate proxies, not actual OHLC market data. The parser cannot reliably identify the Pocket Option chart plot area, candle boundaries, theme, zoom, or price scale across devices. The minute trigger follows the phone's wall clock, not the broker's exact candle-close event. LONG?/SHORT? is only an experimental heuristic, not an AI prediction or an accuracy claim. Prefer WAIT when the screen is unclear.

PiP support and screen capture require testing on the target HONOR phone. The user must approve screen capture each session and can stop it from Android's system controls.

## Build
JDK 17, Android SDK 35, Gradle 8.9:
```sh
gradle :app:assembleDebug
```
