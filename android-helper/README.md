# CANDLEMIND AI Android Connection Helper

This is the native companion shell for the existing CANDLEMIND AI web project. It is intentionally separate from the website: the website remains the research analysis engine; this Android project owns only the user-consented screen-capture session and floating overlay.

## Target device profile
- Broker/chart app: Pocket Option Android app
- User-reported device: Honor BRC-NX1, 8 GB RAM
- OS: Android 15, MagicOS 9 (user-reported)
- Build target: Android SDK 35, min SDK 26

The app is designed to avoid assuming a fixed screen resolution. Honor/MagicOS may apply battery restrictions to background/foreground services; for real-device validation, allow the helper's overlay permission, screen-capture consent, notifications, and battery/background operation as appropriate in system settings. These device settings are user-controlled and can vary by MagicOS build.

## Current scaffold status
- Android Studio project structure and permission flow are present.
- The capture session is user-started and foreground-service based through MediaProjection consent.
- The floating status badge is now draggable; tapping it opens the helper configuration screen.
- The overlay remains a status surface, not a trade control.
- Chart/candle recognition, structured data bridge, timer detection, and live BUY/SELL integration are NOT implemented yet.
- Until those phases are complete and validated, the overlay must not display a real BUY/SELL recommendation.

## Build
Open this folder in Android Studio (Giraffe or newer) with Android SDK 35 installed, then let Gradle sync and build the app. A Gradle wrapper is not checked in yet. The project has not yet been compiled or verified on the Honor handset.

## Permissions and safety
- Android screen-capture consent through MediaProjection (must be granted by the user).
- Display-over-other-apps permission for the floating status surface.
- Foreground-service notification/lifecycle required by Android 15.
- Android/MagicOS may stop the capture service; the user must be able to stop it. Never request broker credentials, cookies, or accessibility control of trading actions.

## Planned next steps
1. Add on-device chart-region and price-scale calibration specific to the Pocket Option Android chart.
2. Extract OHLC and candle-close timer from frames with confidence and stale-data checks.
3. Bridge structured candle observations (not raw screenshots) to the website analysis engine.
4. Trigger an analysis window around T-30 to T-20 seconds only after the timer and OHLC extraction are validated.
5. Render BUY or SELL only after validated input; otherwise show ANALYZING or DATA ERROR (not a fabricated trade direction).
6. Compile, install, and test on the Honor BRC-NX1/MagicOS 9 device and the user's actual Pocket Option chart settings.
