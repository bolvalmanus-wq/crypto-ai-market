// Public historical replay for the V2 shadow brain.
// Uses the same venue/product family as the live feed: Bybit USDT linear perpetuals.
// Historical rows are isolated under v2history: and never enter the live decision path. This v5 replay regenerates historical snapshots with trader-intelligence-v1 features.
const BASE="https://api.bybit.com";
const INTERVALS={"30m":{api:"30",ms:1800000},"1h":{api:"60",ms:3600000},"4h":{api:"240",ms:14400000}};
const SYMBOLS=["BTC","SOL"];
export const TARGET_LABELS=4000;
const HISTORY_PAGES=6;
const MAX_HISTORY_PAGES=16;
const HISTORY_PAGE_SIZE=1000;
const TICK_INTERVAL_MS=120000;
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
async function fetchBars(symbol,timeframe,now,pageCount=HISTORY_PAGES){
  const cfg=INTERVALS[timeframe];
  const fetchPage=async(end)=>{
    const params=new URLSearchParams({category:"linear",symbol:symbol+"USDT",interval:cfg.api,limit:String(HISTORY_PAGE_SIZE)});
    if(Number.isFinite(end))params.set("end",String(end));
    const response=await fetch(BASE+"/v5/market/kline?"+params.toString(),{headers:{Accept:"application/json"},signal:AbortSignal.timeout(7000)});
    if(!response.ok)throw new Error("Bybit history HTTP "+response.status+" for "+symbol+" "+timeframe);
    const payload=await response.json();
    if(payload.retCode!==0||!Array.isArray(payload.result?.list))throw new Error("Bybit history API error for "+symbol+" "+timeframe+": "+(payload.retMsg||"invalid response"));
    return payload.result.list;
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
async function ensureHistory(env){
  const stateKey="brain:history:state:v2";
  let state=await env.ANALYSIS_KV.get(stateKey,"json");
  const needsExpansion=state?.schema==="bybit-v2-history-v5"&&
    (state.status==="INSUFFICIENT_VERIFIED_SAMPLES"||(state.status==="COMPLETE"&&Number(state.stored||0)<TARGET_LABELS));
  if(state?.schema==="bybit-v2-history-v5"&&state.status!=="FETCHING"&&!needsExpansion&&
    (state.status!=="COMPLETE"||Number(state.stored||0)>=TARGET_LABELS))return state;
  const historyPages=needsExpansion
    ?Math.min(MAX_HISTORY_PAGES,Number(state.historyPages||HISTORY_PAGES)+2)
    :HISTORY_PAGES;
  if(needsExpansion&&historyPages<=Number(state.historyPages||HISTORY_PAGES)){
    state.status="HISTORY_EXHAUSTED";state.updatedAt=new Date().toISOString();
    await env.ANALYSIS_KV.put(stateKey,JSON.stringify(state),{expirationTtl:60*60*24*30});
    return state;
  }
  const now=Date.now(),datasets={};
  for(const symbol of SYMBOLS){
    const rows=await Promise.all(Object.keys(INTERVALS).map(async timeframe=>[timeframe,await fetchBars(symbol,timeframe,now,historyPages)]));
    datasets[symbol]=Object.fromEntries(rows);
  }
  const writes=[];
  for(const symbol of SYMBOLS)for(const timeframe of Object.keys(INTERVALS)){
    const bars=datasets[symbol][timeframe];
    writes.push(env.ANALYSIS_KV.put("brain:history:data:"+symbol+":"+timeframe,JSON.stringify({schema:"bybit-linear-klines-v1",symbol,timeframe,fetchedAt:new Date(now).toISOString(),bars}),{expirationTtl:60*60*24*30}));
  }
  await Promise.all(writes);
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
  state={schema:"bybit-v2-history-v5",status:"COLLECTING",source:"Bybit public USDT linear perpetual klines",fetchedAt:new Date(now).toISOString(),startedAt:new Date(Math.ceil(now/TICK_INTERVAL_MS)*TICK_INTERVAL_MS).toISOString(),totalTicks:maxSteps*streams.length,
    labelMethod:"V2 strategy snapshot at confirmed candle close; next candle high/low/close; 1.5 ATR stop, 2R target, 0.18% round-trip friction",
    targetLabels:TARGET_LABELS,historyPages,stored:0,correct:0,wrong:0,neutral:0,unverified:0,scanned:0,streams};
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
  if(state.status==="COMPLETE"||state.status==="HISTORY_EXHAUSTED"||state.stored>=TARGET_LABELS)return {...state,status:state.stored>=TARGET_LABELS?"COMPLETE":state.status};
  const startedAt=Date.parse(state.startedAt||"");
  if(!Number.isFinite(startedAt)||now<startedAt)return state;
  const tickIndex=Math.floor((now-startedAt)/TICK_INTERVAL_MS);
  if(tickIndex>=state.totalTicks){
    const rows=[];let cursor;
    do{
      const page=await env.ANALYSIS_KV.list({prefix:"v2history:v5:",limit:1000,...(cursor?{cursor}:{})});
      rows.push(...(page.keys||[]));cursor=page.list_complete?undefined:page.cursor;
    }while(cursor);
    state.stored=rows.length;
    state.correct=rows.filter(x=>x.metadata?.outcome==="CORRECT").length;
    state.wrong=rows.filter(x=>x.metadata?.outcome==="WRONG").length;
    state.status=state.stored>=TARGET_LABELS?"COMPLETE":state.historyPages>=MAX_HISTORY_PAGES?"HISTORY_EXHAUSTED":"INSUFFICIENT_VERIFIED_SAMPLES";
    state.scanned=state.totalTicks;state.updatedAt=new Date(now).toISOString();
    await env.ANALYSIS_KV.put("brain:history:state:v2",JSON.stringify(state),{expirationTtl:60*60*24*30});
    return state;
  }
  const streamIndex=tickIndex%state.streams.length;
  const stepIndex=Math.floor(tickIndex/state.streams.length);
  const stream=state.streams[streamIndex];
  if(stream.done)return state;
  const cfg=INTERVALS[stream.timeframe],barsData=await env.ANALYSIS_KV.get("brain:history:data:"+stream.symbol+":"+stream.timeframe,"json");
  if(barsData?.schema!=="bybit-linear-klines-v1"||!Array.isArray(barsData.bars))throw new Error("Historical cache missing: "+stream.symbol+" "+stream.timeframe);
  const barIndex=stream.startIndex+stepIndex;
  if(barIndex<stream.endIndex){
    const bars=barsData.bars,bar=bars[barIndex],future=bars[barIndex+1];
    if(bar?.confirmed&&future?.confirmed&&future.time===bar.time+cfg.ms){
      const datasets={};
      for(const tf of Object.keys(INTERVALS)){
        const frame=await env.ANALYSIS_KV.get("brain:history:data:"+stream.symbol+":"+tf,"json");
        if(frame?.schema!=="bybit-linear-klines-v1"||!Array.isArray(frame.bars))throw new Error("Historical cache missing: "+stream.symbol+" "+tf);
        datasets[tf]=frame.bars;
      }
      const decisionAt=bar.time+cfg.ms;
      const data=makeReplayData(datasets,decisionAt,stream.timeframe,bar);
      const market={ticker:{last:bar.close}}; // Historical spread is unavailable; no synthetic bid/ask is invented.
      const result=evaluateV2({symbol:stream.symbol,timeframe:stream.timeframe,data,market,now:decisionAt+1,config:{}});
      const snapshot=result?.featureSnapshot,decision=snapshot?.candidateDirection;
      if(["LONG","SHORT"].includes(decision)){
        const direction=decision==="LONG"?1:-1,atr=Number(snapshot.frames?.entry?.atr);
        const labelled=classifyHistoricalOutcome({direction,entryPrice:bar.close,atr,futureBar:future});
        if(["CORRECT","WRONG"].includes(labelled.outcome)){
          const id="BYBIT-HIST-V5:"+stream.symbol+":"+stream.timeframe+":"+bar.time,key="v2history:v5:"+id;
          if(!await env.ANALYSIS_KV.get(key)){
            const record={id,system:"V2",paperMode:"HISTORICAL_REPLAY",historical:true,dataSource:"BYBIT_PUBLIC_LINEAR_KLINE",
              venue:"Bybit USDT perpetual",symbol:stream.symbol,timeframe:stream.timeframe,decision,outcome:labelled.outcome,
              strategy:result.selectedStrategy,entryPrice:bar.close,exitPrice:labelled.exitPrice,pnlPct:labelled.pnlPct,
              stopLoss:labelled.stop,takeProfit1:labelled.target,decidedAt:new Date(decisionAt).toISOString(),
              candleCloseTime:new Date(decisionAt).toISOString(),evaluatedAt:new Date(decisionAt+cfg.ms).toISOString(),
              labelMethod:state.labelMethod,spreadDataAvailable:false,featureSnapshot:snapshot};
            await env.ANALYSIS_KV.put(key,JSON.stringify(record),{expirationTtl:60*60*24*180,metadata:{
              id,symbol:record.symbol,timeframe:record.timeframe,decision,outcome:record.outcome,decidedAt:record.decidedAt,historical:true}});
          }
        }
      }
    }
  }
  // Persist aggregate progress every 14 minutes, not every Cron tick, to
  // respect the Workers KV write budget. The replay position is time-derived.
  if(tickIndex%7===0||tickIndex+1>=state.totalTicks){
    const rows=[];
    let cursor;
    do{
      const page=await env.ANALYSIS_KV.list({prefix:"v2history:v5:",limit:1000,...(cursor?{cursor}:{})});
      rows.push(...(page.keys||[]));
      cursor=page.list_complete?undefined:page.cursor;
    }while(cursor);
    state.stored=rows.length;
    state.correct=rows.filter(x=>x.metadata?.outcome==="CORRECT").length;
    state.wrong=rows.filter(x=>x.metadata?.outcome==="WRONG").length;
    state.scanned=tickIndex+1;
    state.updatedAt=new Date(now).toISOString();
    if(state.stored>=TARGET_LABELS)state.status="COMPLETE";
    else if(tickIndex+1>=state.totalTicks)state.status=state.historyPages>=MAX_HISTORY_PAGES?"HISTORY_EXHAUSTED":"INSUFFICIENT_VERIFIED_SAMPLES";
    await env.ANALYSIS_KV.put("brain:history:state:v2",JSON.stringify(state),{expirationTtl:60*60*24*30});
  }
  return state;
}
