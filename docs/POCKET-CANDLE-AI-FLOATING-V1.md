# Pocket Candle AI — Floating Companion V1

## Product decision

Pocket Candle AI is a compact Android floating-button companion for Pocket Option. It is not a large side panel and it does not place trades.

- Keep the Pocket Option chart as the primary screen.
- Show a small movable floating button over other apps.
- Tapping the button opens a compact result only: LONG, SHORT, or WAIT, plus the one-minute target candle window and signal time.
- Keep indicator calculations, market-regime checks, data-quality checks, and reasoning internal.
- Provide a separate history/statistics view with date filters.

## Signal evaluation and records

Each emitted signal must be immutable and record at least:
- unique signal ID, instrument label, source, timeframe (initially 1m), signal timestamp and evaluation-window boundaries;
- decision (LONG / SHORT / WAIT), model/rule version, data-source health and the closed-candle reference used;
- eventual outcome (CORRECT / WRONG / DRAW / UNRESOLVED), evaluation timestamp, and the exact price/candle evidence used.

WAIT is not counted as correct or wrong. A signal is scored only after its full one-minute evaluation candle has closed and valid outcome data is available. Missing, stale, incomplete, or conflicting data must produce WAIT or UNRESOLVED, never a fabricated result.

Daily and date-filtered reports should show total actionable signals, LONG/SHORT counts, correct, wrong, unresolved, and accuracy calculated only from evaluated LONG/SHORT signals. Preserve historical records across app restarts and app updates.

## Data integrity and Pocket Option compatibility

The existing repository currently analyses BTC/SOL USDT perpetual markets at 30m, 1h, and 4h through Bybit/OKX market feeds. This is not Pocket Option data and is not a one-minute OTC feed. It must not be relabelled as Pocket Option or used to claim live Pocket Option accuracy.

Before enabling live one-minute signals, implement and validate a permitted, reliable one-minute data source for the selected Pocket Option instrument. Do not scrape private endpoints, bypass access controls, or assume Android screen-overlay permission grants access to another app's chart pixels. If a trustworthy source is unavailable, show DATA UNAVAILABLE / WAIT and explain that no verified feed is connected.

## Architecture plan

1. **Android floating companion:** minimal movable overlay button, explicit Start/Stop, compact signal popup, overlay permission explanation, foreground-service lifecycle, battery/background behavior, and accessibility-safe interaction. No automated taps or trade execution.
2. **Analysis service:** isolated one-minute signal pipeline with closed-candle validation, trend/range/chop regime detection, price-action and indicator confluence, stale-feed guards, and WAIT-first behavior. Keep the existing crypto V2 engine separate until its instruments and timeframes genuinely match.
3. **Signal ledger:** durable per-signal records, deterministic outcome evaluator, idempotent evaluation, and date-indexed history/statistics.
4. **Telegram/chat operations:** retain a secure remote control/update path where credentials are configured. Never request bot tokens or private keys in chat. Chat-based changes are implemented as reviewed version-control updates; they are not arbitrary live code execution.
5. **Verification and release:** unit tests, replay/backtest tests, data-source monitoring, Android build/install testing, then a clearly labelled paper-trading period. Do not publish an accuracy claim until enough independently evaluated signals exist.

## Non-goals

- No automatic Pocket Option trading or button clicking.
- No guaranteed next-candle prediction or guaranteed win rate.
- No invented confidence percentages.
- No reuse of the current BTC/SOL 30m/1h/4h feed as Pocket Option 1m/OTC data.
- No changes to the default branch until the feature branch has been reviewed and the user approves merging.

## Current implementation status

This document records the agreed product scope. It does not mean the Android overlay, Pocket Option data connection, or live Telegram bot is implemented or deployed yet.
