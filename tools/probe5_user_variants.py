# -*- coding: utf-8 -*-
"""用户搜索变体探测（匿名，各 1 次，间隔 1s）：找出不触发 v_voucher 的形态。"""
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
    n = len(res) if isinstance(res, list) else (len(res) if isinstance(res, dict) else 0)
    extra = ""
    if isinstance(res, list) and res and isinstance(res[0], dict):
        extra = " first=" + json.dumps({k: res[0].get(k) for k in ("mid", "uname", "upic", "usign", "fans", "videos", "level", "official_verify") if k in res[0]}, ensure_ascii=False)[:400]
    print(name, "http", st, "code", (j or {}).get("code"), (j or {}).get("message"), "n", n, "voucher", bool(d.get("v_voucher")), "numPages", d.get("numPages"), extra)

now = int(time.time())
st, j = get("https://api.bilibili.com/x/frontend/finger/spi")
d = (j or {}).get("data") or {}
set_cookie("buvid3", d.get("b_3", ""), now + 86400 * 30)
set_cookie("buvid4", d.get("b_4", ""), now + 86400 * 30)
set_cookie("b_nut", str(now), now + 86400 * 30)
time.sleep(1)
st, j = get("https://api.bilibili.com/x/web-interface/nav", save="p5_nav.json")
img = os.path.basename(j["data"]["wbi_img"]["img_url"]).split(".")[0]
sub = os.path.basename(j["data"]["wbi_img"]["sub_url"]).split(".")[0]
time.sleep(1)

# A) 旧接口（无 WBI）bili_user
st, j = get("https://api.bilibili.com/x/web-interface/search/type", params={"search_type": "bili_user", "keyword": "原神", "page": 1}, save="p5_a_old_user.json")
summarize("A old_no_wbi bili_user", st, j)
time.sleep(1)

# B) wbi + bili_user + page_size/order/platform
q = enc_wbi({"search_type": "bili_user", "keyword": "原神", "page": 1, "page_size": 20, "order": "totalrank", "platform": "pc"}, img, sub)
st, j = get("https://api.bilibili.com/x/web-interface/wbi/search/type?" + q, save="p5_b_user_full.json")
summarize("B wbi bili_user full", st, j)
time.sleep(1)

# C) all/v2 综合搜索
q = enc_wbi({"search_type": "video", "keyword": "原神", "page": 1}, img, sub)
st, j = get("https://api.bilibili.com/x/web-interface/wbi/search/all/v2?" + q, save="p5_c_all.json")
d = (j or {}).get("data") or {}
groups = d.get("result") or []
print("C all/v2", "http", st, "code", (j or {}).get("code"), (j or {}).get("message"), "voucher", bool(d.get("v_voucher")), "groups", [(g.get("result_type"), len(g.get("data") or [])) for g in groups if isinstance(g, dict)])
for g in groups:
    if isinstance(g, dict) and g.get("result_type") == "bili_user":
        arr = g.get("data") or []
        print("  bili_user in all:", len(arr), json.dumps({k: arr[0].get(k) for k in ("mid", "uname", "upic", "usign", "fans", "videos", "level", "official_verify") if k in arr[0]}, ensure_ascii=False)[:400] if arr else "")
time.sleep(1)

# D) 视频搜索对照（确认当前会话搜索正常）
q = enc_wbi({"search_type": "video", "keyword": "原神", "page": 1}, img, sub)
st, j = get("https://api.bilibili.com/x/web-interface/wbi/search/type?" + q, save="p5_d_video.json")
summarize("D video search", st, j)
