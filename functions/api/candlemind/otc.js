// Read-only Pocket Option OTC candle adapter for Cloudflare Pages Functions.
// Uses a third-party OTCharts key stored only as a Pages secret.
// Pocket Option does not publish an official developer API.
const TIMEFRAMES = new Set([60, 300, 900, 1800, 3600, 14400]);
const BROKER_CLOCK_OFFSET_SECONDS = 7200;
const finite = value => value !== null && value !== undefined && String(value).trim() !== "" && Number.isFinite(Number(value));

function normalizePocketOptionCandles(payload, timeframeSeconds, now = Date.now()) {
  if (!TIMEFRAMES.has(Number(timeframeSeconds))) throw new Error("Unsupported Pocket Option OTC timeframe");
  if (!Array.isArray(payload?.candles)) throw new Error("OTC provider returned no candle array");
  const intervalMs = Number(timeframeSeconds) * 1000;
  const unique = new Map();
  for (const row of payload.candles) {
    if (!row || !finite(row.time) || !["open","high","low","close"].every(key => finite(row[key]))) continue;
    // OTCharts documents Pocket Option OTC candle times as UTC+2.
    const timestamp = (Number(row.time) - BROKER_CLOCK_OFFSET_SECONDS) * 1000;
    const open=Number(row.open), high=Number(row.high), low=Number(row.low), close=Number(row.close);
    const volume = row.volume === null || row.volume === undefined ? null : Number(row.volume);
    if (!Number.isFinite(timestamp) || timestamp <= 0 || timestamp + intervalMs > now) continue;
    if (high < low || open < low || open > high || close < low || close > high) continue;
    if (volume !== null && (!Number.isFinite(volume) || volume < 0)) continue;
    unique.set(timestamp,{timestamp,open,high,low,close,volume,confirmed:true});
  }
  const bars=[...unique.values()].sort((a,b)=>a.timestamp-b.timestamp);
  if (bars.length < 2) throw new Error("Provider returned fewer than two valid closed OTC candles");
  return bars;
}

async function onRequestGet({request,env}) {
  const url=new URL(request.url);
  if (!env.OTCHARTS_API_KEY) return Response.json({
    error:"OTCHARTS_API_KEY is not configured",
    setup:"Add OTCHARTS_API_KEY as a Cloudflare Pages secret for the project and redeploy the preview."
  },{status:503,headers:{"Cache-Control":"no-store"}});
  const action=url.searchParams.get("action")||"candles";
  if(action!=="candles") return Response.json({error:"Only the read-only candles action is supported"},{status:400});
  const symbol=String(url.searchParams.get("symbol")||"").trim();
  if(!/^(?:#)?[A-Z0-9]{3,18}_otc$/.test(symbol)) return Response.json({error:"Symbol must be a Pocket Option OTC id such as EURUSD_otc"},{status:400});
  const tf=Number(url.searchParams.get("tf")||60);
  if(!TIMEFRAMES.has(tf)) return Response.json({error:"Unsupported timeframe; allowed seconds: 60, 300, 900, 1800, 3600, 14400"},{status:400});
  const requestedLimit=Number(url.searchParams.get("limit")||300);
  if(!Number.isInteger(requestedLimit)||requestedLimit<2||requestedLimit>1500) return Response.json({error:"limit must be an integer from 2 to 1500"},{status:400});
  const upstreamUrl=new URL("https://otcharts.com/v1/candles");
  upstreamUrl.searchParams.set("venue","otc");
  upstreamUrl.searchParams.set("symbol",symbol);
  upstreamUrl.searchParams.set("tf",String(tf));
  upstreamUrl.searchParams.set("limit",String(requestedLimit));
  let response;
  try {
    response=await fetch(upstreamUrl.toString(),{
      headers:{Accept:"application/json",Authorization:"Bearer "+env.OTCHARTS_API_KEY,"User-Agent":"CANDLEMIND-AI-readonly/1.0"},
      signal:AbortSignal.timeout(10000)
    });
  } catch(error) {
    return Response.json({error:"OTC data provider could not be reached",details:String(error?.message||error).slice(0,180)},{status:502,headers:{"Cache-Control":"no-store"}});
  }
  if(!response.ok) return Response.json({
    error:"OTC provider rejected the request",
    providerStatus:response.status,
    detail:response.status===401?"The OTCharts key is invalid or its account is unconfirmed.":response.status===403?"The key does not have access to Pocket Option OTC or this instrument.":response.status===429?"The provider request quota has been reached.":"Check the provider account, instrument and plan."
  },{status:response.status===429?429:502,headers:{"Cache-Control":"no-store"}});
  let payload;
  try{payload=await response.json();}catch{return Response.json({error:"OTC provider returned invalid JSON"},{status:502});}
  let bars;
  try{bars=normalizePocketOptionCandles(payload,tf,Date.now());}
  catch(error){return Response.json({error:error.message},{status:502,headers:{"Cache-Control":"no-store"}});}
  return Response.json({
    metadata:{
      symbol,timeframeSeconds:tf,market:"OTC",
      source:"OTCharts third-party Pocket Option OTC feed (unofficial; compare against broker chart)",
      provider:"OTCharts",brokerClockOffsetSeconds:BROKER_CLOCK_OFFSET_SECONDS,
      fetchedAt:new Date().toISOString(),providerGaps:payload.gaps||null,
      providerCount:Number(payload.count)||payload.candles.length,
      returnedClosedBars:bars.length
    },
    bars
  },{headers:{"Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
}

export { onRequestGet, normalizePocketOptionCandles, BROKER_CLOCK_OFFSET_SECONDS };
