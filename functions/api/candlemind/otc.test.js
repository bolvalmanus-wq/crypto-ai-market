import test from "node:test";
import assert from "node:assert/strict";
import { normalizePocketOptionCandles, BROKER_CLOCK_OFFSET_SECONDS } from "./otc.js";

test("converts documented broker UTC+2 candle times to UTC milliseconds",()=>{
 const now=Date.UTC(2026,0,1,0,5);
 const result=normalizePocketOptionCandles({candles:[
  {time:Date.UTC(2026,0,1,2,0)/1000,open:1,high:1.2,low:.9,close:1.1,volume:10},
  {time:Date.UTC(2026,0,1,2,1)/1000,open:1.1,high:1.3,low:1,close:1.2,volume:12}
 ]},60,now);
 assert.equal(BROKER_CLOCK_OFFSET_SECONDS,7200);
 assert.equal(result[0].timestamp,Date.UTC(2026,0,1,0,0));
 assert.equal(result.length,2);
});

test("drops forming, malformed and invalid OHLC candles and deduplicates timestamps",()=>{
 const now=Date.UTC(2026,0,1,0,3);
 const t=Date.UTC(2026,0,1,2,0)/1000;
 const bars=normalizePocketOptionCandles({candles:[
  {time:t,open:1,high:2,low:.5,close:1.5},
  {time:t,open:1,high:2,low:.5,close:1.6},
  {time:t+60,open:1.5,high:1.7,low:1.4,close:1.6},
  {time:t+120,open:1,high:.8,low:.9,close:1},
  {time:"bad",open:1,high:2,low:.5,close:1.5}
 ]},60,now);
 assert.equal(bars.length,2);
 assert.equal(bars[0].close,1.6);
 assert.ok(bars.every(x=>x.confirmed));
});

test("rejects unsupported timeframe and insufficient closed data",()=>{
 assert.throws(()=>normalizePocketOptionCandles({candles:[]},7),/Unsupported/);
 assert.throws(()=>normalizePocketOptionCandles({candles:[]},60),/fewer than two/);
});
