// Multi-specialist decision council for V2 shadow research only.
import { forecastMarket } from "./forecast-engine.js";
// These are deterministic, auditable agents—not external LLM calls or win probabilities.
const sign = value => value > 0 ? 1 : value < 0 ? -1 : 0;
const clamp = (value, min=-1, max=1) => Math.max(min, Math.min(max, value));
const direction = value => value > 0 ? "LONG" : value < 0 ? "SHORT" : "NEUTRAL";
function frameBias(frame) {
  if (!frame?.valid) return 0;
  const ema = sign(Number(frame.emaSlope)) + sign(Number(frame.ema20GapPct)) + sign(Number(frame.ema50GapPct));
  const di = sign(Number(frame.plusDI) - Number(frame.minusDI));
  const rsi = Number(frame.rsi);
  const rsiBias = Number.isFinite(rsi) ? (rsi > 52 && rsi < 75 ? 1 : rsi < 48 && rsi > 25 ? -1 : 0) : 0;
  const supertrend = frame.supertrend === "UP" ? 1 : frame.supertrend === "DOWN" ? -1 : 0;
  const ichi = frame.ichimokuBull ? 1 : frame.ichimokuBear ? -1 : 0;
  return clamp(ema * .16 + di * .22 + rsiBias * .12 + supertrend * .22 + ichi * .28);
}
function agent(name, bias, evidence, risk="NORMAL") {
  const vote = Math.abs(bias) < .18 ? 0 : sign(bias);
  return {name,vote:direction(vote),score:Number((Math.abs(bias)*100).toFixed(1)),evidence,risk};
}
export function runAICouncil(snapshot) {
  const frames = snapshot?.frames || {};
  const f4=frames["4h"], f1=frames["1h"], f30=frames["30m"], entry=frames.entry;
  const valid=[f4,f1,f30,entry].every(x=>x?.valid);
  if (!valid) return {schema:"shadow-ai-council-v1",mode:"SHADOW_ONLY",available:false,reason:"সব 4H/1H/30M/entry feature frame বৈধ নয়",agents:[],consensus:"NEUTRAL",agreementPct:0,confidenceMeaning:"সম্মতির স্কোর; জয়ের সম্ভাবনা নয়"};
  const trendBias=frameBias(f4)*.45+frameBias(f1)*.35+frameBias(f30)*.20;
  const momentumBias=clamp(sign(Number(entry.emaSlope))*.25+sign(Number(entry.plusDI)-Number(entry.minusDI))*.25+sign(Number(entry.rsi)-50)*.2+sign(Number(entry.vwapDistancePct))*.15+sign(Number(entry.candleBodyPct))*.15);
  const volume=Number(entry.relativeVolume);
  const volumeBias=Number.isFinite(volume)&&volume>=1.15?sign(Number(entry.candleBodyPct))*Math.min(1,(volume-1)/1.5):0;
  const structureBias=clamp(sign(Number(entry.donchianDistancePct))*.45+sign(Number(entry.closePosition))*.25+sign(Number(entry.ema20GapPct))*.30);
  const forecast=forecastMarket(frames);
  const forecastBias=forecast.available?forecast.score:0;
  const atrPct=Number(entry.atrPct),atrRank=Number(entry.atrPercentile),chop=Number(entry.choppiness);
  const highRisk=(Number.isFinite(atrRank)&&atrRank>=90)||(Number.isFinite(atrPct)&&atrPct>=2.5);
  const sideways=Number.isFinite(chop)&&chop>=61.8;
  const agents=[
    agent("TREND_ANALYST",trendBias,["4H/1H/30M EMA slope","DI direction","Supertrend and Ichimoku"]),
    agent("MOMENTUM_ANALYST",momentumBias,["RSI","DI momentum","VWAP distance","confirmed candle body"]),
    agent("VOLUME_ANALYST",volumeBias,["Relative volume","directional candle pressure"]),
    agent("MARKET_STRUCTURE_ANALYST",structureBias,["Donchian position","candle close position","EMA20 distance"]),
    agent("STATISTICAL_FORECAST_ANALYST",forecastBias,["4H/1H/30M statistical forecast baseline; not TimesFM"])
  ];
  const active=agents.filter(x=>x.vote!=="NEUTRAL");
  const longs=active.filter(x=>x.vote==="LONG").length, shorts=active.filter(x=>x.vote==="SHORT").length;
  const consensus=longs===shorts?"NEUTRAL":longs>shorts?"LONG":"SHORT";
  const agreementPct=active.length?Math.round(Math.max(longs,shorts)/active.length*100):0;
  const conflict=longs>0&&shorts>0;
  const vetoReasons=[];
  if(highRisk)vetoReasons.push("উচ্চ volatility: ঝুঁকি পর্যালোচনা প্রয়োজন");
  if(sideways&&consensus!=="NEUTRAL")vetoReasons.push("চপ/সাইডওয়ে বাজারে দিকনির্দেশক মতের নির্ভরযোগ্যতা কম");
  if(conflict)vetoReasons.push("বিশেষজ্ঞদের মধ্যে LONG/SHORT মতবিরোধ আছে");
  return {schema:"shadow-ai-council-v1",mode:"SHADOW_ONLY",available:true,consensus,agreementPct,
    activeAgents:active.length,longVotes:longs,shortVotes:shorts,conflict,highRisk,sideways,
    vetoReasons,forecast,agents,confidenceMeaning:"বিশেষজ্ঞদের সম্মতির স্কোর; calibrated win probability নয়"};
}
