import { clean, ipHash, record } from "../../lib/vote.js";

const reply = (status, body) =>
  new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json", "cache-control": "no-store" } });

export async function onRequestPost({ request, env }) {
  if (Number(request.headers.get("content-length") || 0) > 1024) return reply(413, { ok: false, error: "too big" });
  const body = await request.json().catch(() => null);
  const v = clean(body);
  if (!v) return reply(400, { ok: false, error: "bad vote" });
  const ip = await ipHash(request.headers.get("cf-connecting-ip") || "local", env.SALT || "");
  const day = new Date().toISOString().slice(0, 10);
  const result = await record(env.DB, v, ip, day);
  if (result === "limited") return reply(429, { ok: false, error: "limited" });
  return reply(200, { ok: true, result });
}
