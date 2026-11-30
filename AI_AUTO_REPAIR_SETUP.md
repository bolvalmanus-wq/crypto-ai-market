# OpenAI automatic repair agent

This workflow listens for a failed **Production uptime watchdog** run, sends its logs and a bounded source snapshot to the OpenAI Responses API, and asks for a narrowly scoped repair patch.

## Required repository configuration

Add these GitHub Actions secrets:
- `OPENAI_API_KEY`: an OpenAI API key with API billing enabled.
- `RESEND_API_KEY`: Resend API key used only for unresolved-incident email.
- `ALERT_EMAIL_TO`: destination email address (secret).

Add this GitHub Actions variable:
- `OPENAI_MODEL`: an API model available to the account that supports the Responses API.
- `ALERT_EMAIL_FROM`: a verified sender address/domain in Resend, e.g. `Trading Monitor <alerts@your-verified-domain>`.

Do not put keys in source code, Worker KV, chat messages, or workflow files.

## Repair safety

- The agent only proposes patches to scheduler/backfill/review code, tests, scripts, and the uptime watchdog workflow.
- It explicitly cannot edit `worker.js`, `trading-v2.js`, `brain-model.js`, `index.html`, order execution, or live decision rules.
- The patch must pass `git apply --check`, `npm test`, and `npm run check`.
- A successful repair is published as a pull request. It is **not auto-merged or deployed**; a human must review it. This prevents an AI-generated patch from silently changing production behavior.
- If the API is unavailable, the patch is unsafe, validation fails, or publishing fails, the workflow attempts to send an email. Email delivery itself requires the Resend secrets and a verified sender.

This is an automated OpenAI-powered GitHub agent, not the live ChatGPT conversation or a mechanism that wakes this chat. It does not guarantee every incident can be repaired automatically.
