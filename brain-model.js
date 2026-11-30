// Lightweight, interpretable supervised-learning brain for V2 paper-trade research.
// It never authorizes or changes production LONG/SHORT decisions.
const FEATURE_SCHEMA="v2-brain-features-7";
const MODEL_SYMBOLS=["BTC","ETH","SOL","XRP"];
// Promote only after a larger, balanced, chronological evidence set.
const MIN_TRAINING_SAMPLES=400;
const MIN_PER_CLASS=120;
const MIN_PER_DIRECTION=60;
const MAX_TRAINING_SAMPLES=4000;
const MIN_VALIDATION_SAMPLES=80;
const MIN_VALIDATION_PER_CLASS=20;
const MIN_VALIDATION_PER_DIRECTION=12;
const clamp=(x,lo=-5,hi=5)=>Math.max(lo,Math.min(hi,Number.isFinite(x)?x:0));
const num=(x)=>Number.isFinite(Number(x))?Number(x):0;
const sign=(x)=>x==="UP"?1:x==="DOWN"?-1:x===true?1:x===false?-1:0;

export function brainFeatures(record){
  const snap=record?.featureSnapshot;
  if(!MODEL_SYMBOLS.includes(record?.symbol))return null;
  if(snap?.schema!=="v2-shadow-features-1")return null;
  // v4 is trained only on snapshots enriched with the new trader-intelligence layer.
  const requiredFrames=["4h","1h","30m","entry"];
  if(!requiredFrames.every(tf=>snap.frames?.[tf]?.traderIntelligence?.schema==="trader-intelligence-v1"&&snap.frames[tf].traderIntelligence.valid===true))return null;
  const dir=snap.candidateDirection==="LONG"?1:snap.candidateDirection==="SHORT"?-1:0;
  if(!dir)return null;
  const out=[
    dir,
    record.symbol==="SOL"?1:0,
    record.timeframe==="1h"?1:0,
    record.timeframe==="4h"?1:0,
    ["TREND","MOMENTUM"].includes(record.strategy)?1:0,
    record.strategy==="BREAKOUT"?1:0,
    record.strategy==="RANGE"?1:0,
    record.strategy==="REVERSAL"?1:0,
    snap.regime==="STRONG_BULLISH"?1:0,
    snap.regime==="STRONG_BEARISH"?1:0,
    snap.regime==="SIDEWAYS"?1:0,
    snap.regime==="MIXED"?1:0,
    snap.spreadPct!==null&&snap.spreadPct!==undefined&&Number.isFinite(Number(snap.spreadPct))?1:0,
    clamp(num(snap.spreadPct)*10,0,5)
  ];
  for(const tf of ["4h","1h","30m","entry"]){
    const x=snap.frames?.[tf]||{};
    const valid=x.valid===true;
    out.push(valid?1:0);
    out.push(clamp(num(x.emaSlope)*dir,-5,5));
    out.push(clamp((num(x.ema20GapPct))*dir,-5,5));
    out.push(clamp((num(x.ema50GapPct))*dir,-5,5));
    out.push(clamp((num(x.ema200GapPct))*dir,-5,5));
    out.push(clamp(num(x.adx)/50,0,2));
    out.push(clamp((num(x.plusDI)-num(x.minusDI))*dir/50,-2,2));
    out.push(clamp((num(x.rsi)-50)*dir/25,-2,2));
    out.push(clamp(num(x.cci)*dir/200,-3,3));
    out.push(clamp(num(x.choppiness)/100,0,1));
    out.push(clamp(num(x.atrPct),0,5));
    out.push(clamp(num(x.atrPercentile)/100,0,1));
    out.push(clamp((num(x.relativeVolume)-1)/2,-1,3));
    out.push(clamp(num(x.vwapDistancePct)*dir,-5,5));
    out.push(clamp(num(x.donchianDistancePct)*dir,-5,5));
    out.push(clamp(num(x.closePosition)*dir,-1,1));
    out.push(clamp(num(x.candleBodyPct)*dir,-5,5));
    out.push(sign(x.supertrend)*dir);
    out.push((Number(x.ichimokuBull===true)-Number(x.ichimokuBear===true))*dir);
    out.push((Number(x.bull===true)-Number(x.bear===true))*dir);
    // Trader-intelligence features. Missing exchange feeds are explicitly masked;
    // OHLCV signed-volume remains a proxy and is not confused with real trade delta.
    const ti=x.traderIntelligence||{},c=ti.candle||{},st=ti.structure||{},im=ti.imbalance||{};
    const vol=ti.volume||{},vlt=ti.volatility||{},exe=ti.execution||{},der=ti.derivatives||{},avail=ti.dataAvailability||{};
    out.push(clamp(num(c.bodyPct),0,1),clamp(num(c.upperWickPct),0,1),clamp(num(c.lowerWickPct),0,1),clamp(num(c.closePosition),-1,1));
    out.push(Number(c.bullishEngulfing===true),Number(c.bearishEngulfing===true),Number(c.bullishPin===true),Number(c.bearishPin===true),Number(c.insideBar===true),Number(c.outsideBar===true));
    out.push((st.trend==="BULLISH"?1:st.trend==="BEARISH"?-1:0)*dir);
    out.push((Number(st.higherHigh)-Number(st.lowerHigh))*dir,(Number(st.higherLow)-Number(st.lowerLow))*dir);
    out.push((Number(st.bosBull)-Number(st.bosBear))*dir,(Number(st.chochBull)-Number(st.chochBear))*dir);
    out.push((Number(st.liquiditySweepLow)-Number(st.liquiditySweepHigh))*dir);
    out.push(Number(st.equalHighs),Number(st.equalLows));
    out.push((Number(im.bullishFvg)-Number(im.bearishFvg))*dir,clamp(num(im.fvgSizePct),0,5));
    out.push(clamp(num(vol.relativeVolume)/3,0,3),clamp(num(vol.volumePressureProxy)*dir,-1,1),clamp(num(vol.obvSlope)*dir,-1,1));
    out.push(avail.tradeDelta?clamp(num(vol.realDeltaPct)*dir,-1,1):0,Number(avail.tradeDelta===true));
    // Recent exchange taker-flow state and price/delta divergence, learned only
    // against matured outcomes. These are flow observations, not probabilities.
    out.push(avail.tradeDelta?clamp(num(vol.realDeltaPct),-1,1):0,
      vol.orderFlowDivergence==="BUY_PRICE_SELL_DELTA"?1:vol.orderFlowDivergence==="SELL_PRICE_BUY_DELTA"?-1:0,
      vol.takerFlowState==="BUYERS_AGGRESSIVE"?1:vol.takerFlowState==="SELLERS_AGGRESSIVE"?-1:0);
    out.push(clamp(num(vlt.atrPct),0,5),clamp(num(vlt.realizedVolPct),0,5),clamp(num(vlt.efficiencyRatio),0,1),clamp(num(vlt.rangePosition)*dir,-1,1));
    out.push(clamp(num(exe.vwapDistancePct)*dir,-5,5),avail.orderbook?clamp(num(exe.orderbookImbalance)*dir,-1,1):0,Number(avail.orderbook===true));
    out.push(avail.orderbook?clamp(num(exe.spreadPct),0,2):0);
    out.push(avail.openInterest?clamp(num(der.oiChangePct)*dir,-10,10):0,Number(avail.openInterest===true));
    out.push(avail.funding?clamp(num(der.fundingRate)*dir*10000,-10,10):0,Number(avail.funding===true));
    out.push(avail.longShort?clamp((num(der.longRatio)-.5)*2*dir,-1,1):0,Number(avail.longShort===true));
    // Candle-to-candle pressure features: a compact, direction-aware reading of
    // close location, engulfing/pin rejection, structure shifts and volume flow.
    // These are learned from later verified outcomes; they are not probabilities.
    const pressureEdge=clamp(
      num(c.closePosition)*.28+
      (Number(c.bullishEngulfing)-Number(c.bearishEngulfing))*.16+
      (Number(c.bullishPin)-Number(c.bearishPin))*.10+
      num(vol.volumePressureProxy)*.16+
      num(vol.obvSlope)*.10+
      (Number(st.bosBull)-Number(st.bosBear))*.10+
      (Number(st.chochBull)-Number(st.chochBear))*.10+
      (Number(st.liquiditySweepLow)-Number(st.liquiditySweepHigh))*.10,
      -1,1
    );
    const reversalEdge=clamp(
      (Number(st.liquiditySweepLow)-Number(st.liquiditySweepHigh))*.5+
      (Number(st.chochBull)-Number(st.chochBear))*.3+
      (Number(c.bullishPin)-Number(c.bearishPin))*.2,-1,1
    );
    out.push(pressureEdge*dir,reversalEdge*dir,
      clamp(num(vol.relativeVolume)/3,0,3),
      clamp(num(c.closePosition)*dir,-1,1));
  }
  const scores=snap.scoreBreakdown||{};
  for(const k of ["trend","structure","momentum","volume","multiTimeframe","regime"])out.push(clamp(num(scores[k])/25,0,1));
  // Explicit asset identity prevents ETH/XRP features from being learned as BTC.
  out.push(...MODEL_SYMBOLS.map(symbol=>record.symbol===symbol?1:0));
  return out;
}

