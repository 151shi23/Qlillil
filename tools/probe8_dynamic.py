# -*- coding: utf-8 -*-
"""动态流 / 楼中楼接口探测（匿名，只读）。"""
import json, time, os, gzip, urllib.request, urllib.parse, urllib.error, http.cookiejar

BASE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(BASE, "probe")
os.makedirs(OUT, exist_ok=True)
UA = ("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
COMMON = {"User-Agent": UA, "Accept": "application/json, text/plain, */*",
          "Accept-Language": "zh-CN,zh;q=0.9", "Referer": "https://www.bilibili.com/"}
cj = http.cookiejar.CookieJar()
opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))

def get(url, params=None, save=None):
    if params:
        url += ("&" if "?" in url else "?") + urllib.parse.urlencode(params)
    req = urllib.request.Request(url, headers=dict(COMMON))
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
        return status, json.loads(text)
    except Exception:
        return status, {"_head": text[:300]}

def set_cookie(name, value, expires):
    cj.set_cookie(http.cookiejar.Cookie(0, name, value, None, False, ".bilibili.com", True, True, "/", True, False, int(expires), False, None, None, {}))

now = int(time.time())
st, j = get("https://api.bilibili.com/x/frontend/finger/spi")
d = (j or {}).get("data") or {}
set_cookie("buvid3", d.get("b_3", ""), now + 86400 * 30)
set_cookie("buvid4", d.get("b_4", ""), now + 86400 * 30)
set_cookie("b_nut", str(now), now + 86400 * 30)
time.sleep(1)

# ---- 动态流：三个候选变体 -------------------------------------------------
VARIANTS = [
    ("feed_all", "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed",
     {"type": "all", "offset": "", "features": "itemOpusStyle"}),
    ("feed_no_type", "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed",
     {"offset": "", "features": "itemOpusStyle"}),
    ("feed_old_all", "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/all",
     {"offset": "", "type": "all"}),
]
for name, url, params in VARIANTS:
    st, j = get(url, params, save="p8_%s.json" % name)
    data = (j or {}).get("data") or {}
    items = data.get("items") or []
    print(name, st, (j or {}).get("code"), (j or {}).get("message"),
          "items=", len(items), "has_more=", data.get("has_more"), "offset=", str(data.get("offset"))[:60])
    if items:
        it = items[0]
        print("  item keys:", sorted(it.keys()))
        print("  type:", it.get("type"), "id_str:", it.get("id_str"))
        mod = it.get("modules") or {}
        print("  modules:", sorted(mod.keys()))
        print("  author:", {k: (mod.get("module_author") or {}).get(k) for k in ("mid", "name", "face", "pub_time", "pub_ts")})
        dyn = mod.get("module_dynamic") or {}
        print("  dynamic keys:", sorted(dyn.keys()))
        print("  major:", str(dyn.get("major"))[:400])
        print("  stat:", {k: (v or {}).get("count") for k, v in (mod.get("module_stat") or {}).items() if isinstance(v, dict)})
    time.sleep(1.2)

# ---- 评论主列表 + 楼中楼 --------------------------------------------------
st, j = get("https://api.bilibili.com/x/web-interface/view", {"bvid": "BV1GJ411x7h7"}, save="p8_view.json")
aid = ((j or {}).get("data") or {}).get("aid") or 0
print("view", st, (j or {}).get("code"), "aid=", aid)
time.sleep(1)

st, j = get("https://api.bilibili.com/x/v2/reply/wbi/main",
            {"type": 1, "oid": aid, "mode": 3, "plat": 1, "web_location": 1315875},
            save="p8_reply_main.json")
print("reply_main", st, (j or {}).get("code"), (j or {}).get("message"))
replies = (((j or {}).get("data") or {}).get("replies") or [])
print("  top replies:", len(replies))
if replies:
    root = replies[0].get("rpid")
    print("  first rpid:", root, "rcount:", replies[0].get("rcount"))
    time.sleep(1)
    st, j2 = get("https://api.bilibili.com/x/v2/reply/reply",
                 {"type": 1, "oid": aid, "root": root, "ps": 20, "pn": 1},
                 save="p8_reply_sub.json")
    sub = ((j2 or {}).get("data") or {}).get("replies") or []
    print("reply_sub", st, (j2 or {}).get("code"), (j2 or {}).get("message"), "sub=", len(sub))
    if sub:
        s = sub[0]
        print("  sub keys:", sorted(s.keys()))
        print("  sub sample:", {k: s.get(k) for k in ("rpid", "parent", "root", "floor", "mid", "uname", "content", "like")})
