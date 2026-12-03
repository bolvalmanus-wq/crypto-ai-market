import test from "node:test";
import assert from "node:assert/strict";
import { buildSignals } from "./signal.js";

function bars(count = 100, mode = "up") {
  return Array.from({ length: count }, (_, i) => {
    const close = mode === "up" ? 100 + i * 0.8 : mode === "down" ? 200 - i * 0.8 - i * i * 0.001 : 100 + Math.sin(i / 3);
    const open = close + (mode === "down" ? 0.35 : -0.35);
    return { timestamp: 1700000000000 + i * 60000, open, high: Math.max(open, close) + 0.25, low: Math.min(open, close) - 0.25, close, volume: 100 + i };
  });
}

test("signal output stays aligned and uses ANALYZING during indicator warm-up", () => {
  const result = buildSignals(bars());
  assert.equal(result.valid, true);
  assert.equal(result.signals.length, 100);
  assert.equal(result.signals[0].action, "ANALYZING");
  assert.equal(result.signals[0].ready, false);
  assert.equal(result.signals[0].calibratedProbability, null);
  assert.ok(result.signals.every(signal => ["BUY", "SELL", "ANALYZING"].includes(signal.action)));
});

test("persistent up and down trends produce directional research bias", () => {
  const up = buildSignals(bars(100, "up")).signals.at(-1);
  const down = buildSignals(bars(100, "down")).signals.at(-1);
  assert.equal(up.action, "BUY");
  assert.equal(down.action, "SELL");
  assert.ok(up.strengthScore <= 100);
  assert.ok(down.strengthScore <= 100);
});

test("weak or mixed evidence does not invent a BUY or SELL signal", () => {
  const result = buildSignals(bars(100, "flat"), { threshold: 100 }).signals.at(-1);
  assert.equal(result.action, "ANALYZING");
  assert.equal(result.ready, false);
});

test("invalid OHLC input is rejected", () => {
  assert.equal(buildSignals([{ open: 1, high: 0, low: 2, close: 1 }]).valid, false);
});