function sigmoid(z){if(z>30)return 1;if(z< -30)return 0;return 1/(1+Math.exp(-z));}
function fit(rows,labels,iterations=80){
  const n=rows.length,p=rows[0].length;
  const means=Array(p).fill(0),scales=Array(p).fill(0);
  for(const row of rows)for(let j=0;j<p;j++)means[j]+=row[j]/n;
  for(const row of rows)for(let j=0;j<p;j++)scales[j]+=(row[j]-means[j])**2/n;
  for(let j=0;j<p;j++)scales[j]=Math.sqrt(scales[j])||1;
  const z=rows.map(row=>row.map((v,j)=>clamp((v-means[j])/scales[j],-8,8)));
  const weights=Array(p+1).fill(0),lr=.04,l2=.02;
  for(let step=0;step<iterations;step++){
    const grad=Array(p+1).fill(0);
    for(let i=0;i<n;i++){
      let score=weights[0];
      for(let j=0;j<p;j++)score+=weights[j+1]*z[i][j];
      const err=sigmoid(score)-labels[i];
      grad[0]+=err/n;
      for(let j=0;j<p;j++)grad[j+1]+=err*z[i][j]/n;
    }
    for(let j=1;j<weights.length;j++)grad[j]+=l2*weights[j];
    for(let j=0;j<weights.length;j++)weights[j]-=lr*grad[j];
  }
  return {means,scales,weights};
}
function probability(model,row){
  let z=model.weights[0];
  for(let j=0;j<row.length;j++)z+=model.weights[j+1]*clamp((row[j]-model.means[j])/model.scales[j],-8,8);
  return sigmoid(z);
}
function metrics(rows,labels,model){
  const probs=rows.map(x=>probability(model,x)),pred=probs.map(x=>x>=.5?1:0);
  const tp=pred.filter((x,i)=>x===1&&labels[i]===1).length;
  const tn=pred.filter((x,i)=>x===0&&labels[i]===0).length;
  const positives=labels.filter(x=>x===1).length,negatives=labels.length-positives;
  const accuracy=(tp+tn)/labels.length;
  const balancedAccuracy=((positives?tp/positives:0)+(negatives?tn/negatives:0))/2;
  const brier=probs.reduce((a,p,i)=>a+(p-labels[i])**2,0)/labels.length;
  const logLoss=probs.reduce((a,p,i)=>a-(labels[i]?Math.log(Math.max(1e-8,p)):Math.log(Math.max(1e-8,1-p))),0)/labels.length;
  const prevalence=positives/labels.length;
  const baselineLogLoss=-(prevalence*Math.log(Math.max(1e-8,prevalence))+(1-prevalence)*Math.log(Math.max(1e-8,1-prevalence)));
  const baselineBrier=prevalence*(1-prevalence);
  const calibrationBins=Array.from({length:5},(_,bin)=>{
    const indexes=probs.map((p,i)=>p>=bin*.2&&(bin===4?p<=1:p<(bin+1)*.2)?i:-1).filter(i=>i>=0);
    return {rangePct:[bin*20,(bin+1)*20],samples:indexes.length,
      meanScorePct:indexes.length?Number((indexes.reduce((sum,i)=>sum+probs[i],0)/indexes.length*100).toFixed(1)):null,
      observedCorrectPct:indexes.length?Number((indexes.reduce((sum,i)=>sum+labels[i],0)/indexes.length*100).toFixed(1)):null};
  });
  const groupedAccuracy=keyOf=>{
    const groups={};
    rows.forEach((row,i)=>{
      const key=keyOf(row);if(!groups[key])groups[key]={samples:0,correct:0};
      groups[key].samples++;if(pred[i]===labels[i])groups[key].correct++;
    });
    for(const group of Object.values(groups))group.accuracy=Number((group.correct/group.samples).toFixed(4));
    return groups;
  };
  const bySymbol=groupedAccuracy(row=>MODEL_SYMBOLS.find((symbol,index)=>row[row.length-MODEL_SYMBOLS.length+index]===1)||"OTHER");
  const byTimeframe=groupedAccuracy(row=>row[3]===1?"4h":row[2]===1?"1h":"30m");
  const byDirection={};
  for(const [name,dir] of [["LONG",1],["SHORT",-1]]){
    const indexes=rows.map((row,i)=>row[0]===dir?i:-1).filter(i=>i>=0);
    const groupLabels=indexes.map(i=>labels[i]);
    if(indexes.length){
      const groupPred=indexes.map(i=>pred[i]);
      byDirection[name]={samples:indexes.length,accuracy:Number((groupPred.filter((v,i)=>v===groupLabels[i]).length/indexes.length).toFixed(4)),correct:groupLabels.filter(x=>x===1).length,wrong:groupLabels.filter(x=>x===0).length};
    }else byDirection[name]={samples:0,accuracy:null,correct:0,wrong:0};
  }
  return {samples:labels.length,accuracy:Number(accuracy.toFixed(4)),balancedAccuracy:Number(balancedAccuracy.toFixed(4)),
    brier:Number(brier.toFixed(4)),baselineBrier:Number(baselineBrier.toFixed(4)),
    brierImprovementPct:baselineBrier?Number(((baselineBrier-brier)/baselineBrier*100).toFixed(2)):0,
    logLoss:Number(logLoss.toFixed(4)),baselineLogLoss:Number(baselineLogLoss.toFixed(4)),
    calibrationBins,bySymbol,byTimeframe,positive:positives,negative:negatives,byDirection};
}

