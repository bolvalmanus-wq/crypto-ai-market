// CANDLEMIND AI — curated study registry.
// A registry is not the same as an implementation: status tells the UI whether
// a study is already calculated by the existing engine or is planned for a later phase.
// Never run every study as an independent vote; correlated indicators are grouped by family.
export const STUDY_CATALOG = [
  {id:"sma",name:"Simple Moving Average",family:"trend",status:"available",periods:[20,50,100,200],outputs:["value"]},
  {id:"ema",name:"Exponential Moving Average",family:"trend",status:"available",periods:[9,20,21,50,100,200],outputs:["value"]},
  {id:"wma",name:"Weighted Moving Average",family:"trend",status:"available",periods:[20,50],outputs:["value"]},
  {id:"hma",name:"Hull Moving Average",family:"trend",status:"planned",periods:[9,20,50],outputs:["value"]},
  {id:"vwma",name:"Volume Weighted Moving Average",family:"trend",status:"planned",periods:[20],outputs:["value"]},
  {id:"supertrend",name:"Supertrend",family:"trend",status:"available",periods:[10],outputs:["line","direction"]},
  {id:"ichimoku",name:"Ichimoku Cloud",family:"trend",status:"available",periods:[9,26,52],outputs:["tenkan","kijun","senkouA","senkouB","cloudState"]},
  {id:"parabolic-sar",name:"Parabolic SAR",family:"trend",status:"planned",periods:[],outputs:["sar","direction"]},
  {id:"adx-dmi",name:"ADX / +DI / -DI",family:"trend-strength",status:"available",periods:[14],outputs:["adx","plusDI","minusDI"]},
  {id:"aroon",name:"Aroon Up / Down",family:"trend-strength",status:"planned",periods:[25],outputs:["up","down","oscillator"]},
  {id:"choppiness",name:"Choppiness Index",family:"trend-strength",status:"available",periods:[14],outputs:["value","regime"]},
  {id:"rsi",name:"Relative Strength Index",family:"momentum",status:"available",periods:[7,14,21],outputs:["value"]},
  {id:"stochastic",name:"Stochastic Oscillator",family:"momentum",status:"available",periods:[14,3,3],outputs:["k","d"]},
  {id:"stoch-rsi",name:"Stochastic RSI",family:"momentum",status:"planned",periods:[14,14,3,3],outputs:["k","d"]},
  {id:"macd",name:"MACD",family:"momentum",status:"available",periods:[12,26,9],outputs:["macd","signal","histogram"]},
  {id:"cci",name:"Commodity Channel Index",family:"momentum",status:"available",periods:[20],outputs:["value"]},
  {id:"roc",name:"Rate of Change",family:"momentum",status:"planned",periods:[9,12],outputs:["value"]},
  {id:"momentum",name:"Momentum",family:"momentum",status:"planned",periods:[10],outputs:["value"]},
  {id:"williams-r",name:"Williams %R",family:"momentum",status:"planned",periods:[14],outputs:["value"]},
  {id:"awesome-oscillator",name:"Awesome Oscillator",family:"momentum",status:"planned",periods:[5,34],outputs:["value","saucer","zeroCross"]},
  {id:"tsi",name:"True Strength Index",family:"momentum",status:"planned",periods:[25,13,7],outputs:["value","signal"]},
  {id:"bollinger",name:"Bollinger Bands",family:"volatility",status:"available",periods:[20,2],outputs:["upper","middle","lower","bandwidth","percentB"]},
  {id:"atr",name:"Average True Range",family:"volatility",status:"available",periods:[14],outputs:["value","percent"]},
  {id:"keltner",name:"Keltner Channels",family:"volatility",status:"available",periods:[20,10,2],outputs:["upper","middle","lower"]},
  {id:"donchian",name:"Donchian Channels",family:"volatility",status:"available",periods:[20],outputs:["upper","middle","lower"]},
  {id:"historical-volatility",name:"Historical Volatility",family:"volatility",status:"available",periods:[20],outputs:["value"]},
  {id:"chaikin-volatility",name:"Chaikin Volatility",family:"volatility",status:"planned",periods:[10,10],outputs:["value"]},
  {id:"obv",name:"On-Balance Volume",family:"volume",status:"available",periods:[],outputs:["value","slope"]},
  {id:"mfi",name:"Money Flow Index",family:"volume",status:"planned",periods:[14],outputs:["value"]},
  {id:"cmf",name:"Chaikin Money Flow",family:"volume",status:"planned",periods:[20],outputs:["value"]},
  {id:"vwap",name:"Volume Weighted Average Price",family:"volume",status:"available",periods:[20],outputs:["value","distancePct"]},
  {id:"accumulation-distribution",name:"Accumulation / Distribution",family:"volume",status:"planned",periods:[],outputs:["line","slope"]},
  {id:"volume-profile",name:"Volume Profile / POC / Value Area",family:"volume",status:"planned",periods:[],outputs:["poc","valueAreaHigh","valueAreaLow"],requires:"price-level volume data"},
  {id:"pivot-points",name:"Floor / Fibonacci / Camarilla Pivots",family:"levels",status:"planned",periods:[],outputs:["supportLevels","resistanceLevels"]},
  {id:"fibonacci",name:"Fibonacci Retracement / Extension",family:"levels",status:"planned",periods:[],outputs:["levels"],requires:"confirmed swing points"},
  {id:"swing-structure",name:"HH / HL / LH / LL + BOS / CHoCH",family:"price-action",status:"available",periods:[2,2],outputs:["swings","trend","bos","choch"]},
  {id:"support-resistance",name:"Support / Resistance Zones",family:"price-action",status:"available",periods:[],outputs:["zones","touchCount","strength"]},
  {id:"liquidity-sweep",name:"Equal High/Low + Liquidity Sweep",family:"price-action",status:"available",periods:[],outputs:["equalHighs","equalLows","sweep"]},
  {id:"fair-value-gap",name:"Fair Value Gap",family:"price-action",status:"available",periods:[],outputs:["bullishGap","bearishGap"]},
  {id:"order-block",name:"Order Block Candidate",family:"price-action",status:"planned",periods:[],outputs:["zones"],requires:"explicit deterministic definition"},
  {id:"candlestick-patterns",name:"Candlestick Pattern Library",family:"candlestick",status:"available",periods:[],outputs:["patternCandidates","candleMetrics"]},
  {id:"multi-timeframe",name:"Multi-Timeframe Alignment",family:"context",status:"available",periods:[],outputs:["trendAgreement","conflicts"]}
];

export const STUDY_FAMILIES = [
  {id:"price-action",label:"Price Action & Structure"},
  {id:"candlestick",label:"Candlestick Patterns"},
  {id:"trend",label:"Trend Studies"},
  {id:"trend-strength",label:"Trend Strength"},
  {id:"momentum",label:"Momentum Oscillators"},
  {id:"volatility",label:"Volatility & Bands"},
  {id:"volume",label:"Volume & Flow"},
  {id:"levels",label:"Support, Resistance & Levels"},
  {id:"context",label:"Multi-Timeframe Context"}
];

export function getStudyCatalog({family=null,status=null}={}) {
  return STUDY_CATALOG.filter(study=>(!family||study.family===family)&&(!status||study.status===status));
}
