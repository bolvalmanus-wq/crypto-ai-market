import test from "node:test";
import assert from "node:assert/strict";
import { parseTimestamp, parseCsv, normalizeImportedRows, parseCandleFile } from "./import.js";

test("normalizes Unix seconds, milliseconds and ISO timestamps", () => {
  assert.equal(parseTimestamp(1700000000), 1700000000000);
  assert.equal(parseTimestamp(1700000000000), 1700000000000);
  assert.equal(parseTimestamp("2024-01-01T00:00:00Z"), Date.parse("2024-01-01T00:00:00Z"));
  assert.ok(Number.isNaN(parseTimestamp("not-a-date")));
});

test("parses CSV with quoted fields and optional volume", () => {
  const rows = parseCsv('timestamp,open,high,low,close,volume,source\n1700000000,1,2,0.5,1.5,,"chart, export"\n1700000060,1.5,2,1,1.8,,ok');
  assert.equal(rows.length, 2);
  assert.equal(rows[0].source, "chart, export");
  const bars = normalizeImportedRows(rows);
  assert.equal(bars[0].timestamp, 1700000000000);
  assert.equal(bars[0].volume, null);
});

test("accepts JSON arrays and bars objects", () => {
  const rows = [{ timestamp: "2024-01-01T00:00:00Z", open: 1, high: 2, low: 1, close: 1.5 }];
  assert.equal(parseCandleFile(JSON.stringify({ bars: rows }), "sample.json").length, 1);
});

test("rejects malformed or incomplete input", () => {
  assert.throws(() => parseCsv("timestamp,open,high,low,close\n1,1,2,0,1"), /at least two/);
  assert.throws(() => parseCsv("timestamp,open,high,low,close\n1,1,2,0,1\n2,1,2,0,1,extra"), /more fields/);
  assert.throws(() => normalizeImportedRows([{ timestamp: "bad", open: 1, high: 2, low: 0, close: 1 }]), /invalid timestamp/);
  assert.throws(() => normalizeImportedRows([{ timestamp: 1, open: 1, high: 2, low: 0, close: 1, volume: -1 }]), /invalid volume/);
});
