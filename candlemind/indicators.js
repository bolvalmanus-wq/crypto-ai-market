// CANDLEMIND AI — deterministic OHLCV indicator calculations.
// All returned series align with input candle indexes; warm-up values are null.
// These are descriptive studies, not standalone trade recommendations.
const isNum = v => v !== null && v !== undefined && Number.isFinite(Number(v));
const n = v => Number(v);
const validBars = bars => Array.isArray(bars) && bars.every(b =>
  b && ["open","high","low","close"].every(k => isNum(b[k])) &&
  n(b.high) >= n(b.low) && n(b.open) >= n(b.low) && n(b.open) <= n(b.high) &&
  n(b.close) >= n(b.low) && n(b.close) <= n(b.high) &&
  (b.volume === undefined || b.volume === null || (isNum(b.volume) && n(b.volume) >= 0))
);
const nulls = length => Array(length).fill(null);
const mean = xs => xs.reduce((a,b)=>a+b,0)/xs.length;

function sma(values, period) {
  const out=nulls(values.length);
  if (!Number.isInteger(period)||period<1) return out;
  let sum=0;
  for(let i=0;i<values.length;i++){
    if(!isNum(values[i])) continue;
    sum+=n(values[i]);
    if(i>=period) sum-=n(values[i-period]);
    if(i>=period-1) out[i]=sum/period;
  }
  return out;
}

function ema(values, period) {
  const out=nulls(values.length);
  if (!Number.isInteger(period)||period<1) return out;
  const alpha=2/(period+1);
  let seed=[];
  let previous=null;
  for(let i=0;i<values.length;i++){
    if(!isNum(values[i])) { seed=[]; previous=null; continue; }
    const value=n(values[i]);
    if(previous===null){
      seed.push(value);
      if(seed.length===period){ previous=mean(seed); out[i]=previous; }
    } else {
      previous=alpha*value+(1-alpha)*previous;
      out[i]=previous;
    }
  }
  return out;
}

function wma(values, period) {
  const out=nulls(values.length), divisor=period*(period+1)/2;
  if(!Number.isInteger(period)||period<1) return out;
  for(let i=period-1;i<values.length;i++){
    const window=values.slice(i-period+1,i+1);
    if(window.some(v=>!isNum(v))) continue;
    out[i]=window.reduce((sum,v,j)=>sum+n(v)*(j+1),0)/divisor;
  }
  return out;
}

function rsi(values, period=14) {
  const out=nulls(values.length);
  if(!Number.isInteger(period)||period<1||values.length<=period) return out;
  let gains=0,losses=0;
  for(let i=1;i<=period;i++){
    const d=n(values[i])-n(values[i-1]);
    gains+=Math.max(d,0); losses+=Math.max(-d,0);
  }
  let avgGain=gains/period,avgLoss=losses/period;
  const calc=()=>avgLoss===0?(avgGain===0?50:100):100-100/(1+avgGain/avgLoss);
  out[period]=calc();
  for(let i=period+1;i<values.length;i++){
    const d=n(values[i])-n(values[i-1]);
    avgGain=(avgGain*(period-1)+Math.max(d,0))/period;
    avgLoss=(avgLoss*(period-1)+Math.max(-d,0))/period;
    out[i]=calc();
  }
  return out;
}

function trueRanges(bars) {
  return bars.map((b,i)=>{
    const high=n(b.high),low=n(b.low);
    return i===0?high-low:Math.max(high-low,Math.abs(high-n(bars[i-1].close)),Math.abs(low-n(bars[i-1].close)));
  });
}

function wilderAverage(values, period) {
  const out=nulls(values.length);
  if(!Number.isInteger(period)||period<1||values.length<period) return out;
  let current=mean(values.slice(0,period));
  out[period-1]=current;
  for(let i=period;i<values.length;i++){current=(current*(period-1)+values[i])/period;out[i]=current;}
  return out;
}

function atr(bars, period=14) {
  if(!validBars(bars)) return [];
  return wilderAverage(trueRanges(bars),period);
}

function macd(values, fast=12, slow=26, signal=9) {
  if(!(fast>0&&slow>fast&&signal>0)) return {macd:nulls(values.length),signal:nulls(values.length),histogram:nulls(values.length)};
  const f=ema(values,fast),s=ema(values,slow);
  const line=values.map((_,i)=>f[i]===null||s[i]===null?null:f[i]-s[i]);
  const signalLine=ema(line,signal);
  return {macd:line,signal:signalLine,histogram:line.map((v,i)=>v===null||signalLine[i]===null?null:v-signalLine[i])};
}

function stochastic(bars, period=14, smooth=3) {
  const k=nulls(bars.length);
  for(let i=period-1;i<bars.length;i++){
    const window=bars.slice(i-period+1,i+1),lo=Math.min(...window.map(b=>n(b.low))),hi=Math.max(...window.map(b=>n(b.high)));
    k[i]=hi===lo?50:100*(n(bars[i].close)-lo)/(hi-lo);
  }
  const d=sma(k,smooth);
  return {k,d};
}

function bollinger(values,period=20,multiplier=2) {
  const middle=sma(values,period),upper=nulls(values.length),lower=nulls(values.length),bandwidth=nulls(values.length),percentB=nulls(values.length);
  for(let i=period-1;i<values.length;i++){
    if(middle[i]===null) continue;
    const window=values.slice(i-period+1,i+1).map(n),variance=mean(window.map(v=>(v-middle[i])**2)),sd=Math.sqrt(variance);
    upper[i]=middle[i]+multiplier*sd;lower[i]=middle[i]-multiplier*sd;
    bandwidth[i]=middle[i]===0?null:(upper[i]-lower[i])/middle[i]*100;
    percentB[i]=upper[i]===lower[i]?50:(n(values[i])-lower[i])/(upper[i]-lower[i])*100;
  }
  return {upper,middle,lower,bandwidth,percentB};
}

function analyzeStudies(bars, options={}) {
  if(!validBars(bars)) return {valid:false,error:"Invalid OHLCV input",candleCount:0,studies:{}};
  const closes=bars.map(b=>n(b.close)), period=options.period||14;
  const rsiSeries=rsi(closes,period),atrSeries=atr(bars,period);
  const macdSeries=macd(closes,options.macdFast||12,options.macdSlow||26,options.macdSignal||9);
  const stoch=stochastic(bars,options.stochPeriod||14,options.stochSmooth||3);
  const bands=bollinger(closes,options.bollingerPeriod||20,options.bollingerMultiplier||2);
  const studies={
    sma20:sma(closes,20),sma50:sma(closes,50),ema9:ema(closes,9),ema20:ema(closes,20),ema50:ema(closes,50),
    wma20:wma(closes,20),rsi:rsiSeries,atr:atrSeries,macd:macdSeries,stochastic:stoch,bollinger:bands
  };
  const latest={};
  for(const [key,value] of Object.entries(studies)){
    if(Array.isArray(value)) latest[key]=value.at(-1);
    else {latest[key]={};for(const [sub,series] of Object.entries(value)) latest[key][sub]=series.at(-1);}
  }
  return {schema:"candlemind-studies-v1",valid:true,candleCount:bars.length,studies,latest,
    note:"Indicator outputs are mathematical features. Interpret with price structure, market regime, data quality and out-of-sample validation."};
}

export { sma, ema, wma, rsi, trueRanges, atr, macd, stochastic, bollinger, analyzeStudies, validBars };
