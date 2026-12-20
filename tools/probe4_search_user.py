# -*- coding: utf-8 -*-
"""v0.4.0 新增端点匿名只读探测：bili_user 搜索 + 创作者投稿（带 ticket/b_lsid/dm_img_*）。
每个端点只打 1 次，间隔 0.8s；输出 probe/p4_*.json。"""
import json, time, hashlib, hmac, os, gzip, urllib.request, urllib.parse, urllib.error, http.cookiejar

BASE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(BASE, "probe")
UA = ("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
COMMON = {"User-Agent": UA, "Accept": "application/json, text/plain, */*",
          "Accept-Language": "zh-CN,zh;q=0.9", "Referer": "https://www.bilibili.com/"}

cj = http.cookiejar.CookieJar()
opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))
MIXIN_TAB = [46,47,18,2,53,8,23,32,15,50,10,31,58,3,45,35,27,43,5,49,33,9,42,19,29,28,14,39,12,38,41,13,37,48,7,16,24,55,40,61,26,17,0,1,60,51,30,4,22,25,54,21,56,59,6,63,57,62,11,36,20,34,44,52]

def mixin_key(img, sub):
    raw = img + sub
    return "".join(raw[i] for i in MIXIN_TAB)[:32]

def enc_wbi(params, img, sub):
    p = {k: "".join(ch for ch in str(v) if ch not in "!'()*") for k, v in params.items()}
    p["wts"] = int(time.time())
    q = "&".join(f"{urllib.parse.quote(k, safe='-_.~')}={urllib.parse.quote(str(p[k]), safe='-_.~')}" for k in sorted(p))
    return q + "&w_rid=" + hashlib.md5((q + mixin_key(img, sub)).encode()).hexdigest()

def get(url, params=None, save=None, method="GET", data=None):
    if params:
        url += ("&" if "?" in url else "?") + urllib.parse.urlencode(params)
    req = urllib.request.Request(url, data=data, headers=dict(COMMON), method=method)
    try:
        with opener.open(req, timeout=20) as resp:
            raw = resp.read()
            if resp.headers.get("Content-Encoding", "").lower() == "gzip":
                raw = gzip.decompress(raw)
            status = resp.status
    except urllib.error.HTTPError as e:
        raw, status = e.read(), e.code
    text = raw.decode("utf-8", "replace")
    if save:
        open(os.path.join(OUT, save), "w", encoding="utf-8").write(text)
    try:
        j = json.loads(text)
    except Exception:
        j = None
    return status, j, text[:200]

def set_cookie(name, value, expires):
    cj.set_cookie(http.cookiejar.Cookie(0, name, value, None, False, ".bilibili.com", True, True, "/", True, False, int(expires), False, None, None, {}))

now = int(time.time())
st, j, _ = get("https://api.bilibili.com/x/frontend/finger/spi")
d = (j or {}).get("data") or {}
set_cookie("buvid3", d.get("b_3", ""), now + 86400 * 30)
set_cookie("buvid4", d.get("b_4", ""), now + 86400 * 30)
set_cookie("b_nut", str(now), now + 86400 * 30)
print("spi", st, (j or {}).get("code"))
time.sleep(0.8)

st, j, _ = get("https://api.bilibili.com/x/web-interface/nav", save="p4_nav.json")
img = os.path.basename(j["data"]["wbi_img"]["img_url"]).split(".")[0]
sub = os.path.basename(j["data"]["wbi_img"]["sub_url"]).split(".")[0]
print("nav", st, j.get("code"))
time.sleep(0.8)

ts = int(time.time())
hs = hmac.new(b"XgwSnGZ1p", f"ts{ts}".encode(), hashlib.sha256).hexdigest()
st, j, _ = get("https://api.bilibili.com/bapis/bilibili.api.ticket.v1.Ticket/GenWebTicket",
               params={"key_id": "ec02", "hexsign": hs, "context[ts]": ts, "csrf": ""}, method="POST", data=b"", save="p4_ticket.json")
ticket = ((j or {}).get("data") or {}).get("ticket") or ""
if ticket:
    set_cookie("bili_ticket", ticket, now + 259200)
print("ticket", st, (j or {}).get("code"), "len", len(ticket))
time.sleep(0.8)

# 1) 用户搜索
q = enc_wbi({"search_type": "bili_user", "keyword": "影视飓风", "page": 1}, img, sub)
st, j, head = get("https://api.bilibili.com/x/web-interface/wbi/search/type?" + q, save="p4_search_user.json")
res = ((j or {}).get("data") or {}).get("result") or []
print("search_user", st, (j or {}).get("code"), "n", len(res), "numPages", ((j or {}).get("data") or {}).get("numPages"))
if res:
    o = res[0]
    print("  keys:", sorted(o.keys()))
    print("  first:", {k: o.get(k) for k in ("mid", "uname", "upic", "usign", "fans", "videos", "level", "official_verify", "is_upuser")})
mid = res[0].get("mid") if res else 2
time.sleep(0.8)

# 2) 创作者投稿
set_cookie("b_lsid", "ABCDEF0123456789ABCDEF0123456789", now + 86400)
dm = {"dm_img_list": "[]", "dm_img_str": "V2ViR0wgMS4wIChPcGVuR0wgRVMgMi4wIENocm9taXVtKQ",
      "dm_cover_img_str": "QU5HTEUgKE5WSURJQSwgTlZJRElBIEdlRm9yY2UgR1RYIDEwNjAgNkdCIERpcmVjdDNEMTEgdnNfNV8wIHBzXzVfMCwgRDNEMTEpR29vZ2xlIEluYy4gKE5WSURJQS)",
      "dm_img_inter": '{"ds":[],"wh":[0,0,0],"of":[0,0,0]}'}
q = enc_wbi({"mid": mid, "pn": 1, "ps": 5, "order": "pubdate", **dm}, img, sub)
st, j, head = get("https://api.bilibili.com/x/space/wbi/arc/search?" + q, save="p4_space_arc.json")
vl = (((j or {}).get("data") or {}).get("list") or {}).get("vlist") or []
print("space_arc", st, (j or {}).get("code"), (j or {}).get("message"), "mid", mid, "n", len(vl), "page", ((j or {}).get("data") or {}).get("page"))
if vl:
    o = vl[0]
    print("  keys:", sorted(o.keys()))
    print("  first:", {k: o.get(k) for k in ("bvid", "title", "pic", "author", "length", "play", "video_review")})
