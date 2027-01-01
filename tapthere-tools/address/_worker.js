// Ngeya's own web address (the owner, 1 Jan 2027: "Why is it still showing screen guide? Isn't it supposed to be an independent app").
// Ngeya and ScreenGuide share one server, whose address has ScreenGuide's name. This passes Ngeya's requests on to it, so the link a helper gets
// has Ngeya's name only; and it reaches helpers on a network that refuses the server's own address (the owner's, 14 Dec).
// It keeps nothing: no logs, no storage. It passes on only what Ngeya uses; everything else gets the small page beside it (index.html).
const SERVER = "https://screen-guide-server.onrender.com";
const OURS = /^\/(live\/.+|health|crash|event|config|privacy)$/;
const ROOM = 2_500_000;   // the same limit as the server's

const moment = `<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta http-equiv="refresh" content="4"><title>Ngeya</title></head><body style="font:17px/1.5 system-ui,sans-serif;margin:0;background:#F3F1E7;color:#1F1A14">
<main style="max-width:520px;margin:0 auto;padding:24px 16px"><h1 style="font-size:24px">One moment, please</h1>
<p>We cannot reach their phone yet. This page tries again by itself.</p></main></body></html>`;

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (!OURS.test(url.pathname)) return env.ASSETS.fetch(request);
    const headers = new Headers();
    for (const [k, v] of request.headers)
      if (!/^(host|cookie|content-length|x-real-ip|cf-.*|x-forwarded-.*|x-relay.*)$/i.test(k)) headers.set(k, v);
    const sends = request.method !== "GET" && request.method !== "HEAD";
    const page = !sends && /^\/live\/[\w-]+$/.test(url.pathname);
    const no = (code, say) => page ? new Response(moment, { status: 503, headers: { "content-type": "text/html;charset=utf-8", "cache-control": "no-store" } })
                                   : Response.json({ detail: say }, { status: code });
    if (Number(request.headers.get("content-length")) > ROOM) return no(413, "That is too big. Try a smaller picture.");
    let r;
    try {
      r = await fetch((env.SERVER || SERVER) + url.pathname + url.search, { method: request.method, headers, body: sends ? await request.arrayBuffer() : undefined, redirect: "manual" });
    } catch (e) { return no(502, "No connection to the server. Try again."); }
    if (page && r.status >= 500) return no(503, "");
    const out = new Response(r.body, r);
    for (const k of ["rndr-id", "x-render-origin-server", "set-cookie"]) out.headers.delete(k);
    if (url.pathname.startsWith("/live/") && url.pathname !== "/live/privacy") {   // a link for one person: no search engine keeps it, and it is told to no other site
      out.headers.set("x-robots-tag", "noindex"); out.headers.set("referrer-policy", "no-referrer");
    }
    return out;
  },
};
