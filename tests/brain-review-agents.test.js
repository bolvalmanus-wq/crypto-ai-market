import test from "node:test";
import assert from "node:assert/strict";
import {buildDailyReview} from "../brain-review.js";
test("daily review learns specialist performance only from verified outcomes",()=>{
 const records=Array.from({length:12},(_,i)=>({decision:"LONG",outcome:i<8?"CORRECT":"WRONG",aiCouncil:{consensus:"LONG",agents:[{name:"TREND_ANALYST",vote:"LONG"},{name:"VOLUME_ANALYST",vote:i%2?"SHORT":"LONG"}]}}));
 const report=buildDailyReview(records,"2026-11-29T02:27:00.000Z");
 const trend=report.specialistPerformance.find(x=>x.agent==="TREND_ANALYST");
 assert.equal(trend.votes,12);assert.equal(trend.accuracyPct,66.7);assert.equal(trend.evidenceStatus,"INSUFFICIENT_SAMPLES");
 assert.equal(report.consensusStats.evaluated,12);
});
