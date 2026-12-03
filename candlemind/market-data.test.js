import test from "node:test";
import assert from "node:assert/strict";
import { normalizeBars, reconcileSources, timeframeMilliseconds } from "./market-data.js";

const rows = [
  { timestamp: 60000, open: 1, high: 1.2, low: 0.9, close: 1.1, volume: 10 },
  { timestamp: 120000, open: 1.1, high: 1.3, low: 1, close: 1.2, volume: 12 }
];
const metadata = { symbol: "EURUSD", timeframe: "M1", market: "REGULAR", source: "manual-csv" };

test("normalizes timestamped OHLCV with explicit provenance", () => {
  const result = normalizeBars(rows, metadata);
  assert.equal(result.valid, true);
  assert.equal(result.metadata.symbol, "EURUSD");
  assert.equal(result.quality.rows, 2);
  assert.equal(result.quality.gaps, 0);
});

test("rejects OTC/regular ambiguity and missing provenance", () => {
  assert.equal(normalizeBars(rows, { ...metadata, market: "UNKNOWN" }).valid, false);
  assert.equal(normalizeBars(rows, { symbol: "EURUSD" }).valid, false);
});

test("rejects unordered timestamps, duplicate bars and invalid OHLC", () => {
  assert.equal(normalizeBars([rows[1], rows[0]], metadata).valid, false);
  assert.equal(normalizeBars([rows[0], rows[0]], metadata).valid, false);
  assert.equal(normalizeBars([{ ...rows[0], high: 0.8 }, rows[1]], metadata).valid, false);
});

test("rejects an unclosed candle rather than treating it as final", () => {
  assert.equal(normalizeBars([rows[0], { ...rows[1], confirmed: false }], metadata).valid, false);
});

test("reports missing volume and detects timeframe gaps", () => {
  const result = normalizeBars([ { ...rows[0], volume: null }, { ...rows[1], timestamp: 240000 } ], metadata);
  assert.equal(result.quality.missingVolume, 1);
  assert.equal(result.quality.gaps, 1);
});

test("reconciliation prevents combining different symbols, markets or candle boundaries", () => {
  const a = normalizeBars(rows, metadata);
  const same = normalizeBars(rows, { ...metadata, source: "other-feed" });
  const otc = normalizeBars(rows, { ...metadata, market: "OTC" });
  assert.equal(reconcileSources(a, same).compatible, true);
  assert.equal(reconcileSources(a, otc).compatible, false);
});

test("timeframe parser supports seconds through days", () => {
  assert.equal(timeframeMilliseconds("30S"), 30000);
  assert.equal(timeframeMilliseconds("M1"), 60000);
  assert.equal(timeframeMilliseconds("H4"), 14400000);
  assert.equal(timeframeMilliseconds("5M"), 300000);
  assert.equal(timeframeMilliseconds("1H"), 3600000);
});

test("accepts synthetic DEMO as a separate provenance class", () => {
  const result = normalizeBars(rows, { ...metadata, market: "DEMO", source: "synthetic-only" });
  assert.equal(result.valid, true);
  assert.equal(result.metadata.market, "DEMO");
  assert.equal(reconcileSources(result, normalizeBars(rows, metadata)).compatible, false);
});
