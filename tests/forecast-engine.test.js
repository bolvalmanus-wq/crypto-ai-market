import test from "node:test";
import assert from "node:assert/strict";
import {forecastMarket} from "../forecast-engine.js";
function frame(dir=1){return {valid:true,emaSlope:dir*.5,ema20GapPct:dir*.3,ema50GapPct:dir*.2,ema200GapPct:dir*.1,plusDI:dir>0?32:12,minusDI:dir>0?12:32,rsi:dir>0?64:36,donchianDistancePct:dir*25,candleBodyPct:dir*.4,atrPercentile:40};}
test("forecast baseline returns directional context for valid aligned frames",()=>{
 const f=frame(1),r=forecastMarket({"4h":f,"1h":f,"30m":f});
 assert.equal(r.available,true);assert.equal(r.direction,"LONG");assert.equal(r.model,"LOCAL_BASELINE_NOT_TIMESFM");assert.ok(r.agreementPct>=90);
});
test("forecast baseline refuses missing timeframes",()=>{
 const r=forecastMarket({"4h":frame(1),"1h":null,"30m":frame(1)});
 assert.equal(r.available,false);assert.equal(r.direction,"NEUTRAL");
});
test("forecast baseline identifies high volatility without promising win probability",()=>{
 const f=frame(-1);f.atrPercentile=95;const r=forecastMarket({"4h":f,"1h":f,"30m":f});
 assert.equal(r.direction,"SHORT");assert.equal(r.riskFlag,true);assert.match(r.probabilityMeaning,/not calibrated/);
});
