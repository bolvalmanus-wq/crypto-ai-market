import test from "node:test";
import assert from "node:assert/strict";
import { shouldCheckSchedulerCatchup } from "../scheduler-catchup.js";

test("checks at normal five-minute boundaries", () => {
  for (const minute of [0,5,10,15,20,25,30,35,40,45,50,55]) {
    assert.equal(shouldCheckSchedulerCatchup(new Date(Date.UTC(2026,10,30,12,minute))), true, String(minute));
  }
});

test("checks every minute immediately after each half-hour boundary", () => {
  for (const minute of [1,2,3,4,31,32,33,34]) {
    assert.equal(shouldCheckSchedulerCatchup(new Date(Date.UTC(2026,10,30,12,minute))), true, String(minute));
  }
});

test("does not add extra checks away from candle boundaries", () => {
  for (const minute of [6,7,8,9,11,12,13,14,16,17,18,19,21,22,23,24,26,27,28,29,36,37,38,39,41,42,43,44,46,47,48,49,51,52,53,54,56,57,58,59]) {
    assert.equal(shouldCheckSchedulerCatchup(new Date(Date.UTC(2026,10,30,12,minute))), false, String(minute));
  }
});
