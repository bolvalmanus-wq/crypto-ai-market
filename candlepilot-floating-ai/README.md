# CandlePilot Floating AI (clean-room Android app)

A separate minimal Android application (package: `com.candlepilot.floatingai`) for a draggable accessibility overlay button.

## Current implementation status
- Standalone Gradle Android project under this directory; it is not the previous CandlePilot app.
- Small draggable `TYPE_ACCESSIBILITY_OVERLAY` button, enabled explicitly by the user in Android Accessibility settings.
- Does not inspect accessibility nodes, automate trades, click broker controls, or request broker credentials.

## Important incomplete work
This is a scaffold, **not a completed chart-analysis product**. Android MediaProjection capture, candle extraction, M1 closed-candle detection, signal logic, confidence calibration, and demo validation are not implemented yet. The button currently displays WAIT. Do not use it to trade.

## Build
From this directory, with JDK 17 and Android SDK installed:
```sh
gradle :app:assembleDebug
```
