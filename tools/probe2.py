# -*- coding: utf-8 -*-
"""第二轮探针：楼中楼 / 相关推荐 / 推荐流 / 空间投稿 / 弹幕二进制 / 播放器信息。"""
import json, time, hashlib, os, urllib.request, urllib.parse, urllib.error, http.cookiejar, base64

BASE = os.path.dirname(os.path.abspath(__file__)); OUT = os.path.join(BASE, "probe"); os.makedirs(OUT, exist_ok=True)
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
COMMON = {"User-Agent": UA, "Accept": "application/json, text/plain, */*", "Accept-Language": "zh-CN,zh;q=0.9",
          "Accept-Encoding": "identity", "Referer": "https://www.bilibili.com/", "Origin": "https://www.bilibili.com"}
cj = http.cookiejar.CookieJar()
opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))
MIXIN_TAB = [46,47,18,2,53,8,23,32,15,50,10,31,58,3,45,35,27,43,5,49,33,9,42,19,29,28,14,39,12,38,41,13,37,48,7,16,24,55,40,61,26,17,0,1,60,51,30,4,22,25,54,21,56,59,6,63,57,62,11,36,20,34,44,52]

def mixin(img, sub): return "".join((img+sub)[i] for i in MIXIN_TAB)[:32]
def wbi(params, img, sub):
    p = {k: "".join(ch for ch in str(v) if ch not in "!'()*") for k, v in params.items()}
    p["wts"] = int(time.time())
    q = "&".join(f"{urllib.parse.quote(k, safe='-_.~')}={urllib.parse.quote(str(p[k]), safe='-_.~')}" for k in sorted(p))
    return q + "&w_rid=" + hashlib.md5((q + mixin(img, sub)).encode()).hexdigest()

