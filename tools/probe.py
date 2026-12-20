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

# 1. 首页拿 buvid3 / b_nut
r = call("GET", "https://www.bilibili.com/", save="home.html")
R["home"] = brief(r)
print("home", R["home"])
time.sleep(0.8)

# 2. spi
r = call("GET", "https://api.bilibili.com/x/frontend/finger/spi", save="spi.json")
R["spi"] = brief(r); print("spi", R["spi"])
time.sleep(0.8)

# 3. nav
r = call("GET", "https://api.bilibili.com/x/web-interface/nav", save="nav.json")
R["nav"] = brief(r); print("nav", {k: v for k, v in R["nav"].items() if k != "data_keys"})
nav = r.get("json") or {}
wbi = (nav.get("data") or {}).get("wbi_img") or {}
img_key = os.path.basename(wbi.get("img_url", "")).split(".")[0]
sub_key = os.path.basename(wbi.get("sub_url", "")).split(".")[0]
R["wbi_keys"] = {"img_key": img_key, "sub_key": sub_key, "mixin_key": mixin_key(img_key, sub_key) if img_key else ""}
time.sleep(0.8)

# 4. bili_ticket
ts = int(time.time())
hexsign = hmac.new(b"XgwSnGZ1p", f"ts{ts}".encode(), hashlib.sha256).hexdigest()
r = call("POST", "https://api.bilibili.com/bapis/bilibili.api.ticket.v1.Ticket/GenWebTicket",
         params={"key_id": "ec02", "hexsign": hexsign, "context[ts]": ts, "csrf": ""}, save="ticket.json")
R["ticket"] = brief(r); print("ticket", {k: v for k, v in R["ticket"].items() if k not in ("data_keys",)})
ticket = ((r.get("json") or {}).get("data") or {}).get("ticket")
if ticket:
    ck = http.cookiejar.Cookie(0, "bili_ticket", ticket, None, False, ".bilibili.com", True, True,
                               "/", True, False, int(time.time()) + 259200, False, None, None, {})
    cj.set_cookie(ck)
time.sleep(0.8)

# 5. 扫码登录 generate + poll
r = call("GET", "https://passport.bilibili.com/x/passport-login/web/qrcode/generate", save="qr_generate.json")
R["qr_generate"] = brief(r); print("qr_generate", R["qr_generate"])
qk = ((r.get("json") or {}).get("data") or {}).get("qrcode_key")
time.sleep(0.8)
if qk:
    r = call("GET", "https://passport.bilibili.com/x/passport-login/web/qrcode/poll",
             params={"qrcode_key": qk}, save="qr_poll.json")
    R["qr_poll"] = brief(r); print("qr_poll", R["qr_poll"])
    time.sleep(0.8)

# 6. captcha / key / country
r = call("GET", "https://passport.bilibili.com/x/passport-login/captcha", params={"source": "main_web"}, save="captcha.json")
R["captcha"] = brief(r); print("captcha", R["captcha"]); time.sleep(0.8)
r = call("GET", "https://passport.bilibili.com/x/passport-login/web/key", save="web_key.json")
j = r.get("json") or {}
R["web_key"] = {"status": r.get("status"), "code": j.get("code"),
                "hash_len": len(((j.get("data") or {}).get("hash") or "")),
                "key_head": ((j.get("data") or {}).get("key") or "")[:40]}
print("web_key", R["web_key"]); time.sleep(0.8)
r = call("GET", "https://passport.bilibili.com/web/generic/country/list", save="country.json")
j = r.get("json") or {}
R["country"] = {"code": j.get("code"), "common": len(((j.get("data") or {}).get("common") or []))}
print("country", R["country"]); time.sleep(0.8)

# 7. 排行榜拿一个当前 bvid
r = call("GET", "https://api.bilibili.com/x/web-interface/ranking/v2", params={"rid": 0, "type": "all"}, save="ranking.json")
R["ranking"] = brief(r); print("ranking", {k: v for k, v in R["ranking"].items() if k != "data_keys"})
lst = ((r.get("json") or {}).get("data") or {}).get("list") or []
bvid = lst[0].get("bvid") if lst else None
aid = lst[0].get("aid") if lst else None
cid = None
time.sleep(0.8)

# 8. view 普通 + wbi view
if bvid:
    r = call("GET", "https://api.bilibili.com/x/web-interface/view", params={"bvid": bvid}, save="view.json")
    R["view"] = brief(r); print("view", {k: v for k, v in R["view"].items() if k != "data_keys"})
    dd = (r.get("json") or {}).get("data") or {}
    aid = dd.get("aid", aid)
    cid = dd.get("cid") or (dd.get("pages") or [{}])[0].get("cid")
    time.sleep(0.8)
    q = enc_wbi({"bvid": bvid}, img_key, sub_key)
    r = call("GET", "https://api.bilibili.com/x/web-interface/wbi/view?" + q, save="wbi_view.json")
    R["wbi_view"] = brief(r); print("wbi_view", {k: v for k, v in R["wbi_view"].items() if k != "data_keys"})
    time.sleep(0.8)
    # 不带签名访问 wbi 接口
    r = call("GET", "https://api.bilibili.com/x/web-interface/wbi/view", params={"bvid": bvid}, save="wbi_view_unsigned.json")
    R["wbi_view_unsigned"] = brief(r); print("wbi_view_unsigned", R["wbi_view_unsigned"]); time.sleep(0.8)
    # 错误签名
    r = call("GET", "https://api.bilibili.com/x/web-interface/wbi/view?" + enc_wbi({"bvid": bvid}, img_key, sub_key).replace("w_rid=", "w_rid=0"), save="wbi_view_badsign.json")
    R["wbi_view_badsign"] = brief(r); print("wbi_view_badsign", R["wbi_view_badsign"]); time.sleep(0.8)

