# -*- coding: utf-8 -*-
"""B站 Web 协议现场探针：只做匿名只读探测，每个端点 1 次，间隔 0.8s。
输出：bili_reverse/probe/result.json + 每个端点的响应原文。
"""
import json, time, hashlib, hmac, os, sys, gzip, zlib, urllib.request, urllib.parse, urllib.error, http.cookiejar

BASE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(BASE, "probe")
os.makedirs(OUT, exist_ok=True)

UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
COMMON = {
    "User-Agent": UA,
    "Accept": "application/json, text/plain, */*",
    "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.8",
    "Accept-Encoding": "identity",
    "Referer": "https://www.bilibili.com/",
    "Origin": "https://www.bilibili.com",
}

cj = http.cookiejar.CookieJar()
opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))

MIXIN_TAB = [46,47,18,2,53,8,23,32,15,50,10,31,58,3,45,35,27,43,5,49,33,9,42,19,29,28,14,39,12,38,41,13,37,48,7,16,24,55,40,61,26,17,0,1,60,51,30,4,22,25,54,21,56,59,6,63,57,62,11,36,20,34,44,52]

def mixin_key(img_key, sub_key):
    raw = img_key + sub_key
    return "".join(raw[i] for i in MIXIN_TAB)[:32]

def enc_wbi(params, img_key, sub_key):
    p = {k: "".join(ch for ch in str(v) if ch not in "!'()*") for k, v in params.items()}
    p["wts"] = int(time.time())
    query = "&".join(
        f"{urllib.parse.quote(k, safe='-_.~')}={urllib.parse.quote(str(p[k]), safe='-_.~')}"
        for k in sorted(p)
    )
    w_rid = hashlib.md5((query + mixin_key(img_key, sub_key)).encode()).hexdigest()
    return query + "&w_rid=" + w_rid

def call(method, url, params=None, form=None, json_body=None, extra_headers=None, save=None):
    if params:
        url += ("&" if "?" in url else "?") + urllib.parse.urlencode(params)
    data = None
    headers = dict(COMMON)
    if form is not None:
        data = urllib.parse.urlencode(form).encode()
        headers["Content-Type"] = "application/x-www-form-urlencoded"
    if json_body is not None:
        data = json.dumps(json_body, ensure_ascii=False).encode()
        headers["Content-Type"] = "application/json"
    if extra_headers:
        headers.update(extra_headers)
    r = urllib.request.Request(url, data=data, headers=headers, method=method)
    t0 = time.time()
    try:
        with opener.open(r, timeout=20) as resp:
            raw = resp.read()
            status = resp.status
            hdrs = dict(resp.headers.items())
    except urllib.error.HTTPError as e:
        raw = e.read()
        status = e.code
        hdrs = dict(e.headers.items()) if e.headers else {}
    except Exception as e:
        return {"ok": False, "error": repr(e), "url": url}
    if hdrs.get("Content-Encoding", "").lower() == "gzip":
        try: raw = gzip.decompress(raw)
        except Exception: pass
    text = raw.decode("utf-8", "replace")
    if save:
        with open(os.path.join(OUT, save), "w", encoding="utf-8") as f:
            f.write(text)
    keep = {k: v for k, v in hdrs.items() if k.lower() in
            ("set-cookie", "bili-status-code", "x-bili-gaia-vvoucher", "x-bili-trace-id", "content-type", "location")}
    out = {"ok": True, "status": status, "ms": int((time.time()-t0)*1000), "url": url, "headers": keep}
    try:
        out["json"] = json.loads(text)
    except Exception:
        out["text_head"] = text[:300]
    return out

