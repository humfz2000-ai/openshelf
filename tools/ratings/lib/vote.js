export const IP_DAILY = 60;
export const INSTALL_DAILY = 30;

const REPO = /^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})\/(?!\.{1,2}$)[A-Za-z0-9_.-]{1,100}$/;
const INSTALL = /^[0-9a-f]{32}$/;

export function clean(body) {
  if (!body || typeof body !== "object") return null;
  const { app, install, works, brand, model, sdk } = body;
  if (typeof app !== "string" || !REPO.test(app)) return null;
  if (typeof install !== "string" || !INSTALL.test(install)) return null;
  if (typeof works !== "boolean") return null;
  if (!Number.isInteger(sdk) || sdk < 21 || sdk > 60) return null;
  const b = String(brand ?? "").toLowerCase().replace(/[^a-z0-9 ]+/g, " ").replace(/\s+/g, " ").trim().slice(0, 30);
  const m = String(model ?? "").replace(/[^\w .()+-]+/g, " ").replace(/\s+/g, " ").trim().slice(0, 60);
  return { app: app.toLowerCase(), install, works: works ? 1 : 0, brand: b || "other", model: m, sdk };
}

export async function ipHash(ip, salt) {
  const data = new TextEncoder().encode(`${salt}:${ip}`);
  const digest = await crypto.subtle.digest("SHA-256", data);
  return [...new Uint8Array(digest)].slice(0, 16).map((x) => x.toString(16).padStart(2, "0")).join("");
}

function bump(db, app, brand, works, by) {
  const col = works ? "yes" : "no";
  return db
    .prepare(`INSERT INTO tally (app, brand, ${col}) VALUES (?1, ?2, ?3) ON CONFLICT (app, brand) DO UPDATE SET ${col} = MAX(0, ${col} + ?3)`)
    .bind(app, brand, by);
}

export async function record(db, v, ip, day) {
  const caps = await db
    .prepare("SELECT (SELECT COUNT(*) FROM votes WHERE ip = ?1 AND day = ?2) AS byIp, (SELECT COUNT(*) FROM votes WHERE install = ?3 AND day = ?2) AS byInstall")
    .bind(ip, day, v.install)
    .first();
  const old = await db.prepare("SELECT works, brand, day FROM votes WHERE app = ?1 AND install = ?2").bind(v.app, v.install).first();
  if (old && old.works === v.works && old.brand === v.brand) return "same";
  if (old ? old.day === day : caps.byIp >= IP_DAILY || caps.byInstall >= INSTALL_DAILY) return "limited";
  const steps = [
    db
      .prepare(
        "INSERT INTO votes (app, install, works, brand, model, sdk, ip, day) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8) " +
          "ON CONFLICT (app, install) DO UPDATE SET works = ?3, brand = ?4, model = ?5, sdk = ?6, ip = ?7, day = ?8",
      )
      .bind(v.app, v.install, v.works, v.brand, v.model, v.sdk, ip, day),
  ];
  if (old) steps.push(bump(db, v.app, old.brand, old.works, -1));
  steps.push(bump(db, v.app, v.brand, v.works, 1));
  await db.batch(steps);
  return old ? "changed" : "added";
}

export function summarise(rows, top = 3) {
  const out = {};
  for (const r of rows) {
    const a = (out[r.app] ??= { yes: 0, no: 0, brands: [] });
    a.yes += r.yes;
    a.no += r.no;
    if (r.yes > 0 && r.brand !== "other") a.brands.push([r.brand, r.yes]);
  }
  for (const a of Object.values(out)) {
    a.brands = a.brands.sort((x, y) => y[1] - x[1] || x[0].localeCompare(y[0])).slice(0, top).map(([b]) => b);
  }
  return out;
}
