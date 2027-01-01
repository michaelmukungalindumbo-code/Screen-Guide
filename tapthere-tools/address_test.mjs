// Ngeya's own web address (address/_worker.js) tried here, without Cloudflare.
//   node address_test.mjs                 the checks, with a pretend server behind it
//   node address_test.mjs serve 8902 URL  the address itself on port 8902, in front of the server at URL (with slow.py: PAGE=http://127.0.0.1:8902)
import http from "node:http"; import { readFileSync } from "node:fs"; import { dirname, join } from "node:path"; import { fileURLToPath } from "node:url"; import assert from "node:assert/strict";
const here = join(dirname(fileURLToPath(import.meta.url)), "address"), home = readFileSync(join(here, "index.html"), "utf8");
const { default: door } = await import("data:text/javascript;base64," + Buffer.from(readFileSync(join(here, "_worker.js"))).toString("base64"));
const env = SERVER => ({ SERVER, ASSETS: { fetch: async () => new Response(home, { headers: { "content-type": "text/html" } }) } });
let count = 0;
const open = (port, to) => new Promise(ok => { const s = http.createServer(async (q, a) => {
  count++; const parts = []; for await (const p of q) parts.push(p); const body = Buffer.concat(parts), send = q.method !== "GET" && q.method !== "HEAD";
  const r = await door.fetch(new Request("http://127.0.0.1:" + port + q.url, { method: q.method, headers: q.headers, body: send ? body : undefined }), env(to));
  const h = Object.fromEntries(r.headers); delete h["content-encoding"]; delete h["content-length"]; delete h["transfer-encoding"]; a.writeHead(r.status, h); a.end(Buffer.from(await r.arrayBuffer()));
}).listen(port, "127.0.0.1", () => ok(s)); });

if (process.argv[2] === "serve") { await open(+process.argv[3], process.argv[4]); process.on("SIGTERM", () => { console.log("requests", count); process.exit(0); }); console.log("ready"); }
else {
  const got = []; let answer = { code: 200, type: "application/json", text: "{}" };
  const behind = http.createServer(async (q, a) => { const parts = []; for await (const p of q) parts.push(p); got.push({ m: q.method, u: q.url, h: q.headers, b: Buffer.concat(parts) });
    a.writeHead(answer.code, { "content-type": answer.type, "rndr-id": "x", "set-cookie": "a=b" }); a.end(answer.text); });
  await new Promise(ok => behind.listen(8911, "127.0.0.1", ok)); const S = "http://127.0.0.1:8911", N = "https://ngeya.example";
  const ask = (path, o = {}, to = S) => door.fetch(new Request(N + path, o), env(to));
  // What Ngeya uses goes to the server: the same path, question, words and body; nothing that tells who asked
  let r = await ask("/live/abc_-12/view?v=3&wait=8&p=1", { headers: { cookie: "c=1", "cf-connecting-ip": "10.0.0.1", "x-forwarded-for": "10.0.0.1", "x-relay-key": "k", accept: "*/*" } }), g = got.pop();
  assert.equal(r.status, 200); assert.equal(g.u, "/live/abc_-12/view?v=3&wait=8&p=1"); for (const k of ["cookie", "cf-connecting-ip", "x-forwarded-for", "x-relay-key"]) assert.equal(g.h[k], undefined, k);
  assert.equal(r.headers.get("x-robots-tag"), "noindex"); assert.equal(r.headers.get("referrer-policy"), "no-referrer"); assert.equal(r.headers.get("rndr-id"), null); assert.equal(r.headers.get("set-cookie"), null);
  const big = Buffer.from(Array.from({ length: 300000 }, (_, i) => i % 256));
  r = await ask("/live/start", { method: "POST", body: big, headers: { "x-app-token": "t", "x-install-id": "i", "content-type": "application/json" } }); g = got.pop();
  assert.equal(g.m, "POST"); assert.ok(g.b.equals(big)); assert.equal(g.h["x-app-token"], "t"); assert.equal(g.h["x-install-id"], "i"); assert.equal(g.h["content-length"], "300000");
  for (const p of ["/health", "/crash", "/event", "/config", "/privacy", "/live/privacy", "/live/abc/voice/2"]) { await ask(p); assert.equal(got.pop().u, p); }
  assert.equal((await ask("/live/privacy")).headers.get("x-robots-tag"), null); got.length = 0;
  // The rest of the server cannot be reached by this address: the small page instead
  for (const p of ["/", "/live", "/live/", "/ask", "/next", "/admin/report?key=1", "/version", "/status", "/healthy", "//live/x", "/x/live/y"]) { r = await ask(p); assert.ok((await r.text()).includes("Did someone send you a link?"), p); assert.equal(got.length, 0, p); }
  // The server's own answers stay: ended, too fast, not allowed
  for (const code of [404, 429, 403, 422]) { answer = { code, type: "application/json", text: '{"detail":"x"}' }; r = await ask("/live/abc/view"); assert.equal(r.status, code); assert.deepEqual(await r.json(), { detail: "x" }); }
  answer = { code: 404, type: "text/html", text: "<h2>This live help has ended</h2>" }; r = await ask("/live/abc"); assert.equal(r.status, 404); assert.ok((await r.text()).includes("has ended"));
  // The server is starting again, or cannot be reached: a page that tries again by itself; the helper's open page and the app get an error they know
  answer = { code: 502, type: "text/html", text: "Bad gateway" }; r = await ask("/live/abc"); let t = await r.text(); assert.equal(r.status, 503); assert.ok(t.includes('http-equiv="refresh"') && !/render|screen ?guide/i.test(t));
  assert.equal((await ask("/live/abc/view")).status, 502);
  r = await ask("/live/abc", {}, "http://127.0.0.1:1"); assert.equal(r.status, 503); r = await ask("/live/abc/point", { method: "POST", body: "{}" }, "http://127.0.0.1:1"); assert.equal(r.status, 502); assert.ok((await r.json()).detail);
  got.length = 0; r = await ask("/live/abc/screen", { method: "POST", body: "x", headers: { "content-length": "2500001" } }); assert.equal(r.status, 413); assert.equal(got.length, 0);
  assert.ok(!/screen ?guide|render/i.test(home)); behind.close(); console.log("Ngeya's address: all checks passed");
}
