const headers = { "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" };

export function onRequestGet() {
  return Response.json({
    schema: "candlemind-health-v1",
    service: "CANDLEMIND AI",
    status: "ok",
    capabilities: {
      browserCandleAnalysis: true,
      helperPost: true,
      otcReadOnlyFeed: true,
      brokerOrderExecution: false
    },
    timestamp: new Date().toISOString()
  }, { headers });
}

export function onRequest({ request }) {
  if (request.method !== "GET") {
    return new Response("Method Not Allowed", { status: 405, headers: { ...headers, Allow: "GET" } });
  }
  return onRequestGet();
}
