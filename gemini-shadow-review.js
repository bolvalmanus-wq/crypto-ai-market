// Optional Gemini shadow reviewer. Disabled unless explicitly configured.
// The response is stored for research only and never changes production decisions.
export async function requestGeminiShadowReview(env,context){
 if(env.GEMINI_SHADOW_ENABLED!=="true"||!env.GEMINI_API_KEY||!env.GEMINI_MODEL)return {status:"DISABLED",reason:"Gemini shadow review is not configured"};
 const {symbol,timeframe,candleCloseTime,technicalDecision,forecast,council}=context;
 const endpoint="https://generativelanguage.googleapis.com/v1beta/models/"+encodeURIComponent(env.GEMINI_MODEL)+":generateContent?key="+encodeURIComponent(env.GEMINI_API_KEY);
 const prompt={
  task:"Review this crypto trading setup for research only. Do not invent missing data. Return JSON with verdict (LONG, SHORT, WAIT), risks (array of short strings), agreement (0-100 integer), rationale (max 240 chars). This is not a trade instruction and must not claim win probability.",
  symbol,timeframe,candleCloseTime,technicalDecision,forecast,council
 };
 const response=await fetch(endpoint,{method:"POST",headers:{"content-type":"application/json"},body:JSON.stringify({
  contents:[{parts:[{text:JSON.stringify(prompt)}]}],
  generationConfig:{temperature:0.1,maxOutputTokens:300,responseMimeType:"application/json"}
 }),signal:AbortSignal.timeout(9000)});
 if(!response.ok)throw new Error("Gemini API HTTP "+response.status);
 const data=await response.json();
 const raw=data?.candidates?.[0]?.content?.parts?.map(x=>x.text||"").join("")||"";
 let parsed;try{parsed=JSON.parse(raw)}catch(_){throw new Error("Gemini returned invalid JSON")}
 const verdict=["LONG","SHORT","WAIT"].includes(parsed.verdict)?parsed.verdict:"WAIT";
 return {status:"REVIEWED",mode:"SHADOW_ONLY",model:env.GEMINI_MODEL,verdict,
  agreement:Number.isFinite(Number(parsed.agreement))?Math.max(0,Math.min(100,Math.round(Number(parsed.agreement)))):null,
  risks:Array.isArray(parsed.risks)?parsed.risks.slice(0,5).map(x=>String(x).slice(0,120)):[],
  rationale:String(parsed.rationale||"").slice(0,240),reviewedAt:new Date().toISOString(),
  disclaimer:"External AI opinion; not a calibrated probability and not used for live decisions"};
}
