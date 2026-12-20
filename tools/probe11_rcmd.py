# -*- coding: utf-8 -*-
"""首页推荐接口复测：WBI 签名 v1 rcmd 与无 WBI 旧接口对照。"""
import json, time, os, gzip, hashlib, urllib.request, urllib.parse, urllib.error, http.cookiejar

BASE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(BASE, "probe")
UA = ("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
COMMON = {"User-Agent": UA, "Accept": "application/json, text/plain, */*",
          "Accept-Language": "zh-CN,zh;q=0.9", "Referer": "https://www.bilibili.com/"}
cj = http.cookiejar.CookieJar()
opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))
MIXIN = [46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35, 27, 43, 5, 49,
         33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13, 37, 48, 7, 16, 24, 55, 40,
         61, 26, 17, 0, 1, 60, 51, 30, 4, 22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52]

def call(url, save=None):
    req = urllib.request.Request(url, headers=dict(COMMON))
    try:
        with opener.open(req, timeout=20) as r:
            raw = r.read(); st = r.status
    except urllib.error.HTTPError as e:
        raw, st = e.read(), e.code
    text = raw.decode("utf-8", "replace")
    if save:
        open(os.path.join(OUT, save), "w", encoding="utf-8").write(text)
    try:
        return st, json.loads(text)
    except Exception:
        return st, {"_head": text[:200]}

def set_cookie(name, value, expires):
    cj.set_cookie(http.cookiejar.Cookie(0, name, value, None, False, ".bilibili.com", True, True, "/", True, False, int(expires), False, None, None, {}))

def mixin_key(img, sub):
    s = img + sub
    return "".join(s[i] for i in MIXIN)[:32]

def enc_wbi(params, img, sub):
    p = {k: "".join(ch for ch in str(v) if ch not in "!'()*") for k, v in params.items()}
    p["wts"] = int(time.time())
    q = "&".join(f"{urllib.parse.quote(k, safe='-_.~')}={urllib.parse.quote(str(p[k]), safe='-_.~')}" for k in sorted(p))
    return q + "&w_rid=" + hashlib.md5((q + mixin_key(img, sub)).encode()).hexdigest()

now = int(time.time())
st, j = call("https://api.bilibili.com/x/frontend/finger/spi")
d = (j or {}).get("data") or {}
set_cookie("buvid3", d.get("b_3", ""), now + 86400 * 30)
set_cookie("buvid4", d.get("b_4", ""), now + 86400 * 30)
set_cookie("b_nut", str(now), now + 86400 * 30)
time.sleep(1)

st, j = call("https://api.bilibili.com/x/web-interface/nav", save="p11_nav.json")
wbi = (((j or {}).get("data") or {}).get("wbi_img") or {})
img = wbi.get("img_url", "").rsplit("/", 1)[-1].split(".")[0]
sub = wbi.get("sub_url", "").rsplit("/", 1)[-1].split(".")[0]
print("nav", st, j.get("code"), "login=", (j or {}).get("data", {}).get("isLogin"), "img=", img[:8], "sub=", sub[:8])
time.sleep(1)

params = {"ps": 20, "fresh_type": 4, "feed_version": "V8", "fresh_idx": 1, "fresh_idx_1h": 1}
q = enc_wbi(params, img, sub)
st, j = call("https://api.bilibili.com/x/web-interface/wbi/index/top/feed/rcmd?" + q, save="p11_rcmd_wbi.json")
data = (j or {}).get("data") or {}
items = data.get("item") or []
print("rcmd_wbi", st, j.get("code"), j.get("message"), "items=", len(items), "av=", sum(1 for x in items if x.get("goto") == "av"))
for x in items[:3]:
    print("  ", x.get("goto"), str(x.get("title"))[:40], (x.get("owner") or {}).get("name"))
time.sleep(1)

st, j2 = call("https://api.bilibili.com/x/web-interface/index/top/feed/rcmd?ps=20&fresh_type=4&feed_version=V8&fresh_idx=1&fresh_idx_1h=1", save="p11_rcmd_old.json")
d2 = (j2 or {}).get("data") or {}
it2 = d2.get("item") or []
print("rcmd_old", st, j2.get("code"), j2.get("message"), "items=", len(it2), "av=", sum(1 for x in it2 if x.get("goto") == "av"))
