import test from "node:test";
import assert from "node:assert/strict";
import {runAICouncil} from "../ai-council.js";
function frame(dir=1){
 return {valid:true,emaSlope:dir*.4,ema20GapPct:dir*.3,ema50GapPct:dir*.2,plusDI:dir>0?35:10,minusDI:dir>0?10:35,rsi:dir>0?64:36,supertrend:dir>0?"UP":"DOWN",ichimokuBull:dir>0,ichimokuBear:dir<0,relativeVolume:1.8,donchianDistancePct:dir*30,closePosition:dir*.7,candleBodyPct:dir*.3,vwapDistancePct:dir*.2,atrPct:.7,atrPercentile:40,choppiness:45};
}
test("council returns auditable shadow votes for valid multi-timeframe features",()=>{
 const f=frame(1),result=runAICouncil({frames:{"4h":f,"1h":f,"30m":f,entry:f}});
 assert.equal(result.available,true);
 assert.equal(result.mode,"SHADOW_ONLY");
 assert.equal(result.agents.length,5);
 assert.equal(result.consensus,"LONG");
 assert.ok(result.agreementPct>=80);
 assert.match(result.confidenceMeaning,/not calibrated|calibrated win probability/i);
});
test("council refuses to manufacture a vote when feature frames are incomplete",()=>{
 const result=runAICouncil({frames:{"4h":frame(1),"1h":null,"30m":frame(1),entry:frame(1)}});
 assert.equal(result.available,false);
 assert.equal(result.consensus,"NEUTRAL");
});
test("council reports disagreement and high volatility without overriding decisions",()=>{
 const bull=frame(1),bear=frame(-1),volatile=frame(1);volatile.atrPercentile=98;
 const result=runAICouncil({frames:{"4h":bull,"1h":bear,"30m":bull,entry:volatile}});
 assert.equal(result.mode,"SHADOW_ONLY");
 assert.equal(result.highRisk,true);
 assert.equal(typeof result.conflict,"boolean");
});
