# -*- coding: utf-8 -*-
"""动态点赞接口候选路径存在性（匿名 POST，无副作用）。"""
import json, time, gzip, urllib.request, urllib.parse, urllib.error, http.cookiejar
UA = ("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
cj = http.cookiejar.CookieJar()
opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj))
def post(url, body):
    r = urllib.request.Request(url, headers={"User-Agent": UA, "Referer": "https://www.bilibili.com/",
                                             "Content-Type": "application/x-www-form-urlencoded"},
                               data=urllib.parse.urlencode(body).encode(), method="POST")
    try:
        with opener.open(r, timeout=15) as resp:
            raw = resp.read(); st = resp.status
    except urllib.error.HTTPError as e:
        raw, st = e.read(), e.code
    try:
        j = json.loads(raw.decode("utf-8", "replace"))
        return st, j.get("code"), j.get("message")
    except Exception:
        return st, None, raw[:80].decode("utf-8", "replace")
for url in [
    "https://api.bilibili.com/x/dynamic/feed/dyn/thumb",
    "https://api.bilibili.com/x/polymer/web-dynamic/v1/like/like",
    "https://api.bilibili.com/x/polymer/web-dynamic/v1/like",
]:
    print(url, post(url, {"dynamic_id": "0", "type": 1, "csrf": ""}))
    time.sleep(1)
