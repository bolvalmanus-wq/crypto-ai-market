import test from "node:test";
import assert from "node:assert/strict";
import { sma, ema, wma, rsi, atr, macd, stochastic, bollinger, analyzeStudies } from "./indicators.js";

const bars=Array.from({length:60},(_,i)=>({open:100+i,high:102+i,low:99+i,close:101+i,volume:1000+i}));

test("SMA, EMA and WMA align to input indexes and seed after warmup",()=>{
  assert.equal(sma([1,2,3,4],3)[2],2);
  assert.equal(ema([1,2,3,4],3)[1],null);
  assert.equal(ema([1,2,3,4],3)[2],2);
  assert.equal(wma([1,2,3],3)[2],14/6);
});

test("RSI handles monotonic gains and flat prices",()=>{
  assert.equal(rsi(Array.from({length:16},(_,i)=>i+1),14)[14],100);
  assert.equal(rsi(Array(16).fill(5),14)[14],50);
});

test("ATR, MACD, stochastic and Bollinger return aligned series",()=>{
  assert.equal(atr(bars,14).length,bars.length);
  assert.equal(macd(bars.map(b=>b.close)).macd.length,bars.length);
  assert.equal(stochastic(bars,14,3).k.length,bars.length);
  assert.equal(bollinger(bars.map(b=>b.close),20,2).upper.length,bars.length);
  assert.ok(Number.isFinite(bollinger(bars.map(b=>b.close),20,2).percentB.at(-1)));
});

test("study analysis rejects malformed input and returns latest feature snapshot",()=>{
  assert.equal(analyzeStudies([{open:2,high:1,low:0,close:1}]).valid,false);
  const result=analyzeStudies(bars);
  assert.equal(result.valid,true);
  assert.equal(result.candleCount,60);
  assert.equal(result.latest.rsi,100);
  assert.ok(Number.isFinite(result.latest.macd.macd));
});
