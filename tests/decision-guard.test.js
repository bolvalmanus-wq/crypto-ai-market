import test from "node:test";
import assert from "node:assert/strict";
import { evaluateRecentLossGuard } from "../decision-guard.js";

const now = Date.parse("2026-11-29T12:00:00.000Z");
const rows = outcomes => outcomes.map((outcome,i)=>({
  decision:"SHORT",outcome,
  decidedAt:new Date(now-(outcomes.length-i)*10*60*1000).toISOString(),
  evaluatedAt:new Date(now-(outcomes.length-i)*10*60*1000).toISOString()
}));

test("blocks a direction after at least five wrong in the latest six verified outcomes",()=>{
  const result=evaluateRecentLossGuard(rows(["WRONG","WRONG","WRONG","WRONG","WRONG","CORRECT"]),"SHORT",now);
  assert.equal(result.blocked,true);
  assert.equal(result.sampleSize,6);
  assert.equal(result.wrong,5);
});

test("does not block when evidence is small or balanced",()=>{
  assert.equal(evaluateRecentLossGuard(rows(["WRONG","WRONG","WRONG"]),"SHORT",now).blocked,false);
  assert.equal(evaluateRecentLossGuard(rows(["WRONG","WRONG","WRONG","CORRECT","CORRECT","CORRECT"]),"SHORT",now).blocked,false);
});

test("does not block the opposite direction",()=>{
  assert.equal(evaluateRecentLossGuard(rows(["WRONG","WRONG","WRONG","WRONG","WRONG","WRONG"]),"LONG",now).blocked,false);
});

test("the safety pause expires after one hour",()=>{
  const data=rows(["WRONG","WRONG","WRONG","WRONG","WRONG","WRONG"]);
  assert.equal(evaluateRecentLossGuard(data,"SHORT",now+61*60*1000).blocked,false);
});

test("does not use outcomes older than 24 hours",()=>{
  const old=rows(["WRONG","WRONG","WRONG","WRONG","WRONG","WRONG"]).map(r=>({...r,decidedAt:"2026-11-27T00:00:00.000Z",evaluatedAt:"2026-11-27T00:00:00.000Z"}));
  assert.equal(evaluateRecentLossGuard(old,"SHORT",now).blocked,false);
});

test("scopes a losing streak to the same symbol, timeframe and regime",()=>{
 const scoped=outcomes(["WRONG","WRONG","WRONG","WRONG","WRONG","WRONG"]).map(r=>({...r,symbol:"BTC",timeframe:"30m",indicatorSnapshot:{regime:"SIDEWAYS"}}));
 assert.equal(evaluateRecentLossGuard(scoped,"SHORT",now,{symbol:"BTC",timeframe:"30m",regime:"SIDEWAYS"}).blocked,true);
 assert.equal(evaluateRecentLossGuard(scoped,"SHORT",now,{symbol:"SOL",timeframe:"30m",regime:"SIDEWAYS"}).blocked,false);
 assert.equal(evaluateRecentLossGuard(scoped,"SHORT",now,{symbol:"BTC",timeframe:"1h",regime:"SIDEWAYS"}).blocked,false);
 assert.equal(evaluateRecentLossGuard(scoped,"SHORT",now,{symbol:"BTC",timeframe:"30m",regime:"STRONG_BEARISH"}).blocked,false);
});
