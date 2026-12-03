import test from "node:test";
import assert from "node:assert/strict";
import { onRequestPost } from "./helper.js";

const request = body => new Request("https://example.test/api/candlemind/helper", {
  method: "POST",
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify(body)
});

test("rejects non-JSON requests", async () => {
  const response = await onRequestPost({ request: new Request("https://x.test", { method: "POST", body: "x" }) });
  assert.equal(response.status, 415);
});

test("stale screen frames return WAIT", async () => {
  const response = await onRequestPost({ request: request({ capturedAt: new Date(Date.now() - 10_000).toISOString() }) });
  const body = await response.json();
  assert.equal(body.decision, "WAIT");
  assert.match(body.reason, /STALE/);
});

test("OCR timer alone can never create a directional signal", async () => {
  const response = await onRequestPost({ request: request({
    capturedAt: new Date().toISOString(), kind: "ocr_timer", timerSeconds: 23, text: "00:23"
  }) });
  const body = await response.json();
  assert.equal(body.connection, "connected");
  assert.equal(body.decision, "WAIT");
  assert.equal(body.chartDataReady, false);
});
