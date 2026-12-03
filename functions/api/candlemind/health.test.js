import test from "node:test";
import assert from "node:assert/strict";
import { onRequest, onRequestGet } from "./health.js";

test("health endpoint reports available research capabilities without secrets", async () => {
  const response = onRequestGet();
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("cache-control"), "no-store");
  const body = await response.json();
  assert.equal(body.schema, "candlemind-health-v1");
  assert.equal(body.status, "ok");
  assert.equal(body.capabilities.browserCandleAnalysis, true);
  assert.equal(body.capabilities.helperPost, true);
  assert.equal(body.capabilities.brokerOrderExecution, false);
  assert.equal("apiKey" in body, false);
});

test("health endpoint rejects non-GET methods", () => {
  const response = onRequest({ request: new Request("https://example.test/api/candlemind/health", { method: "POST" }) });
  assert.equal(response.status, 405);
  assert.equal(response.headers.get("allow"), "GET");
});
