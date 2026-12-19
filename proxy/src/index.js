// Serves the app the live sport on a region's TV channels, from Sky's TV guide (see epg.js).
// Responses are cached so every user asking for the same day and region shares one set of
// requests to Sky.

import { REGIONS, liveSport, sportsForApp } from "./epg.js";

const CACHE_SECONDS = 30 * 60;
// Bump when a change alters responses (such as adding guide channels), so deploying it takes effect
// at once instead of after cached responses expire.
const CACHE_VERSION = "v11";

export default {
  // The web app calls this from another origin, so every response (errors included) allows that.
  // The data is public listings, so any origin may read it.
  async fetch(request, env, ctx) {
    const response = await handle(request, ctx);
    const withCors = new Response(response.body, response);
    withCors.headers.set("access-control-allow-origin", "*");
    return withCors;
  },
};

async function handle(request, ctx) {
  const url = new URL(request.url);
  if (request.method !== "GET" || url.pathname !== "/epg") {
    return new Response("Not found", { status: 404 });
  }

  // Only the queries the app makes are allowed. Region defaults to Ireland, which is all the
  // guide covered before the UK was added.
  const date = url.searchParams.get("d") ?? "";
  const region = url.searchParams.get("r") ?? "ie";
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || !Object.hasOwn(REGIONS, region)) {
    return new Response("Bad request", { status: 400 });
  }

  const cacheKey = new Request(`https://cache.internal/${CACHE_VERSION}/epg?d=${date}&r=${region}`);
  const cache = caches.default;
  const cached = await cache.match(cacheKey);
  if (cached) return withCacheStatus(cached, "HIT");

  let guide;
  try {
    guide = await liveSport(date, region);
  } catch (error) {
    console.error(String(error?.message ?? error));
    return new Response("Upstream error", { status: 502 });
  }
  const response = new Response(JSON.stringify({ sports: sportsForApp(), programmes: guide.programmes }), {
    headers: {
      "content-type": "application/json",
      // Retry soon if some channels were missing, rather than serving the gap for 30 minutes.
      "cache-control": `public, max-age=${guide.complete ? CACHE_SECONDS : 5 * 60}`,
    },
  });
  ctx.waitUntil(cache.put(cacheKey, response.clone()));
  return withCacheStatus(response, "MISS");
}

// Lets you check caching works on the deployed Worker: `curl -I` twice and look for HIT.
function withCacheStatus(response, status) {
  const copy = new Response(response.body, response);
  copy.headers.set("x-cache", status);
  return copy;
}