def brief(r):
    if not r.get("ok"):
        return {"error": r.get("error"), "url": r.get("url")}
    d = {"status": r["status"], "ms": r["ms"]}
    h = r.get("headers", {})
    if "Set-Cookie" in h: d["set-cookie"] = h["Set-Cookie"][:300]
    if "x-bili-gaia-vvoucher" in h: d["vvoucher_header"] = h["x-bili-gaia-vvoucher"]
    j = r.get("json")
    if isinstance(j, dict):
        d["code"] = j.get("code"); d["message"] = j.get("message")
        dd = j.get("data")
        if isinstance(dd, dict):
            d["data_keys"] = list(dd.keys())[:30]
            for k in ("isLogin", "refresh", "status", "code", "mid", "bvid", "aid", "cid", "voucher",
                      "url", "qrcode_key", "refresh_token", "token", "gt", "challenge", "ticket",
                      "is_valid", "grisk_id", "b_3", "b_4", "vipStatus", "uname"):
                if k in dd and k not in ("url",):
                    v = dd[k]
                    d[k] = v if not isinstance(v, str) or len(v) < 80 else v[:80] + "..."
            if "wbi_img" in dd:
                d["wbi_img"] = dd["wbi_img"]
            if "v_voucher" in dd:
                d["v_voucher"] = dd["v_voucher"]
            if "list" in dd and isinstance(dd["list"], list):
                d["list_len"] = len(dd["list"])
            if "result" in dd and isinstance(dd["result"], list):
                d["result_len"] = len(dd["result"])
            if "page" in dd and isinstance(dd["page"], dict):
                d["page"] = {k: dd["page"].get(k) for k in ("num","size","count","acount")}
            if "dash" in dd and isinstance(dd["dash"], dict):
                d["dash_video"] = len(dd["dash"].get("video") or [])
                d["dash_audio"] = len(dd["dash"].get("audio") or [])
                d["accept_quality"] = dd.get("accept_quality")
                d["accept_description"] = dd.get("accept_description")
            if "replies" in dd and isinstance(dd["replies"], list):
                d["replies_len"] = len(dd["replies"])
            if "cursor" in dd and isinstance(dd["cursor"], dict):
                d["cursor"] = {k: dd["cursor"].get(k) for k in ("is_end","next","mode","all_count")}
            if "data" in dd and isinstance(dd["data"], dict) and "list" in dd["data"]:
                d["nested_list_len"] = len(dd["data"]["list"])
        elif isinstance(dd, list):
            d["data_list_len"] = len(dd)
    elif "text_head" in r:
        d["text_head"] = r["text_head"][:160]
    return d


R = {}
# 首页 + spi + ticket
call("GET", "https://www.bilibili.com/")
spi = call("GET", "https://api.bilibili.com/x/frontend/finger/spi")["json"]["data"]
for n, v in (("buvid3", spi["b_3"]), ("buvid4", spi["b_4"]), ("b_nut", str(int(time.time())))):
    cj.set_cookie(http.cookiejar.Cookie(0, n, v, None, False, ".bilibili.com", True, True, "/", True, False, int(time.time())+86400, False, None, None, {}))
time.sleep(0.5)
nav = call("GET", "https://api.bilibili.com/x/web-interface/nav")["json"]
img = os.path.basename(nav["data"]["wbi_img"]["img_url"]).split(".")[0]
sub = os.path.basename(nav["data"]["wbi_img"]["sub_url"]).split(".")[0]
ts = int(time.time()); hs = hmac.new(b"XgwSnGZ1p", f"ts{ts}".encode(), hashlib.sha256).hexdigest()
r = call("POST", "https://api.bilibili.com/bapis/bilibili.api.ticket.v1.Ticket/GenWebTicket", params={"key_id":"ec02","hexsign":hs,"context[ts]":ts,"csrf":""})
ticket = ((r.get("json") or {}).get("data") or {}).get("ticket")
cj.set_cookie(http.cookiejar.Cookie(0, "bili_ticket", ticket, None, False, ".bilibili.com", True, True, "/", True, False, int(time.time())+259200, False, None, None, {}))
time.sleep(0.5)

BVID="BV1XAmRz1EQy"; CID=44522145364; AID=117800198801024

def show(name, r, keys=()):
    j = r.get("json") or {}
    d = {"code": j.get("code"), "message": j.get("message")}
    dd = j.get("data")
    if isinstance(dd, dict):
        for k in keys:
            if k in dd: d[k] = dd[k]
    print(name, d)

