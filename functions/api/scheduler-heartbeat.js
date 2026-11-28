import { fetchMarketWorker, readWorkerJson, proxyJson } from "../_shared/worker-proxy.js";

export async function onRequest({ request, env }) {
  if (request.method !== "GET") return new Response("Method Not Allowed", { status: 405 });
  try {
    const response = await fetchMarketWorker(env, "/scheduler/heartbeat", {
      method: "GET",
      headers: { Accept: "application/json", "Cache-Control": "no-cache" },
      signal: AbortSignal.timeout(10000)
    });
    const data = await readWorkerJson(response, "Worker scheduler heartbeat");
    return proxyJson(data, response.status);
  } catch (error) {
    console.error("Scheduler heartbeat proxy failed", error instanceof Error ? error.stack : String(error));
    return proxyJson({
      ok: false,
      status: "WORKER_UNREACHABLE",
      error: error instanceof Error ? error.message : String(error),
      checkedAt: new Date().toISOString()
    }, error?.status || 502);
  }
}
