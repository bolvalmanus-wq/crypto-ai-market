import { normalizeBars } from "./market-data.js";
import { replayCandles } from "./replay.js";
import { analyzeStudies } from "./indicators.js";
import { parseCandleFile } from "./import.js";
import { buildSignals } from "./signal.js";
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
 $("currentSignal").textContent=current.action+" · score "+current.score+" · strength "+current.strengthScore+"/100";
 $("currentReasons").textContent=current.reasons.join(" | ");
 const split=replay.signalStatsBySplit;
 $("signalRows").innerHTML=["train","validation","test"].map(name=>{const s=split[name];const rate=s.directionalHitRate===null?"—":(s.directionalHitRate*100).toFixed(1)+"%";return "<tr><td>"+name+"</td><td>"+s.evaluated+"</td><td>"+s.buy+"</td><td>"+s.sell+"</td><td>"+s.correct+"</td><td>"+s.incorrect+"</td><td>"+s.flat+"</td><td>"+rate+"</td></tr>";}).join("");
 $("signals").hidden=false;
}
async function analyze(){
 const file=$("file").files[0];if(!file)return;
 $("analyze").disabled=true;$("status").textContent="ফাইল যাচাই ও replay চলছে…";
 try{
  const raw=await file.text();
  const bars=parseCandleFile(raw,file.name);
  const normalized=normalizeBars(bars,{symbol:$("symbol").value,timeframe:$("timeframe").value,market:$("market").value,source:$("source").value});
  if(!normalized.valid)throw new Error(normalized.error+(normalized.row!==undefined?" (row "+(normalized.row+1)+")":""));
  const replay=replayCandles(normalized.bars,{market:normalized.metadata.market,timeframe:normalized.metadata.timeframe,source:normalized.metadata.source});
  if(!replay.valid)throw new Error(replay.error);
  lastResult={metadata:normalized.metadata,quality:normalized.quality,replay};
  showStats(normalized,replay);
  $("status").textContent="সফল: "+normalized.bars.length+"টি closed candle যাচাই হয়েছে। ফলাফল লোকাল ব্রাউজারেই তৈরি হয়েছে।";
  $("export").disabled=false;
 }catch(error){lastResult=null;$("status").textContent="বিশ্লেষণ করা যায়নি: "+(error?.message||"অজানা ত্রুটি");$("export").disabled=true;}
 finally{$("analyze").disabled=false;}
}
$("file").addEventListener("change",()=>{$("analyze").disabled=!$("file").files.length;$("analyze").textContent=$("file").files.length?"বিশ্লেষণ শুরু করুন":"ফাইল নির্বাচন করুন";});
$("analyze").addEventListener("click",analyze);
$("export").addEventListener("click",()=>{if(!lastResult)return;const blob=new Blob([JSON.stringify(lastResult,null,2)],{type:"application/json"});const url=URL.createObjectURL(blob);const a=document.createElement("a");a.href=url;a.download="candlemind-replay-results.json";a.click();URL.revokeObjectURL(url);});
