const MAX_IMAGE_BYTES=8*1024*1024;
const MIME_TYPES=new Set(["image/png","image/jpeg","image/webp"]);
const STRATEGY=`You are CANDLEMIND AI, a conservative visual price-action chart analyst.
Analyze only what is visibly supported by the screenshot. Never invent prices, levels, candles, or market structure.
Uptrend requires visible Higher Highs AND Higher Lows; only BUY may be considered.
Downtrend requires visible Lower Lows AND Lower Highs; only SELL may be considered.
BUY requires price near clearly visible support in an uptrend AND bullish rejection there (meaningful lower wick and bullish response).
SELL requires price near clearly visible resistance in a downtrend AND bearish rejection there (meaningful upper wick and bearish response).
Return WAIT if trend, level, rejection, or chart visibility is unclear; price is mid-range; or conditions conflict.
A valid BUY requires all three: uptrend, support proximity, bullish rejection.
A valid SELL requires all three: downtrend, resistance proximity, bearish rejection.
Return only JSON: {"signal":"BUY|SELL|WAIT","reason":"one short sentence in English"}.
Do not provide confidence percentages, prices, or extra fields.`;
function response(data,status=200){return new Response(JSON.stringify(data),{status,headers:{"Content-Type":"application/json; charset=utf-8","Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}})}
function parseImage(body){
 let mimeType=body.mimeType||"image/png",base64=body.image||body.imageBase64;
 if(typeof base64!=="string")throw Error("Base64 image অনুপস্থিত।");
 const match=base64.match(/^data:(image\/(?:png|jpeg|webp));base64,([A-Za-z0-9+/=]+)$/);
 if(match){mimeType=match[1];base64=match[2]}
 if(!MIME_TYPES.has(mimeType))throw Error("শুধু PNG, JPEG এবং WebP ছবি গ্রহণযোগ্য।");
 if(!/^[A-Za-z0-9+/]+={0,2}$/.test(base64)||base64.length%4!==0)throw Error("Base64 image সঠিক নয়।");
 const size=Math.floor(base64.length*3/4);if(!size||size>MAX_IMAGE_BYTES)throw Error("ছবির আকার ৮ MB-এর বেশি হতে পারবে না।");
 return {mimeType,base64};
}
function providerFor(key,requested){if(requested==="gemini"||requested==="openai")return requested;if(key.startsWith("AIza"))return "gemini";if(key.startsWith("sk-"))return "openai";throw Error("Provider শনাক্ত করা যায়নি; Gemini অথবা OpenAI নির্বাচন করুন।")}
function validateResult(raw){
 const parsed=JSON.parse(raw),signal=String(parsed.signal||"").toUpperCase();
 if(!["BUY","SELL","WAIT"].includes(signal))throw Error("Vision model invalid signal দিয়েছে।");
 const reason=String(parsed.reason||"").replace(/[\r\n]+/g," ").trim().slice(0,240);if(!reason)throw Error("Vision model কোনো কারণ দেয়নি।");
 return {signal,reason};
}
async function callGemini(key,image){
 const r=await fetch("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent",{method:"POST",headers:{"Content-Type":"application/json","x-goog-api-key":key},body:JSON.stringify({contents:[{role:"user",parts:[{text:STRATEGY},{inline_data:{mime_type:image.mimeType,data:image.base64}}]}],generationConfig:{temperature:0.1,responseMimeType:"application/json"}})});
 const d=await r.json();if(!r.ok)throw Error(d.error?.message||"Gemini API request ব্যর্থ হয়েছে।");
 const t=d.candidates?.[0]?.content?.parts?.map(p=>p.text||"").join("");if(!t)throw Error("Gemini কোনো বিশ্লেষণ ফেরত দেয়নি।");return validateResult(t);
}
async function callOpenAI(key,image){
 const r=await fetch("https://api.openai.com/v1/responses",{method:"POST",headers:{"Content-Type":"application/json","Authorization":"Bearer "+key},body:JSON.stringify({model:"gpt-4.1-mini",store:false,input:[{role:"user",content:[{type:"input_text",text:STRATEGY},{type:"input_image",image_url:"data:"+image.mimeType+";base64,"+image.base64,detail:"high"}]}],text:{format:{type:"json_object"}},temperature:0.1})});
 const d=await r.json();if(!r.ok)throw Error(d.error?.message||"OpenAI API request ব্যর্থ হয়েছে।");
 const t=(d.output||[]).flatMap(x=>x.content||[]).filter(x=>x.type==="output_text").map(x=>x.text).join("");if(!t)throw Error("OpenAI কোনো বিশ্লেষণ ফেরত দেয়নি।");return validateResult(t);
}
async function analyze(request){
 if(Number(request.headers.get("Content-Length")||0)>12*1024*1024)return response({success:false,error:"Request body অতিরিক্ত বড়।"},413);
 let body;try{body=await request.json()}catch{return response({success:false,error:"Request JSON সঠিক নয়।"},400)}
 const apiKey=typeof body.apiKey==="string"?body.apiKey.trim():"";if(apiKey.length<20||apiKey.length>300)return response({success:false,error:"API Key অনুপস্থিত বা দৈর্ঘ্য সঠিক নয়। Admin Panel-এ Key সংরক্ষণ করুন।"},400);
 let provider,image;try{provider=providerFor(apiKey,body.provider||"auto");image=parseImage(body)}catch(e){return response({success:false,error:e.message},400)}
 try{const result=provider==="gemini"?await callGemini(apiKey,image):await callOpenAI(apiKey,image);return response({success:true,signal:result.signal,reason:result.reason,provider,timestamp:new Date().toISOString()})}
 catch(e){return response({success:false,error:e.message||"Vision বিশ্লেষণ ব্যর্থ হয়েছে।"},502)}
}
export default {async fetch(request,env){
 const url=new URL(request.url);
 if(url.pathname==="/analyze"){if(request.method!=="POST")return response({success:false,error:"Method not allowed."},405);return analyze(request)}
 if(url.pathname==="/health")return response({success:true,system:"CANDLEMIND AI",status:"online"});
 if((url.pathname==="/"||url.pathname==="/index.html"||url.pathname==="/admin"||url.pathname==="/admin/")&&env.ASSETS){const path=url.pathname.startsWith("/admin")?"/admin.html":"/index.html";return env.ASSETS.fetch(new Request(new URL(path,url),request))}
 return response({success:false,error:"Not found."},404);
}};
