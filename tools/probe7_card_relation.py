# -*- coding: utf-8 -*-
"""创作者主页接口探测：card / relation/stat / relation（匿名，各 1 次）。"""
import json, time, os, gzip, urllib.request, urllib.parse, urllib.error, http.cookiejar

BASE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(BASE, "probe")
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
        return status, {"_head": text[:200]}

def set_cookie(name, value, expires):
    cj.set_cookie(http.cookiejar.Cookie(0, name, value, None, False, ".bilibili.com", True, True, "/", True, False, int(expires), False, None, None, {}))

now = int(time.time())
st, j = get("https://api.bilibili.com/x/frontend/finger/spi")
d = (j or {}).get("data") or {}
set_cookie("buvid3", d.get("b_3", ""), now + 86400 * 30)
set_cookie("buvid4", d.get("b_4", ""), now + 86400 * 30)
set_cookie("b_nut", str(now), now + 86400 * 30)
time.sleep(1)

st, j = get("https://api.bilibili.com/x/web-interface/card", params={"mid": 2, "photo": "false"}, save="p7_card.json")
d = (j or {}).get("data") or {}
card = d.get("card") or {}
print("card", st, (j or {}).get("code"), (j or {}).get("message"))
print("  data keys:", sorted(d.keys()))
print("  card keys:", sorted(card.keys()))
print("  card sample:", {k: card.get(k) for k in ("mid", "name", "face", "sign", "fans", "level_info", "Official", "official", "official_verify", "spacesta")})
print("  top:", {k: d.get(k) for k in ("following", "follower", "archive_count", "article_count", "like_num")})
time.sleep(1)

st, j = get("https://api.bilibili.com/x/relation/stat", params={"vmid": 2}, save="p7_relation_stat.json")
print("relation_stat", st, (j or {}).get("code"), (j or {}).get("message"), (j or {}).get("data"))
time.sleep(1)

st, j = get("https://api.bilibili.com/x/relation", params={"fid": 2}, save="p7_relation.json")
print("relation(anon)", st, (j or {}).get("code"), (j or {}).get("message"), str((j or {}).get("data"))[:200])
