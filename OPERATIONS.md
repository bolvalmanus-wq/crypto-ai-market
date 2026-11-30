# Always-on operations

The Cloudflare Worker is event-driven and does not need a process manager or a manual restart. Its one-minute Cron is responsible for market snapshots, scheduled closed-candle analysis, catch-up checks, matured-outcome evaluation, and isolated historical-brain backfill. The watchdog workflow independently checks the public Worker, KV binding, scheduler heartbeat, Pages heartbeat proxy, and brain endpoint every 10 minutes.

## One-time email alert setup

In the GitHub repository settings, add these Actions repository secrets:

- `RESEND_API_KEY`: API key from the Resend account.
- `ALERT_EMAIL_TO`: the email address that should receive alerts.
- `ALERT_EMAIL_FROM`: a sender address verified in Resend.

Do not put API keys in source code or chat. If these secrets are absent, the watchdog still checks service health and records failures in GitHub Actions, but cannot send email.

## Recovery boundaries

- A missed 30-minute / 1-hour / 4-hour analysis is eligible for the Worker catch-up path on later Cron ticks.
- Historical brain backfill is isolated from live analysis; a backfill failure is logged and does not intentionally stop the production indicator engine.
- A stale heartbeat or unavailable endpoint is reported by the watchdog. It cannot safely restart or redeploy Cloudflare without a separately configured Cloudflare API token and deployment permissions.
- No watchdog can guarantee uninterrupted operation during Cloudflare, exchange, DNS, network, or KV outages. A healthy heartbeat proves the scheduler recently completed; it does not prove that every market-data provider or every analysis task succeeded.
- The V2 brain remains shadow/research-only until its verified sample and validation gates pass. It must not be forced into live decisions merely to increase signal frequency.
