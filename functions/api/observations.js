import { fetchMarketWorker, readWorkerJson, proxyJson } from "../_shared/worker-proxy.js";
export async function onRequest({request,env}) {
  if(request.method!=="GET")return new Response("Method Not Allowed",{status:405});
  const incoming=new URL(request.url),date=incoming.searchParams.get("date")||"";
  try{
    const response=await fetchMarketWorker(env,"/observations?date="+encodeURIComponent(date),{headers:{Accept:"application/json","Cache-Control":"no-cache"},signal:AbortSignal.timeout(15000)});
    const data=await readWorkerJson(response,"Worker daily observations endpoint");
    return proxyJson(data,response.status);
  }catch(error){console.error("Daily observations proxy failed",String(error));return proxyJson({error:"দৈনিক পর্যবেক্ষণের তথ্য আনা যায়নি",details:error instanceof Error?error.message:String(error)},error?.status||502);}
}
