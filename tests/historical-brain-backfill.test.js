import test from "node:test";
import assert from "node:assert/strict";
import {normalizeBybitKlines,classifyHistoricalOutcome} from "../historical-brain-backfill.js";

test("normalizes Bybit candles in chronological order and drops incomplete/invalid rows",()=>{
 const now=20_000_000;
 const rows=[
  [7_200_000,"100","102","99","101","10"],
  [3_600_000,"100","101","98","100","8"],
  [9_000_000,"100","102","99","101","10"],
  [10_000_000,"100","101","99","100","10"],
  [1_800_000,"0","1","0","1","1"]
 ];
 const bars=normalizeBybitKlines(rows,3_600_000,now);
 assert.deepEqual(bars.map(x=>x.time),[3_600_000,7_200_000,9_000_000,10_000_000]);
 assert.ok(bars.every(x=>x.confirmed));
});

test("labels LONG and SHORT using stop, target, friction and next candle",()=>{
 const longWin=classifyHistoricalOutcome({direction:1,entryPrice:100,atr:1,futureBar:{high:104,low:99,close:103}});
 assert.equal(longWin.outcome,"CORRECT");
 assert.ok(Math.abs(longWin.pnlPct-2.82)<1e-9);
 const shortLoss=classifyHistoricalOutcome({direction:-1,entryPrice:100,atr:1,futureBar:{high:102,low:98,close:99}});
 assert.equal(shortLoss.outcome,"WRONG");
 assert.ok(Math.abs(shortLoss.pnlPct+1.68)<1e-9);
});

test("excludes ambiguous stop and target touches in the same candle",()=>{
 const result=classifyHistoricalOutcome({direction:1,entryPrice:100,atr:1,futureBar:{high:104,low:98,close:101}});
 assert.equal(result.outcome,"UNVERIFIED");
});

test("rejects malformed candidate inputs",()=>{
 assert.equal(classifyHistoricalOutcome({direction:0,entryPrice:100,atr:1,futureBar:{high:101,low:99,close:100}}).outcome,"UNVERIFIED");
});
