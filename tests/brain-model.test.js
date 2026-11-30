import test from "node:test";
import assert from "node:assert/strict";
import {brainFeatures,trainBrainModel,predictBrainModel} from "../brain-model.js";

function sample(i,label,direction=i%2===0?1:-1){
 const aligned=label?direction:-direction;
 const rsi=aligned>0?68:32, slope=aligned*.35;
 const frame={valid:true,traderIntelligence:{schema:"trader-intelligence-v1",valid:true},emaSlope:slope,ema20GapPct:slope,ema50GapPct:slope*.8,ema200GapPct:slope*.6,adx:28,plusDI:aligned>0?35:12,minusDI:aligned>0?12:35,choppiness:42,atrPct:.8,atrPercentile:35,rsi,cci:aligned>0?110:-110,relativeVolume:1.8,vwapDistancePct:aligned*.2,donchianDistancePct:aligned*25,closePosition:aligned*.7,candleBodyPct:aligned*.25,supertrend:aligned>0?"UP":"DOWN",ichimokuBull:aligned>0,ichimokuBear:aligned<0,bull:aligned>0,bear:aligned<0};
 return {id:String(i),symbol:"BTC",timeframe:i%3===0?"1h":"30m",strategy:"TREND",decidedAt:new Date(Date.UTC(2026,0,1)+i*1800000).toISOString(),outcome:label?"CORRECT":"WRONG",featureSnapshot:{schema:"v2-shadow-features-1",candidateDirection:direction>0?"LONG":"SHORT",regime:aligned>0?"STRONG_BULLISH":"STRONG_BEARISH",spreadPct:.02,scoreBreakdown:{trend:25,structure:20,momentum:15,volume:15,multiTimeframe:15,regime:10},frames:{"4h":frame,"1h":frame,"30m":frame,entry:frame}}};
}

test("brain feature vector is fixed-width and direction-aware",()=>{
 const a=brainFeatures(sample(1,1)),b=brainFeatures(sample(2,0));
 assert.ok(Array.isArray(a));assert.equal(a.length,b.length);assert.notDeepEqual(a,b);
});
test("brain waits for enough verified historical outcomes",()=>{
 const result=trainBrainModel(Array.from({length:50},(_,i)=>sample(i,i%2)),Date.UTC(2026,1,1));
 assert.equal(result.status.status,"COLLECTING_DATA");assert.equal(result.model,null);
});
test("brain trains only after chronological validation beats baseline",()=>{
 const records=Array.from({length:520},(_,i)=>sample(i,i%2));
 const result=trainBrainModel(records,Date.UTC(2026,1,1));
 assert.equal(result.status.status,"SHADOW_MODEL_READY");
 assert.ok(result.status.validation.balancedAccuracy>=.55);
 assert.ok(result.status.validation.byDirection.LONG.samples>=12);
 assert.ok(result.status.validation.byDirection.SHORT.samples>=12);
 assert.ok(result.status.validation.brier<result.status.validation.baselineBrier);
 assert.equal(result.status.validation.calibrationBins.length,5);
 assert.ok(result.status.validation.bySymbol.BTC.samples>0);
 assert.ok(result.status.validation.byTimeframe["30m"].samples>0);
 const prediction=predictBrainModel(result.model,sample(300,1));
 assert.ok(prediction.scorePct>50);
 assert.equal(prediction.meaning.includes("not a calibrated win probability"),true);
});
test("brain prediction is unavailable for incompatible schema",()=>{
 assert.equal(predictBrainModel(null,sample(1,1)),null);
});

test("brain refuses to train on one-sided SHORT/LONG-only history",()=>{
 const records=Array.from({length:520},(_,i)=>sample(i,i%2,1));
 const result=trainBrainModel(records,Date.UTC(2026,1,1));
 assert.equal(result.status.status,"COLLECTING_DATA");
 assert.equal(result.status.shortCandidates,0);
 assert.equal(result.model,null);
});

test("brain distinguishes missing historical spread from a measured spread",()=>{
 const record=sample(999,1);
 const measured=brainFeatures(record);
 record.featureSnapshot.spreadPct=null;
 const missing=brainFeatures(record);
 assert.equal(measured[12],1);
 assert.equal(missing[12],0);
});

test("brain excludes duplicate historical/live observations for the same candle",()=>{
 const paper=Array.from({length:520},(_,i)=>sample(i,i%2));
 const historical=paper.map((r,i)=>({...r,id:"history-"+i,historical:true,
   featureSnapshot:{...r.featureSnapshot,spreadPct:null}}));
 const result=trainBrainModel([...historical,...paper],Date.UTC(2026,1,1));
 assert.equal(result.status.status,"SHADOW_MODEL_READY");
 assert.equal(result.status.samples,520);
 assert.equal(result.status.duplicateSamplesExcluded,520);
});

test("brain can use up to 4000 recent verified samples",()=>{
 const records=Array.from({length:4500},(_,i)=>sample(i,i%2));
 const result=trainBrainModel(records,Date.UTC(2026,1,1));
 assert.equal(result.status.samples,4000);
 assert.equal(result.status.maximumTrainingSamples,4000);
 assert.equal(result.model?.samples,4000);
});

test("brain distinguishes all supported historical assets with one-hot identity",()=>{
 const eth=sample(700,1);eth.symbol="ETH";
 const xrp=sample(701,0);xrp.symbol="XRP";
 const ethFeatures=brainFeatures(eth),xrpFeatures=brainFeatures(xrp);
 assert.ok(ethFeatures&&xrpFeatures);
 assert.deepEqual(ethFeatures.slice(-4),[0,1,0,0]);
 assert.deepEqual(xrpFeatures.slice(-4),[0,0,0,1]);
 assert.equal(brainFeatures({...sample(702,1),symbol:"UNKNOWN"}),null);
});

test("brain keeps distinct strategy examples from the same candle without timestamp leakage",()=>{
 const a=sample(1000,1,1),b={...sample(1000,1,1),strategy:"BREAKOUT"};
 const result=trainBrainModel(Array.from({length:520},(_,i)=>sample(i,i%2)).concat(a,b),Date.UTC(2026,1,1));
 assert.equal(result.status.status,"SHADOW_MODEL_READY");
 assert.equal(result.status.samples,522);
 assert.equal(result.status.duplicateSamplesExcluded,0);
 assert.ok(result.status.uniqueCandles<result.status.samples);
 assert.ok(result.status.validationSamples>0);
});
