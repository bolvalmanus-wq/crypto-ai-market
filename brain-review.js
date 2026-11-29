// Daily post-mortem for verified V2 paper outcomes. This records findings only;
// it never changes live trading rules or authorizes trades.
export function buildDailyReview(records, generatedAt = new Date().toISOString()) {
  const usable = (records || []).filter(r => ["CORRECT", "WRONG", "NEUTRAL"].includes(r?.outcome));
  const wrong = usable.filter(r => r.outcome === "WRONG");
  const correct = usable.filter(r => r.outcome === "CORRECT");
  const group = keyOf => {
    const map = new Map();
    for (const r of usable) {
      const key = String(keyOf(r) || "UNKNOWN");
      const item = map.get(key) || {group:key,total:0,correct:0,wrong:0,neutral:0};
      item.total++;
      if(r.outcome==="CORRECT")item.correct++;
      if(r.outcome==="WRONG")item.wrong++;
      if(r.outcome==="NEUTRAL")item.neutral++;
      map.set(key,item);
    }
    return [...map.values()].filter(x=>x.total>=5).map(x=>({...x,accuracyPct:Number((x.correct/x.total*100).toFixed(1))}))
      .sort((a,b)=>a.accuracyPct-b.accuracyPct||b.total-a.total);
  };
  const errorPatterns=group(r=>[r.symbol,r.timeframe,r.strategy,r.featureSnapshot?.regime].join("|"));
  const wrongCases=wrong.slice().sort((a,b)=>(Date.parse(b.decidedAt||"")||0)-(Date.parse(a.decidedAt||"")||0)).slice(0,30).map(r=>({
    id:r.id||null,symbol:r.symbol||null,timeframe:r.timeframe||null,strategy:r.strategy||null,
    direction:r.decision||null,regime:r.featureSnapshot?.regime||null,decidedAt:r.decidedAt||null,
    outcome:r.outcome,entryPrice:r.entryPrice??null,exitPrice:r.exitPrice??null,
    pnlPct:r.pnlPct!==null&&r.pnlPct!==undefined&&Number.isFinite(Number(r.pnlPct))?Number(r.pnlPct):null,featureSnapshot:r.featureSnapshot||null
  }));
  const agentStats=new Map();
  for(const r of usable){
    const agents=r.aiCouncil?.agents;
    if(!Array.isArray(agents))continue;
    for(const a of agents){
      if(!["LONG","SHORT"].includes(a?.vote))continue;
      const item=agentStats.get(a.name)||{agent:a.name,votes:0,correct:0,wrong:0,longVotes:0,shortVotes:0};
      item.votes++;
      if(a.vote==="LONG")item.longVotes++;else item.shortVotes++;
      if(r.outcome==="CORRECT")item.correct++;
      if(r.outcome==="WRONG")item.wrong++;
      agentStats.set(a.name,item);
    }
  }
  const specialistPerformance=[...agentStats.values()].map(x=>({...x,
    accuracyPct:x.correct+x.wrong?Number((x.correct/(x.correct+x.wrong)*100).toFixed(1)):null,
    evidenceStatus:x.correct+x.wrong<20?"INSUFFICIENT_SAMPLES":"OBSERVATIONAL_ONLY"
  })).sort((a,b)=>(a.accuracyPct??101)-(b.accuracyPct??101));
  const consensusStats={evaluated:usable.filter(r=>["LONG","SHORT"].includes(r.aiCouncil?.consensus)).length,
    matching:usable.filter(r=>["CORRECT","WRONG"].includes(r.outcome)&&r.aiCouncil?.consensus===r.decision&&r.outcome==="CORRECT").length,
    wrong:usable.filter(r=>["CORRECT","WRONG"].includes(r.outcome)&&["LONG","SHORT"].includes(r.aiCouncil?.consensus)&&r.outcome==="WRONG").length};
  const lessons=errorPatterns.filter(x=>x.accuracyPct<50).slice(0,10).map(x=>({
    pattern:x.group,samples:x.total,correct:x.correct,wrong:x.wrong,accuracyPct:x.accuracyPct,
    note:"এই গোষ্ঠীতে ফল তুলনামূলক দুর্বল; আরও নমুনা না পাওয়া পর্যন্ত নিয়ম পরিবর্তন নয়"
  }));
  return {
    schema:"brain-daily-review-v1",generatedAt,mode:"RESEARCH_ONLY",liveDecisionImpact:false,
    sampleCounts:{verified:usable.length,correct:correct.length,wrong:wrong.length,
      neutral:usable.filter(r=>r.outcome==="NEUTRAL").length,
      winRatePct:correct.length+wrong.length?Number((correct.length/(correct.length+wrong.length)*100).toFixed(1)):null},
    wrongCases,errorPatterns,specialistPerformance,consensusStats,lessons,
    learningPolicy:"ভুলের কারণ ও পুনরাবৃত্ত প্যাটার্ন নথিভুক্ত; মডেল কেবল যাচাইকৃত ফল দিয়ে পুনঃপ্রশিক্ষিত হবে; লাইভ সিদ্ধান্তের নিয়ম স্বয়ংক্রিয়ভাবে বদলাবে না",
    dataNote:usable.length<20?"নমুনা কম; কোনো প্যাটার্নকে নির্ভরযোগ্য সিদ্ধান্ত হিসেবে ধরা যাবে না":null
  };
}
