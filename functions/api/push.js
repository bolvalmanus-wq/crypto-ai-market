import { fetchMarketWorker, readWorkerJson, proxyJson } from "../_shared/worker-proxy.js";

export async function onRequest({ request, env }) {
  const incoming = new URL(request.url);
  const action = incoming.searchParams.get("action");
  if (!["health", "public-key", "subscribe", "unsubscribe", "test"].includes(action)) {
    return proxyJson({ error: "Unsupported push action" }, 400);
  }
  if ((action === "public-key" || action === "health") && request.method !== "GET") {
    return proxyJson({ error: "Method not allowed" }, 405);
  }
  if (action !== "public-key" && action !== "health" && request.method !== "POST") {
    return proxyJson({ error: "Method not allowed" }, 405);
  }
  try {
    const init = {
      method: request.method,
      headers: { Accept: "application/json", Origin: "https://crypto-ai-market.pages.dev" }
    };
    if (request.method === "POST") {
      init.headers["Content-Type"] = "application/json";
      init.body = await request.text();
    }
    const response = await fetchMarketWorker(env, "/push/" + action, init);
    const data = await readWorkerJson(response, "Push Worker");
    return proxyJson(data, response.status);
  } catch (error) {
    console.error("Push proxy failed", String(error));
    return proxyJson({ error: "Push সার্ভারের সঙ্গে সংযোগ করা যায়নি", details: error instanceof Error ? error.message : String(error) }, 502);
  }
}
