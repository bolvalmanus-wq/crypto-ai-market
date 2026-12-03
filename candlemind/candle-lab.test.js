import test from "node:test";
import assert from "node:assert/strict";
import { analyzeCandles, candleMetrics } from "./candle-lab.js";
import { STUDY_CATALOG, getStudyCatalog } from "./study-catalog.js";

test("candle metrics describe body, wick and close location",()=>{
  const m=candleMetrics({open:10,high:13,low:9,close:12});
  assert.equal(m.direction,"BULLISH");
  assert.equal(m.range,4);
  assert.equal(m.body,2);
  assert.ok(m.upperWickRatio>=0&&m.upperWickRatio<=1);
  assert.ok(m.lowerWickRatio>=0&&m.lowerWickRatio<=1);
});

test("candle lab detects engulfing candidates and keeps context caveat",()=>{
  const result=analyzeCandles([
    {open:12,high:12.5,low:9.5,close:10},
    {open:9.8,high:13,low:9.4,close:12.8}
  ]);
  assert.equal(result.valid,true);
  assert.ok(result.latest.patterns.some(p=>p.id==="bullish-engulfing"));
  assert.equal(result.latest.patterns.find(p=>p.id==="bullish-engulfing").contextRequired,true);
});

test("invalid OHLC rows are discarded safely",()=>{
  const result=analyzeCandles([{open:10,high:9,low:8,close:8.5}]);
  assert.equal(result.valid,false);
  assert.equal(result.candleCount,0);
});

test("study registry distinguishes implemented studies from planned studies",()=>{
  assert.ok(STUDY_CATALOG.length>=35);
  assert.ok(getStudyCatalog({status:"available"}).some(x=>x.id==="rsi"));
  assert.ok(getStudyCatalog({family:"candlestick"}).some(x=>x.id==="candlestick-patterns"));
  assert.ok(getStudyCatalog({status:"available"}).some(x=>x.id==="macd"));
  assert.ok(getStudyCatalog({status:"planned"}).some(x=>x.id==="hma"));
});
