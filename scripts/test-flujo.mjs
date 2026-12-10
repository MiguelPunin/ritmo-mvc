import assert from "node:assert/strict";

const base = new URL(process.argv[2] ?? "http://localhost:8080").origin;
const cookies = new Map();
async function call(path, body, method = "POST", expected = 200) {
  const response = await fetch(base + path, {
    method: body === undefined ? "GET" : method,
    headers: {
      ...(body === undefined
        ? {}
        : { "Content-Type": "application/json", Origin: base }),
      Cookie: [...cookies].map(([k, v]) => k + "=" + v).join("; "),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  for (const header of response.headers.getSetCookie()) {
    const [entry] = header.split(";");
    const [name, ...value] = entry.split("=");
    if (value.join("=")) cookies.set(name, value.join("="));
    else cookies.delete(name);
  }
  const data = await response.json();
  assert.equal(response.status, expected, JSON.stringify(data));
  return data;
}
await call("/api/session", { action: "demo", role: "cliente", reset: true });
const catalog = await call("/api/onboarding");
assert.equal(catalog.length, 5);
const input = {
  request_id: crypto.randomUUID(),
  type: "GANAR_MASA",
  height_cm: 180,
  athlete_id: catalog[0].id,
  values: { weight: 75, chest: 110, arm: 34, waist: 80, thigh: 60, calf: 40 },
};
await call(
  "/api/onboarding",
  { ...input, values: { ...input.values, arm: -2 } },
  "POST",
  422,
);
const saved = await call("/api/onboarding", input);
assert.equal((await call("/api/onboarding", input)).goal_id, saved.goal_id);
const result = await call("/api/metas/" + saved.goal_id + "/athlete");
assert.equal(result.comparisons.length, 6);
await call("/api/session", { action: "demo", role: "entrenador" }, "POST", 422);
await call("/api/admin", { action: "substance", meta_id: saved.goal_id }, "POST", 400);
await call("/api/session", { action: "logout" });
assert.equal((await call("/api/session")).user, null);
console.log(
  "OK: onboarding automático, comparación, reintentos y rechazo de funcionalidades retiradas.",
);
