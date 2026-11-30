import test from "node:test";
import assert from "node:assert/strict";
import { extractTraderIntelligence } from "./trader-intelligence.js";
import { brainFeatures } from "./brain-model.js";

function makeBars(count=80){
  const bars=[];let close=100;
  for(let i=0;i<count;i++){
    const open=close;
    close+=i%7===0?-.18:.32;
    const high=Math.max(open,close)+.22,low=Math.min(open,close)-.2;
    bars.push({time:1700000000000+i*1800000,open,high,low,close,volume:1000+(i%9)*120,confirmed:true});
  }
  return bars;
}

test("extracts candle, structure, liquidity, imbalance and volatility intelligence",()=>{
  const result=extractTraderIntelligence(makeBars());
  assert.equal(result.schema,"trader-intelligence-v1");
  assert.equal(result.valid,true);
  for(const key of ["candle","structure","imbalance","volume","volatility","execution","derivatives","dataAvailability"])
    assert.ok(result[key],key+" section should exist");
  assert.ok(Number.isFinite(result.candle.closePosition));
  assert.ok(Number.isFinite(result.structure.priorSwingHigh));
  assert.ok(Number.isFinite(result.volatility.atrPct));
  assert.equal(result.volume.realDelta,null,"OHLCV must not be misrepresented as real trade delta");
  assert.equal(result.dataAvailability.tradeDelta,false);
});

test("uses exchange orderbook and taker buy/sell data only when supplied",()=>{
  const result=extractTraderIntelligence(makeBars(),{
    orderbook:{bids:[[100,8],[99.9,5]],asks:[[100.1,4],[100.2,3]]},
    tradeFlow:{buyVolume:140,sellVolume:60,sampleCount:100,source:"BYBIT_RECENT_EXECUTED_TRADES"},
    fundingHistory:[{rate:0.0001}],
    openInterest30m:[{value:1000},{value:1050}],
    longShort30m:[{long:.57}]
  });
  assert.equal(result.dataAvailability.orderbook,true);
  assert.equal(result.dataAvailability.tradeDelta,true);
  assert.ok(result.execution.orderbookImbalance>0);
  assert.equal(result.volume.realDelta,80);
  assert.ok(result.derivatives.oiChangePct>0);
  assert.equal(result.derivatives.longRatio,.57);
});

test("brain feature vector consumes the new intelligence fields",()=>{
  const intelligence=extractTraderIntelligence(makeBars());
  const frames={};
  for(const tf of ["4h","1h","30m","entry"])frames[tf]={valid:true,relativeVolume:1.2,traderIntelligence:intelligence};
  const features=brainFeatures({
    symbol:"BTC",timeframe:"30m",strategy:"TREND",
    featureSnapshot:{schema:"v2-shadow-features-1",candidateDirection:"LONG",frames,scoreBreakdown:{}}
  });
  assert.ok(Array.isArray(features));
  assert.ok(features.length>150,"new trader-intelligence fields should be part of the model vector");
  assert.ok(features.every(Number.isFinite));
});

test("insufficient candle history returns a safe invalid snapshot",()=>{
  const result=extractTraderIntelligence(makeBars(12));
  assert.equal(result.valid,false);
  assert.match(result.reason,/30/);
});

test("v4 brain excludes legacy snapshots without trader-intelligence features",()=>{
  const legacy=brainFeatures({
    symbol:"BTC",timeframe:"30m",strategy:"TREND",
    featureSnapshot:{schema:"v2-shadow-features-1",candidateDirection:"LONG",frames:{},scoreBreakdown:{}}
  });
  assert.equal(legacy,null);
});
