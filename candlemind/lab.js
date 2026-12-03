import { normalizeBars } from "./market-data.js";
import { replayCandles } from "./replay.js";
import { analyzeStudies } from "./indicators.js";
const $=id=>document.getElementById(id);
let lastResult=null;
function parseCsv(text){
 const lines=text.replace(/^\uFEFF/,"").trim().split(/\r?\n/);
 if(lines.length<3)throw new Error("CSV-তে header সহ অন্তত ২টি candle থাকতে হবে।");
 const split=line=>{const out=[];let value="",quoted=false;for(let i=0;i<line.length;i++){const c=line[i];if(c==='"'&&line[i+1]==='"'&&quoted){value+='"';i++;}else if(c==='"')quoted=!quoted;else if(c===","&&!quoted){out.push(value.trim());value="";}else value+=c;}out.push(value.trim());return out;};
 const headers=split(lines[0]).map(x=>x.toLowerCase());
 const required=["timestamp","open","high","low","close"];
 for(const key of required)if(!headers.includes(key))throw new Error("CSV header-এ "+key+" কলাম নেই।");
 return lines.slice(1).filter(x=>x.trim()).map((line,index)=>{const cells=split(line),row={};headers.forEach((h,i)=>row[h]=cells[i]??"");if(!row.timestamp)throw new Error("CSV row "+(index+2)+"-এ timestamp নেই।");return row;});
}
function parseTimestamp(row){
 const raw=row.timestamp??row.time??row.date;
 if(typeof raw==="number"||/^\d+(\.\d+)?$/.test(String(raw).trim()))return Number(raw);
 const parsed=Date.parse(raw);return parsed;
}
function normalizeInput(rows){
 return rows.map(row=>({...row,timestamp:parseTimestamp(row),open:Number(row.open),high:Number(row.high),low:Number(row.low),close:Number(row.close),volume:row.volume===""||row.volume==null?null:Number(row.volume)}));
}
function showStats(normalized,replay){
 const o=replay.overall;
 $("stats").innerHTML=[
 ["Candles",replay.candleCount],["Evaluated",o.evaluated],["Next UP",o.up],["Next DOWN",o.down],["Flat",o.flat],["Missing volume",normalized.quality.missingVolume],["Data gaps",normalized.quality.gaps]
 ].map(([label,value])=>'<div class="stat"><b>'+value+'</b><span>'+label+'</span></div>').join("");
 $("method").textContent="Source: "+normalized.metadata.source+" · "+normalized.metadata.symbol+" · "+normalized.metadata.timeframe+" · "+normalized.metadata.market+" · Features use current and earlier candles only; next candle is only an outcome label.";
 $("summary").hidden=false;
 $("patternRows").innerHTML=replay.patternStats.length?replay.patternStats.map(p=>'<tr><td>'+p.label+'</td><td>'+p.samples+'</td><td class="good">'+p.correct+'</td><td class="bad">'+p.incorrect+'</td><td>'+p.flat+'</td><td>'+(p.hitRate===null?"—":(p.hitRate*100).toFixed(1)+"%")+'</td></tr>').join(""):'<tr><td colspan="6">এই ডেটায় কোনো directional pattern পাওয়া যায়নি।</td></tr>';
 $("patterns").hidden=false;
 const studies=analyzeStudies(normalized.bars).latest;
 const flat=[];for(const [key,value] of Object.entries(studies)){if(value&&typeof value==="object"){for(const [sub,v] of Object.entries(value))flat.push([key+" · "+sub,v]);}else flat.push([key,value]);}
 $("studyRows").innerHTML=flat.map(([k,v])=>'<tr><td>'+k+'</td><td>'+(v===null||!Number.isFinite(v)?"Warm-up / N/A":Number(v).toFixed(6))+'</td></tr>').join("");
 $("latest").hidden=false;
}
async function analyze(){
 const file=$("file").files[0];if(!file)return;
 $("analyze").disabled=true;$("status").textContent="ফাইল যাচাই ও replay চলছে…";
 try{
  const raw=await file.text();let rows;
  if(file.name.toLowerCase().endsWith(".json")){const parsed=JSON.parse(raw);rows=Array.isArray(parsed)?parsed:parsed.bars;if(!Array.isArray(rows))throw new Error("JSON-এ bars array পাওয়া যায়নি।");}
  else rows=parseCsv(raw);
  const bars=normalizeInput(rows);
  const normalized=normalizeBars(bars,{symbol:$("symbol").value,timeframe:$("timeframe").value,market:$("market").value,source:$("source").value});
  if(!normalized.valid)throw new Error(normalized.error+(normalized.row!==undefined?" (row "+(normalized.row+1)+")":""));
  const replay=replayCandles(normalized.bars);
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
