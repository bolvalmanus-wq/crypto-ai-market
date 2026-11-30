// Public historical replay for the V2 shadow brain.
// Uses the same venue/product family as the live feed: Bybit USDT linear perpetuals.
// Historical rows are isolated under v2history: and never enter the live decision path. This v6 replay regenerates historical snapshots with trader-intelligence-v1 features.
const BASE="https://api.bybit.com";
const INTERVALS={"30m":{api:"30",ms:1800000},"1h":{api:"60",ms:3600000},"4h":{api:"240",ms:14400000}};
const SYMBOLS=["BTC","ETH","SOL","XRP"];
export const TARGET_LABELS=4000;
const HISTORY_PAGES=8;
const MAX_HISTORY_PAGES=16;
const HISTORY_PAGE_SIZE=1000;
const TICK_INTERVAL_MS=120000;
const FRICTION_PCT=0.18;

export async function mapWithConcurrency(items,limit,mapper){
  const output=new Array(items.length);
  let next=0;
  const workers=Array.from({length:Math.min(Math.max(1,limit),items.length)},async()=>{
    while(true){
      const index=next++;
      if(index>=items.length)return;
      output[index]=await mapper(items[index],index);
    }
  });
  await Promise.all(workers);
  return output;
}
function validBar(row,intervalMs,now=Date.now()){
  if(!Array.isArray(row)||row.length<6)return null;
  const [time,open,high,low,close,volume]=row.slice(0,6).map(Number);
  if(![time,open,high,low,close,volume].every(Number.isFinite)||time<=0||time+intervalMs>now||
    low<=0||high<low||open<low||open>high||close<low||close>high||volume<0)return null;
  return {time,open,high,low,close,volume,confirmed:true};
}
export function normalizeBybitKlines(rows,intervalMs,now=Date.now()){
  const unique=new Map();
  for(const row of Array.isArray(rows)?rows:[]){
    const bar=validBar(row,intervalMs,now);
    if(bar)unique.set(bar.time,bar);
  }
  return [...unique.values()].sort((a,b)=>a.time-b.time);
}
export function classifyHistoricalOutcome({direction,entryPrice,atr,futureBar}){
  if(![1,-1].includes(direction)||![entryPrice,atr].every(x=>Number.isFinite(x)&&x>0)||!futureBar)return {outcome:"UNVERIFIED",reason:"invalid input"};
  const stopDistance=Math.max(atr*1.5,entryPrice*0.001);
  const stop=direction>0?entryPrice-stopDistance:entryPrice+stopDistance;
  const target=direction>0?entryPrice+2*stopDistance:entryPrice-2*stopDistance;
  const stopHit=direction>0?futureBar.low<=stop:futureBar.high>=stop;
  const targetHit=direction>0?futureBar.high>=target:futureBar.low<=target;
  if(stopHit&&targetHit)return {outcome:"UNVERIFIED",reason:"stop and target touched in the same candle",stop,target};
  const exitPrice=stopHit?stop:targetHit?target:futureBar.close;
  const gross=(exitPrice/entryPrice-1)*direction*100;
  const pnlPct=gross-FRICTION_PCT;
  return {outcome:pnlPct>0.01?"CORRECT":pnlPct< -0.01?"WRONG":"NEUTRAL",pnlPct,exitPrice,stop,target,
    reason:stopHit?"stop-loss touched":targetHit?"take-profit touched":"one-candle horizon close"};
}
async function fetchBars(symbol,timeframe,now,pageCount=HISTORY_PAGES){
  const cfg=INTERVALS[timeframe];
  const fetchPage=async(end)=>{
    const params=new URLSearchParams({category:"linear",symbol:symbol+"USDT",interval:cfg.api,limit:String(HISTORY_PAGE_SIZE)});
    if(Number.isFinite(end))params.set("end",String(end));
    let lastError=null;
    for(let attempt=1;attempt<=3;attempt++){
      try{
        const response=await fetch(BASE+"/v5/market/kline?"+params.toString(),{
          headers:{Accept:"application/json","User-Agent":"crypto-ai-market-historical-replay"},
          signal:AbortSignal.timeout(12000)
        });
        if(!response.ok)throw new Error("Bybit history HTTP "+response.status+" for "+symbol+" "+timeframe);
        const payload=await response.json();
        if(payload.retCode!==0||!Array.isArray(payload.result?.list))
          throw new Error("Bybit history API error for "+symbol+" "+timeframe+": "+(payload.retMsg||"invalid response")+" (retCode "+payload.retCode+")");
        return payload.result.list;
      }catch(error){
        lastError=error;
        if(attempt<3)await new Promise(resolve=>setTimeout(resolve,attempt*350));
      }
    }
    throw lastError||new Error("Bybit history request failed for "+symbol+" "+timeframe);
  };
  const rows=await fetchPage();
  // Bybit returns newest-first candles. Fetch one older page so the brain can
  // replay a wider chronological window without inventing or interpolating bars.
  for(let page=1;page<pageCount&&rows.length>=(page*HISTORY_PAGE_SIZE);page++){
    const earliest=Math.min(...rows.map(row=>Number(row?.[0])).filter(Number.isFinite));
    if(!Number.isFinite(earliest)||earliest<=0)break;
    const older=await fetchPage(earliest-1);
    if(!older.length)break;
    rows.push(...older);
    if(older.length<HISTORY_PAGE_SIZE)break;
  }
  const bars=normalizeBybitKlines(rows,cfg.ms,now);
  if(bars.length<230)throw new Error("Insufficient confirmed Bybit history for "+symbol+" "+timeframe+": "+bars.length);
  return bars;
}
async function countExistingHistory(env){
  let cursor,stored=0,correct=0,wrong=0;
  do{
    const page=await env.ANALYSIS_KV.list({prefix:"v2history:v7:",limit:1000,...(cursor?{cursor}:{})});
    for(const key of page.keys||[]){
      stored++;
      if(key.metadata?.outcome==="CORRECT")correct++;
      else if(key.metadata?.outcome==="WRONG")wrong++;
    }
    cursor=page.list_complete?undefined:page.cursor;
  }while(cursor);
  return {stored,correct,wrong};
}
async function ensureHistory(env){
  const stateKey="brain:history:state:v3";
  let state=await env.ANALYSIS_KV.get(stateKey,"json");
  const needsExpansion=state?.schema==="bybit-v2-history-v7"&&
    (state.status==="INSUFFICIENT_VERIFIED_SAMPLES"||(state.status==="COMPLETE"&&Number(state.stored||0)<TARGET_LABELS));
  if(state?.schema==="bybit-v2-history-v7"&&state.status!=="FETCHING"&&!needsExpansion&&
    (state.status!=="COMPLETE"||Number(state.stored||0)>=TARGET_LABELS||state.status==="HISTORY_EXHAUSTED"))return state;
  const wasFetching=state?.schema==="bybit-v2-history-v7"&&state.status==="FETCHING";
  const historyPages=wasFetching
    ?Math.min(MAX_HISTORY_PAGES,Number(state.historyPages||HISTORY_PAGES))
    :needsExpansion?Math.min(MAX_HISTORY_PAGES,Number(state.historyPages||HISTORY_PAGES)+2):HISTORY_PAGES;
  if(needsExpansion&&historyPages<=Number(state.historyPages||HISTORY_PAGES)){
    state.status="HISTORY_EXHAUSTED";state.updatedAt=new Date().toISOString();
    await env.ANALYSIS_KV.put(stateKey,JSON.stringify(state),{expirationTtl:60*60*24*180});
    return state;
  }
  const now=Date.now();
  if(!wasFetching){
    state={schema:"bybit-v2-history-v7",status:"FETCHING",source:"Bybit public USDT linear perpetual klines",
      symbols:SYMBOLS,timeframes:Object.keys(INTERVALS),historyPages,targetLabels:TARGET_LABELS,
      startedAt:new Date(now).toISOString(),downloadedFrames:[],totalFrames:SYMBOLS.length*Object.keys(INTERVALS).length};
    await env.ANALYSIS_KV.put(stateKey,JSON.stringify(state),{expirationTtl:60*60*24*180});
  }
  // Download only two asset/timeframe datasets per Cron invocation. Each is
  // cached independently, so a failed request resumes without restarting the
  // other ten downloads or holding a long HTTP status request open.
  const jobs=SYMBOLS.flatMap(symbol=>Object.keys(INTERVALS).map(timeframe=>({symbol,timeframe,
    key:"brain:history:data:v3:"+symbol+":"+timeframe})));
  const cachedRows=await Promise.all(jobs.map(async job=>{
    const cached=await env.ANALYSIS_KV.get(job.key,"json");
    const valid=cached?.schema==="bybit-linear-klines-v1"&&Number(cached.historyPages)>=historyPages&&
      Array.isArray(cached.bars)&&cached.bars.length>=230;
    return {job,cached:valid?cached:null};
  }));
  const pending=cachedRows.filter(x=>!x.cached).map(x=>x.job);
  const batch=pending.slice(0,2);
  const loaded=await mapWithConcurrency(batch,2,async job=>{
    try{
      const bars=await fetchBars(job.symbol,job.timeframe,now,historyPages);
      const dataset={schema:"bybit-linear-klines-v1",symbol:job.symbol,timeframe:job.timeframe,
        fetchedAt:new Date(now).toISOString(),historyPages,bars};
      await env.ANALYSIS_KV.put(job.key,JSON.stringify(dataset),{expirationTtl:60*60*24*90});
      return {job,cached:dataset};
    }catch(error){return {job,error:String(error?.message||error)};}
  });
  const failures=loaded.filter(x=>x.error);
  if(failures.length)throw new Error("Bybit historical download incomplete: "+
    failures.map(x=>x.job.symbol+"/"+x.job.timeframe+": "+x.error).join("; ").slice(0,1800));
  const datasetsByKey=new Map(cachedRows.filter(x=>x.cached).map(x=>[x.job.key,x.cached]));
  for(const item of loaded)if(item.cached)datasetsByKey.set(item.job.key,item.cached);
  const missing=jobs.filter(job=>!datasetsByKey.has(job.key));
  if(missing.length){
    state={...state,status:"FETCHING",historyPages,downloadedFrames:jobs.filter(job=>datasetsByKey.has(job.key)).map(job=>job.symbol+"/"+job.timeframe),
      totalFrames:jobs.length,updatedAt:new Date(now).toISOString()};
    await env.ANALYSIS_KV.put(stateKey,JSON.stringify(state),{expirationTtl:60*60*24*180});
    return state;
  }
  const datasets={};
  for(const job of jobs){
    if(!datasets[job.symbol])datasets[job.symbol]={};
    datasets[job.symbol][job.timeframe]=datasetsByKey.get(job.key).bars;
  }
  const streams=[];
  for(const symbol of SYMBOLS){
    const frames=datasets[symbol];
    const earliestUsable=Math.max(...Object.keys(INTERVALS).map(tf=>frames[tf][0].time+210*INTERVALS[tf].ms));
    for(const timeframe of Object.keys(INTERVALS)){
      const bars=frames[timeframe],step=INTERVALS[timeframe].ms;
      const startIndex=bars.findIndex(bar=>bar.time+step>=earliestUsable);
      streams.push({symbol,timeframe,startIndex:Math.max(0,startIndex),endIndex:bars.length-1,done:startIndex<0||startIndex>=bars.length-1});
    }
  }
  const maxSteps=Math.max(0,...streams.filter(x=>!x.done).map(x=>x.endIndex-x.startIndex));
  const existing=await countExistingHistory(env);
  state={schema:"bybit-v2-history-v7",status:existing.stored>=TARGET_LABELS?"COMPLETE":"COLLECTING",
    source:"Bybit public USDT linear perpetual klines",symbols:SYMBOLS,timeframes:Object.keys(INTERVALS),
    fetchedAt:new Date(now).toISOString(),startedAt:new Date(now).toISOString(),updatedAt:new Date(now).toISOString(),
    totalTicks:maxSteps*streams.length,labelMethod:"Each eligible V2 strategy candidate at confirmed candle close; next candle high/low/close; 1.5 ATR stop, 2R target, 0.18% round-trip friction",
    targetLabels:TARGET_LABELS,historyPages,stored:existing.stored,correct:existing.correct,wrong:existing.wrong,
    neutral:0,unverified:0,scanned:0,streams,downloadedFrames:jobs.map(job=>job.symbol+"/"+job.timeframe),totalFrames:jobs.length};
  await env.ANALYSIS_KV.put(stateKey,JSON.stringify(state),{expirationTtl:60*60*24*180});
  return state;
}
export function historicalStrategyCandidates(result){
  const snapshot=result?.featureSnapshot;
  if(!snapshot?.frames?.entry||!snapshot.frames["4h"]||!snapshot.frames["1h"]||!snapshot.frames["30m"])return [];
  const strategies=result?.strategies||{};
  const candidates=[];
  for(const [name,value] of Object.entries(strategies)){
    if(!["trend","breakout","range","reversal","momentum"].includes(name))continue;
    const direction=Number(value?.direction);
    if(![-1,1].includes(direction)||!(Number(value?.score)>0))continue;
    const strategy=name.toUpperCase();
    const featureSnapshot={...snapshot,selectedStrategy:strategy,candidateDirection:direction>0?"LONG":"SHORT"};
    candidates.push({strategy,direction,featureSnapshot});
  }
  if(!candidates.length&&["LONG","SHORT"].includes(snapshot.candidateDirection)){
    candidates.push({strategy:String(result.selectedStrategy||snapshot.selectedStrategy||"TREND").toUpperCase(),
      direction:snapshot.candidateDirection==="LONG"?1:-1,featureSnapshot:snapshot});
  }
  return candidates;
}
function makeReplayData(datasets,now){
  const candles={};
  for(const tf of Object.keys(INTERVALS)){
    const step=INTERVALS[tf].ms,bars=datasets[tf];
    let lo=0,hi=bars.length;
    while(lo<hi){
      const mid=(lo+hi)>>1;
      if(bars[mid].confirmed&&bars[mid].time+step<=now)lo=mid+1;
      else hi=mid;
    }
    candles[tf]=bars.slice(Math.max(0,lo-299),lo);
  }
  return {candles};
}
export async function runHistoricalBrainBackfill(env,evaluateV2,now=Date.now()){
  if(!env?.ANALYSIS_KV)return {status:"UNAVAILABLE",reason:"ANALYSIS_KV binding missing"};
  const retryAt=Number(await env.ANALYSIS_KV.get("brain:history:retry-after"));
  if(Number.isFinite(retryAt)&&retryAt>now)return {status:"RETRY_BACKOFF",retryAt};
  let state;
  try{
    state=await ensureHistory(env);
    await env.ANALYSIS_KV.delete("brain:history:retry-after");
    await env.ANALYSIS_KV.delete("brain:history:last-error");
  }catch(error){
    const detail={at:new Date(now).toISOString(),message:String(error?.message||error).slice(0,2000),
      stack:String(error?.stack||"").slice(0,4000),retryAt:now+2*60*1000};
    await Promise.all([
      env.ANALYSIS_KV.put("brain:history:last-error",JSON.stringify(detail),{expirationTtl:60*60*24*7}),
      env.ANALYSIS_KV.put("brain:history:retry-after",String(detail.retryAt),{expirationTtl:60*10})
    ]);
    throw error;
  }
  if(state.status==="COMPLETE"||state.status==="HISTORY_EXHAUSTED"||Number(state.stored)>=TARGET_LABELS)return {...state,status:Number(state.stored)>=TARGET_LABELS?"COMPLETE":state.status};
  if(state.status==="FETCHING")return state;
  const startedAt=Date.parse(state.startedAt||"");
  if(!Number.isFinite(startedAt)||now<startedAt)return state;
  // Load each cached historical frame once per invocation and reuse it.
  const historyCache={};
  await Promise.all((state.symbols||SYMBOLS).map(async symbol=>{
    const frames=await Promise.all(Object.keys(INTERVALS).map(async timeframe=>{
      const frame=await env.ANALYSIS_KV.get("brain:history:data:v3:"+symbol+":"+timeframe,"json");
      if(frame?.schema!=="bybit-linear-klines-v1"||!Array.isArray(frame.bars))throw new Error("Historical cache missing: "+symbol+" "+timeframe);
      return [timeframe,frame.bars];
    }));
    historyCache[symbol]=Object.fromEntries(frames);
  }));

  // Advance several historical candles per scheduled invocation. The previous
  // time-derived one-candle cursor needed one Cron tick per candle (often weeks
  // for a full replay). A persisted cursor makes bounded batches resumable and
  // prevents duplicate work after retries or Worker restarts.
  const MAX_REPLAY_STEPS_PER_INVOCATION=12;
  let cursor=Math.max(0,Number(state.scanned)||0);
  let processed=0,newStored=0,newCorrect=0,newWrong=0,newNeutral=0,newUnverified=0;
  while(cursor<state.totalTicks&&processed<MAX_REPLAY_STEPS_PER_INVOCATION){
    const streamIndex=cursor%state.streams.length;
    const stepIndex=Math.floor(cursor/state.streams.length);
    const stream=state.streams[streamIndex];
    cursor++;
    processed++;
    if(stream.done)continue;
    const cfg=INTERVALS[stream.timeframe];
    const datasets=historyCache[stream.symbol];
    if(!datasets)throw new Error("Historical cache missing: "+stream.symbol);
    const bars=datasets[stream.timeframe];
    const barIndex=stream.startIndex+stepIndex;
    if(barIndex>=stream.endIndex)continue;
    const bar=bars[barIndex],future=bars[barIndex+1];
    if(!bar?.confirmed||!future?.confirmed||future.time!==bar.time+cfg.ms)continue;
    const decisionAt=bar.time+cfg.ms;
    const data=makeReplayData(datasets,decisionAt);
    const market={ticker:{last:bar.close}}; // Historical spread is unavailable; no synthetic bid/ask is invented.
    const result=evaluateV2({symbol:stream.symbol,timeframe:stream.timeframe,data,market,now:decisionAt+1,config:{}});
    const candidates=historicalStrategyCandidates(result);
    for(const candidate of candidates){
      const {strategy,direction,featureSnapshot}=candidate;
      const decision=direction>0?"LONG":"SHORT",atr=Number(featureSnapshot.frames?.entry?.atr);
      const labelled=classifyHistoricalOutcome({direction,entryPrice:bar.close,atr,futureBar:future});
      if(labelled.outcome==="NEUTRAL"){newNeutral++;continue;}
      if(labelled.outcome==="UNVERIFIED"){newUnverified++;continue;}
      if(!["CORRECT","WRONG"].includes(labelled.outcome))continue;
      const id="BYBIT-HIST-V7:"+stream.symbol+":"+stream.timeframe+":"+bar.time+":"+strategy+":"+decision;
      const key="v2history:v7:"+id;
      if(await env.ANALYSIS_KV.get(key))continue;
      const record={id,system:"V2",paperMode:"HISTORICAL_REPLAY",historical:true,dataSource:"BYBIT_PUBLIC_LINEAR_KLINE",replaySchema:"bybit-v2-history-v7",
        venue:"Bybit USDT perpetual",symbol:stream.symbol,timeframe:stream.timeframe,decision,outcome:labelled.outcome,
        strategy,entryPrice:bar.close,exitPrice:labelled.exitPrice,pnlPct:labelled.pnlPct,
        stopLoss:labelled.stop,takeProfit1:labelled.target,decidedAt:new Date(decisionAt).toISOString(),
        candleCloseTime:new Date(decisionAt).toISOString(),evaluatedAt:new Date(decisionAt+cfg.ms).toISOString(),
        labelMethod:state.labelMethod,spreadDataAvailable:false,featureSnapshot};
      await env.ANALYSIS_KV.put(key,JSON.stringify(record),{expirationTtl:60*60*24*180,metadata:{
        id,symbol:record.symbol,timeframe:record.timeframe,decision,outcome:record.outcome,decidedAt:record.decidedAt,historical:true}});
      newStored++;
      if(labelled.outcome==="CORRECT")newCorrect++;else newWrong++;
    }
  }

  state.scanned=cursor;
  state.stored=Number(state.stored||0)+newStored;
  state.correct=Number(state.correct||0)+newCorrect;
  state.wrong=Number(state.wrong||0)+newWrong;
  state.neutral=Number(state.neutral||0)+newNeutral;
  state.unverified=Number(state.unverified||0)+newUnverified;
  state.updatedAt=new Date(now).toISOString();
  if(state.stored>=TARGET_LABELS)state.status="COMPLETE";
  else if(cursor>=state.totalTicks)state.status=state.historyPages>=MAX_HISTORY_PAGES?"HISTORY_EXHAUSTED":"INSUFFICIENT_VERIFIED_SAMPLES";
  else state.status="COLLECTING";
  await env.ANALYSIS_KV.put("brain:history:state:v3",JSON.stringify(state),{expirationTtl:60*60*24*180});
  return state;
}
