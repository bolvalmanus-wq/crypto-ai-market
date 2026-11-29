// Google TimesFM through BigQuery ML AI.FORECAST (TimesFM 2.5).
// Requires GCP BigQuery API + billing and a service account with BigQuery Job User.
// Research-only: output never changes legacy decisions or sends trades.
const enc = value => btoa(String.fromCharCode(...new TextEncoder().encode(value))).replace(/\+/g,"-").replace(/\//g,"_").replace(/=+$/g,"");
const decodePem = pem => {
 const body=String(pem||"").replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g,"");
 if(!body)throw new Error("Google service-account private_key is missing");
 const binary=atob(body);
 return Uint8Array.from(binary,c=>c.charCodeAt(0));
};
async function googleAccessToken(serviceAccount){
 const now=Math.floor(Date.now()/1000);
 const header=enc(JSON.stringify({alg:"RS256",typ:"JWT"}));
 const claims=enc(JSON.stringify({iss:serviceAccount.client_email,scope:"https://www.googleapis.com/auth/bigquery",aud:serviceAccount.token_uri||"https://oauth2.googleapis.com/token",iat:now,exp:now+3600}));
 const unsigned=header+"."+claims;
 const key=await crypto.subtle.importKey("pkcs8",decodePem(serviceAccount.private_key),{name:"RSASSA-PKCS1-v1_5",hash:"SHA-256"},false,["sign"]);
 const signature=new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5",key,new TextEncoder().encode(unsigned)));
 const assertion=unsigned+"."+btoa(String.fromCharCode(...signature)).replace(/\+/g,"-").replace(/\//g,"_").replace(/=+$/g,"");
 const response=await fetch(serviceAccount.token_uri||"https://oauth2.googleapis.com/token",{method:"POST",headers:{"content-type":"application/x-www-form-urlencoded"},body:"grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion="+encodeURIComponent(assertion),signal:AbortSignal.timeout(8000)});
 const body=await response.json();
 if(!response.ok||!body.access_token)throw new Error("Google OAuth failed: "+(body.error_description||body.error||response.status));
 return body.access_token;
}
export function contextSize(length){
 const supported=[64,128,256,512,1024,2048,4096,8192,15360];
 return supported.filter(n=>n<=length).at(-1)||0;
}
export function makeForecastSql(bars,horizon,context){
 if(!Array.isArray(bars)||bars.length<3||!Number.isInteger(horizon)||horizon<1||horizon>10000||!Number.isInteger(context)||context<64||context>15360)throw new Error("Invalid TimesFM query parameters");
 const rows=bars.map(x=>{
  const time=Number(x?.time),close=Number(x?.close);
  if(!Number.isSafeInteger(time)||time<=0||!Number.isFinite(close)||close<=0)throw new Error("Invalid TimesFM input bar");
  return "SELECT TIMESTAMP_MILLIS("+Math.trunc(time)+") AS ts, "+close.toString()+" AS close";
 }).join("\nUNION ALL\n");
 return "SELECT * FROM AI.FORECAST((SELECT ts, close FROM ("+rows+") ORDER BY ts), data_col => 'close', timestamp_col => 'ts', model => 'TimesFM 2.5', horizon => "+horizon+", confidence_level => 0.8, context_window => "+context+", output_historical_time_series => FALSE)";
}
function parseRows(response){
 const names=(response.schema?.fields||[]).map(x=>x.name);
 return (response.rows||[]).map(row=>Object.fromEntries((row.f||[]).map((cell,i)=>[names[i],cell.v])));
}
export async function forecastWithGoogleTimesFM(env,{bars,timeframe}){
 if(env.TIMESFM_ENABLED!=="true"||!env.GCP_PROJECT_ID||!env.GCP_SERVICE_ACCOUNT_JSON)return {status:"DISABLED",provider:"GOOGLE_BIGQUERY_TIMESFM",model:"TimesFM 2.5"};
 let serviceAccount;
 try{serviceAccount=JSON.parse(env.GCP_SERVICE_ACCOUNT_JSON);}catch(_){throw new Error("GCP_SERVICE_ACCOUNT_JSON is not valid JSON");}
 if(!serviceAccount.client_email||!serviceAccount.private_key)throw new Error("Google service account JSON is missing client_email/private_key");
 const interval=({"30m":1800000,"1h":3600000,"4h":14400000})[timeframe];
 if(!interval)throw new Error("Unsupported TimesFM timeframe");
 const clean=(Array.isArray(bars)?bars:[]).filter(x=>x?.confirmed===true&&Number.isFinite(Number(x.time))&&Number.isFinite(Number(x.close))&&Number(x.close)>0&&Number(x.time)>0)
  .sort((a,b)=>Number(a.time)-Number(b.time))
  .filter((x,i,a)=>i===0||Number(x.time)-Number(a[i-1].time)===interval);
 if(clean.length<64)return {status:"INSUFFICIENT_DATA",provider:"GOOGLE_BIGQUERY_TIMESFM",model:"TimesFM 2.5",bars:clean.length,required:64};
 const size=contextSize(clean.length),input=clean.slice(-size).map(x=>({time:Number(x.time)+interval,close:Number(x.close)}));
 const horizon=3,sql=makeForecastSql(input,horizon,size);
 const token=await googleAccessToken(serviceAccount);
 const endpoint="https://bigquery.googleapis.com/bigquery/v2/projects/"+encodeURIComponent(env.GCP_PROJECT_ID)+"/queries";
 let response=await fetch(endpoint,{method:"POST",headers:{authorization:"Bearer "+token,"content-type":"application/json"},body:JSON.stringify({query:sql,useLegacySql:false,timeoutMs:10000,location:env.GCP_BIGQUERY_LOCATION||"US"}),signal:AbortSignal.timeout(12000)});
 let body=await response.json();
 if(!response.ok)throw new Error("BigQuery query failed: "+(body.error?.message||response.status));
 if(!body.jobComplete&&body.jobReference?.jobId){
  const job=body.jobReference.jobId;
  for(let i=0;i<3&&!body.jobComplete;i++){
   await new Promise(resolve=>setTimeout(resolve,700));
   const url="https://bigquery.googleapis.com/bigquery/v2/projects/"+encodeURIComponent(env.GCP_PROJECT_ID)+"/queries/"+encodeURIComponent(job)+"?location="+encodeURIComponent(body.jobReference.location||env.GCP_BIGQUERY_LOCATION||"US");
   response=await fetch(url,{headers:{authorization:"Bearer "+token},signal:AbortSignal.timeout(8000)});
   body=await response.json();
   if(!response.ok)throw new Error("BigQuery result fetch failed: "+(body.error?.message||response.status));
  }
 }
 if(!body.jobComplete)throw new Error("TimesFM BigQuery query did not finish within the allowed wait");
 const rows=parseRows(body),valid=rows.filter(x=>!x.ai_forecast_status&&Number.isFinite(Number(x.forecast_value)));
 if(!valid.length)throw new Error(rows[0]?.ai_forecast_status||"TimesFM returned no valid forecast values");
 const last=input[input.length-1].close,forecast=Number(valid[0].forecast_value);
 const lower=Number(valid[0].prediction_interval_lower_bound),upper=Number(valid[0].prediction_interval_upper_bound);
 const changePct=(forecast/last-1)*100;
 const direction=changePct>0.02?"LONG":changePct<-.02?"SHORT":"NEUTRAL";
 return {status:"OK",provider:"GOOGLE_BIGQUERY_TIMESFM",model:"TimesFM 2.5",timeframe,horizon,
  contextPoints:input.length,lastClose:last,forecastValue:forecast,changePct:Number(changePct.toFixed(5)),direction,
  lowerBound:Number.isFinite(lower)?lower:null,upperBound:Number.isFinite(upper)?upper:null,
  confidenceLevel:0.8,forecastTimestamps:valid.map(x=>x.forecast_timestamp),
  evaluatedAt:new Date().toISOString(),mode:"SHADOW_ONLY",
  note:"দামের পূর্বাভাস; LONG/SHORT জয়ের সম্ভাবনা নয়। এটি একা ট্রেড অনুমোদন করে না।"};
}
