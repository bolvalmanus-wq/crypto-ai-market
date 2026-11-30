import test from "node:test";
import assert from "node:assert/strict";
import {normalizeBybitKlines,classifyHistoricalOutcome,mapWithConcurrency,historicalStrategyCandidates} from "../historical-brain-backfill.js";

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

test("historical download pool never exceeds its concurrency limit and preserves order",async()=>{
 let active=0,maximum=0;
 const values=await mapWithConcurrency([1,2,3,4,5],2,async value=>{
  active++;maximum=Math.max(maximum,active);
  await Promise.resolve();
  active--;return value*2;
 });
 assert.equal(maximum,2);
 assert.deepEqual(values,[2,4,6,8,10]);
});

test("replay creates separate verified candidates for every active V2 strategy",()=>{
 const frame={valid:true,atr:1,traderIntelligence:{schema:"trader-intelligence-v1",valid:true}};
 const result={
  selectedStrategy:"TREND",
  featureSnapshot:{schema:"v2-shadow-features-1",candidateDirection:"LONG",frames:{"4h":frame,"1h":frame,"30m":frame,entry:frame}},
  strategies:{
   trend:{direction:1,score:78},
   breakout:{direction:-1,score:82},
   range:{direction:0,score:0},
   reversal:{direction:1,score:84},
   momentum:{direction:0,score:0}
  }
 };
 const candidates=historicalStrategyCandidates(result);
 assert.deepEqual(candidates.map(x=>[x.strategy,x.direction]),[["TREND",1],["BREAKOUT",-1],["REVERSAL",1]]);
 assert.equal(candidates[1].featureSnapshot.candidateDirection,"SHORT");
 assert.equal(candidates[1].featureSnapshot.selectedStrategy,"BREAKOUT");
});
