# CANDLEMIND AI

This directory contains a separate CANDLEMIND AI implementation. It is intentionally isolated from the existing Crypto AI Market application at the repository root.

## Components
- `website/`: Cloudflare Worker API and API-key management page.
- `android/`: Android Studio Java/XML helper application.

## Important deployment notes
- Configure Worker KV binding `CANDLEMIND_KEYS`.
- Configure secrets `APP_TOKEN` and `API_KEY_ENCRYPTION_SECRET`.
- Protect the admin hostname with Cloudflare Access; route the API hostname to the same Worker without the Access login wall.
- Configure `ADMIN_HOST` and `API_HOST` as Worker variables and restrict CORS to the Android/API origin policy.
- An APK containing a shared static token cannot keep that token secret. Use per-install credentials or an authenticated token exchange for production.
- Vision output is probabilistic. Use paper testing; do not treat BUY/SELL as guaranteed trading advice.

The existing root application is not replaced by this subproject.