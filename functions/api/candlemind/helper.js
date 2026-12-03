import { buildSignals } from "../../../candlemind/signal.js";

const MAX_BODY_BYTES = 48_000;
const MAX_AGE_MS = 5_000;
const noStore = { "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" };

function reply(body, status = 200) {
  return Response.json(body, { status, headers: noStore });
}

function wait(reason, extra = {}) {
  return {
    schema: "candlemind-helper-response-v1",
    decision: "WAIT",
    status: "ANALYZING",
    reason,
    signalIsTradeInstruction: false,
    receivedAt: new Date().toISOString(),
    ...extra
  };
}

export async function onRequestPost({ request }) {
  const type = request.headers.get("content-type") || "";
  if (!type.toLowerCase().includes("application/json")) {
    return reply({ error: "Content-Type must be application/json" }, 415);
  }

  const declaredLength = Number(request.headers.get("content-length") || 0);
  if (declaredLength > MAX_BODY_BYTES) return reply({ error: "Payload too large" }, 413);

  let payload;
  try {
    const raw = await request.text();
    if (new TextEncoder().encode(raw).byteLength > MAX_BODY_BYTES) {
      return reply({ error: "Payload too large" }, 413);
    }
    payload = JSON.parse(raw);
  } catch {
    return reply({ error: "Invalid JSON payload" }, 400);
  }

  const now = Date.now();
  const capturedAt = Date.parse(payload?.capturedAt || "");
  if (!Number.isFinite(capturedAt) || capturedAt > now + 2_000 || now - capturedAt > MAX_AGE_MS) {
    return reply(wait("SCREEN_FRAME_STALE_OR_INVALID", { connection: "connected" }));
  }

  // OCR text and a countdown timer are transport diagnostics only. They are
  // deliberately insufficient to generate a directional market decision.
  if (payload?.kind !== "calibrated_ohlc" || payload?.chartCalibrated !== true) {
    return reply(wait("CHART_NOT_CALIBRATED: timer/OCR alone cannot produce BUY or SELL", {
      connection: "connected",
      timerSeconds: Number.isInteger(payload?.timerSeconds) ? payload.timerSeconds : null,
      chartDataReady: false
    }));
  }

  const candles = payload.candles;
  const secondsToClose = Number(payload.secondsToClose);
  const chartConfidence = Number(payload.chartConfidence);
  if (!Array.isArray(candles) || candles.length < 35 || candles.length > 100 ||
      payload.timeframeSeconds !== 60 ||
      !Number.isFinite(chartConfidence) || chartConfidence < 0.80 ||
      !Number.isFinite(secondsToClose) || secondsToClose < 20 || secondsToClose > 30) {
    return reply(wait("OHLC_HISTORY_OR_T_MINUS_30_TO_20_VALIDATION_MISSING", {
      connection: "connected",
      chartDataReady: false
    }));
  }

  const last = candles[candles.length - 1];
  const timestamps = candles.map(c => Number(c?.timestamp));
  if (timestamps.some((t, i) => !Number.isFinite(t) || (i > 0 && t - timestamps[i - 1] !== 60_000))) {
    return reply(wait("CANDLE_SEQUENCE_INVALID", { connection: "connected" }));
  }
  const values = candles.flatMap(c => [c?.open, c?.high, c?.low, c?.close, c?.volume ?? 0]).map(Number);
  if (!values.every(Number.isFinite) || candles.some(c =>
      Number(c.low) <= 0 || Number(c.high) < Number(c.low) ||
      Number(c.open) < Number(c.low) || Number(c.open) > Number(c.high) ||
      Number(c.close) < Number(c.low) || Number(c.close) > Number(c.high) ||
      Number(c.volume ?? 0) < 0)) {
    return reply(wait("INVALID_OHLC_VALUES", { connection: "connected" }));
  }

  const lastTime = Number(last.timestamp);
  const expectedElapsedMs = (60 - secondsToClose) * 1_000;
  const observedElapsedMs = capturedAt - lastTime;
  // The final sample must represent the currently forming M1 candle, not an
  // older candle that happens to be within a broad 65-second tolerance.
  if (!Number.isFinite(lastTime) || observedElapsedMs < 0 ||
      Math.abs(observedElapsedMs - expectedElapsedMs) > 5_000) {
    return reply(wait("CANDLE_TIMESTAMP_MISMATCH", { connection: "connected" }));
  }

  const analysis = buildSignals(candles, { threshold: 3.0 });
  if (!analysis.valid) return reply(wait("OHLC_VALIDATION_FAILED", { connection: "connected" }));
  const result = analysis.signals.at(-1);
  // A rule score is not a calibrated win probability. Withhold direction when
  // the evidence is weak or the current candle is not the expected live bar.
  if (!result?.ready || !["BUY", "SELL"].includes(result.action)) {
    return reply(wait("DIRECTIONAL_EVIDENCE_TOO_WEAK", {
      connection: "connected",
      chartDataReady: true,
      strengthScore: result?.strengthScore ?? null,
      reasons: result?.reasons ?? []
    }));
  }

  return reply({
    schema: "candlemind-helper-response-v1",
    decision: result.action,
    status: "RESEARCH_SIGNAL",
    reason: "Rule-based candle study; not a calibrated probability or guarantee",
    signalIsTradeInstruction: false,
    strengthScore: result.strengthScore,
    score: result.score,
    reasons: result.reasons,
    capturedAt: new Date(capturedAt).toISOString(),
    receivedAt: new Date().toISOString(),
    secondsToClose,
    chartDataReady: true,
    chartConfidence
  });
}

export async function onRequest({ request }) {
  if (request.method !== "POST") {
    return new Response("Method Not Allowed", { status: 405, headers: { Allow: "POST" } });
  }
  return onRequestPost({ request });
}
