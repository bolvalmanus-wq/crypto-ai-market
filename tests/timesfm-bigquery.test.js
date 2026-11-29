import test from "node:test";
import assert from "node:assert/strict";
import {contextSize,makeForecastSql,forecastWithGoogleTimesFM} from "../timesfm-bigquery.js";
test("TimesFM selects a supported context window no larger than available history",()=>{
 assert.equal(contextSize(63),0);assert.equal(contextSize(64),64);assert.equal(contextSize(300),256);assert.equal(contextSize(2048),2048);assert.equal(contextSize(20000),15360);
});
test("TimesFM query includes only numeric values and requests the documented BigQuery model",()=>{
 const sql=makeForecastSql([{time:1800000,close:65000},{time:3600000,close:65100},{time:5400000,close:65200}],3,64);
 assert.match(sql,/AI\.FORECAST/);assert.match(sql,/model => 'TimesFM 2\.5'/);assert.match(sql,/horizon => 3/);assert.match(sql,/TIMESTAMP_MILLIS\(1800000\)/);
 assert.throws(()=>makeForecastSql([{time:"0); DROP TABLE x; --",close:2}],1,64),/Invalid/);
});
test("TimesFM integration is safely disabled without explicit Google Cloud credentials",async()=>{
 const result=await forecastWithGoogleTimesFM({}, {bars:[],timeframe:"30m"});
 assert.equal(result.status,"DISABLED");assert.equal(result.provider,"GOOGLE_BIGQUERY_TIMESFM");
});
