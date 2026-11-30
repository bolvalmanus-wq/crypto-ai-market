// Conservative bridge between the validated research brain and production signal decisions.
// It can only preserve or veto an existing LONG/SHORT signal; it never creates a new entry.
const SCHEMA="v2-brain-features-6";
export function isValidatedLiveBrain(model){
  const v=model?.validation;
  if(model?.schema!==SCHEMA||Number(model.samples)<4000||!v)return false;
  if(Number(v.samples)<80||Number(v.balancedAccuracy)<0.55)return false;
  if(!(Number(v.logLoss)<Number(v.baselineLogLoss)*0.99))return false;
  if(!(Number(v.brier)<Number(v.baselineBrier)*0.99))return false;
  return ["LONG","SHORT"].every(direction=>
    Number(v.byDirection?.[direction]?.samples)>=12&&
    Number(v.byDirection?.[direction]?.accuracy)>=0.52
  );
}
export function evaluateLiveBrainGate({decision,model,brainCandidateDirection,prediction}={}){
  if(!["LONG","SHORT"].includes(decision))
    return {status:"NO_DIRECTIONAL_SIGNAL",applied:false,decision,reason:"No production LONG/SHORT signal to review"};
  if(!isValidatedLiveBrain(model))
    return {status:"MODEL_NOT_VALIDATED",applied:false,decision,reason:"Brain remains in research mode until chronological validation passes"};
  if(brainCandidateDirection!==decision)
    return {status:"BRAIN_DIRECTION_DISAGREEMENT",applied:true,decision:"WAIT",reason:"Validated brain and production engine disagree; directional signal withheld"};
  const score=Number(prediction?.scorePct);
  if(!Number.isFinite(score))
    return {status:"BRAIN_SCORE_UNAVAILABLE",applied:false,decision,reason:"Brain score unavailable; production signal unchanged"};
  if(score<45)
    return {status:"LOW_HISTORICAL_SCORE_VETO",applied:true,decision:"WAIT",scorePct:score,reason:"Validated brain assigns a low historical score; directional signal withheld"};
  return {status:score>=65?"BRAIN_SUPPORTS_SIGNAL":"BRAIN_UNCERTAIN_SIGNAL",applied:true,decision,scorePct:score,
    reason:score>=65?"Validated brain supports the existing direction":"Brain score is uncertain; existing production safeguards remain decisive"};
}
