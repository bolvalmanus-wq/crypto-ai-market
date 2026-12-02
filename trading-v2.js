// Trading Analysis Software V2 — isolated research engine.
// This module never places orders and never changes the legacy decision.
import { predictBrainModel } from "./brain-model.js";
import { runAICouncil } from "./ai-council.js";
import { extractTraderIntelligence } from "./trader-intelligence.js";
const FRAMES = { "1m":60000,"30m":1800000,"1h":3600000,"4h":14400000 };
const clamp=(x,a=0,b=100)=>Math.max(a,Math.min(b,x));
const finite=x=>x!==null&&x!==undefined&&x!==""&&Number.isFinite(Number(x));
function confirmed(bars, tf, now=Date.now()){
  const step=FRAMES[tf];
  if(!step||!Array.isArray(bars))return [];
  const unique=new Map();
  for(const x of bars){
    if(!x||x.confirmed!==true||![x.time,x.open,x.high,x.low,x.close,x.volume].every(finite))continue;
    const time=Number(x.time),open=Number(x.open),high=Number(x.high),low=Number(x.low),close=Number(x.close),volume=Number(x.volume);
    if(!Number.isFinite(time)||time<=0||time+step>now||low<=0||high<low||open<low||open>high||close<low||close>high||volume<0)continue;
    unique.set(time,{...x,time,open,high,low,close,volume,confirmed:true});
  }
  const sorted=[...unique.values()].sort((a,b)=>a.time-b.time);
  // A missing interval invalidates rolling indicators across the gap. Keep only
  // the newest uninterrupted segment; if it is too short, the engine returns NO TRADE.
  let segmentStart=0;
  for(let i=1;i<sorted.length;i++)if(sorted[i].time-sorted[i-1].time!==step)segmentStart=i;
  return sorted.slice(segmentStart);
}
function ema(values,n){
  if(values.length<n)return NaN;
  const k=2/(n+1);let v=values.slice(0,n).reduce((a,b)=>a+b,0)/n;
  for(let i=n;i<values.length;i++)v=values[i]*k+v*(1-k);
  return v;
}
function wilderRsi(values,period=14){
  if(values.length<=period)return 50;
  let gain=0,loss=0;
  for(let i=1;i<=period;i++){const d=values[i]-values[i-1];gain+=Math.max(0,d);loss+=Math.max(0,-d);}
  let avgGain=gain/period,avgLoss=loss/period;
  for(let i=period+1;i<values.length;i++){const d=values[i]-values[i-1];avgGain=(avgGain*(period-1)+Math.max(0,d))/period;avgLoss=(avgLoss*(period-1)+Math.max(0,-d))/period;}
  if(avgGain===0&&avgLoss===0)return 50;
  if(avgLoss===0)return 100;
  if(avgGain===0)return 0;
  return 100-100/(1+avgGain/avgLoss);
}
function stats(bars){
  const c=bars.map(x=>Number(x.close)),h=bars.map(x=>Number(x.high)),l=bars.map(x=>Number(x.low)),v=bars.map(x=>Math.max(0,Number(x.volume)||0));
  if(c.length<210)return {valid:false,count:c.length,reason:"EMA200-এর জন্য কমপক্ষে ২১০টি নিশ্চিত ক্যান্ডেল দরকার"};
  const e20=ema(c,20),e50=ema(c,50),e200=ema(c,200),prev20=ema(c.slice(0,-5),20);
  const trs=bars.slice(1).map((x,i)=>Math.max(x.high-x.low,Math.abs(x.high-bars[i].close),Math.abs(x.low-bars[i].close)));
  const atr=trs.slice(-14).reduce((a,b)=>a+b,0)/14;
  const tr14=trs.slice(-14),hh=Math.max(...h.slice(-14)),ll=Math.min(...l.slice(-14));
  const chop=hh>ll?100*Math.log10(tr14.reduce((a,b)=>a+b,0)/(hh-ll))/Math.log10(14):100;
  // Wilder-smoothed directional movement and ADX(14).
  const dmPlus=[],dmMinus=[],trAll=[];
  for(let i=1;i<bars.length;i++){const up=h[i]-h[i-1],dn=l[i-1]-l[i];dmPlus.push(up>dn&&up>0?up:0);dmMinus.push(dn>up&&dn>0?dn:0);trAll.push(Math.max(h[i]-l[i],Math.abs(h[i]-c[i-1]),Math.abs(l[i]-c[i-1])));}
  let smTR=trAll.slice(0,14).reduce((a,b)=>a+b,0),smPlus=dmPlus.slice(0,14).reduce((a,b)=>a+b,0),smMinus=dmMinus.slice(0,14).reduce((a,b)=>a+b,0);
  const dx=[];
  for(let i=14;i<trAll.length;i++){smTR=smTR-smTR/14+trAll[i];smPlus=smPlus-smPlus/14+dmPlus[i];smMinus=smMinus-smMinus/14+dmMinus[i];const pdi=smTR?smPlus/smTR*100:0,mdi=smTR?smMinus/smTR*100:0;dx.push(100*Math.abs(pdi-mdi)/Math.max(1e-12,pdi+mdi));}
  let adx=dx.length>=14?dx.slice(0,14).reduce((a,b)=>a+b,0)/14:dx.length?dx.reduce((a,b)=>a+b,0)/dx.length:0;
  for(let i=14;i<dx.length;i++)adx=(adx*13+dx[i])/14;
  const plusDI=smTR?smPlus/smTR*100:0,minusDI=smTR?smMinus/smTR*100:0;
  const atrPct=atr/c[c.length-1]*100;
  const atrHist=[];
  // Compare each historical ATR with that bar's own close, not today's close.
  for(let end=Math.max(14,trs.length-100);end<=trs.length;end++){
    const window=trs.slice(end-14,end);
    const closeAtEnd=c[end];
    if(window.length===14&&Number.isFinite(closeAtEnd)&&closeAtEnd>0){
      atrHist.push(window.reduce((a,b)=>a+b,0)/14/closeAtEnd*100);
    }
  }
  const atrRank=atrHist.length?atrHist.filter(x=>x<=atrPct).length/atrHist.length*100:50;
  const rsi=wilderRsi(c,14);
  const avgVol=v.slice(-21,-1).reduce((a,b)=>a+b,0)/20,relVol=avgVol>0?v[v.length-1]/avgVol:null;
  const last=bars[bars.length-1],prior=bars.slice(-21,-1);
  const dcHigh=Math.max(...prior.map(x=>x.high)),dcLow=Math.min(...prior.map(x=>x.low));
  const vwapVol=bars.slice(-20).reduce((a,x)=>a+x.volume,0);
  const vwap=vwapVol?bars.slice(-20).reduce((a,x)=>a+(x.high+x.low+x.close)/3*x.volume,0)/vwapVol:last.close;
  const price=last.close, slope=finite(prev20)&&prev20!==0?(e20/prev20-1)*100:0;
  const mid=n=>(Math.max(...h.slice(-n))+Math.min(...l.slice(-n)))/2;
  const tenkan=mid(9),kijun=mid(26),spanA=(tenkan+kijun)/2,spanB=mid(52),cloudHigh=Math.max(spanA,spanB),cloudLow=Math.min(spanA,spanB);
  const ichimokuBull=price>cloudHigh&&tenkan>kijun,ichimokuBear=price<cloudLow&&tenkan<kijun;
  const typical=bars.slice(-20).map(x=>(x.high+x.low+x.close)/3),typicalMean=typical.reduce((a,b)=>a+b,0)/typical.length,typicalDev=typical.reduce((a,b)=>a+Math.abs(b-typicalMean),0)/typical.length;
  const cci=typicalDev?(typical[typical.length-1]-typicalMean)/(.015*typicalDev):0;
  const keltnerUpper=e20+2*atr,keltnerLower=e20-2*atr;
  const start=Math.max(1,bars.length-40);
  let supertrend=c[start-1]>=ema(c.slice(Math.max(0,start-200),start),20)?"UP":"DOWN",stUpper=Infinity,stLower=-Infinity;
  for(let i=start;i<bars.length;i++){
    const mp=(h[i]+l[i])/2,previousUpper=stUpper,previousLower=stLower;
    const trWindow=trs.slice(Math.max(0,i-14),i),localAtr=trWindow.length?trWindow.reduce((a,b)=>a+b,0)/trWindow.length:atr;
    const basicUpper=mp+1.5*Math.max(localAtr,1e-12),basicLower=mp-1.5*Math.max(localAtr,1e-12);
    stUpper=i===start?basicUpper:(basicUpper<previousUpper||c[i-1]>previousUpper?basicUpper:previousUpper);
    stLower=i===start?basicLower:(basicLower>previousLower||c[i-1]<previousLower?basicLower:previousLower);
    if(supertrend==="DOWN"&&c[i]>previousUpper)supertrend="UP";
    else if(supertrend==="UP"&&c[i]<previousLower)supertrend="DOWN";
  }
  const bull=price>e20&&e20>e50&&e50>e200&&slope>0&&ichimokuBull&&supertrend==="UP";
  const bear=price<e20&&e20<e50&&e50<e200&&slope<0&&ichimokuBear&&supertrend==="DOWN";
  return {valid:true,count:c.length,price,ema20:e20,ema50:e50,ema200:e200,emaSlope:slope,adx,plusDI,minusDI,choppiness:chop,atr,atrPct,atrPercentile:atrRank,rsi,cci,relativeVolume:relVol,vwap,keltnerUpper,keltnerLower,ichimokuBull,ichimokuBear,supertrend,donchianHigh:dcHigh,donchianLow:dcLow,bull,bear,last,high20:Math.max(...h.slice(-20)),low20:Math.min(...l.slice(-20)),_prior10:bars.slice(-11,-1),_older10:bars.slice(-21,-11)};
}
function regimeOf(x){
  if(!x.valid)return "INSUFFICIENT_DATA";
  if(x.atrPercentile>=90||x.atrPct>=2.5)return "HIGH_VOLATILITY";
  if(x.bull&&x.adx>=22&&x.choppiness<61.8)return "STRONG_BULLISH";
  if(x.bear&&x.adx>=22&&x.choppiness<61.8)return "STRONG_BEARISH";
  if(x.choppiness>=61.8||x.adx<18)return "SIDEWAYS";
  return "MIXED";
}
function sign(x){return x>0?1:x<0?-1:0;}
function assessCandlePressure(x,ti={}) {
  if(!x?.valid||!x.last)return {bias:"BALANCED",buyerScore:0,sellerScore:0,edge:0,nextCandle:"INDECISIVE",evidence:["Confirmed candle data unavailable"]};
  const c=x.last,range=Math.max(1e-12,Number(c.high)-Number(c.low));
  const closePosition=(2*Number(c.close)-Number(c.high)-Number(c.low))/range;
  const body=(Number(c.close)-Number(c.open))/range;
  const candle=ti.candle||{},structure=ti.structure||{},volume=ti.volume||{},availability=ti.dataAvailability||{};
  let buyer=0,seller=0;
  const evidence=[];
  const add=(direction,weight,label)=>{if(direction>0)buyer+=weight;else if(direction<0)seller+=weight;if(direction)evidence.push(label);};
  add(Math.abs(closePosition)>.15?Math.sign(closePosition):0,18,"Candle close location");
  add(Math.abs(body)>.12?Math.sign(body):0,14,"Candle body pressure");
  add(candle.bullishEngulfing?1:candle.bearishEngulfing?-1:0,14,"Engulfing pattern");
  add(candle.bullishPin?1:candle.bearishPin?-1:0,10,"Wick rejection");
  add((Number(structure.bosBull)-Number(structure.bosBear))+(Number(structure.chochBull)-Number(structure.chochBear)),12,"Structure break / change of character");
  add(Math.sign(Number(volume.volumePressureProxy)||0),8,"OHLCV volume-pressure proxy");
  add(Math.sign(Number(volume.obvSlope)||0),6,"OBV direction");
  if(availability.tradeDelta===true&&finite(volume.realDeltaPct))add(Math.sign(Number(volume.realDeltaPct)),18,"Real exchange taker-flow");
  if(finite(x.relativeVolume)&&x.relativeVolume>=1.2){
    if(closePosition>=.35&&body>0)buyer+=5;
    if(closePosition<=-.35&&body<0)seller+=5;
    if(closePosition>=.35&&body>0||closePosition<=-.35&&body<0)evidence.push("Above-average volume supports candle direction");
  }
  const edge=buyer-seller;
  const bias=edge>=18?"BUYER_PRESSURE":edge<=-18?"SELLER_PRESSURE":"BALANCED";
  const confirmedSweep=(structure.liquiditySweepLow&&
    (structure.chochBull||candle.bullishPin||candle.bullishEngulfing))?1:
    (structure.liquiditySweepHigh&&(structure.chochBear||candle.bearishPin||candle.bearishEngulfing))?-1:0;
  const nextCandle=confirmedSweep&&Math.sign(edge)===confirmedSweep?"REVERSAL_BIAS":
    Math.abs(edge)>=28?"CONTINUATION_BIAS":"INDECISIVE";
  return {bias,buyerScore:Math.round(buyer),sellerScore:Math.round(seller),edge:Math.round(edge),nextCandle,
    evidence:[...new Set(evidence)]};
}
function strategyScores(x, regime, ti={}) {
  const empty={
    trend:{direction:0,score:0,evidence:[]},
    breakout:{direction:0,score:0,evidence:[]},
    range:{direction:0,score:0,evidence:[]},
    reversal:{direction:0,score:0,evidence:[]},
    momentum:{direction:0,score:0,evidence:[]}
  };
  if(!x?.valid||!x.last)return empty;
  const c=x.last,range=Math.max(1e-12,c.high-c.low),closePos=(2*c.close-c.high-c.low)/range;
  const candle=ti.candle||{},structure=ti.structure||{},volume=ti.volume||{},volatility=ti.volatility||{};
  const candlePressure=assessCandlePressure(x,ti);
  const pressureDirection=candlePressure.bias==="BUYER_PRESSURE"?1:candlePressure.bias==="SELLER_PRESSURE"?-1:0;
  const execution=ti.execution||{},derivatives=ti.derivatives||{},availability=ti.dataAvailability||{};
  const trend=x.bull?1:x.bear?-1:0;
  const pullback=Math.abs(c.close-x.ema20)<=x.atr*1.25;
  const trendScore=trend&&sign(x.rsi-50)===trend&&sign(c.close-x.vwap)===trend&&pullback&&sign(closePos)===trend?trend:0;
  const momentumBull=x.adx>=25&&x.relativeVolume>=0.7&&x.emaSlope>=0.15&&x.supertrend==="UP"&&x.ichimokuBull&&x.rsi>=55&&x.rsi<=78&&c.close>x.vwap;
  const momentumBear=x.adx>=25&&x.relativeVolume>=0.7&&x.emaSlope<=-0.15&&x.supertrend==="DOWN"&&x.ichimokuBear&&x.rsi>=22&&x.rsi<=45&&c.close<x.vwap;
  let momentum=momentumBull?1:momentumBear?-1:0;
  // Real exchange taker flow is a confirmation only when it is actually supplied.
  if(momentum&&availability.tradeDelta===true&&finite(volume.realDeltaPct)&&sign(volume.realDeltaPct)!==momentum)momentum=0;
  const brokeUp=c.close>x.donchianHigh,brokeDown=c.close<x.donchianLow;
  const squeeze=finite(volatility.atrPct)&&x.atrPercentile<=25;
  const breakout=brokeUp&&x.relativeVolume>=(squeeze?1.5:1.3)?1:
    brokeDown&&x.relativeVolume>=(squeeze?1.5:1.3)?-1:0;
  const nearLow=c.close<=x.low20+x.atr*.35,nearHigh=c.close>=x.high20-x.atr*.35;
  const vwapStretch=finite(execution.vwapDistancePct)&&Math.abs(execution.vwapDistancePct)>=0.35;
  const bullishReject=closePos>0.25&&(candle.bullishPin===true||candle.bullishEngulfing===true||Number(candle.lowerWickPct)>=0.5);
  const bearishReject=closePos<-.25&&(candle.bearishPin===true||candle.bearishEngulfing===true||Number(candle.upperWickPct)>=0.5);
  const rangeScore=regime==="SIDEWAYS"?
    (nearLow&&x.rsi<42&&x.cci<-60&&c.close>x.keltnerLower&&bullishReject&&(!vwapStretch||execution.vwapDistancePct<0)?1:
     nearHigh&&x.rsi>58&&x.cci>60&&c.close<x.keltnerUpper&&bearishReject&&(!vwapStretch||execution.vwapDistancePct>0)?-1:0):0;
  // Reversal is enabled only after a confirmed liquidity sweep plus an independent
  // CHoCH or candle rejection. A wick alone is never treated as a reversal signal.
  const bullSweep=structure.liquiditySweepLow===true&&(structure.chochBull===true||bullishReject);
  const bearSweep=structure.liquiditySweepHigh===true&&(structure.chochBear===true||bearishReject);
  const deltaBull=availability.tradeDelta===true&&Number(volume.realDeltaPct)>0.05;
  const deltaBear=availability.tradeDelta===true&&Number(volume.realDeltaPct)<-0.05;
  const fundingCrowdedLong=availability.funding===true&&availability.longShort===true&&
    Number(derivatives.fundingRate)>0.0003&&Number(derivatives.longRatio)>0.60;
  const fundingCrowdedShort=availability.funding===true&&availability.longShort===true&&
    Number(derivatives.fundingRate)<-0.0003&&Number(derivatives.longRatio)<0.40;
  const reversal=bullSweep&&(!availability.tradeDelta||deltaBull||volume.obvSlope>0)?1:
    bearSweep&&(!availability.tradeDelta||deltaBear||volume.obvSlope<0)?-1:0;
  // Crowded positioning adds evidence, but is not a standalone entry trigger.
  const reversalScore=reversal?(fundingCrowdedLong&&reversal<0||fundingCrowdedShort&&reversal>0?90:84):0;
  return {
    trend:{direction:trendScore,score:trendScore?78:0,evidence:["EMA20/50/200 alignment","EMA slope","RSI + VWAP pullback confirmation"]},
    breakout:{direction:breakout,score:breakout?(squeeze?88:82):0,evidence:[squeeze?"ATR compression then confirmed Donchian expansion":"Close beyond previous 20-candle Donchian level","Relative volume confirmation"]},
    range:{direction:rangeScore,score:rangeScore?78:0,evidence:["Sideways regime","Support/resistance proximity","VWAP stretch and confirmed candle rejection"]},
    reversal:{direction:reversal,score:reversalScore,evidence:["Confirmed liquidity sweep","CHoCH or independent candle rejection",availability.tradeDelta?"Real taker-flow confirmation":"No real trade-delta feed; OHLCV proxy only",fundingCrowdedLong||fundingCrowdedShort?"Crowded derivatives positioning":"Funding/positioning not extreme"]},
    momentum:{direction:momentum,score:momentum?84:0,evidence:["ADX >= 25","EMA slope + Supertrend + Ichimoku","RSI/VWAP continuation",availability.tradeDelta?"Real taker-flow agrees":"Trade delta unavailable; not fabricated"]},
    candlePressure
  };
}
function featureRow(x,traderIntelligence=null){
  if(!x?.valid)return {valid:false,count:Number(x?.count)||0};
  const last=x.last||{};
  const range=Math.max(1e-12,Number(last.high)-Number(last.low));
  const donchianWidth=Math.max(1e-12,x.donchianHigh-x.donchianLow);
  return {
    valid:true,count:x.count,
    price:x.price,ema20:x.ema20,ema50:x.ema50,ema200:x.ema200,emaSlope:x.emaSlope,
    ema20GapPct:x.price?(x.price/x.ema20-1)*100:0,
    ema50GapPct:x.price?(x.price/x.ema50-1)*100:0,
    ema200GapPct:x.price?(x.price/x.ema200-1)*100:0,
    adx:x.adx,plusDI:x.plusDI,minusDI:x.minusDI,choppiness:x.choppiness,
    atr:x.atr,atrPct:x.atrPct,atrPercentile:x.atrPercentile,rsi:x.rsi,cci:x.cci,
    relativeVolume:x.relativeVolume,vwap:x.vwap,vwapDistancePct:x.vwap?(x.price/x.vwap-1)*100:null,
    donchianDistancePct:((x.price-(x.donchianHigh+x.donchianLow)/2)/donchianWidth)*100,
    closePosition:range?(2*Number(last.close)-Number(last.high)-Number(last.low))/range:0,
    candleBodyPct:x.price?(Number(last.close)-Number(last.open))/x.price*100:0,
    keltnerUpper:x.keltnerUpper,keltnerLower:x.keltnerLower,
    traderIntelligence,
    ichimokuBull:x.ichimokuBull,ichimokuBear:x.ichimokuBear,supertrend:x.supertrend,
    donchianHigh:x.donchianHigh,donchianLow:x.donchianLow,bull:x.bull,bear:x.bear
  };
}
function evaluateV2({symbol,timeframe,data,market,now=Date.now(),accountEquity=null,config={},brainModel=null}){
  const frames=data?.candles||{};
  const four=confirmed(frames["4h"],"4h",now);
  const one=confirmed(frames["1h"],"1h",now);
  const thirty=confirmed(frames["30m"],"30m",now);
  const entryTf=["1m","30m","1h","4h"].includes(timeframe)?timeframe:"30m";
  const entry=confirmed(frames[entryTf],entryTf,now);
  const s4=stats(four),s1=stats(one),s30=stats(thirty),se=stats(entry);
  const regimes=[regimeOf(s4),regimeOf(s1),regimeOf(s30)];
  const regime=[...regimes,regimeOf(se)].includes("HIGH_VOLATILITY")?"HIGH_VOLATILITY":regimes[0];
  const intelligence={
    "4h":extractTraderIntelligence(four,data?.derivatives,market),
    "1h":extractTraderIntelligence(one,data?.derivatives,market),
    "30m":extractTraderIntelligence(thirty,data?.derivatives,market),
    entry:extractTraderIntelligence(entry,data?.derivatives,market)
  };
  const strategies=strategyScores(se,regime,intelligence.entry);
  const candleForecast=strategies.candlePressure||assessCandlePressure(se,intelligence.entry);
  const eligible=Object.entries(strategies).filter(([k,v])=>v.direction!==0&&v.score>0);
  eligible.sort((a,b)=>b[1].score-a[1].score);
  const selected=eligible[0]||null;
  const direction=selected?selected[1].direction:0;
  const directionName=direction>0?"LONG":direction<0?"SHORT":"NO TRADE";
  const price=Number(market?.ticker?.last);
  const bid=Number(market?.ticker?.bid),ask=Number(market?.ticker?.ask);
  const spreadPct=bid>0&&ask>=bid?(ask-bid)/((ask+bid)/2)*100:null;
  const reasons=[];
  if(!s4.valid||!s1.valid||!s30.valid||!se.valid)reasons.push("4H/1H/30M এবং entry timeframe-এ পর্যাপ্ত নিশ্চিত candle নেই");
  if(regime==="HIGH_VOLATILITY")reasons.push("High-volatility regime: নতুন trade বন্ধ");
  if(!selected)reasons.push("কোনো strategy-তে পূর্ণ entry setup নেই");
  const htfAligned=direction!==0&&(
    selected?.[0]==="range"
      ? regimes[0]==="SIDEWAYS"&&regimes[1]==="SIDEWAYS"
      : (direction>0&&s4.bull&&s1.bull)||(direction<0&&s4.bear&&s1.bear)
  );
  if(direction!==0&&!htfAligned)reasons.push("4H ও 1H trend একই দিকে নিশ্চিত নয়");
  const s30Entry=strategyScores(s30,regimes[2],intelligence["30m"])[selected?.[0]||"trend"];
  const entryAligned=direction!==0&&(
    selected?.[0]==="range"
      ? regimes[2]==="SIDEWAYS"&&s30Entry?.direction===direction
      : selected?.[0]==="breakout"
        ? s30Entry?.direction===direction
        : direction>0?s30.bull: s30.bear
  );
  if(direction!==0&&!entryAligned)reasons.push("30M trend/structure confirmation অনুপস্থিত");
  if(!finite(price)||price<=0)reasons.push("Live ticker price অনুপস্থিত বা অবৈধ");
  if(spreadPct===null)reasons.push("Bid/Ask spread data অনুপস্থিত");
  else if(spreadPct>Number(config.maxSpreadPct??0.10))reasons.push("Spread অনুমোদিত সীমার বেশি");
  if(se.atr<=0||!finite(se.atr))reasons.push("ATR/stop distance অবৈধ");
  const scoreParts={
    trend:htfAligned?25:0,
    structure:selected?20:0,
    momentum:selected&&sign(se.rsi-50)===direction?15:0,
    volume:selected&&finite(se.relativeVolume)&&se.relativeVolume>=(selected[0]==="reversal"?1.1:1.3)?15:0,
    multiTimeframe:htfAligned&&entryAligned?15:0,
    regime:regime!=="HIGH_VOLATILITY"&&regime!=="INSUFFICIENT_DATA"?10:0
  };
  const score=Object.values(scoreParts).reduce((a,b)=>a+b,0);
  const confidenceScore=score;
  const entryPrice=price;
  const stopDistance=Math.max(se.atr*Number(config.atrStopMultiple??1.5),entryPrice*0.001);
  const stopLoss=direction>0?entryPrice-stopDistance:direction<0?entryPrice+stopDistance:null;
  const tp1=direction>0?entryPrice+2*stopDistance:direction<0?entryPrice-2*stopDistance:null;
  const tp2=direction>0?entryPrice+3*stopDistance:direction<0?entryPrice-3*stopDistance:null;
  const rr=direction?Math.abs(tp1-entryPrice)/Math.abs(entryPrice-stopLoss):0;
  if(direction&&rr+1e-9<2)reasons.push("Risk/Reward 1:2-এর কম");
  const mandatoryOk=reasons.length===0&&score>=75&&direction!==0;
  const decision=mandatoryOk?directionName:"NO TRADE";
  const equity=Number(accountEquity);
  const riskFraction=clamp(Number(config.riskPct??0.5),0.01,1)/100;
  const riskAmount=finite(equity)&&equity>0?equity*riskFraction:null;
  const positionSize=riskAmount!==null&&stopDistance>0?riskAmount/stopDistance:null;
  const featureSnapshot={
    schema:"v2-shadow-features-1",
    capturedAt:new Date(now).toISOString(),
    regime,
    regimeByTimeframe:{"4h":regimes[0],"1h":regimes[1],"30m":regimes[2]},\n    entryTimeframe:entryTf,
    selectedStrategy:selected?selected[0]:"NONE",
    candidateDirection:directionName,
    scoreBreakdown:scoreParts,
    spreadPct,
    frames:{
      "4h":featureRow(s4,intelligence["4h"]),
      "1h":featureRow(s1,intelligence["1h"]),
      "30m":featureRow(s30,intelligence["30m"]),
      entry:featureRow(se,intelligence.entry)
    }
  };
  const aiCouncil=runAICouncil(featureSnapshot);
  featureSnapshot.aiCouncil=aiCouncil;
  const brainPrediction=predictBrainModel(brainModel,{symbol,timeframe,strategy:selected?selected[0].toUpperCase():"NONE",featureSnapshot});
  return {
    version:"V2",mode:"TESTING_ONLY",liveTrading:false,symbol,timeframe,
    marketRegime:regime,regimeByTimeframe:{ "4h":regimes[0],"1h":regimes[1],"30m":regimes[2]},
    mainTrend:s4.bull?"BULLISH":s4.bear?"BEARISH":"SIDEWAYS",
    selectedStrategy:selected?selected[0].toUpperCase():"NONE",
    strategies:Object.fromEntries(Object.entries(strategies).map(([k,v])=>[k,{...v}])),
    decision,confidenceScore,confidenceMeaning:"Rule-based score; not a calibrated win probability",
    entryPrice:decision==="NO TRADE"?null:entryPrice,stopLoss:decision==="NO TRADE"?null:stopLoss,
    takeProfit1:decision==="NO TRADE"?null:tp1,takeProfit2:decision==="NO TRADE"?null:tp2,
    riskReward:decision==="NO TRADE"?null:rr,riskPct:Number(config.riskPct??0.5),
    riskAmount,positionSize,spreadPct,scoreBreakdown:scoreParts,
    timeframeAgreement:{ "4h":s4.bull?"LONG":s4.bear?"SHORT":"NEUTRAL","1h":s1.bull?"LONG":s1.bear?"SHORT":"NEUTRAL","30m":s30.bull?"LONG":s30.bear?"SHORT":"NEUTRAL"},
    evidence:[...(selected?.[1].evidence||[]),...candleForecast.evidence],candleForecast,contradictingEvidence:reasons,
    invalidation:decision==="LONG"?"Entry timeframe close below stop-loss / confirmed structure break":decision==="SHORT"?"Entry timeframe close above stop-loss / confirmed structure break":"No valid entry; remain flat",
    dataQuality:{ "4h":{valid:s4.valid,count:s4.count},"1h":{valid:s1.valid,count:s1.count},"30m":{valid:s30.valid,count:s30.count},entry:{timeframe:entryTf,valid:se.valid,count:se.count}},
    // Immutable, compact feature vector for later supervised calibration.
    // These are raw observations, not probabilities or learned weights.
    featureSnapshot,
    aiCouncil,
    brainPrediction,
    createdAt:new Date(now).toISOString()
  };
}
export { evaluateV2, strategyScores };
