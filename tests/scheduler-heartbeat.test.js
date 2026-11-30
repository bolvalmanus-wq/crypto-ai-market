import test from "node:test";
import assert from "node:assert/strict";
import { shouldPersistSchedulerHeartbeat, getSchedulerHeartbeatAgeSeconds, isSchedulerHeartbeatStale, SCHEDULER_HEARTBEAT_STALE_AFTER_SECONDS } from "../scheduler-heartbeat.js";

test("scheduler heartbeat persists on five-minute UTC boundaries only",()=>{
  for(const minute of [0,5,10,15,20,25,30,35,40,45,50,55]) assert.equal(shouldPersistSchedulerHeartbeat(new Date(Date.UTC(2026,10,30,12,minute))),true);
  for(const minute of [1,2,3,4,6,14,16,59]) assert.equal(shouldPersistSchedulerHeartbeat(new Date(Date.UTC(2026,10,30,12,minute))),false);
  assert.equal(shouldPersistSchedulerHeartbeat(new Date(NaN)),false);
});

test("heartbeat freshness uses completion time and tolerates the configured cadence",()=>{
  const now=Date.parse("2026-11-30T12:10:00.000Z");
  const heartbeat={lastCompletedAt:"2026-11-30T12:03:00.000Z"};
  assert.equal(getSchedulerHeartbeatAgeSeconds(heartbeat,now),420);
  assert.equal(isSchedulerHeartbeatStale(heartbeat,now),false);
  assert.equal(isSchedulerHeartbeatStale(heartbeat,now+1000),true);
  assert.equal(SCHEDULER_HEARTBEAT_STALE_AFTER_SECONDS,420);
});

test("missing or malformed heartbeat is stale",()=>{
  assert.equal(isSchedulerHeartbeatStale(null),true);
  assert.equal(isSchedulerHeartbeatStale({lastCompletedAt:"not-a-date"}),true);
});
