import { beforeEach, test } from "node:test";
import assert from "node:assert/strict";
import worker from "../src/index.js";

let upstreamCalls;
let upstreamResponse;
let store;
let pending;

beforeEach(() => {
  upstreamCalls = [];
  upstreamResponse = () => Response.json({ schedule: [{ events: [] }] });
  store = new Map();
  pending = [];
  globalThis.fetch = async (url) => {
    upstreamCalls.push(url);
    return upstreamResponse();
  };
  globalThis.caches = {
    default: {
      match: async (request) => store.get(request.url)?.clone(),
      put: async (request, response) => void store.set(request.url, response),
    },
  };
});

const ctx = { waitUntil: (promise) => pending.push(promise) };

async function get(path) {
  const response = await worker.fetch(new Request(`https://proxy.test${path}`), {}, ctx);
  await Promise.all(pending);
  return response;
}

test("serves the Sky guide and caches it", async () => {
  const first = await get("/epg?d=2026-12-12&r=ie");
  assert.equal(first.status, 200);
  assert.equal(first.headers.get("x-cache"), "MISS");
  const body = await first.json();
  assert.deepEqual(body.programmes, []);
  assert.deepEqual(
    body.sports.map((sport) => sport.id),
    ["Rugby", "Soccer", "Golf", "Tennis", "Basketball", "Darts", "Snooker", "AmericanFootball"],
  );
  assert.ok(upstreamCalls.length > 0);
  assert.ok(upstreamCalls.every((url) => url.startsWith("https://awk.epgsky.com/")));

  const calls = upstreamCalls.length;
  assert.equal((await get("/epg?d=2026-12-12&r=ie")).headers.get("x-cache"), "HIT");
  assert.equal(upstreamCalls.length, calls);
});

test("lets the web app read every response from another origin", async () => {
  assert.equal((await get("/epg?d=2026-12-12")).headers.get("access-control-allow-origin"), "*");
  assert.equal((await get("/epg?d=2026-12-12")).headers.get("access-control-allow-origin"), "*"); // Cached
  assert.equal((await get("/epg?d=today")).headers.get("access-control-allow-origin"), "*");
});

test("region defaults to Ireland, and the UK is cached separately", async () => {
  await get("/epg?d=2026-12-12");
  const irelandCalls = upstreamCalls.length;
  assert.equal((await get("/epg?d=2026-12-12&r=ie")).headers.get("x-cache"), "HIT");

  assert.equal((await get("/epg?d=2026-12-12&r=uk")).headers.get("x-cache"), "MISS");
  assert.ok(upstreamCalls.length > irelandCalls);
});

test("guide failure is a 502 and isn't cached", async () => {
  upstreamResponse = () => new Response("down", { status: 503 });

  assert.equal((await get("/epg?d=2026-12-12")).status, 502);
  assert.equal(store.size, 0);
});

test("rejects queries the app doesn't make", async () => {
  for (const path of ["/epg?d=today", "/epg", "/epg?d=2026-12-12&r=fr"]) {
    assert.equal((await get(path)).status, 400, path);
  }
  // The TheSportsDB routes the Worker used to have.
  for (const path of ["/tv?d=2026-12-13&a=Ireland&s=Rugby", "/events?d=2026-12-13&s=Rugby", "/"]) {
    assert.equal((await get(path)).status, 404, path);
  }
  assert.equal(upstreamCalls.length, 0);
});
