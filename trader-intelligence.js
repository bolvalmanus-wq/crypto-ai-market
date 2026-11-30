// Trader-grade market intelligence for V2 shadow research.
// Uses confirmed OHLCV bars only. OHLCV-derived signed volume is a proxy,
// never labelled as exchange trade-delta/CVD. Missing external data stays null.
const finite = value => value !== null && value !== undefined && value !== "" && Number.isFinite(Number(value));
const clamp = (value, low=-1, high=1) => Math.max(low, Math.min(high, Number.isFinite(value) ? value : 0));
const mean = values => values.length ? values.reduce((a,b)=>a+b,0)/values.length : 0;

function pivots(bars, left=2, right=2) {
  const highs=[], lows=[];
  for(let i=left;i<bars.length-right;i++){
    const high=Number(bars[i].high),low=Number(bars[i].low);
    if(bars.slice(i-left,i+right+1).every((bar,j)=>j===left||high>=Number(bar.high)))highs.push({index:i,price:high});
    if(bars.slice(i-left,i+right+1).every((bar,j)=>j===left||low<=Number(bar.low)))lows.push({index:i,price:low});
  }
  return {highs,lows};
}
function extractTraderIntelligence(bars, derivatives={}, market={}) {
  const rows=Array.isArray(bars)?bars.filter(x=>x&&[x.open,x.high,x.low,x.close,x.volume].every(finite)).slice(-120):[];
  const empty={schema:"trader-intelligence-v1",valid:false,reason:"কমপক্ষে 30টি নিশ্চিত candle প্রয়োজন"};
  if(rows.length<30)return empty;
  const last=rows.at(-1),prev=rows.at(-2),price=Number(last.close);
  const range=Math.max(1e-12,Number(last.high)-Number(last.low));
  const body=Number(last.close)-Number(last.open),upper=Number(last.high)-Math.max(Number(last.open),Number(last.close));
  const lower=Math.min(Number(last.open),Number(last.close))-Number(last.low);
  const closePosition=clamp((2*price-Number(last.high)-Number(last.low))/range);
  const bodyPct=Math.abs(body)/range,upperWickPct=upper/range,lowerWickPct=lower/range;
  const bullishEngulfing=Number(prev.close)<Number(prev.open)&&price>Number(last.open)&&Number(last.open)<=Number(prev.close)&&price>=Number(prev.open);
  const bearishEngulfing=Number(prev.close)>Number(prev.open)&&price<Number(last.open)&&Number(last.open)>=Number(prev.close)&&price<=Number(prev.open);
  const bullishPin=lowerWickPct>=.58&&bodyPct<=.32&&closePosition>=.35;
  const bearishPin=upperWickPct>=.58&&bodyPct<=.32&&closePosition<=-.35;
  const insideBar=Number(last.high)<Number(prev.high)&&Number(last.low)>Number(prev.low);
  const outsideBar=Number(last.high)>Number(prev.high)&&Number(last.low)<Number(prev.low);
  const prior=rows.slice(-21,-1),priorHigh=Math.max(...prior.map(x=>Number(x.high))),priorLow=Math.min(...prior.map(x=>Number(x.low)));
  const currentVolume=Number(last.volume),averageVolume=mean(prior.map(x=>Number(x.volume)));
  const relativeVolume=averageVolume>0?currentVolume/averageVolume:null;
  const signedVolumeProxy=rows.slice(-20).reduce((sum,x)=>sum+(Number(x.close)>Number(x.open)?Number(x.volume):Number(x.close)<Number(x.open)?-Number(x.volume):0),0);
  const totalVolume=rows.slice(-20).reduce((sum,x)=>sum+Number(x.volume),0);
  const volumePressureProxy=totalVolume?signedVolumeProxy/totalVolume:0;
  let obv=0;const obvSeries=[];
  for(let i=1;i<rows.length;i++){obv+=Math.sign(Number(rows[i].close)-Number(rows[i-1].close))*Number(rows[i].volume);obvSeries.push(obv);}
  const obvSlope=obvSeries.length>5?clamp((obvSeries.at(-1)-obvSeries.at(-6))/(Math.abs(obvSeries.at(-6))+totalVolume+1),-1,1):0;
  const swings=pivots(rows);
  const lastHighs=swings.highs.slice(-2),lastLows=swings.lows.slice(-2);
  const higherHigh=lastHighs.length===2&&lastHighs[1].price>lastHighs[0].price;
  const lowerHigh=lastHighs.length===2&&lastHighs[1].price<lastHighs[0].price;
  const higherLow=lastLows.length===2&&lastLows[1].price>lastLows[0].price;
  const lowerLow=lastLows.length===2&&lastLows[1].price<lastLows[0].price;
  const structureTrend=higherHigh&&higherLow?"BULLISH":lowerHigh&&lowerLow?"BEARISH":"RANGE";
  const priorSwingHigh=lastHighs.at(-1)?.price??priorHigh,priorSwingLow=lastLows.at(-1)?.price??priorLow;
  const bosBull=price>priorSwingHigh,bosBear=price<priorSwingLow;
  const previousTrend=rows.length>=12?(Number(rows.at(-6).close)>Number(rows.at(-12).close)?"BULLISH":"BEARISH"):"RANGE";
  const chochBull=previousTrend==="BEARISH"&&bosBull,chochBear=previousTrend==="BULLISH"&&bosBear;
  const liquiditySweepHigh=Number(last.high)>priorSwingHigh&&price<priorSwingHigh;
  const liquiditySweepLow=Number(last.low)<priorSwingLow&&price>priorSwingLow;
  const recentHighs=swings.highs.slice(-5).map(x=>x.price),recentLows=swings.lows.slice(-5).map(x=>x.price);
  const equalHighs=recentHighs.length>=2&&Math.abs(recentHighs.at(-1)-recentHighs.at(-2))/price<.0015;
  const equalLows=recentLows.length>=2&&Math.abs(recentLows.at(-1)-recentLows.at(-2))/price<.0015;
  const threeBack=rows.at(-3);
  const bullishFvg=Number(last.low)>Number(threeBack.high);
  const bearishFvg=Number(last.high)<Number(threeBack.low);
  const fvgSizePct=bullishFvg?(Number(last.low)-Number(threeBack.high))/price*100:bearishFvg?(Number(threeBack.low)-Number(last.high))/price*100:0;
  const atr=mean(rows.slice(-15).slice(1).map((x,i)=>Math.max(Number(x.high)-Number(x.low),Math.abs(Number(x.high)-Number(rows.slice(-15)[i].close)),Math.abs(Number(x.low)-Number(rows.slice(-15)[i].close)))));
  const atrPct=price>0?atr/price*100:0;
  const recentReturns=rows.slice(-21).slice(1).map((x,i)=>Number(x.close)/Number(rows.slice(-21)[i].close)-1);
  const returnMean=mean(recentReturns),realizedVolPct=Math.sqrt(mean(recentReturns.map(x=>(x-returnMean)**2)))*100;
  const pathLength=recentReturns.reduce((sum,x)=>sum+Math.abs(x),0);
  const efficiencyRatio=pathLength?Math.abs(recentReturns.reduce((sum,x)=>sum+x,0))/pathLength:0;
  const rangePosition=priorHigh>priorLow?clamp((price-priorLow)/(priorHigh-priorLow)*2-1):0;
  const vwapVolume=rows.slice(-20).reduce((sum,x)=>sum+Number(x.volume),0);
  const rollingVwap=vwapVolume?rows.slice(-20).reduce((sum,x)=>sum+((Number(x.high)+Number(x.low)+Number(x.close))/3)*Number(x.volume),0)/vwapVolume:price;
  const vwapDistancePct=rollingVwap?(price/rollingVwap-1)*100:0;
  const book=derivatives?.orderbook||market?.orderbook||market?.ticker?.orderbook;
  let orderbookImbalance=null,spreadPct=null;
  if(Array.isArray(book?.bids)&&Array.isArray(book?.asks)&&book.bids.length&&book.asks.length){
    const bid=book.bids.slice(0,20).reduce((s,x)=>s+Number(x[0])*Number(x[1]),0);
    const ask=book.asks.slice(0,20).reduce((s,x)=>s+Number(x[0])*Number(x[1]),0);
    if(bid+ask>0)orderbookImbalance=(bid-ask)/(bid+ask);
    const bestBid=Number(book.bids[0][0]),bestAsk=Number(book.asks[0][0]);
    if(bestBid>0&&bestAsk>=bestBid)spreadPct=(bestAsk-bestBid)/((bestAsk+bestBid)/2)*100;
  }
  const trades=derivatives?.takerBuySell||derivatives?.tradeFlow||{};
  const buyVolume=finite(trades.buyVolume)?Number(trades.buyVolume):finite(derivatives?.takerBuyVolume)?Number(derivatives.takerBuyVolume):null;
  const sellVolume=finite(trades.sellVolume)?Number(trades.sellVolume):finite(derivatives?.takerSellVolume)?Number(derivatives.takerSellVolume):null;
  const realDelta=buyVolume!==null&&sellVolume!==null?buyVolume-sellVolume:null;
  const realDeltaPct=realDelta!==null&&buyVolume+sellVolume>0?realDelta/(buyVolume+sellVolume):null;
  // Exchange-reported taker flow: positive means aggressive buyers lifted asks;
  // negative means aggressive sellers hit bids. This is a recent-trade window,
  // not a fabricated historical CVD series.
  const candleReturnPct=Number(prev.close)>0?(price/Number(prev.close)-1)*100:0;
  const takerFlowState=realDeltaPct===null?"UNAVAILABLE":
    realDeltaPct>=.12?"BUYERS_AGGRESSIVE":realDeltaPct<=-.12?"SELLERS_AGGRESSIVE":"BALANCED";
  const orderFlowDivergence=realDeltaPct===null?"UNAVAILABLE":
    candleReturnPct>0.03&&realDeltaPct<-.08?"BUY_PRICE_SELL_DELTA":
    candleReturnPct<-.03&&realDeltaPct>.08?"SELL_PRICE_BUY_DELTA":"ALIGNED_OR_NEUTRAL";

  const oi=derivatives?.openInterest30m||derivatives?.openInterest1h||derivatives?.openInterest;
  const oiChangePct=Array.isArray(oi)&&oi.length>=2&&finite(oi[0]?.value)&&finite(oi.at(-1)?.value)&&Number(oi[0].value)>0?(Number(oi.at(-1).value)/Number(oi[0].value)-1)*100:null;
  const fundingHistory=derivatives?.fundingHistory;
  const funding=finite(derivatives?.fundingRate)?Number(derivatives.fundingRate):finite(derivatives?.funding?.rate)?Number(derivatives.funding.rate):Array.isArray(fundingHistory)&&finite(fundingHistory.at(-1)?.rate)?Number(fundingHistory.at(-1).rate):finite(market?.ticker?.fundingRate)?Number(market.ticker.fundingRate):null;
  const longShort=derivatives?.longShort30m||derivatives?.longShort1h||derivatives?.longShort;
  const longRatio=Array.isArray(longShort)&&longShort.length&&finite(longShort.at(-1)?.long)?Number(longShort.at(-1).long):null;
  return {
    schema:"trader-intelligence-v1",valid:true,
    candle:{bodyPct,upperWickPct,lowerWickPct,closePosition,bullishEngulfing,bearishEngulfing,bullishPin,bearishPin,insideBar,outsideBar},
    structure:{trend:structureTrend,higherHigh,higherLow,lowerHigh,lowerLow,bosBull,bosBear,chochBull,chochBear,liquiditySweepHigh,liquiditySweepLow,equalHighs,equalLows,priorSwingHigh,priorSwingLow},
    imbalance:{bullishFvg,bearishFvg,fvgSizePct},
    volume:{relativeVolume,volumePressureProxy,signedVolumeProxy,obvSlope,realDelta,realDeltaPct,realDeltaAvailable:realDelta!==null,takerFlowState,orderFlowDivergence,candleReturnPct},
    volatility:{atrPct,realizedVolPct,efficiencyRatio,rangePosition},
    execution:{rollingVwap,vwapDistancePct,orderbookImbalance,spreadPct,orderbookAvailable:orderbookImbalance!==null},
    derivatives:{oiChangePct,fundingRate:funding,longRatio,oiAvailable:oiChangePct!==null,fundingAvailable:funding!==null,longShortAvailable:longRatio!==null},
    dataAvailability:{confirmedCandles:rows.length,orderbook:orderbookImbalance!==null,tradeDelta:realDelta!==null,openInterest:oiChangePct!==null,funding:funding!==null,longShort:longRatio!==null}
  };
}
export { extractTraderIntelligence };
