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

test("OTC screenshot can pass only when broker label, 1m chart and 1m expiry are visible", () => {
  const result = normalizePocketOptionVisionResult(good, "OTC");
  assert.equal(result.decision, "CALL");
  assert.deepEqual(result.validation_reasons, []);
});

test("OTC selection without visible OTC instrument label fails closed to WAIT", () => {
  const result = normalizePocketOptionVisionResult({ ...good, instrument_label: "EUR/USD" }, "OTC");
  assert.equal(result.decision, "WAIT");
  assert.match(result.rationale, /OTC/);
});

test("wrong timeframe, expiry, low candle count or obscured chart fails closed", () => {
  for (const patch of [
    { chart_timeframe: "5m" }, { timeframe_confirmed: false },
    { trade_expiry: "5 min" }, { expiry_confirmed: false },
    { visible_candle_count: 7 }, { chart_quality: "UNCLEAR" }
  ]) {
    assert.equal(normalizePocketOptionVisionResult({ ...good, ...patch }, "OTC").decision, "WAIT");
  }
});

test("common one-minute UI labels M1 and 00:01:00 are accepted", () => {
  assert.equal(normalizePocketOptionVisionResult({ ...good, chart_timeframe: "M1", trade_expiry: "00:01:00" }, "OTC").decision, "CALL");
});

test("Normal mode rejects a screenshot whose instrument is marked OTC", () => {
  assert.equal(normalizePocketOptionVisionResult(good, "NORMAL").decision, "WAIT");
});

test("invalid or missing model decisions are converted to WAIT", () => {
  assert.equal(normalizePocketOptionVisionResult({ ...good, decision: "BUY" }, "OTC").decision, "WAIT");
});

test("prompt explicitly forbids external OTC feed substitution", () => {
  const prompt = buildPocketOptionVisionPrompt("OTC");
  assert.match(prompt, /no external OTC price feed/);
  assert.match(prompt, /MUST be WAIT/);
});