# 1) qn=112 匿名
q = enc_wbi({"bvid": BVID, "cid": CID, "fnval": 4048, "fnver": 0, "fourk": 1, "qn": 112}, img, sub)
r = call("GET", "https://api.bilibili.com/x/player/wbi/playurl?" + q, save="p3_play_112.json")
show("play112", r, ("quality",)); time.sleep(0.7)
# 2) qn=80 带 cookie 无 wbi
r = call("GET", "https://api.bilibili.com/x/player/playurl", params={"bvid": BVID, "cid": CID, "fnval": 4048, "fnver": 0, "fourk": 1, "qn": 80}, save="p3_play_nowbi.json")
show("play_nowbi", r, ("quality",)); time.sleep(0.7)
# 3) html5
q = enc_wbi({"bvid": BVID, "cid": CID, "platform": "html5", "high_quality": 1, "qn": 80}, img, sub)
r = call("GET", "https://api.bilibili.com/x/player/wbi/playurl?" + q, save="p3_play_html5.json")
j = r.get("json") or {}; dd = j.get("data") or {}
print("play_html5", {"code": j.get("code"), "quality": dd.get("quality"), "format": dd.get("format"), "durl": len(dd.get("durl") or []), "dash": bool(dd.get("dash"))}); time.sleep(0.7)
# 4) 评论 wbi/main 签名
q = enc_wbi({"type": 1, "oid": AID, "mode": 3, "pagination_str": '{"offset":""}', "plat": 1, "web_location": 1315875}, img, sub)
r = call("GET", "https://api.bilibili.com/x/v2/reply/wbi/main?" + q, save="p3_reply_wbi_main.json")
j = r.get("json") or {}; dd = j.get("data") or {}
print("reply_wbi_main", {"code": j.get("code"), "message": j.get("message"), "replies": len(dd.get("replies") or []), "cursor": {k:(dd.get("cursor") or {}).get(k) for k in ("next","is_end","all_count","mode")}, "pagination_reply": (dd.get("cursor") or {}).get("pagination_reply")}); time.sleep(0.7)
# 5) 评论 wbi/main 不带签名
r = call("GET", "https://api.bilibili.com/x/v2/reply/wbi/main", params={"type": 1, "oid": AID, "mode": 3, "plat": 1, "web_location": 1315875}, save="p3_reply_wbi_unsigned.json")
show("reply_wbi_unsigned", r); time.sleep(0.7)
# 6) 评论 mode=2（按时间）
r = call("GET", "https://api.bilibili.com/x/v2/reply/main", params={"type": 1, "oid": AID, "mode": 2, "next": 0, "ps": 20}, save="p3_reply_mode2.json")
j = r.get("json") or {}; dd = j.get("data") or {}
print("reply_mode2", {"code": j.get("code"), "replies": len(dd.get("replies") or []), "cursor": {k:(dd.get("cursor") or {}).get(k) for k in ("next","is_end","all_count","mode")}}); time.sleep(0.7)
# 7) 空间投稿带 ticket + b_lsid + dm
dm = {"dm_img_list": "[]", "dm_img_str": "V2ViR0wgMS4wIChPcGVuR0wgRVMgMi4wIENocm9taXVtKQ",
      "dm_cover_img_str": "QU5HTEUgKE5WSURJQSwgTlZJRElBIEdlRm9yY2UgR1RYIDEwNjAgNkdCIERpcmVjdDNEMTEgdnNfNV8wIHBzXzVfMCwgRDNEMTEpR29vZ2xlIEluYy4gKE5WSURJQS)",
      "dm_img_inter": '{"ds":[],"wh":[0,0,0],"of":[0,0,0]}'}
cj.set_cookie(http.cookiejar.Cookie(0, "b_lsid", "ABCDEF0123456789ABCDEF0123456789", None, False, ".bilibili.com", True, True, "/", True, False, int(time.time())+86400, False, None, None, {}))
q = enc_wbi({"mid": 2, "pn": 1, "ps": 5, "order": "pubdate", **dm}, img, sub)
r = call("GET", "https://api.bilibili.com/x/space/wbi/arc/search?" + q, save="p3_space_arc.json")
show("space_arc_ticket", r); time.sleep(0.7)
# 8) 空间投稿 旧接口（不带 wbi）
r = call("GET", "https://api.bilibili.com/x/space/arc/search", params={"mid": 2, "pn": 1, "ps": 5}, save="p3_space_arc_old.json")
show("space_arc_old", r)
open(os.path.join(OUT, "result3.json"), "w", encoding="utf-8").write(json.dumps(R, ensure_ascii=False, indent=2))
print("DONE")