# 9. 评论列表（匿名）
if aid:
    r = call("GET", "https://api.bilibili.com/x/v2/reply/main", params={"type": 1, "oid": aid, "mode": 3, "next": 0, "ps": 20}, save="reply_main.json")
    R["reply_main"] = brief(r); print("reply_main", {k: v for k, v in R["reply_main"].items() if k != "data_keys"}); time.sleep(0.8)
    r = call("GET", "https://api.bilibili.com/x/v2/reply", params={"type": 1, "oid": aid, "pn": 1, "ps": 20, "sort": 2}, save="reply_list.json")
    R["reply_list"] = brief(r); print("reply_list", {k: v for k, v in R["reply_list"].items() if k != "data_keys"}); time.sleep(0.8)

# 10. playurl（WBI）与 player/v2
if bvid and cid:
    q = enc_wbi({"bvid": bvid, "cid": cid, "fnval": 4048, "fnver": 0, "fourk": 1, "qn": 80}, img_key, sub_key)
    r = call("GET", "https://api.bilibili.com/x/player/wbi/playurl?" + q, save="playurl.json")
    R["playurl"] = brief(r); print("playurl", {k: v for k, v in R["playurl"].items() if k != "data_keys"}); time.sleep(0.8)
    r = call("GET", "https://api.bilibili.com/x/player/v2", params={"bvid": bvid, "cid": cid}, save="player_v2.json")
    R["player_v2"] = brief(r); print("player_v2", {k: v for k, v in R["player_v2"].items() if k != "data_keys"}); time.sleep(0.8)

# 11. 空间信息（WBI）
q = enc_wbi({"mid": 2}, img_key, sub_key)
r = call("GET", "https://api.bilibili.com/x/space/wbi/acc/info?" + q, save="space_info.json")
R["space_info"] = brief(r); print("space_info", {k: v for k, v in R["space_info"].items() if k != "data_keys"}); time.sleep(0.8)

# 12. card / relation
r = call("GET", "https://api.bilibili.com/x/web-interface/card", params={"mid": 2}, save="card.json")
R["card"] = brief(r); print("card", {k: v for k, v in R["card"].items() if k != "data_keys"}); time.sleep(0.8)
r = call("GET", "https://api.bilibili.com/x/relation/stat", params={"vmid": 2}, save="relation_stat.json")
R["relation_stat"] = brief(r); print("relation_stat", R["relation_stat"]); time.sleep(0.8)

# 13. 搜索（WBI）
q = enc_wbi({"keyword": "python", "search_type": "video", "page": 1}, img_key, sub_key)
r = call("GET", "https://api.bilibili.com/x/web-interface/search/type?" + q, save="search_type.json")
R["search_type"] = brief(r); print("search_type", {k: v for k, v in R["search_type"].items() if k != "data_keys"}); time.sleep(0.8)

# 14. 热门
r = call("GET", "https://api.bilibili.com/x/web-interface/popular", params={"pn": 1, "ps": 5}, save="popular.json")
R["popular"] = brief(r); print("popular", {k: v for k, v in R["popular"].items() if k != "data_keys"}); time.sleep(0.8)

# 15. 动态流（匿名）
r = call("GET", "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/all", params={"timezone_offset": -480, "type": "all"}, save="dynamic_all.json")
R["dynamic_all"] = brief(r); print("dynamic_all", {k: v for k, v in R["dynamic_all"].items() if k != "data_keys"}); time.sleep(0.8)

# 16. 弹幕 XML（匿名）
if cid:
    r = call("GET", "https://api.bilibili.com/x/v1/dm/list.so", params={"oid": cid}, save="dm_list.txt")
    R["dm_list"] = {"status": r.get("status"), "len": len(r.get("text_head", "")) if not r.get("json") else "json", "code": (r.get("json") or {}).get("code") if isinstance(r.get("json"), dict) else None}
    print("dm_list", R["dm_list"]); time.sleep(0.8)
    r = call("GET", "https://api.bilibili.com/x/v2/dm/web/seg.so", params={"type": 1, "oid": cid, "segment_index": 1}, save="dm_seg.bin")
    R["dm_seg"] = {"status": r.get("status"), "json": (r.get("json") or {}).get("code") if isinstance(r.get("json"), dict) else None, "head": r.get("text_head", "")[:80]}
    print("dm_seg", R["dm_seg"]); time.sleep(0.8)

# 17. ExClimbWuzhi 空 payload 探测（只探一次，观察错误结构）
r = call("POST", "https://api.bilibili.com/x/internal/gaia-gateway/ExClimbWuzhi", json_body={"payload": "{}"}, save="exclimb.json")
R["exclimb"] = brief(r); print("exclimb", R["exclimb"])

# cookies 快照
cookies = {c.name: (c.value[:24] + "..." if len(c.value) > 24 else c.value) for c in cj}
R["cookies_after"] = cookies
with open(os.path.join(OUT, "result.json"), "w", encoding="utf-8") as f:
    json.dump(R, f, ensure_ascii=False, indent=2)
print("\nDONE ->", os.path.join(OUT, "result.json"))
