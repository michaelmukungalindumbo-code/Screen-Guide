"""The real server code (main.py), the real helper's page in Chrome, and a pretend phone, over networks as slow as we like.
usage: slow.py <old|new> <good|fair|weak|poor> [seconds] ; old: Ngeya 0.8 (with server 1.29.0), new: 0.9 with 1.30.0. SERVER: the folder of the server; PICS: a folder with four screenshots
s0.png to s3.png of a real phone (never put those in this repository: it is public). It prints how long a tap takes to reach the phone, and a new screen to reach the helper.
PAGE: where the helper opens the link, when that is not the server itself: Ngeya's own address (address_test.mjs serve 8902 http://127.0.0.1:8901, then PAGE=http://127.0.0.1:8902)."""
import sys, asyncio, json, time, re, gzip, base64, random, io, os, statistics as st
SRV = os.environ.get('SERVER', '/home/claude/screen-guide-server'); sys.path[:0] = [SRV + '/tests/stubs', SRV]
import main
from PIL import Image, ImageDraw
way, netname = sys.argv[1], sys.argv[2]; SECS = float(sys.argv[3]) if len(sys.argv) > 3 else 60
# (rtt s, phone up kbit/s, helper down kbit/s, helper up kbit/s)
NETS = {'good': (.25, 3000, 8000, 3000), 'fair': (.45, 400, 1000, 400), 'weak': (.7, 128, 300, 128), 'poor': (1.0, 64, 120, 64)}
rtt, up, hdown, hup = NETS[netname]
HD = dict(x_app_token="tok", x_install_id="sim")
main._check = lambda *a, **k: "sim"
# ---- the server, over real HTTP for Chrome
async def handle(r, w):
    try:
        while True:
            line = await r.readline()
            if not line: break
            m, path, _ = line.decode().split(); h = {}
            while (l := (await r.readline()).decode().strip()): k, v = l.split(':', 1); h[k.lower()] = v.strip()
            body = await r.readexactly(int(h.get('content-length', 0) or 0)); p, _, q = path.partition('?')
            q = dict(x.split('=') for x in q.split('&') if '=' in x); hdr = {}; code = 200
            try:
                a = p.split('/')
                if p.startswith('/live/') and len(a) == 3: res = await main.live_page(a[2]) if asyncio.iscoroutinefunction(main.live_page) else main.live_page(a[2]); data = (res if isinstance(res, str) else res.body).encode(); ct = 'text/html; charset=utf-8'
                elif a[-1] == 'view':
                    kw = {k: (float(v) if k == 'wait' else int(v)) for k, v in q.items()}
                    res = await main.live_view(a[2], **kw)
                    if isinstance(res.body, bytes): data, ct, hdr = res.body, res.media_type, res.headers
                    else: data, ct = json.dumps(res.body).encode(), 'application/json'
                elif a[-1] == 'point': res = await main.live_point(a[2], main.LivePoint(**json.loads(body))); data, ct = json.dumps(res).encode(), 'application/json'
                elif len(a) > 3 and a[3] == 'pic': res = await main.live_pic(a[2], int(a[4])); data, ct = res.body, res.media_type
                elif a[-1] == 'left': await main.live_left(a[2]); data, ct = b'{}', 'application/json'
                else: raise main.HTTPException(404, 'no')
            except main.HTTPException as e: code, data, ct = e.status_code, json.dumps({'detail': e.detail}).encode(), 'application/json'
            if w.is_closing(): break
            w.write(('HTTP/1.1 %d X\r\nContent-Type: %s\r\nContent-Length: %d\r\n%s\r\n' % (code, ct, len(data), ''.join('%s: %s\r\n' % x for x in hdr.items()))).encode() + data); await w.drain()
    except (ConnectionError, asyncio.IncompleteReadError, ValueError): pass
    finally: w.close()
