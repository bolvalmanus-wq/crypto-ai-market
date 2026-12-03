# CANDLEMIND AI

This directory contains a separate CANDLEMIND AI implementation. It is intentionally isolated from the existing Crypto AI Market application at the repository root.

## Components
- `website/`: Cloudflare Worker API and API-key management page.
- `android/`: Android Studio Java/XML helper application.

## Free Cloudflare workers.dev deployment

The `.github/workflows/deploy-candlemind-workers.yml` workflow deploys the Worker and static admin page to the free `workers.dev` hostname. It also builds a debug APK containing the same app token after a successful deployment.

Create a Cloudflare KV namespace named `CANDLEMIND_KEYS`, enable the account's `workers.dev` subdomain, and add these GitHub repository Actions secrets:

| Secret | Value |
|---|---|
| `CLOUDFLARE_API_TOKEN` | Cloudflare API token with Workers Scripts edit, Workers KV storage edit, and account access needed to deploy |
| `CLOUDFLARE_ACCOUNT_ID` | Cloudflare account ID |
| `CANDLEMIND_KV_NAMESPACE_ID` | ID of the `CANDLEMIND_KEYS` namespace |
| `CANDLEMIND_APP_TOKEN` | Random token of at least 32 characters |
| `CANDLEMIND_API_KEY_ENCRYPTION_SECRET` | Exactly 64 hexadecimal characters (32 random bytes) |
| `CANDLEMIND_ADMIN_PASSWORD` | Strong admin password of at least 16 characters |

Run **Actions → Deploy CANDLEMIND to Cloudflare Workers → Run workflow**. The workflow deploys `candlemind-ai` with `workers_dev = true`, stores the three Worker secrets, then builds and uploads the token-configured debug APK artifact.

The URL will be `https://candlemind-ai.<your-account-workers-subdomain>.workers.dev`. Cloudflare assigns the account subdomain; the exact hostname is visible in the successful Wrangler deploy output. Open that URL and sign in with username `admin` and the `CANDLEMIND_ADMIN_PASSWORD` you configured. Paste the Gemini or OpenAI API key into the admin form. The key is encrypted with AES-GCM before being stored in KV.

Enter the same base URL in the Android app (the app appends `/analyze` automatically). Do not put the API key or password in the app URL.

## Security notes
- Never commit API keys, Cloudflare tokens, encryption secrets, admin passwords, or app tokens to Git.
- The APK contains a shared app token and that token can be extracted from an APK. This is a private/testing prototype, not a production-grade public authentication design. Use per-install credentials or a token exchange before public distribution.
- The admin page and key-save endpoint require HTTP Basic authentication. Keep the admin password private.
- Vision output is probabilistic. Test on a demo account; BUY/SELL signals are not guaranteed trading advice.

The existing root application is not replaced by this subproject.
