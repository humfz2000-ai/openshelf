import { summarise } from "../../lib/vote.js";

export async function onRequestGet({ request, env, waitUntil }) {
  const cache = caches.default;
  const key = new Request(new URL("/api/totals", request.url).toString());
  const hit = await cache.match(key);
  if (hit) return hit;
  const { results } = await env.DB.prepare("SELECT app, brand, yes, no FROM tally WHERE yes > 0 OR no > 0").all();
  const res = new Response(JSON.stringify({ apps: summarise(results) }), {
    headers: { "content-type": "application/json", "cache-control": "public, max-age=600" },
  });
  waitUntil(cache.put(key, res.clone()));
  return res;
}
