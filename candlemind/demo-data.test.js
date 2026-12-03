import test from "node:test";
import assert from "node:assert/strict";
import { createDemoBars } from "./demo-data.js";
test("creates deterministic, chronological synthetic candles with valid OHLCV",()=>{
 const a=createDemoBars({count:240}),b=createDemoBars({count:240});
 assert.deepEqual(a,b);assert.equal(a.length,240);
 for(let i=0;i<a.length;i++){const x=a[i];assert.ok(x.high>=Math.max(x.open,x.close));assert.ok(x.low<=Math.min(x.open,x.close));assert.ok(x.volume>=0);if(i)assert.equal(x.timestamp-a[i-1].timestamp,60000);}
});
test("rejects too-short and excessively large demo datasets",()=>{
 assert.throws(()=>createDemoBars({count:1}),/between 2 and 10000/);
 assert.throws(()=>createDemoBars({count:10001}),/between 2 and 10000/);
});
