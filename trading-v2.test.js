import test from "node:test";
import assert from "node:assert/strict";
import { strategyScores } from "./trading-v2.js";

const base={
  valid:true,
  last:{open:100,high:101,low:98,close:100.8},
  bull:false,bear:false,ema20:100,ema50:101,ema200:102,atr:2,
  rsi:48,cci:0,vwap:100,adx:18,relativeVolume:1,
  emaSlope:0,supertrend:"DOWN",ichimokuBull:false,ichimokuBear:false,
  donchianHigh:110,donchianLow:90,low20:98,high20:110,
  keltnerUpper:104,keltnerLower:96,atrPercentile:50
};

test("liquidity reversal requires a sweep plus independent structure/candle confirmation",()=>{
  const swept={...base,last:{...base.last,high:101,low:96,close:100.8}};
  const weak=strategyScores(swept,"MIXED",{structure:{liquiditySweepLow:true}});
  assert.equal(weak.reversal.direction,0,"a sweep alone must not trigger");
  const confirmed=strategyScores(swept,"MIXED",{
    structure:{liquiditySweepLow:true,chochBull:true},
    candle:{bullishPin:true,lowerWickPct:.62,closePosition:.55},
    dataAvailability:{tradeDelta:false}
  });
  assert.equal(confirmed.reversal.direction,1);
  assert.ok(confirmed.reversal.score>=84);
});

test("real taker-flow opposing momentum suppresses continuation setup",()=>{
  const trend={...base,bull:true,emaSlope:.3,adx:30,relativeVolume:1.2,rsi:62,
    last:{open:100,high:103,low:99,close:102},vwap:100,supertrend:"UP",ichimokuBull:true};
  const ti={dataAvailability:{tradeDelta:true},volume:{realDeltaPct:-.2}};
  assert.equal(strategyScores(trend,"STRONG_BULLISH",ti).momentum.direction,0);
});

test("volatility compression requires stronger breakout participation",()=>{
  const breakout={...base,last:{open:108,high:113,low:107,close:112},donchianHigh:110,donchianLow:90,
    relativeVolume:1.35,atrPercentile:12};
  assert.equal(strategyScores(breakout,"MIXED",{volatility:{atrPct:1}}).breakout.direction,0);
  breakout.relativeVolume=1.6;
  assert.equal(strategyScores(breakout,"MIXED",{volatility:{atrPct:1}}).breakout.direction,1);
});

test("missing exchange derivatives do not create synthetic flow or funding signals",()=>{
  const result=strategyScores(base,"MIXED",{});
  assert.equal(result.reversal.direction,0);
  assert.equal(result.momentum.direction,0);
  assert.ok(result.reversal.evidence.some(x=>x.includes("No real trade-delta feed")));
});

test("candle pressure estimates buyer/seller control and next-candle bias without claiming certainty",()=>{
  const buyer=strategyScores({...base,last:{open:99,high:103,low:98,close:102.8},relativeVolume:1.8},"MIXED",{
    candle:{bullishEngulfing:true},volume:{volumePressureProxy:.7,obvSlope:.4},
    dataAvailability:{tradeDelta:false}
  }).candlePressure;
  assert.equal(buyer.bias,"BUYER_PRESSURE");
  assert.equal(buyer.nextCandle,"CONTINUATION_BIAS");
  assert.ok(buyer.buyerScore>buyer.sellerScore);
  const seller=strategyScores({...base,last:{open:102,high:103,low:98,close:98.2},relativeVolume:1.8},"MIXED",{
    candle:{bearishEngulfing:true},volume:{volumePressureProxy:-.7,obvSlope:-.4},
    dataAvailability:{tradeDelta:false}
  }).candlePressure;
  assert.equal(seller.bias,"SELLER_PRESSURE");
  assert.equal(seller.nextCandle,"CONTINUATION_BIAS");
  assert.ok(seller.sellerScore>seller.buyerScore);
});

test("neutral candle pressure remains indecisive when there is no directional evidence",()=>{
  const neutral={...base,last:{open:100,high:102,low:98,close:100},relativeVolume:1};
  const result=strategyScores(neutral,"MIXED",{}).candlePressure;
  assert.equal(result.bias,"BALANCED");
  assert.equal(result.nextCandle,"INDECISIVE");
});
