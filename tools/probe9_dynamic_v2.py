# -*- coding: utf-8 -*-
"""动态流 v2 / 用户动态 space / 楼中楼 reply/reply / 动态点赞接口存在性（匿名只读）。"""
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

def req(method, url, params=None, body=None, save=None):
    if params:
        url += ("&" if "?" in url else "?") + urllib.parse.urlencode(params)
    data = urllib.parse.urlencode(body).encode() if body else None
    r = urllib.request.Request(url, headers=dict(COMMON), data=data, method=method)
    try:
        with opener.open(r, timeout=20) as resp:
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
        return status, {"_head": text[:160]}

def set_cookie(name, value, expires):
    cj.set_cookie(http.cookiejar.Cookie(0, name, value, None, False, ".bilibili.com", True, True, "/", True, False, int(expires), False, None, None, {}))

now = int(time.time())
st, j = req("GET", "https://api.bilibili.com/x/frontend/finger/spi")
d = (j or {}).get("data") or {}
set_cookie("buvid3", d.get("b_3", ""), now + 86400 * 30)
set_cookie("buvid4", d.get("b_4", ""), now + 86400 * 30)
set_cookie("b_nut", str(now), now + 86400 * 30)
time.sleep(1)

def report(name, st, j):
    data = (j or {}).get("data") or {}
    items = data.get("items") or []
    print(name, st, (j or {}).get("code"), (j or {}).get("message"),
          "items=", len(items), "has_more=", data.get("has_more"), "offset=", str(data.get("offset"))[:50])
    for it in items[:2]:
        mod = it.get("modules") or {}
        au = mod.get("module_author") or {}
        dyn = mod.get("module_dynamic") or {}
        print("  type=", it.get("type"), "id_str=", it.get("id_str"),
              "author=", {k: au.get(k) for k in ("mid", "name", "pub_ts")},
              "dyn_keys=", sorted(dyn.keys()))
        print("  major=", str(dyn.get("major"))[:260])
        print("  stat=", {k: (v or {}).get("count") for k, v in (mod.get("module_stat") or {}).items() if isinstance(v, dict)})
    return items

# 动态流 v2（全站）
st, j = req("GET", "https://api.bilibili.com/x/polymer/web-dynamic/v2/feed/all",
            {"type": "all", "offset": "", "features": "itemOpusStyle"}, save="p9_feed_v2_all.json")
report("v2_feed_all", st, j)
time.sleep(1.2)

# 用户动态（匿名可读？）
st, j = req("GET", "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/space",
            {"host_mid": 2, "offset": "", "features": "itemOpusStyle"}, save="p9_feed_space.json")
report("v1_feed_space", st, j)
time.sleep(1.2)

# 楼中楼（用 p3 已验证的 aid / root）
st, j = req("GET", "https://api.bilibili.com/x/v2/reply/reply",
            {"type": 1, "oid": 117800198801024, "root": 327578447008, "ps": 20, "pn": 1},
            save="p9_reply_sub.json")
print("reply_sub", st, (j or {}).get("code"), (j or {}).get("message"))
sub = ((j or {}).get("data") or {}).get("replies") or []
print("  sub=", len(sub))
if sub:
    s = sub[0]
    print("  keys:", sorted(s.keys()))
    print("  sample:", {k: s.get(k) for k in ("rpid", "parent", "root", "floor", "mid", "uname", "like")})
    print("  content:", str((s.get("content") or {}).get("message"))[:100])
time.sleep(1.2)

# 动态点赞接口存在性（匿名 POST 不产生副作用）
st, j = req("POST", "https://api.bilibili.com/x/polymer/web-dynamic/v1/like",
            body={"dynamic_id": "0", "csrf": ""}, save="p9_dynamic_like.json")
print("dynamic_like(anon)", st, (j or {}).get("code"), (j or {}).get("message"))
