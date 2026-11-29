// Conservative feedback guard for production indicator decisions.
// It never flips a signal. It temporarily changes a repeatedly losing direction to WAIT.
export function evaluateRecentLossGuard(records, candidate, now = Date.now()) {
  if (!["LONG", "SHORT"].includes(candidate)) {
    return { blocked:false, sampleSize:0, wrong:0, reason:null, until:null };
  }
  const cutoff = now - 24 * 60 * 60 * 1000;
  const recent = (Array.isArray(records) ? records : [])
    .filter(r => r && r.decision === candidate &&
      ["CORRECT", "WRONG"].includes(r.outcome) &&
      Date.parse(r.evaluatedAt || r.decidedAt || "") >= cutoff)
    .sort((a,b) => Date.parse(b.evaluatedAt || b.decidedAt || "") - Date.parse(a.evaluatedAt || a.decidedAt || ""))
    .slice(0, 6);
  const wrong = recent.filter(r => r.outcome === "WRONG").length;
  const latestAt = recent.length ? Date.parse(recent[0].evaluatedAt || recent[0].decidedAt || "") : NaN;
  const until = recent.length >= 6 && wrong >= 5 && Number.isFinite(latestAt)
    ? latestAt + 60 * 60 * 1000 : null;
  const blocked = Number.isFinite(until) && now < until;
  return {
    blocked,
    sampleSize:recent.length,
    wrong,
    correct:recent.length - wrong,
    reason:blocked ? `সাম্প্রতিক ${recent.length}টি ${candidate} ফলের মধ্যে ${wrong}টি ভুল; ৬০ মিনিটের সুরক্ষা বিরতি` : null,
    until:blocked ? new Date(until).toISOString() : null
  };
}
