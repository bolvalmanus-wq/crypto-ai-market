import test from "node:test";
import assert from "node:assert/strict";
import { replayCandles, classifyOutcome, chronologicalSplit } from "./replay.js";

const bars = [
  { timestamp: 1, open: 10, high: 11, low: 9, close: 9.5, volume: 100 },
  { timestamp: 2, open: 9.4, high: 10, low: 9, close: 9.9, volume: 110 },
  { timestamp: 3, open: 9.9, high: 11, low: 9.8, close: 10.8, volume: 120 },
  { timestamp: 4, open: 10.8, high: 11, low: 10, close: 10.1, volume: 130 },
  { timestamp: 5, open: 10.1, high: 10.5, low: 9.8, close: 10.4, volume: 140 },
  { timestamp: 6, open: 10.4, high: 11.2, low: 10.3, close: 11.1, volume: 150 }
];

test("classifies next candle direction and flat threshold", () => {
  assert.equal(classifyOutcome({ open: 1, close: 2 }, 0.1), "UP");
  assert.equal(classifyOutcome({ open: 2, close: 1 }, 0.1), "DOWN");
  assert.equal(classifyOutcome({ open: 1, close: 1.02 }, 0.03), "FLAT");
});

test("replay labels each candle with exactly the following candle outcome", () => {
  const result = replayCandles(bars, { minMoveAbs: 0 });
  assert.equal(result.valid, true);
  assert.equal(result.records.length, bars.length - 1);
  assert.equal(result.records[0].timestamp, bars[0].timestamp);
  assert.equal(result.records[0].nextTimestamp, bars[1].timestamp);
  assert.equal(result.records[0].nextOutcome, "UP");
  assert.ok(result.records[0].signal);
  assert.ok(result.records.every(record => ["BUY", "SELL", "ANALYZING"].includes(record.signal.action)));
  assert.equal(result.signalStats.evaluated, result.signalStats.buy + result.signalStats.sell);
  assert.ok(result.signalStatsBySplit.test);
  assert.equal(result.methodology.lookAheadFeatures, false);
  assert.equal(result.market, "unspecified");
});

test("features for earlier candles do not change when future candles are appended", () => {
  const first = replayCandles(bars.slice(0, 4), { minMoveAbs: 0 });
  const extended = replayCandles(bars, { minMoveAbs: 0 });
  assert.deepEqual(first.records[1].features, extended.records[1].features);
  assert.deepEqual(first.records[1].signal, extended.records[1].signal);
});

test("invalid and undersized datasets are rejected", () => {
  assert.equal(replayCandles([{ open: 2, high: 1, low: 0, close: 1 }]).valid, false);
  assert.equal(replayCandles([bars[0]]).valid, false);
});

test("pattern statistics expose sample counts and nullable hit rate", () => {
  const result = replayCandles(bars, { minMoveAbs: 0 });
  assert.ok(Array.isArray(result.patternStats));
  for (const item of result.patternStats) {
    assert.equal(item.samples, item.correct + item.incorrect + item.flat);
    assert.ok(item.hitRate === null || (item.hitRate >= 0 && item.hitRate <= 1));
  }
});

test("maxBars bounds replay workload", () => {
  const result = replayCandles(bars, { maxBars: 3, minMoveAbs: 0 });
  assert.equal(result.candleCount, 3);
  assert.equal(result.records.length, 2);
});

test("chronological split preserves order and isolates final test segment", () => {
  const records = Array.from({ length: 20 }, (_, index) => ({ index }));
  const split = chronologicalSplit(records);
  assert.equal(split.shuffled, false);
  assert.equal(split.train[0].index, 0);
  assert.equal(split.validation[0].index, split.train.length);
  assert.equal(split.test.at(-1).index, 19);
  assert.equal(split.train.length + split.validation.length + split.test.length, 20);
});

test("chronological split rejects invalid ratios", () => {
  assert.throws(() => chronologicalSplit(bars, { train: 0.8, validation: 0.2 }), RangeError);
});

test("replay retains explicit market, timeframe and source provenance", () => {
  const result = replayCandles(bars, { market: "OTC", timeframe: "M1", source: "manual-import" });
  assert.equal(result.market, "OTC");
  assert.equal(result.timeframe, "M1");
  assert.equal(result.source, "manual-import");
});

test("zero-valued OHLC is handled consistently by both validators", () => {
  const result = replayCandles([
    { open: 0, high: 1, low: 0, close: 0.5 },
    { open: 0.5, high: 1, low: 0.2, close: 0.8 }
  ]);
  assert.equal(result.valid, true);
  assert.equal(result.records.length, 1);
});
