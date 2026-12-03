# CANDLEMIND AI Android Connection Helper

This is the native companion shell for the existing CANDLEMIND AI web project. It is intentionally separate from the website: the website remains the analysis engine; this Android project owns only the user-consented screen-capture session and floating overlay.

## Current scaffold status
- Android Studio project structure and permission flow are being added.
- The capture session is user-started and foreground-service based.
- The overlay is a status surface, not a trade control.
- Chart/candle recognition, structured data bridge, and live BUY/SELL integration are NOT implemented yet.
- Until those phases are complete and validated, the overlay must not display a real BUY/SELL recommendation.

## Build
Open this folder in Android Studio (Giraffe or newer) with Android SDK 35 installed, then let Gradle sync and build the app. A Gradle wrapper is not checked in yet.

## Permissions
The helper requests:
- Android screen-capture consent through MediaProjection.
- Display-over-other-apps permission for the floating status surface.

Android may stop the capture service; the user must be able to stop it from the notification. Never request broker credentials, cookies, or accessibility control of trading actions.

## Planned next steps
1. Add on-device chart-region and price-scale calibration.
2. Extract OHLC and timestamps from frames with confidence and stale-data checks.
3. Send structured candle observations (not raw screenshots) to the website analysis engine.
4. Render BUY or SELL only after validated input; otherwise show ANALYZING or DATA ERROR.
5. Test on the user's actual Android device and Pocket Option chart settings.
