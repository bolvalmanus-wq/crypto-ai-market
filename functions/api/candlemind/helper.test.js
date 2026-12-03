import test from "node:test";
import assert from "node:assert/strict";
import { onRequestPost } from "./helper.js";

const request = body => new Request("https://example.test/api/candlemind/helper", {
  method: "POST",
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify(body)
});

test("rejects non-JSON requests", async () => {
  const response = await onRequestPost({ request: new Request("https://x.test", { method: "POST", body: "x" }) });
  assert.equal(response.status, 415);
});

test("stale screen frames return WAIT", async () => {
  const response = await onRequestPost({ request: request({ capturedAt: new Date(Date.now() - 10_000).toISOString() }) });
  const body = await response.json();
  assert.equal(body.decision, "WAIT");
  assert.match(body.reason, /STALE/);
});

test("OCR timer alone can never create a directional signal", async () => {
  const response = await onRequestPost({ request: request({
    capturedAt: new Date().toISOString(), kind: "ocr_timer", timerSeconds: 23, text: "00:23"
  }) });
  const body = await response.json();
  assert.equal(body.connection, "connected");
  assert.equal(body.decision, "WAIT");
  assert.equal(body.chartDataReady, false);
});

test("uncalibrated chart confidence cannot create a directional signal", async () => {
  const response = await onRequestPost({ request: request({
    capturedAt: new Date().toISOString(),
    kind: "calibrated_ohlc",
    chartCalibrated: true,
    chartConfidence: 0.4,
    timeframeSeconds: 60,
    secondsToClose: 25,
    candles: []
  }) });
  const body = await response.json();
  assert.equal(body.decision, "WAIT");
  assert.equal(body.chartDataReady, false);
});

test("calibrated payload with non-chronological candles returns WAIT", async () => {
  const capturedAt = Date.now();
  const candles = Array.from({ length: 40 }, (_, i) => ({
    timestamp: capturedAt - 35_000 - (39 - i) * 60_000,
    open: 100 + i, high: 102 + i, low: 99 + i, close: 101 + i, volume: 0
  }));
  candles[20].timestamp = candles[19].timestamp;
  const response = await onRequestPost({ request: request({
    capturedAt: new Date(capturedAt).toISOString(),
    kind: "calibrated_ohlc",
    chartCalibrated: true,
    chartConfidence: 0.95,
    timeframeSeconds: 60,
    secondsToClose: 25,
    candles
  }) });
  const body = await response.json();
  assert.equal(body.decision, "WAIT");
  assert.equal(body.reason, "CANDLE_SEQUENCE_INVALID");
});


test("rejects candles that do not match the currently forming minute", async () => {
  const capturedAt = Date.now();
  const candles = Array.from({ length: 40 }, (_, i) => ({
    timestamp: capturedAt - 35_000 - (39 - i) * 60_000,
    open: 100 + i, high: 102 + i, low: 99 + i, close: 101 + i, volume: 0
  }));
  // The expected current candle starts 35 seconds before capture at T-25.
  candles[39].timestamp = capturedAt - 60_000;
  const response = await onRequestPost({ request: request({
    capturedAt: new Date(capturedAt).toISOString(),
    kind: "calibrated_ohlc",
    chartCalibrated: true,
    chartConfidence: 0.95,
    timeframeSeconds: 60,
    secondsToClose: 25,
    candles
  }) });
  const body = await response.json();
  assert.equal(body.decision, "WAIT");
  assert.equal(body.reason, "CANDLE_TIMESTAMP_MISMATCH");
});
