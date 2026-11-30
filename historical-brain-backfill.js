// Public historical replay for the V2 shadow brain.
// Uses the same venue/product family as the live feed: Bybit USDT linear perpetuals.
// Historical rows are isolated under v2history: and never enter the live decision path.
const BASE="https://api.bybit.com";
const INTERVALS={"30m":{api:"30",ms:1800000},"1h":{api:"60",ms:3600000},"4h":{api:"240",ms:14400000}};
const SYMBOLS=["BTC","SOL"];
const TARGET_LABELS=600;
const BATCH_PER_TICK=1;
const FRICTION_PCT=0.18;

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
async function fetchBars(symbol,timeframe,now){
  const cfg=INTERVALS[timeframe];
  const url=BASE+"/v5/market/kline?category=linear&symbol="+symbol+"USDT&interval="+cfg.api+"&limit=1000";
  const response=await fetch(url,{headers:{Accept:"application/json"},signal:AbortSignal.timeout(7000)});
  if(!response.ok)throw new Error("Bybit history HTTP "+response.status+" for "+symbol+" "+timeframe);
  const payload=await response.json();
  if(payload.retCode!==0||!Array.isArray(payload.result?.list))throw new Error("Bybit history API error for "+symbol+" "+timeframe+": "+(payload.retMsg||"invalid response"));
  const bars=normalizeBybitKlines(payload.result.list,cfg.ms,now);
  if(bars.length<230)throw new Error("Insufficient confirmed Bybit history for "+symbol+" "+timeframe+": "+bars.length);
  return bars;
}
async function ensureHistory(env){
  const stateKey="brain:history:state:v1";
  let state=await env.ANALYSIS_KV.get(stateKey,"json");
  if(state?.schema==="bybit-v2-history-v1"&&state.status!=="FETCHING")return state;
  const now=Date.now(),datasets={};
  for(const symbol of SYMBOLS){
    const rows=await Promise.all(Object.keys(INTERVALS).map(async timeframe=>[timeframe,await fetchBars(symbol,timeframe,now)]));
    datasets[symbol]=Object.fromEntries(rows);
  }
  const writes=[];
  for(const symbol of SYMBOLS)for(const timeframe of Object.keys(INTERVALS)){
    const bars=datasets[symbol][timeframe];
    writes.push(env.ANALYSIS_KV.put("brain:history:data:"+symbol+":"+timeframe,JSON.stringify({schema:"bybit-linear-klines-v1",symbol,timeframe,fetchedAt:new Date(now).toISOString(),bars}),{expirationTtl:60*60*24*14}));
  }
  await Promise.all(writes);
  const streams=[];
  for(const symbol of SYMBOLS){
    const frames=datasets[symbol];
    const earliestUsable=Math.max(...Object.keys(INTERVALS).map(tf=>frames[tf][0].time+210*INTERVALS[tf].ms));
    for(const timeframe of Object.keys(INTERVALS)){
      const bars=frames[timeframe],step=INTERVALS[timeframe].ms;
      const startIndex=bars.findIndex(bar=>bar.time+step>=earliestUsable);
      streams.push({symbol,timeframe,index:Math.max(0,startIndex),endIndex:bars.length-1,done:startIndex<0||startIndex>=bars.length-1,scanned:0,candidates:0,stored:0});
    }
  }
  state={schema:"bybit-v2-history-v1",status:"COLLECTING",source:"Bybit public USDT linear perpetual klines",fetchedAt:new Date(now).toISOString(),
    labelMethod:"V2 strategy snapshot at confirmed candle close; next candle high/low/close; 1.5 ATR stop, 2R target, 0.18% round-trip friction",
    targetLabels:TARGET_LABELS,stored:0,correct:0,wrong:0,neutral:0,unverified:0,scanned:0,streams};
  await env.ANALYSIS_KV.put(stateKey,JSON.stringify(state),{expirationTtl:60*60*24*30});
  return state;
}
function makeReplayData(datasets,now,timeframe,bar){
  const candles={};
  for(const tf of Object.keys(INTERVALS)){
    const step=INTERVALS[tf].ms;
    candles[tf]=datasets[tf].filter(x=>x.confirmed&&x.time+step<=now).slice(-299);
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
  }catch(error){
    await env.ANALYSIS_KV.put("brain:history:retry-after",String(now+5*60*1000),{expirationTtl:60*10});
    throw error;
  }
  if(state.status==="COMPLETE"||state.stored>=TARGET_LABELS)return {...state,status:"COMPLETE"};
  const datasets={};
  for(const symbol of SYMBOLS){
    datasets[symbol]={};
    for(const timeframe of Object.keys(INTERVALS)){
      const data=await env.ANALYSIS_KV.get("brain:history:data:"+symbol+":"+timeframe,"json");
      if(data?.schema!=="bybit-linear-klines-v1"||!Array.isArray(data.bars))throw new Error("Historical cache missing: "+symbol+" "+timeframe);
      datasets[symbol][timeframe]=data.bars;
    }
  }
  let processed=0;
  const startStream=Number(state.nextStream)||0;
  for(let offset=0;offset<state.streams.length&&processed<BATCH_PER_TICK;offset++){
    const stream=state.streams[(startStream+offset)%state.streams.length];
    if(stream.done||state.stored>=TARGET_LABELS)continue;
    const cfg=INTERVALS[stream.timeframe],bars=datasets[stream.symbol][stream.timeframe];
    for(let n=0;n<1&&stream.index<stream.endIndex&&state.stored<TARGET_LABELS;n++){
      processed++;
      const index=stream.index++,bar=bars[index],future=bars[index+1];
      stream.scanned++;state.scanned++;
      if(!bar?.confirmed||!future?.confirmed||future.time!==bar.time+cfg.ms) { state.unverified++; continue; }
      const decisionAt=bar.time+cfg.ms;
      const data=makeReplayData(datasets[stream.symbol],decisionAt,stream.timeframe,bar);
      const market={ticker:{last:bar.close}}; // Historical spread is unavailable; no synthetic bid/ask is invented.
      const result=evaluateV2({symbol:stream.symbol,timeframe:stream.timeframe,data,market,now:decisionAt+1,config:{}});
      const snapshot=result?.featureSnapshot;
      const decision=snapshot?.candidateDirection;
      if(!["LONG","SHORT"].includes(decision))continue;
      stream.candidates++;state.candidates=(state.candidates||0)+1;
      const direction=decision==="LONG"?1:-1,atr=Number(snapshot.frames?.entry?.atr);
      const labelled=classifyHistoricalOutcome({direction,entryPrice:bar.close,atr,futureBar:future});
      if(!["CORRECT","WRONG"].includes(labelled.outcome)){
        if(labelled.outcome==="NEUTRAL")state.neutral++;
        else state.unverified++;
        continue;
      }
      const id="BYBIT-HIST:"+stream.symbol+":"+stream.timeframe+":"+bar.time;
      const key="v2history:"+id;
      if(await env.ANALYSIS_KV.get(key))continue;
      const record={id,system:"V2",paperMode:"HISTORICAL_REPLAY",historical:true,dataSource:"BYBIT_PUBLIC_LINEAR_KLINE",
        venue:"Bybit USDT perpetual",symbol:stream.symbol,timeframe:stream.timeframe,decision,outcome:labelled.outcome,
        strategy:result.selectedStrategy,entryPrice:bar.close,exitPrice:labelled.exitPrice,pnlPct:labelled.pnlPct,
        stopLoss:labelled.stop,takeProfit1:labelled.target,decidedAt:new Date(decisionAt).toISOString(),
        candleCloseTime:new Date(decisionAt).toISOString(),evaluatedAt:new Date(decisionAt+cfg.ms).toISOString(),
        labelMethod:state.labelMethod,spreadDataAvailable:false,featureSnapshot:snapshot};
      await env.ANALYSIS_KV.put(key,JSON.stringify(record),{expirationTtl:60*60*24*180,metadata:{
        id,symbol:record.symbol,timeframe:record.timeframe,decision,outcome:record.outcome,decidedAt:record.decidedAt,historical:true}});
      stream.stored++;state.stored++;
      if(labelled.outcome==="CORRECT")state.correct++;else state.wrong++;
    }
    stream.done=stream.index>=stream.endIndex;
  }
  state.nextStream=(startStream+processed)%state.streams.length;
  state.updatedAt=new Date(now).toISOString();
  if(state.stored>=TARGET_LABELS||state.streams.every(x=>x.done))state.status="COMPLETE";
  await env.ANALYSIS_KV.put("brain:history:state:v1",JSON.stringify(state),{expirationTtl:60*60*24*30});
  return state;
}
