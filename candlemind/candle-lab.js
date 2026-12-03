// CANDLEMIND AI — deterministic candle-by-candle feature extraction.
// Patterns are descriptive candidates, not standalone forecasts or trade instructions.
const finite = value => value !== null && value !== undefined && Number.isFinite(Number(value));
const clamp = (value,min=0,max=1) => Math.max(min,Math.min(max,value));
const num = value => Number(value);

function candleMetrics(bar) {
  const open=num(bar.open),high=num(bar.high),low=num(bar.low),close=num(bar.close);
  const range=Math.max(0,high-low),body=Math.abs(close-open);
  const upperWick=high-Math.max(open,close),lowerWick=Math.min(open,close)-low;
  const safeRange=range||Number.EPSILON;
  return {
    direction:close>open?"BULLISH":close<open?"BEARISH":"DOJI",
    range,body,bodyRatio:clamp(body/safeRange),upperWick,lowerWick,
    upperWickRatio:clamp(upperWick/safeRange),lowerWickRatio:clamp(lowerWick/safeRange),
    closeLocation:clamp((close-low)/safeRange),
    closePosition:clamp((2*close-high-low)/safeRange,-1,1),
    isLongBody:body/safeRange>=0.7,
    isSmallBody:body/safeRange<=0.1
  };
}

function analyzeCandles(input) {
  const bars=Array.isArray(input)?input.filter(b=>b&&["open","high","low","close"].every(k=>finite(b[k])&&num(b[k])>0)&&num(b.high)>=num(b.low)&&num(b.open)>=num(b.low)&&num(b.open)<=num(b.high)&&num(b.close)>=num(b.low)&&num(b.close)<=num(b.high)): [];
  const rows=bars.map((bar,index)=>({index,bar,metrics:candleMetrics(bar),patterns:[]}));
  const add=(row,id,label,direction,confidence,contextRequired=false)=>{
    row.patterns.push({id,label,direction,confidence,contextRequired});
  };
  for(let i=0;i<rows.length;i++){
    const row=rows[i],m=row.metrics,b=row.bar,prev=rows[i-1],prev2=rows[i-2];
    if(m.isSmallBody){
      if(m.upperWickRatio>=.65&&m.lowerWickRatio<=.1)add(row,"gravestone-doji","Gravestone Doji","NEUTRAL",0.7,true);
      else if(m.lowerWickRatio>=.65&&m.upperWickRatio<=.1)add(row,"dragonfly-doji","Dragonfly Doji","NEUTRAL",0.7,true);
      else add(row,"doji","Doji","NEUTRAL",0.6,true);
    } else if(m.bodyRatio<=.3&&m.upperWickRatio>=.3&&m.lowerWickRatio>=.3){
      add(row,"spinning-top","Spinning Top","NEUTRAL",0.55,true);
    }
    if(m.bodyRatio>=.9&&m.upperWickRatio<=.05&&m.lowerWickRatio<=.05)
      add(row,"marubozu",m.direction==="BULLISH"?"Bullish Marubozu":"Bearish Marubozu",m.direction,0.8,false);
    if(m.lowerWickRatio>=.58&&m.bodyRatio<=.32&&m.closePosition>=.25)
      add(row,"hammer","Hammer-shaped Rejection","BULLISH",0.65,true);
    if(m.upperWickRatio>=.58&&m.bodyRatio<=.32&&m.closePosition<=-.25)
      add(row,"shooting-star","Shooting-Star-shaped Rejection","BEARISH",0.65,true);
    if(prev){
      const p=prev.metrics,pb=prev.bar;
      if(num(b.high)<num(pb.high)&&num(b.low)>num(pb.low))add(row,"inside-bar","Inside Bar","NEUTRAL",0.65,true);
      if(num(b.high)>num(pb.high)&&num(b.low)<num(pb.low))add(row,"outside-bar","Outside Bar","NEUTRAL",0.65,true);
      const prevBull=num(pb.close)>num(pb.open),currBull=num(b.close)>num(b.open);
      if(prevBull!==currBull&&num(b.open)<=Math.max(num(pb.open),num(pb.close))&&num(b.open)>=Math.min(num(pb.open),num(pb.close))&&num(b.close)>=Math.max(num(pb.open),num(pb.close))&&currBull)
        add(row,"bullish-engulfing","Bullish Engulfing","BULLISH",0.78,true);
      if(prevBull!==currBull&&num(b.open)<=Math.max(num(pb.open),num(pb.close))&&num(b.open)>=Math.min(num(pb.open),num(pb.close))&&num(b.close)<=Math.min(num(pb.open),num(pb.close))&&!currBull)
        add(row,"bearish-engulfing","Bearish Engulfing","BEARISH",0.78,true);
      if(prevBull&&!currBull&&num(b.open)>num(pb.close)&&num(b.close)<(num(pb.open)+num(pb.close))/2&&num(b.close)>num(pb.open))
        add(row,"dark-cloud-cover","Dark Cloud Cover","BEARISH",0.68,true);
      if(!prevBull&&currBull&&num(b.open)<num(pb.close)&&num(b.close)>(num(pb.open)+num(pb.close))/2&&num(b.close)<num(pb.open))
        add(row,"piercing-line","Piercing Line","BULLISH",0.68,true);
      if(Math.abs(num(b.high)-num(pb.high))<=Math.max(m.range,p.range)*.08)add(row,"tweezer-top-candidate","Tweezer Top Candidate","BEARISH",0.55,true);
      if(Math.abs(num(b.low)-num(pb.low))<=Math.max(m.range,p.range)*.08)add(row,"tweezer-bottom-candidate","Tweezer Bottom Candidate","BULLISH",0.55,true);
    }
    if(prev&&prev2){
      const a=prev2.metrics,mid=prev.metrics,ab=prev2.bar,mb=prev.bar;
      const firstBear=num(ab.close)<num(ab.open),firstBull=num(ab.close)>num(ab.open);
      const lastBull=num(b.close)>num(b.open),lastBear=num(b.close)<num(b.open);
      if(firstBear&&mid.bodyRatio<.35&&lastBull&&num(b.close)>(num(ab.open)+num(ab.close))/2)
        add(row,"morning-star-candidate","Morning Star Candidate","BULLISH",0.65,true);
      if(firstBull&&mid.bodyRatio<.35&&lastBear&&num(b.close)<(num(ab.open)+num(ab.close))/2)
        add(row,"evening-star-candidate","Evening Star Candidate","BEARISH",0.65,true);
    }
    if(i>=2){
      const a=rows[i-2].bar,c=rows[i-1].bar;
      if(num(a.close)>num(a.open)&&num(c.close)>num(c.open)&&num(b.close)>num(b.open)&&num(c.close)>num(a.close)&&num(b.close)>num(c.close))
        add(row,"three-white-soldiers-candidate","Three White Soldiers Candidate","BULLISH",0.62,true);
      if(num(a.close)<num(a.open)&&num(c.close)<num(c.open)&&num(b.close)<num(b.open)&&num(c.close)<num(a.close)&&num(b.close)<num(c.close))
        add(row,"three-black-crows-candidate","Three Black Crows Candidate","BEARISH",0.62,true);
    }
  }
  return {
    schema:"candlemind-candle-lab-v1",
    valid:rows.length>0,
    candleCount:rows.length,
    candles:rows,
    latest:rows.at(-1)||null,
    note:"Pattern matches are candidates. Trend, location, volatility, session and next-candle outcome must be evaluated separately."
  };
}

export { candleMetrics, analyzeCandles };
