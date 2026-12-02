# CandlePilot Floating AI (standalone Android app)

A separate minimal Android project. It is not the previous CandlePilot app.

## What it does
- Provides a draggable accessibility-overlay bubble above other apps.
- Requests Android MediaProjection permission and samples the visible screen.
- Refreshes at the next phone-clock minute boundary and on a bubble tap.
- Shows LONG / SHORT / WAIT / LOW DATA, with a conservative confidence label.
- Does not inspect accessibility node content, enter trades, or click broker controls.

## Important limitations
The current analyzer is an experimental screen-pixel colour-bias heuristic, **not a validated market AI model**. It counts red/green pixels in a broad central screen crop; chart themes, indicators, menus, zoom, OTC rendering, and screen layout can mislead it. A LONG/SHORT label is not a reliable next-candle forecast and must not be used with real money. It does not have Pocket Option OHLC/API access. A true robust analyzer requires a verified candle feed or chart-specific image parser and paper-trading validation.

Android requires the user to enable the accessibility service and approve screen capture. Some HONOR firmware may block overlays or background capture; no app can guarantee zero OS restrictions. This app never executes trades.

## Build
From this directory with JDK 17 and Gradle 8.9:
`gradle assembleDebug`
