# -*- coding: utf-8 -*-
"""全新会话对照：WBI 与非 WBI 的 search/type（video / bili_user），每个 1 次、间隔 1.2s。"""
import json, time, hashlib, os, gzip, urllib.request, urllib.parse, urllib.error, http.cookiejar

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

def summarize(name, st, j):
    d = (j or {}).get("data") or {}
    res = d.get("result")
    n = len(res) if isinstance(res, list) else 0
    first = ""
    if isinstance(res, list) and res and isinstance(res[0], dict):
        first = " first=" + json.dumps({k: res[0].get(k) for k in ("mid", "uname", "bvid", "title", "author", "fans", "videos") if k in res[0]}, ensure_ascii=False)[:200]
    print(name, "http", st, "code", (j or {}).get("code"), "n", n, "voucher", bool(d.get("v_voucher")), "numPages", d.get("numPages"), first)

now = int(time.time())
st, j = get("https://api.bilibili.com/x/frontend/finger/spi")
d = (j or {}).get("data") or {}
set_cookie("buvid3", d.get("b_3", ""), now + 86400 * 30)
set_cookie("buvid4", d.get("b_4", ""), now + 86400 * 30)
set_cookie("b_nut", str(now), now + 86400 * 30)
time.sleep(1.2)
st, j = get("https://api.bilibili.com/x/web-interface/nav", save="p6_nav.json")
img = os.path.basename(j["data"]["wbi_img"]["img_url"]).split(".")[0]
sub = os.path.basename(j["data"]["wbi_img"]["sub_url"]).split(".")[0]
time.sleep(1.2)

q = enc_wbi({"search_type": "video", "keyword": "编程", "page": 1}, img, sub)
st, j = get("https://api.bilibili.com/x/web-interface/wbi/search/type?" + q, save="p6_a_wbi_video.json")
summarize("A wbi video", st, j)
time.sleep(1.2)

q = enc_wbi({"search_type": "bili_user", "keyword": "编程", "page": 1}, img, sub)
st, j = get("https://api.bilibili.com/x/web-interface/wbi/search/type?" + q, save="p6_b_wbi_user.json")
summarize("B wbi bili_user", st, j)
time.sleep(1.2)

st, j = get("https://api.bilibili.com/x/web-interface/search/type", params={"search_type": "bili_user", "keyword": "编程", "page": 1}, save="p6_c_old_user.json")
summarize("C old bili_user", st, j)
time.sleep(1.2)

st, j = get("https://api.bilibili.com/x/web-interface/search/type", params={"search_type": "video", "keyword": "编程", "page": 1}, save="p6_d_old_video.json")
summarize("D old video", st, j)
