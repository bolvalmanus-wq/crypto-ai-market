// Durable scheduler heartbeat policy. Five-minute cadence uses 288 KV writes/day.
// The seven-minute freshness window allows normal execution jitter but detects
// a genuinely missed scheduler for more than one full interval.
export const SCHEDULER_HEARTBEAT_INTERVAL_MINUTES = 5;
export const SCHEDULER_HEARTBEAT_STALE_AFTER_SECONDS = 420;

export function shouldPersistSchedulerHeartbeat(date) {
  return date instanceof Date && Number.isFinite(date.getTime()) &&
    date.getUTCMinutes() % SCHEDULER_HEARTBEAT_INTERVAL_MINUTES === 0;
}

export function getSchedulerHeartbeatAgeSeconds(heartbeat, now = Date.now()) {
  const completed = Date.parse(heartbeat?.lastCompletedAt || "");
  const started = Date.parse(heartbeat?.startedAt || "");
  const reference = Number.isFinite(completed) ? completed : started;
  return Number.isFinite(reference) ? Math.max(0, Math.round((now - reference) / 1000)) : null;
}

export function isSchedulerHeartbeatStale(heartbeat, now = Date.now()) {
  const age = getSchedulerHeartbeatAgeSeconds(heartbeat, now);
  return age === null || age > SCHEDULER_HEARTBEAT_STALE_AFTER_SECONDS;
}
