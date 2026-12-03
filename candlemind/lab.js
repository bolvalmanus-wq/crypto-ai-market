import { normalizeBars } from "./market-data.js";
import { replayCandles } from "./replay.js";
import { analyzeStudies } from "./indicators.js";
import { parseCandleFile } from "./import.js";
import { buildSignals } from "./signal.js";
import { createDemoBars } from "./demo-data.js";
const $=id=>document.getElementById(id);
let lastResult=null;
function showStats(normalized,replay){
 const o=replay.overall;
 $("stats").innerHTML=[
 ["Candles",replay.candleCount],["Evaluated",o.evaluated],["Next UP",o.up],["Next DOWN",o.down],["Flat",o.flat],["Missing volume",normalized.quality.missingVolume],["Data gaps",normalized.quality.gaps],["BUY signals",replay.signalStats.buy],["SELL signals",replay.signalStats.sell],["Test hit rate",replay.signalStatsBySplit.test.directionalHitRate===null?"—":(replay.signalStatsBySplit.test.directionalHitRate*100).toFixed(1)+"%"]
 ].map(([label,value])=>'<div class="stat"><b>'+value+'</b><span>'+label+'</span></div>').join("");
 $("method").textContent="Source: "+normalized.metadata.source+" · "+normalized.metadata.symbol+" · "+normalized.metadata.timeframe+" · "+normalized.metadata.market+" · Features use current and earlier candles only; next candle is only an outcome label.";
 $("summary").hidden=false;
 $("patternRows").innerHTML=replay.patternStats.length?replay.patternStats.map(p=>'<tr><td>'+p.label+'</td><td>'+p.samples+'</td><td class="good">'+p.correct+'</td><td class="bad">'+p.incorrect+'</td><td>'+p.flat+'</td><td>'+(p.hitRate===null?"—":(p.hitRate*100).toFixed(1)+"%")+'</td></tr>').join(""):'<tr><td colspan="6">এই ডেটায় কোনো directional pattern পাওয়া যায়নি।</td></tr>';
 $("patterns").hidden=false;
 const studies=analyzeStudies(normalized.bars).latest;
 const flat=[];for(const [key,value] of Object.entries(studies)){if(value&&typeof value==="object"){for(const [sub,v] of Object.entries(value))flat.push([key+" · "+sub,v]);}else flat.push([key,value]);}
 $("studyRows").innerHTML=flat.map(([k,v])=>'<tr><td>'+k+'</td><td>'+(v===null||!Number.isFinite(v)?"Warm-up / N/A":Number(v).toFixed(6))+'</td></tr>').join("");
 $("latest").hidden=false;
 const current=buildSignals(normalized.bars).signals.at(-1);
 const card=$("signalCard");
 card.className="signal-card "+(current.action==="BUY"?"buy":current.action==="SELL"?"sell":"analyzing");
 $("currentSignal").textContent=current.action;
 $("currentMeta").textContent=current.ready?"Score "+current.score+" · Strength "+current.strengthScore+"/100":"পর্যাপ্ত তথ্য পাওয়া যাচ্ছে না — কোনো দিকনির্দেশক সিগন্যাল নেই";
 $("currentReasons").textContent=current.reasons.join(" | ");
 const split=replay.signalStatsBySplit;
 $("signalRows").innerHTML=["train","validation","test"].map(name=>{const s=split[name];const rate=s.directionalHitRate===null?"—":(s.directionalHitRate*100).toFixed(1)+"%";return "<tr><td>"+name+"</td><td>"+s.evaluated+"</td><td>"+s.buy+"</td><td>"+s.sell+"</td><td>"+s.correct+"</td><td>"+s.incorrect+"</td><td>"+s.flat+"</td><td>"+rate+"</td></tr>";}).join("");
}
function runAnalysis(bars,metadata){
 $("status").textContent="ফাইল যাচাই ও replay চলছে…";
 try{
  const normalized=normalizeBars(bars,metadata);
  if(!normalized.valid)throw new Error(normalized.error+(normalized.row!==undefined?" (row "+(normalized.row+1)+")":""));
  const replay=replayCandles(normalized.bars,{market:normalized.metadata.market,timeframe:normalized.metadata.timeframe,source:normalized.metadata.source});
  if(!replay.valid)throw new Error(replay.error);
  lastResult={metadata:normalized.metadata,quality:normalized.quality,replay};
  showStats(normalized,replay);
  $("status").textContent="সফল: "+normalized.bars.length+"টি closed candle যাচাই হয়েছে। ফলাফল লোকাল ব্রাউজারেই তৈরি হয়েছে।";
  $("export").disabled=false;
 }catch(error){lastResult=null;$("status").textContent="বিশ্লেষণ করা যায়নি: "+(error?.message||"অজানা ত্রুটি");$("export").disabled=true;}
}
async function analyze(){
 const file=$("file").files[0];if(!file)return;
 $("analyze").disabled=true;
 try{const bars=parseCandleFile(await file.text(),file.name);runAnalysis(bars,{symbol:$("symbol").value,timeframe:$("timeframe").value,market:$("market").value,source:$("source").value});}
 catch(error){lastResult=null;$("status").textContent="বিশ্লেষণ করা যায়নি: "+(error?.message||"অজানা ত্রুটি");$("export").disabled=true;}
 finally{$("analyze").disabled=false;}
}
$("file").addEventListener("change",()=>{$("analyze").disabled=!$("file").files.length;$("analyze").textContent=$("file").files.length?"বিশ্লেষণ শুরু করুন":"ফাইল নির্বাচন করুন";});
$("analyze").addEventListener("click",analyze);
$("otcFetch").addEventListener("click",async()=>{
 const button=$("otcFetch");button.disabled=true;
 try{
  const symbol=$("symbol").value.trim().toUpperCase();
  const tfMap={"1M":60,"5M":300,"15M":900,"30M":1800,"1H":3600,"4H":14400};
  const tf=tfMap[$("timeframe").value];
  $("status").textContent="তৃতীয় পক্ষের OTC feed থেকে closed candles আনা হচ্ছে…";
  const response=await fetch("/api/candlemind/otc?symbol="+encodeURIComponent(symbol)+"&tf="+tf+"&limit=300",{headers:{Accept:"application/json"},cache:"no-store"});
  const payload=await response.json();
  if(!response.ok)throw new Error(payload.error+(payload.setup?" — "+payload.setup:"")+(payload.detail?" — "+payload.detail:""));
  $("market").value="OTC";$("source").value=payload.metadata.source;
  runAnalysis(payload.bars,{symbol:payload.metadata.symbol,timeframe:$("timeframe").value,market:"OTC",source:payload.metadata.source});
  $("status").textContent="OTC feed থেকে "+payload.bars.length+"টি closed candle এসেছে। Provider gaps: "+(payload.metadata.providerGaps?.missingBars??"অজানা")+". ব্রোকার চার্টের সঙ্গে symbol/time/price মিলিয়ে নিন।";
 }catch(error){$("status").textContent="OTC ডেটা আনা যায়নি: "+(error?.message||"অজানা ত্রুটি");}
 finally{button.disabled=false;}
});
$("demo").addEventListener("click",()=>{
 const bars=createDemoBars();
 $("symbol").value="DEMO-ASSET";$("timeframe").value="1M";$("market").value="DEMO";
 $("source").value="Synthetic demo data — NOT a live market feed";
 runAnalysis(bars,{symbol:"DEMO-ASSET",timeframe:"1M",market:"DEMO",source:"Synthetic demo data — NOT a live market feed"});
 $("status").textContent="Demo data বিশ্লেষণ হয়েছে। এটি কৃত্রিম ডেটা, বাস্তব মার্কেট নয়।";
});
$("template").addEventListener("click",()=>{
 const rows=[
  {timestamp:"2024-01-01T00:00:00.000Z",open:100,high:101,low:99.5,close:100.5,volume:1200},
  {timestamp:"2024-01-01T00:01:00.000Z",open:100.5,high:101.4,low:100.2,close:101.1,volume:1350},
  {timestamp:"2024-01-01T00:02:00.000Z",open:101.1,high:101.3,low:100.4,close:100.7,volume:980}
 ];
 const blob=new Blob([JSON.stringify({bars:rows},null,2)],{type:"application/json"});
 const url=URL.createObjectURL(blob);const a=document.createElement("a");a.href=url;a.download="candlemind-candle-template.json";a.click();URL.revokeObjectURL(url);
});
$("export").addEventListener("click",()=>{if(!lastResult)return;const blob=new Blob([JSON.stringify(lastResult,null,2)],{type:"application/json"});const url=URL.createObjectURL(blob);const a=document.createElement("a");a.href=url;a.download="candlemind-replay-results.json";a.click();URL.revokeObjectURL(url);});
