import test from "node:test";
import assert from "node:assert/strict";
import {buildDailyReview} from "../brain-review.js";

test("daily review reports verified mistakes without changing live decisions",()=>{
 const records=Array.from({length:10},(_,i)=>({
  id:String(i),symbol:"BTC",timeframe:"30m",strategy:"TREND",decision:"LONG",
  decidedAt:new Date(Date.UTC(2026,0,1)+i*1800000).toISOString(),
  outcome:i<6?"WRONG":"CORRECT",
  featureSnapshot:{regime:"SIDEWAYS",schema:"v2-shadow-features-1"}
 }));
 const report=buildDailyReview(records,"2026-11-29T02:27:00.000Z");
 assert.equal(report.sampleCounts.verified,10);
 assert.equal(report.sampleCounts.wrong,6);
 assert.equal(report.wrongCases.length,6);
 assert.equal(report.errorPatterns[0].total,10);
 assert.equal(report.lessons.length,1);
 assert.equal(report.liveDecisionImpact,false);
 assert.equal(report.mode,"RESEARCH_ONLY");
});

test("daily review clearly marks insufficient evidence",()=>{
 const report=buildDailyReview([{outcome:"WRONG"}],"2026-11-29T02:27:00.000Z");
 assert.match(report.dataNote,/নমুনা কম/);
 assert.equal(report.sampleCounts.winRatePct,null);
});
