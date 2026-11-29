import test from "node:test";
import assert from "node:assert/strict";
import {requestGeminiShadowReview} from "../gemini-shadow-review.js";
test("Gemini reviewer remains disabled without explicit configuration",async()=>{
 const r=await requestGeminiShadowReview({},{});assert.equal(r.status,"DISABLED");
});
