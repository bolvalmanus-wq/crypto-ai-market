import test from "node:test";
import assert from "node:assert/strict";
import {evaluateLiveBrainGate,isValidatedLiveBrain} from "../live-brain-gate.js";
const readyModel={schema:"v2-brain-features-7",samples:4000,validation:{samples:80,balancedAccuracy:.58,
  logLoss:.62,baselineLogLoss:.68,brier:.21,baselineBrier:.24,
  byDirection:{LONG:{samples:20,accuracy:.55},SHORT:{samples:20,accuracy:.56}}}};
test("brain is not allowed into live gate before all 4000 samples and full validation",()=>{
 const model={...readyModel,samples:3999};
 assert.equal(isValidatedLiveBrain(model),false);
 const gate=evaluateLiveBrainGate({decision:"LONG",model,brainCandidateDirection:"LONG",prediction:{scorePct:80}});
 assert.equal(gate.applied,false);assert.equal(gate.decision,"LONG");
});
test("validated brain can only preserve a matching production direction",()=>{
 const gate=evaluateLiveBrainGate({decision:"SHORT",model:readyModel,brainCandidateDirection:"SHORT",prediction:{scorePct:70}});
 assert.equal(gate.applied,true);assert.equal(gate.decision,"SHORT");assert.equal(gate.status,"BRAIN_SUPPORTS_SIGNAL");
});
test("validated brain vetoes low historical score without creating new signals",()=>{
 const gate=evaluateLiveBrainGate({decision:"LONG",model:readyModel,brainCandidateDirection:"LONG",prediction:{scorePct:40}});
 assert.equal(gate.decision,"WAIT");assert.equal(gate.status,"LOW_HISTORICAL_SCORE_VETO");
 assert.equal(evaluateLiveBrainGate({decision:"WAIT",model:readyModel}).applied,false);
});
test("validated brain vetoes directional disagreement",()=>{
 const gate=evaluateLiveBrainGate({decision:"LONG",model:readyModel,brainCandidateDirection:"SHORT",prediction:{scorePct:90}});
 assert.equal(gate.decision,"WAIT");assert.equal(gate.status,"BRAIN_DIRECTION_DISAGREEMENT");
});
test("validation must beat both baselines and pass both directions",()=>{
 const bad={...readyModel,validation:{...readyModel.validation,byDirection:{...readyModel.validation.byDirection,SHORT:{samples:20,accuracy:.51}}}};
 assert.equal(isValidatedLiveBrain(bad),false);
});