# ---- the phone
class Up:   # the phone's way out: one after the other, in pieces of 16 KB (what waits in the phone's own modem)
    def __init__(s): s.lock = asyncio.Lock(); s.sent = 0
    async def send(s, n):
        s.sent += n
        while n > 0:
            k = min(n, 16384)
            async with s.lock: await asyncio.sleep(k * 8 / up / 1000)
            n -= k
        await asyncio.sleep(rtt / 2)
SRC = [Image.open('%s/s%d.png' % (os.environ.get('PICS', '/tmp/net'), i)).convert('RGB') for i in range(4)]
def shot(i, w, q): im = SRC[i % 4]; b = io.BytesIO(); im.resize((w, int(im.height * w / im.width)), Image.LANCZOS).save(b, 'WEBP', quality=q, method=4); return b.getvalue()
def words(i): return {"app": "Drive", "ratio": 2.2, "clean": True, "items": [{"t": "Button %d of page %d" % (k, i), "k": "tap", "x": .05, "y": round(.05 + k * .03, 4), "w": .9, "h": .028} for k in range(28)] + [{"t": "Some words on the page %d" % k, "k": "text", "x": .1, "y": round(.05 + k * .03, 4), "w": .5, "h": .02} for k in range(28)]}
async def main_():
    srv = await asyncio.start_server(handle, '127.0.0.1', 8901); u = Up()
    s = await main.live_start(main.LiveStart(app="Ngeya"), **HD); lid, key = s['id'], s['key']; S = main.LIVE[lid]
    now = {'i': 0, 'at': time.time()}; got = {}; rings = {}; ph = {'helper': False, 'last': 0, 'shown': 0, 'flips': 0, 'took': 0, 'level': 1, 'sent': None}; dirty = asyncio.Event(); dirty.set(); up_t = []
    async def poll():
        while True:
            sh = ph['shown']; hold = 0 if not ph['helper'] else (8 if way == 'new' else 3)
            await u.send(900)
            try: r = await main.live_screen(lid, main.LiveScreen(key=key, last_point=ph['last'], shown=sh, wait=hold), **HD)
            except main.HTTPException: return
            await asyncio.sleep(rtt / 2)
            take(r)
            if not ph['helper']: await asyncio.sleep(1.5)
    def take(r):
        if r['helper'] != ph['helper']:
            ph['helper'] = r['helper']; ph['flips'] += 1
            if r['helper']: ph['sent'] = None; dirty.set()
        p = r['point']
        if p and p['id'] > ph['last']: ph['last'] = p['id']; rings[p['id']] = time.time(); ph['shown'] = p['id']; now['ring'] = p['id']; dirty.set(); asyncio.ensure_future(told(p['id']))
    async def told(n):
        await u.send(900)
        try: await main.live_screen(lid, main.LiveScreen(key=key, last_point=ph['last'], shown=n), **HD)
        except main.HTTPException: pass
    async def sketch(i):
        await asyncio.sleep(.3); ph['seq'] = q = ph.get('seq', 0) + 1; W = words(i); await u.send(len(json.dumps(W, separators=(',', ':'))) + 900); sk[S['v'] + 1] = i
        try: await main.live_screen(lid, main.LiveScreen(key=key, last_point=ph['last'], screen=W, coming=True, seq=q), **HD)
        except main.HTTPException: pass
    async def pics():
        while True:
            await dirty.wait()
            if not ph['helper']: await asyncio.sleep(.3); continue
            await asyncio.sleep(.6); dirty.clear(); i = now['i']; W = words(i); t = time.time()
            if way == 'old':
                P = base64.b64encode(shot(i, 540, 50)).decode(); await u.send(len(P) + len(json.dumps(W)) + 900)
                b = main.LiveScreen(key=key, last_point=ph['last'], screen=W, pic=P)
                f = main.live_screen(lid, b, **HD)
            else:
                w, q = ((540, 50), (400, 38), (320, 28))[ph['level']]; same = i == ph['sent']; ph['seq'] = sq = ph.get('seq', 0) + 1; P = '' if same else base64.b64encode(shot(i, w, q)).decode()
                await u.send(len(P) + len(json.dumps(W, separators=(',', ':'))) + 900); f = main.live_screen(lid, main.LiveScreen(key=key, last_point=ph['last'], screen=W, pic=P, same=same, seq=sq, took=ph['took']), **HD)
            try: r = await f
            except main.HTTPException: return
            await asyncio.sleep(rtt / 2); ph['took'] = int((time.time() - t) * 1000); v2i[S['v']] = i
            if way == 'new' and same: take(r); continue
            up_t.append(ph['took'] / 1000); ph['sent'] = i
            if way == 'new':
                T = ph['took']; ph['level'] = min(2, ph['level'] + (2 if T > 6000 else 1)) if T > 2500 else max(0, ph['level'] - 1) if T < 900 else ph['level']
            take(r)
    v2i = {}; sk = {}; sks = {}
    ts = [asyncio.ensure_future(poll()), asyncio.ensure_future(pics())]
    from playwright.async_api import async_playwright
    async with async_playwright() as pw:
        b = await pw.chromium.launch(executable_path='/usr/bin/google-chrome', args=['--no-sandbox']); c = await b.new_context(viewport={'width': 600, 'height': 790}); pg = await c.new_page()
        await c.add_init_script("try{localStorage.setItem('helper','1')}catch(e){}")
        cdp = await c.new_cdp_session(pg); await cdp.send('Network.enable'); await cdp.send('Network.emulateNetworkConditions', {'offline': False, 'latency': rtt * 1000, 'downloadThroughput': hdown * 125, 'uploadThroughput': hup * 125})
        t0 = time.time(); await pg.goto(os.environ.get('PAGE', 'http://127.0.0.1:8901') + '/live/' + lid)
        seen = {}; taps = []; seenring = []
        async def watch():
            while True:
                try: v = await pg.evaluate("typeof v === 'undefined' || !shot ? 0 : v")
                except Exception: return
                if v in v2i and v2i[v] not in seen: seen[v2i[v]] = time.time()
                try: q = await pg.evaluate("screen && screen.coming ? v : 0")
                except Exception: return
                if q in sk: sks.setdefault(sk[q], time.time())
                await asyncio.sleep(.05)
        wt = asyncio.ensure_future(watch()); changed = {0: t0}
        while 0 not in seen and time.time() - t0 < 60: await asyncio.sleep(.05)
        first = seen.get(0, 0) - t0
        # like real help: the helper sees the page, taps after a moment; the person taps there; the next page opens
        end = time.time() + SECS; i = 0
        while time.time() < end:
            await asyncio.sleep(1.0); n = S['pt']; t = time.time()
            await pg.evaluate("point(screen.items[%d], '')" % (3 + i % 9))
            while S['pt'] == n and time.time() - t < 20: await asyncio.sleep(.03)
            while S['pt'] not in rings and time.time() - t < 30: await asyncio.sleep(.03)
            if S['pt'] in rings: taps.append(rings[S['pt']] - t)
            await asyncio.sleep(1.2); i += 1; now['i'] = i; changed[i] = time.time(); dirty.set()
            if way == 'new' and ph['took'] > 2500: asyncio.ensure_future(sketch(i))
            while i not in seen and time.time() - changed[i] < 40: await asyncio.sleep(.05)
        news = [seen[k] - changed[k] for k in changed if k in seen and k]
        f = lambda l: '%.1f (worst %.1f)' % (st.median(l), max(l)) if l else '-'
        print('%-4s %-5s first picture %.1f | tap -> ring %s | new page -> helper %s | its words %s | rounds %d | helper "gone" %d times | sending a picture %s | data %d KB' % (way, netname, first, f(taps), f(news), f([sks[k] - changed[k] for k in sks if k in changed]), len(news), max(0, ph['flips'] - 1) // 2, f(up_t), u.sent // 1024))
        for x in ts + [wt]: x.cancel()
        await b.close()
asyncio.run(main_())
