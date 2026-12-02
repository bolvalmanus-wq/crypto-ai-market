import test from "node:test";
import assert from "node:assert/strict";
import { buildPocketOptionVisionPrompt, normalizePocketOptionVisionResult } from "../pocket-option-vision.js";

const good = {
  decision: "CALL", confidence: "MEDIUM", trend: "ঊর্ধ্বমুখী",
  rationale: "উচ্চতর swing low এবং bullish momentum",
  invalidation: "শেষ swing low ভাঙলে", visible_evidence: "সবুজ ক্যান্ডেল ও higher low",
  chart_quality: "CLEAR", instrument_label: "EUR/USD OTC", market_label_confirmed: true,
  timeframe_confirmed: true, chart_timeframe: "1m",
  expiry_confirmed: true, trade_expiry: "1 min", visible_candle_count: 18
};

test("readable OTC chart passes even when label OCR is unavailable", () => {
  const result = normalizePocketOptionVisionResult(good, "OTC");
  assert.equal(result.decision, "CALL");
  assert.deepEqual(result.validation_reasons, []);
});

test("missing market, timeframe and expiry labels do not block a readable chart", () => {
  const result = normalizePocketOptionVisionResult({
    ...good, instrument_label: "UNKNOWN", market_label_confirmed: false,
    timeframe_confirmed: false, chart_timeframe: "UNKNOWN",
    expiry_confirmed: false, trade_expiry: "UNKNOWN"
  }, "OTC");
  assert.equal(result.decision, "CALL");
  assert.deepEqual(result.validation_reasons, []);
});

test("only unreadable chart or fewer than eight candles blocks a signal", () => {
  for (const patch of [{ visible_candle_count: 7 }, { chart_quality: "UNCLEAR" }]) {
    assert.equal(normalizePocketOptionVisionResult({ ...good, ...patch }, "OTC").decision, "WAIT");
  }
  assert.equal(normalizePocketOptionVisionResult({ ...good, chart_timeframe: "5m", trade_expiry: "5 min" }, "OTC").decision, "CALL");
});

test("common one-minute UI labels M1 and 00:01:00 are accepted", () => {
  assert.equal(normalizePocketOptionVisionResult({ ...good, chart_timeframe: "M1", trade_expiry: "00:01:00" }, "OTC").decision, "CALL");
});

test("Normal/OTC screen label OCR does not block a technically readable chart", () => {
  assert.equal(normalizePocketOptionVisionResult(good, "NORMAL").decision, "CALL");
});

test("model WAIT from uncertainty is converted to a directional fallback", () => {
  assert.equal(normalizePocketOptionVisionResult({ ...good, decision: "WAIT", trend: "নিম্নমুখী" }, "OTC").decision, "PUT");
  assert.equal(normalizePocketOptionVisionResult({ ...good, decision: "BUY" }, "OTC").decision, "CALL");
});

test("prompt explicitly forbids external OTC feed substitution", () => {
  const prompt = buildPocketOptionVisionPrompt("OTC");
  assert.match(prompt, /no external OTC price feed/);
  assert.match(prompt, /WAIT is allowed only when the screenshot\\/chart is technically unusable/);
});