def call(method, url, params=None, json_body=None, raw=False, save=None):
    if params: url += ("&" if "?" in url else "?") + urllib.parse.urlencode(params)
    data = json.dumps(json_body).encode() if json_body is not None else None
    h = dict(COMMON)
    if data: h["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, headers=h, method=method)
    try:
        with opener.open(req, timeout=20) as r:
            b = r.read(); st = r.status; hs = r.headers
    except urllib.error.HTTPError as e:
        b = e.read(); st = e.code; hs = e.headers
    if save:
        open(os.path.join(OUT, save), "wb").write(b)
    if raw: return {"status": st, "bytes": len(b), "head": b[:24].hex()}
    t = b.decode("utf-8", "replace")
    try: return {"status": st, "json": json.loads(t)}
    except Exception: return {"status": st, "text": t[:300]}

R = {}
# 首页 + spi 拿 cookie
call("GET", "https://www.bilibili.com/")
spi = call("GET", "https://api.bilibili.com/x/frontend/finger/spi")["json"]["data"]
for n, v in (("buvid3", spi["b_3"]), ("buvid4", spi["b_4"]), ("b_nut", str(int(time.time())))):
    cj.set_cookie(http.cookiejar.Cookie(0, n, v, None, False, ".bilibili.com", True, True, "/", True, False, int(time.time())+86400, False, None, None, {}))
time.sleep(0.6)
nav = call("GET", "https://api.bilibili.com/x/web-interface/nav")["json"]
img = os.path.basename(nav["data"]["wbi_img"]["img_url"]).split(".")[0]
sub = os.path.basename(nav["data"]["wbi_img"]["sub_url"]).split(".")[0]

# 空间信息：带 dm_img_* 反爬参数
dm = {
    "dm_img_list": "[]",
    "dm_img_str": base64.b64encode(b"WebGL 1.0 (OpenGL ES 2.0 Chromium)").decode(),
    "dm_cover_img_str": base64.b64encode(b"ANGLE (NVIDIA, NVIDIA GeForce GTX 1060 6GB Direct3D11 vs_5_0 ps_5_0, D3D11)Google Inc. (NVIDIA)").decode(),
    "dm_img_inter": '{"ds":[],"wh":[0,0,0],"of":[0,0,0]}',
}
p = {"mid": 2, **dm}
r = call("GET", "https://api.bilibili.com/x/space/wbi/acc/info?" + wbi(p, img, sub)); R["space_info_dm"] = r.get("json") or r
print("space_info_dm:", {k: R["space_info_dm"].get(k) for k in ("code", "message")}, str(R["space_info_dm"].get("data"))[:160]); time.sleep(0.8)
p = {"mid": 2, "pn": 1, "ps": 5, "order": "pubdate", **dm}
r = call("GET", "https://api.bilibili.com/x/space/wbi/arc/search?" + wbi(p, img, sub), save="space_arc.json"); j = r.get("json") or {}
R["space_arc"] = {"code": j.get("code"), "message": j.get("message"), "vlist": len(((j.get("data") or {}).get("list") or {}).get("vlist") or [])}
print("space_arc:", R["space_arc"]); time.sleep(0.8)

# 推荐流（WBI）
p = {"ps": 6, "fresh_type": 4, "feed_version": "V8", "fresh_idx": 1, "fresh_idx_1h": 1}
r = call("GET", "https://api.bilibili.com/x/web-interface/wbi/index/top/feed/rcmd?" + wbi(p, img, sub), save="rcmd.json"); j = r.get("json") or {}
R["rcmd"] = {"code": j.get("code"), "message": j.get("message"), "items": len(((j.get("data") or {}).get("item") or []))}
print("rcmd:", R["rcmd"]); time.sleep(0.8)

# 相关推荐
r = call("GET", "https://api.bilibili.com/x/web-interface/archive/related", params={"bvid": "BV1XAmRz1EQy"}, save="related.json"); j = r.get("json") or {}
R["related"] = {"code": j.get("code"), "message": j.get("message"), "n": len(j.get("data") or [])}
print("related:", R["related"]); time.sleep(0.8)

# 楼中楼
r = call("GET", "https://api.bilibili.com/x/v2/reply/reply", params={"type": 1, "oid": 117800198801024, "root": 323496422161, "pn": 1, "ps": 10}, save="reply_reply.json"); j = r.get("json") or {}
R["reply_reply"] = {"code": j.get("code"), "message": j.get("message"), "n": len((j.get("data") or {}).get("replies") or [])}
print("reply_reply:", R["reply_reply"]); time.sleep(0.8)

# 视频详情 detail
r = call("GET", "https://api.bilibili.com/x/web-interface/view/detail", params={"bvid": "BV1XAmRz1EQy"}, save="view_detail.json"); j = r.get("json") or {}
R["view_detail"] = {"code": j.get("code"), "message": j.get("message"), "keys": list((j.get("data") or {}).keys())[:20]}
print("view_detail:", R["view_detail"]); time.sleep(0.8)

# 弹幕原始二进制
r = call("GET", "https://api.bilibili.com/x/v2/dm/web/seg.so", params={"type": 1, "oid": 44522145364, "segment_index": 1}, raw=True, save="dm_seg.bin")
R["dm_seg"] = r; print("dm_seg:", r); time.sleep(0.8)
r = call("GET", "https://api.bilibili.com/x/v2/dm/web/view", params={"type": 1, "oid": 44522145364}, raw=True, save="dm_view.bin")
R["dm_view"] = r; print("dm_view:", r); time.sleep(0.8)

# 播放器信息（WBI 版）
p = {"bvid": "BV1XAmRz1EQy", "cid": 44522145364}
r = call("GET", "https://api.bilibili.com/x/player/wbi/v2?" + wbi(p, img, sub), save="player_wbi_v2.json"); j = r.get("json") or {}
R["player_wbi_v2"] = {"code": j.get("code"), "message": j.get("message"), "keys": list((j.get("data") or {}).keys())[:25]}
print("player_wbi_v2:", R["player_wbi_v2"]); time.sleep(0.8)

# 弹幕发送/互动类只读探测（预期 -101/-400，不提交）
r = call("POST", "https://api.bilibili.com/x/v2/reply/add", json_body={}); j = r.get("json") or {}
R["reply_add_empty"] = {"status": r["status"], "code": j.get("code"), "message": j.get("message")}
print("reply_add_empty:", R["reply_add_empty"]); time.sleep(0.8)

open(os.path.join(OUT, "result2.json"), "w", encoding="utf-8").write(json.dumps(R, ensure_ascii=False, indent=2))
print("DONE")
