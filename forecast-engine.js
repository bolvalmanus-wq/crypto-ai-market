// Lightweight, auditable statistical forecast baseline for shadow research.
// This is NOT Google's TimesFM and does not claim calibrated probabilities.
const clamp=(v,lo=-1,hi=1)=>Math.max(lo,Math.min(hi,Number.isFinite(v)?v:0));
const sign=v=>v>0?1:v<0?-1:0;
function frameMomentum(x){
 const slope=clamp(Number(x.emaSlope)/0.8);
 const alignment=clamp((Number(x.ema20GapPct)+Number(x.ema50GapPct)+Number(x.ema200GapPct))/1.8);
 const directional=clamp((Number(x.plusDI)-Number(x.minusDI))/35);
 const rsi=clamp((Number(x.rsi)-50)/28);
 const structure=clamp(Number(x.donchianDistancePct)/60);
 const candle=clamp(Number(x.candleBodyPct)/0.8);
 return clamp(slope*.24+alignment*.18+directional*.2+rsi*.12+structure*.14+candle*.12);
}
export function forecastMarket(frames={}){
 const entries=[["4h",frames["4h"],.45],["1h",frames["1h"],.35],["30m",frames["30m"],.20]];
 if(entries.some(([,x])=>!x?.valid))return {schema:"statistical-forecast-v1",available:false,model:"LOCAL_BASELINE",direction:"NEUTRAL",score:0,agreementPct:0,reason:"Forecast-এর জন্য 4H/1H/30M বৈধ feature প্রয়োজন",probabilityMeaning:"কোনো win probability নয়"};
 const signals=entries.map(([timeframe,x,weight])=>({timeframe,weight,bias:frameMomentum(x)}));
 const score=clamp(signals.reduce((sum,x)=>sum+x.bias*x.weight,0));
 const direction=Math.abs(score)<.12?"NEUTRAL":score>0?"LONG":"SHORT";
 const same=signals.filter(x=>direction!=="NEUTRAL"&&Math.sign(x.bias)===Math.sign(score)).reduce((n,x)=>n+x.weight,0);
 const agreementPct=direction==="NEUTRAL"?0:Math.round(same*100);
 const volatility=Number(frames["30m"].atrPercentile);
 const riskFlag=Number.isFinite(volatility)&&volatility>=90;
 return {schema:"statistical-forecast-v1",available:true,model:"LOCAL_BASELINE_NOT_TIMESFM",direction,score:Number(score.toFixed(4)),
  agreementPct,signals:signals.map(x=>({timeframe:x.timeframe,bias:Number(x.bias.toFixed(4))})),riskFlag,
  horizon:"next confirmed candle; directional context only",
  probabilityMeaning:"Forecast score and timeframe agreement; not calibrated win probability"};
}