export function trainBrainModel(records,now=Date.now()){
  // Historical replay and live paper ledgers can describe the same closed candle.
  // Keep one observation per symbol/timeframe/candle/direction and prefer the
  // live paper result because it uses the actual scheduled entry snapshot.
  const unique=new Map();
  let duplicateSamplesExcluded=0;
  for(const r of records||[]){
    if(!["CORRECT","WRONG"].includes(r?.outcome))continue;
    const features=brainFeatures(r);
    if(!features)continue;
    const time=Date.parse(r.candleCloseTime||r.decidedAt||"")||0;
    const key=[r.symbol||"UNKNOWN",r.timeframe||"UNKNOWN",time,features[0],r.strategy||"UNKNOWN"].join("|");
    const row={features,label:r.outcome==="CORRECT"?1:0,time,historical:r.historical===true};
    const previous=unique.get(key);
    if(previous){
      duplicateSamplesExcluded++;
      if(previous.historical&&!row.historical)unique.set(key,row);
    }else unique.set(key,row);
  }
  const rows=[...unique.values()].sort((a,b)=>a.time-b.time);
  const usable=rows.slice(-MAX_TRAINING_SAMPLES);
  const positives=usable.filter(x=>x.label===1).length,negatives=usable.length-positives;
  const longCandidates=usable.filter(x=>x.features[0]===1).length,shortCandidates=usable.length-longCandidates;
  const base={schema:FEATURE_SCHEMA,trainedAt:new Date(now).toISOString(),samples:usable.length,maximumTrainingSamples:MAX_TRAINING_SAMPLES,duplicateSamplesExcluded,uniqueCandles:new Set(usable.map(x=>x.time)).size,positive:positives,negative:negatives,longCandidates,shortCandidates};
  if(usable.length<MIN_TRAINING_SAMPLES||positives<MIN_PER_CLASS||negatives<MIN_PER_CLASS||longCandidates<MIN_PER_DIRECTION||shortCandidates<MIN_PER_DIRECTION){
    return {status:{...base,status:"COLLECTING_DATA",minimumSamples:MIN_TRAINING_SAMPLES,minimumPerClass:MIN_PER_CLASS,maximumTrainingSamples:MAX_TRAINING_SAMPLES,minimumPerDirection:MIN_PER_DIRECTION,message:"প্রশিক্ষণের জন্য অন্তত ৪০০টি যাচাইকৃত ফল, প্রতিটি শ্রেণিতে ১২০টি এবং LONG/SHORT উভয় দিকে অন্তত ৬০টি করে নমুনা প্রয়োজন"},model:null};
  }
  // Group by candle timestamp so multiple strategy examples from the same
  // candle can never leak across the chronological train/validation boundary.
  const candleTimes=[...new Set(usable.map(x=>x.time))].sort((a,b)=>a-b);
  const splitTimeIndex=Math.max(1,Math.floor(candleTimes.length*.8));
  const validationStartTime=candleTimes[Math.min(splitTimeIndex,candleTimes.length-1)];
  const train=usable.filter(x=>x.time<validationStartTime);
  const valid=usable.filter(x=>x.time>=validationStartTime);
  const validPos=valid.filter(x=>x.label===1).length,validNeg=valid.length-validPos;
  const validLong=valid.filter(x=>x.features[0]===1).length,validShort=valid.length-validLong;
  if(valid.length<MIN_VALIDATION_SAMPLES||validPos<MIN_VALIDATION_PER_CLASS||validNeg<MIN_VALIDATION_PER_CLASS||validLong<MIN_VALIDATION_PER_DIRECTION||validShort<MIN_VALIDATION_PER_DIRECTION){
    return {status:{...base,status:"COLLECTING_VALIDATION_DATA",validationSamples:valid.length,validationLong:validLong,validationShort:validShort,minimumValidationSamples:MIN_VALIDATION_SAMPLES,minimumValidationPerClass:MIN_VALIDATION_PER_CLASS,minimumValidationPerDirection:MIN_VALIDATION_PER_DIRECTION,message:"সময়-অনুযায়ী পরীক্ষায় অন্তত ৮০টি নমুনা, সঠিক/ভুল উভয় ফল এবং LONG/SHORT উভয় দিকে অন্তত ১২টি করে নমুনা প্রয়োজন"},model:null};
  }
  const validationFit=fit(train.map(x=>x.features),train.map(x=>x.label));
  const validation=metrics(valid.map(x=>x.features),valid.map(x=>x.label),validationFit);
  const improves=validation.logLoss<validation.baselineLogLoss*.99&&validation.brier<validation.baselineBrier*.99;
  const bothDirectionsPass=["LONG","SHORT"].every(dir=>validation.byDirection[dir]?.samples>=MIN_VALIDATION_PER_DIRECTION&&validation.byDirection[dir]?.accuracy>=.52);
  const passes=validation.balancedAccuracy>=.55&&improves&&bothDirectionsPass;
  if(!passes){
    return {status:{...base,status:"NOT_PROMOTED",validation,minimumBalancedAccuracy:.55,minimumDirectionalAccuracy:.52,minimumLogLossImprovementPct:1,minimumBrierImprovementPct:1,message:"সময়-অনুযায়ী পরীক্ষায় balanced accuracy, LONG/SHORT এবং log-loss/Brier—সব মানে উন্নতির প্রমাণ মেলেনি; মডেল সক্রিয় করা হবে না"},model:null};
  }
  const finalFit=fit(usable.map(x=>x.features),usable.map(x=>x.label));
  return {
    status:{...base,status:"SHADOW_MODEL_READY",validation,trainingSamples:train.length,validationSamples:valid.length,minimumBalancedAccuracy:.55,minimumDirectionalAccuracy:.52,minimumLogLossImprovementPct:1,minimumBrierImprovementPct:1,targetPrecisionPct:80,message:"সময়-অনুযায়ী পরীক্ষায় balanced accuracy, LONG/SHORT এবং log-loss/Brier—সব ন্যূনতম মান পাস; মডেল শুধু shadow বিশ্লেষণে ব্যবহৃত হবে, ৮০% লক্ষ্য নিশ্চয়তা নয়"},
    model:{schema:FEATURE_SCHEMA,trainedAt:new Date(now).toISOString(),samples:usable.length,means:finalFit.means,scales:finalFit.scales,weights:finalFit.weights,validation}
  };
}

export function predictBrainModel(model,record){
  if(model?.schema!==FEATURE_SCHEMA)return null;
  const row=brainFeatures(record);
  if(!row||!Array.isArray(model.weights)||model.weights.length!==row.length+1||model.means?.length!==row.length||model.scales?.length!==row.length)return null;
  const score=probability(model,row);
  return {modelSchema:FEATURE_SCHEMA,trainedAt:model.trainedAt,samples:model.samples,scorePct:Math.round(score*100),band:score>=.65?"HIGHER_HISTORICAL_SCORE":score<=.45?"LOWER_HISTORICAL_SCORE":"UNCERTAIN",meaning:"Historical paper-trade model score; not a calibrated win probability and not used to change decisions"};
}
