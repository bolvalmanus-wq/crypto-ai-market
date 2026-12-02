import test from "node:test";
import assert from "node:assert/strict";
import { buildPocketOptionVisionPrompt, normalizePocketOptionVisionResult } from "../pocket-option-vision.js";

const good = {
  decision: "CALL", directional_bias: "UP", confidence: "MEDIUM", trend: "ঊর্ধ্বমুখী",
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

test("only explicitly unreadable chart or fewer than five candles blocks a signal", () => {
  assert.equal(normalizePocketOptionVisionResult({ ...good, visible_candle_count: 4 }, "OTC").decision, "WAIT");
  assert.equal(normalizePocketOptionVisionResult({ ...good, chart_quality: "UNCLEAR" }, "OTC").decision, "WAIT");
  assert.equal(normalizePocketOptionVisionResult({ ...good, chart_timeframe: "5m", trade_expiry: "5 min" }, "OTC").decision, "CALL");
});

test("readable chart with uncertain candle count and clear evidence can still signal", () => {
  const result = normalizePocketOptionVisionResult({
    ...good, visible_candle_count: "unknown", chart_quality: "CLEAR"
  }, "NORMAL");
  assert.equal(result.decision, "CALL");
  assert.equal(result.chart_quality, "CLEAR");
});

test("model WAIT with bearish bias becomes PUT", () => {
  const result = normalizePocketOptionVisionResult({
    ...good, decision: "WAIT", directional_bias: "DOWN"
  }, "OTC");
  assert.equal(result.decision, "PUT");
  assert.equal(result.confidence, "MEDIUM");
});

test("model WAIT can fall back to Bengali trend or evidence, never arbitrary CALL", () => {
  assert.equal(normalizePocketOptionVisionResult({
    ...good, decision: "WAIT", directional_bias: "UNCLEAR", trend: "নিম্নমুখী"
  }, "OTC").decision, "PUT");
  assert.equal(normalizePocketOptionVisionResult({
    ...good, decision: "WAIT", directional_bias: "UNCLEAR", trend: "অজানা",
    rationale: "দাম নিচের দিকে ভেঙেছে", visible_evidence: "lower low"
  }, "OTC").decision, "PUT");
  assert.equal(normalizePocketOptionVisionResult({
    ...good, decision: "WAIT", directional_bias: "UNCLEAR", trend: "অজানা",
    rationale: "তথ্য অস্পষ্ট", visible_evidence: "মিশ্র ক্যান্ডেল"
  }, "OTC").decision, "WAIT");
});

test("prompt requires a directional bias and forbids uncertainty-only WAIT", () => {
  const prompt = buildPocketOptionVisionPrompt("OTC");
  assert.match(prompt, /no external OTC price feed/);
  assert.match(prompt, /directional_bias/);
  assert.match(prompt, /Mixed evidence is not a reason to return WAIT/);
});
