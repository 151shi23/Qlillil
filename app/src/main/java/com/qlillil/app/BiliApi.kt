package com.qlillil.app

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class BiliException(val code: Int, message: String) : Exception("[$code] $message")

/**
 * 轻量版 B 站 Web 协议客户端：只用 OkHttp + org.json，无 Retrofit / 序列化框架。
 * 协议口径来自 OUTPUT_哔哩哔哩Web协议逆向与安卓第三方客户端移植_v1.0.md。
 *
 * 对服务器友好的节流（v0.4.0）：
 *  - 全局 API 请求串行化 + 最小间隔 [MIN_GAP_MS]（320ms），单个连接复用；
 *  - OkHttp Dispatcher 限制总并发 6 / 单主机 3；
 *  - 命中 412 / 429 / -412 / -509 / -799 时进入指数退避冷却（1.5s→3s→6s→12s，上限 15s），
 *    冷却期内所有 API 请求自动等待，成功后清零。
 */
class BiliApi(private val jar: PersistentCookieJar, context: Context) {

    private val prefs = context.getSharedPreferences("qlillil_session", Context.MODE_PRIVATE)
    private val cache = ApiCache(context)

    @Volatile private var imgKey: String? = prefs.getString("wbi_img", null)
    @Volatile private var subKey: String? = prefs.getString("wbi_sub", null)
    @Volatile private var wbiFetchedAt: Long = prefs.getLong("wbi_at", 0L)

    @Volatile var lastNav: User? = null
        private set

    // ------------------------------------------------------------ 全局节流状态

    private val rateLock = Any()
    @Volatile private var nextSlotAt: Long = 0L
    @Volatile private var cooldownUntil: Long = 0L
    private var rateStreak: Int = 0

    private fun awaitSlot() {
        synchronized(rateLock) {
            val now = System.currentTimeMillis()
            val target = maxOf(nextSlotAt, cooldownUntil)
            if (target > now) Thread.sleep((target - now).coerceAtMost(MAX_WAIT_MS))
            nextSlotAt = System.currentTimeMillis() + MIN_GAP_MS
        }
    }

    private fun noteRateLimited() {
        synchronized(rateLock) {
            rateStreak = (rateStreak + 1).coerceAtMost(5)
            val backoff = (1500L shl (rateStreak - 1)).coerceAtMost(15_000L)
            cooldownUntil = System.currentTimeMillis() + backoff
        }
    }

    private fun noteOk() {
        if (rateStreak != 0) synchronized(rateLock) { rateStreak = 0 }
    }

    private val dispatcher = Dispatcher().apply {
        maxRequests = 6
        maxRequestsPerHost = 3
    }

    private val client = OkHttpClient.Builder()
        .dispatcher(dispatcher)
        .cookieJar(jar)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request()
            val host = req.url.host
            val isApi = host == "api.bilibili.com" || host == "passport.bilibili.com"
            if (isApi) awaitSlot()
            val b = req.newBuilder()
                .header("User-Agent", UA)
                .header("Referer", "https://www.bilibili.com/")
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "zh-CN,zh;q=0.9")
            val resp = chain.proceed(b.build())
            if (isApi) {
                if (resp.code == 412 || resp.code == 429) noteRateLimited() else if (resp.isSuccessful) noteOk()
            }
            resp
        }
        .build()

    // ------------------------------------------------------------ 设置项

    fun danmakuDefaultOn(): Boolean = prefs.getBoolean("danmaku_default", true)

    fun setDanmakuDefault(on: Boolean) {
        prefs.edit().putBoolean("danmaku_default", on).apply()
    }

    // ------------------------------------------------------------ 底层请求

    private fun exec(req: Request): String {
        client.newCall(req).execute().use { resp ->
            return resp.body?.string() ?: ""
        }
    }

    private suspend fun getJson(url: String): JSONObject = withContext(Dispatchers.IO) {
        val body = exec(Request.Builder().url(url).get().build())
        try {
            JSONObject(body)
        } catch (e: Exception) {
            // 412 风控页通常是 HTML，统一转成可读的限流异常
            throw BiliException(-412, "接口返回异常（可能触发风控校验），已自动降速，请稍后重试")
        }
    }

    private suspend fun getBytes(url: String): ByteArray = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).get().build()).execute().use { it.body?.bytes() ?: ByteArray(0) }
    }

    private suspend fun postForm(url: String, form: Map<String, String>): JSONObject = withContext(Dispatchers.IO) {
        val fb = FormBody.Builder()
        for ((k, v) in form) fb.add(k, v)
        JSONObject(exec(Request.Builder().url(url).post(fb.build()).build()))
    }

    private fun ensureCode(json: JSONObject) {
        val code = json.optInt("code", -1)
        if (code != 0) {
            if (code == -412 || code == -509 || code == -799) noteRateLimited()
            throw BiliException(code, json.str("message").ifEmpty { json.str("msg") })
        }
    }

    private val csrf: String
        get() = jar.value("bili_jct") ?: throw BiliException(-101, "账号未登录")

    val isLoggedIn: Boolean
        get() = !jar.value("SESSDATA").isNullOrEmpty()

    private fun uidKey(): String = jar.value("DedeUserID") ?: ""

    // ------------------------------------------------------------ 接口缓存（v0.5.0）

    /**
     * 带 TTL 的 GET 缓存：
     *  - 命中且未过期 → 直接返回缓存，不发请求；
     *  - 过期或未命中 → 发请求并写缓存；
     *  - 请求失败且存在未超过「TTL + staleMs」的旧缓存 → 降级返回旧缓存（离线可用）。
     */
    private suspend fun cachedJson(
        key: String,
        ttlMs: Long,
        staleMs: Long = DEFAULT_STALE_MS,
        fetch: suspend () -> JSONObject
    ): JSONObject {
        val hit = cache.get(key)
        val now = System.currentTimeMillis()
        if (hit != null && now - hit.savedAt <= ttlMs) return JSONObject(hit.text)
        return try {
            val json = fetch()
            cache.put(key, json.toString())
            json
        } catch (e: Exception) {
            if (hit != null && now - hit.savedAt <= ttlMs + staleMs) JSONObject(hit.text) else throw e
        }
    }

    /** 强制回源（刷新用）：成功后覆盖缓存；失败时退回旧缓存（不超过 staleMs）。 */
    private suspend fun refreshJson(key: String, staleMs: Long = DEFAULT_STALE_MS, fetch: suspend () -> JSONObject): JSONObject {
        return try {
            val json = fetch()
            cache.put(key, json.toString())
            json
        } catch (e: Exception) {
            val hit = cache.get(key)
            val now = System.currentTimeMillis()
            if (hit != null && now - hit.savedAt <= staleMs) JSONObject(hit.text) else throw e
        }
    }

    /** 二进制响应缓存（弹幕段）：内容以 Base64 存入文本缓存。 */
    private suspend fun cachedBytes(
        key: String,
        ttlMs: Long,
        staleMs: Long,
        fetch: suspend () -> ByteArray
    ): ByteArray {
        val hit = cache.get(key)
        val now = System.currentTimeMillis()
        if (hit != null && now - hit.savedAt <= ttlMs) {
            return runCatching { Base64.decode(hit.text, Base64.NO_WRAP) }.getOrDefault(ByteArray(0))
        }
        return try {
            val bytes = fetch()
            if (bytes.isNotEmpty()) cache.put(key, Base64.encodeToString(bytes, Base64.NO_WRAP))
            bytes
        } catch (e: Exception) {
            if (hit != null && now - hit.savedAt <= ttlMs + staleMs) {
                runCatching { Base64.decode(hit.text, Base64.NO_WRAP) }.getOrDefault(ByteArray(0))
            } else throw e
        }
    }

    /** 清除全部接口缓存（设置页「清除缓存」与退出登录时调用）。 */
    suspend fun clearCache() {
        cache.clear()
    }

    suspend fun cacheSizeBytes(): Long = cache.sizeBytes()

    // ------------------------------------------------------------ 访客标识与 WBI key

    /** 首次启动从官方 spi 接口拿 buvid3/buvid4 并落 Cookie；不轮换。 */
    suspend fun ensureBuvid() {
        ensureLsid()
        if (!jar.value("buvid3").isNullOrEmpty()) return
        runCatching {
            val json = getJson("https://api.bilibili.com/x/frontend/finger/spi")
            val data = json.optJSONObject("data") ?: return@runCatching
            val b3 = data.str("b_3")
            val b4 = data.str("b_4")
            if (b3.isNotEmpty()) jar.put("buvid3", b3)
            if (b4.isNotEmpty()) jar.put("buvid4", b4)
            jar.put("b_nut", (System.currentTimeMillis() / 1000).toString())
        }
    }

    /** b_lsid：会话级 32 位十六进制指纹串，本地生成并持久化，24 小时过期。 */
    private fun ensureLsid() {
        if (!jar.value("b_lsid").isNullOrEmpty()) return
        val hex = buildString(32) {
            for (i in 0 until 32) append("0123456789ABCDEF"[(Math.random() * 16).toInt()])
        }
        jar.put("b_lsid", hex, expiresAt = System.currentTimeMillis() + 24 * 3600_000L)
    }

    /**
     * bili_ticket（主文档 §2.5）：POST GenWebTicket，HMAC-SHA256 签名，ticket 有效期 3 天。
     * 本地剩余 < 24h 才重新申请；失败不阻塞主流程。启动时调用一次即可。
     */
    suspend fun ensureTicket(force: Boolean = false) {
        if (!force) {
            val t = jar.value("bili_ticket")
            if (!t.isNullOrEmpty() && ticketRemainSeconds(t) > 24 * 3600) return
        }
        runCatching {
            val ts = System.currentTimeMillis() / 1000
            val sign = BiliSign.biliTicketHexsign(ts)
            val csrf = jar.value("bili_jct") ?: ""
            val url = "https://api.bilibili.com/bapis/bilibili.api.ticket.v1.Ticket/GenWebTicket" +
                "?key_id=ec02&hexsign=$sign&context%5Bts%5D=$ts&csrf=$csrf"
            val json = postForm(url, emptyMap())
            if (json.optInt("code", -1) != 0) return@runCatching
            val d = json.optJSONObject("data") ?: return@runCatching
            val ticket = d.str("ticket")
            if (ticket.isNotEmpty()) {
                jar.put("bili_ticket", ticket, expiresAt = System.currentTimeMillis() + 259200_000L)
            }
            val navObj = d.optJSONObject("nav")
            if (navObj != null) {
                val img = BiliSign.keyFromUrl(navObj.str("img"))
                val sub = BiliSign.keyFromUrl(navObj.str("sub"))
                if (img.isNotEmpty() && sub.isNotEmpty()) {
                    imgKey = img
                    subKey = sub
                    wbiFetchedAt = System.currentTimeMillis()
                    prefs.edit().putString("wbi_img", img).putString("wbi_sub", sub).putLong("wbi_at", wbiFetchedAt).apply()
                }
            }
        }
    }

    private fun ticketRemainSeconds(jwt: String): Long {
        val payload = jwt.split(".").getOrNull(1) ?: return 0
        return runCatching {
            val json = String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
            val exp = JSONObject(json).optLong("exp", 0L)
            exp - System.currentTimeMillis() / 1000
        }.getOrDefault(0L)
    }

    /** nav 同时返回登录态与 wbi_img；WBI key 12 小时刷新一次。 */
    suspend fun nav(forceRefreshKeys: Boolean = false): User {
        val needKeys = forceRefreshKeys || imgKey == null || subKey == null ||
            System.currentTimeMillis() - wbiFetchedAt > 12 * 3600_000L
        if (!needKeys && lastNav != null) return lastNav!!
        val json = getJson("https://api.bilibili.com/x/web-interface/nav")
        val data = json.optJSONObject("data")
        val wbi = data?.optJSONObject("wbi_img")
        if (wbi != null) {
            val img = BiliSign.keyFromUrl(wbi.str("img_url"))
            val sub = BiliSign.keyFromUrl(wbi.str("sub_url"))
            if (img.isNotEmpty() && sub.isNotEmpty()) {
                imgKey = img
                subKey = sub
                wbiFetchedAt = System.currentTimeMillis()
                prefs.edit().putString("wbi_img", img).putString("wbi_sub", sub).putLong("wbi_at", wbiFetchedAt).apply()
            }
        }
        val user = if (json.optInt("code", -1) == 0 && data != null) {
            User(
                mid = data.long("mid"),
                uname = data.str("uname"),
                face = data.str("face"),
                isLogin = data.optBoolean("isLogin", false)
            )
        } else {
            User(0, "", "", false)
        }
        lastNav = user
        return user
    }

    private suspend fun signedGet(baseUrl: String, params: Map<String, String>): JSONObject {
        var attempt = 0
        while (true) {
            if (imgKey == null || subKey == null) {
                nav(forceRefreshKeys = true)
                if (imgKey == null || subKey == null) {
                    throw BiliException(-1, "无法获取 WBI 签名密钥，请检查网络后重试")
                }
            }
            val query = BiliSign.wbiSign(params, imgKey!!, subKey!!, System.currentTimeMillis() / 1000)
            val json = getJson("$baseUrl?$query")
            val code = json.optInt("code", -1)
            if ((code == -403 || code == -352) && attempt == 0) {
                attempt++
                nav(forceRefreshKeys = true)
                continue
            }
            ensureCode(json)
            return json
        }
    }

    // ------------------------------------------------------------ 推荐 / 搜索 / 创作者

    private suspend fun fetchRcmd(freshIdx: Int): JSONObject = signedGet(
        "https://api.bilibili.com/x/web-interface/wbi/index/top/feed/rcmd",
        mapOf(
            "ps" to "20",
            "fresh_type" to "4",
            "feed_version" to "V8",
            "fresh_idx" to freshIdx.toString(),
            "fresh_idx_1h" to freshIdx.toString()
        )
    )

    private fun parseRcmd(json: JSONObject): List<FeedItem> {
        val arr = json.optJSONObject("data")?.optJSONArray("item") ?: return emptyList()
        val out = ArrayList<FeedItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.str("goto") != "av") continue
            val bvid = o.str("bvid")
            if (bvid.isEmpty()) continue
            val owner = o.optJSONObject("owner")
            val stat = o.optJSONObject("stat")
            out.add(
                FeedItem(
                    bvid = bvid,
                    title = o.str("title"),
                    pic = normalizeUrl(o.str("pic")),
                    author = owner?.str("name") ?: "",
                    durationText = formatDuration(o.long("duration")),
                    view = stat?.long("view") ?: 0L,
                    like = stat?.long("like") ?: 0L,
                    danmaku = stat?.long("danmaku") ?: 0L
                )
            )
        }
        return out
    }

    /**
     * 首页推荐（WBI + Cookie）。实测 2026-12-20 匿名 ps=20 返回 20 条，其中 17–18 条为 av 稿件，
     * 其余为广告/直播，按 goto=="av" 且 bvid 非空过滤。
     * 首屏（freshIdx=1）走缓存：TTL 10 分钟；forceRefresh=true 时强制回源（下拉刷新），失败退回旧缓存。
     * 后续页不缓存，按 fresh_idx 顺序拉取。
     */
    suspend fun rcmd(freshIdx: Int, forceRefresh: Boolean = false): List<FeedItem> {
        val key = "rcmd:v7:$freshIdx"
        val json = when {
            freshIdx != 1 -> fetchRcmd(freshIdx)
            forceRefresh -> refreshJson(key, staleMs = RCMD_STALE) { fetchRcmd(1) }
            else -> cachedJson(key, RCMD_TTL) { fetchRcmd(1) }
        }
        return parseRcmd(json)
    }

    /**
     * 视频搜索。实测（2026-12-20 复测）：wbi/search/type 对匿名会话返回 data 仅含 v_voucher（gaia 校验），
     * 而旧接口 x/web-interface/search/type（仍带 Cookie + Referer）稳定返回 20 条，故统一走旧接口；
     * 只带 search_type/keyword/page 最小参数集。结果缓存 30 分钟（离线可回退 7 天）。
     */
    suspend fun search(keyword: String, page: Int): List<FeedItem> {
        val key = "search:video:$keyword:$page"
        val json = cachedJson(key, SEARCH_TTL) {
            val j = getJson(
                "https://api.bilibili.com/x/web-interface/search/type?search_type=video" +
                    "&keyword=${BiliSign.encodeURIComponent(keyword)}&page=$page"
            )
            ensureCode(j)
            val d = j.optJSONObject("data")
            if (d != null && d.str("v_voucher").isNotEmpty()) {
                noteRateLimited()
                throw BiliException(-352, "搜索触发风控校验，已自动降速，请稍后重试")
            }
            j
        }
        val arr = json.optJSONObject("data")?.optJSONArray("result") ?: return emptyList()
        val out = ArrayList<FeedItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val bvid = o.str("bvid")
            if (bvid.isEmpty()) continue
            out.add(
                FeedItem(
                    bvid = bvid,
                    title = stripTags(o.str("title")),
                    pic = normalizeUrl(o.str("pic")),
                    author = stripTags(o.str("author")),
                    durationText = o.str("duration"),
                    view = o.long("play"),
                    danmaku = o.long("video_review")
                )
            )
        }
        return out
    }

    /** 搜索用户 / 创作者（UP 主）：search_type=bili_user（旧接口，原因同 search），缓存 30 分钟。 */
    suspend fun searchUsers(keyword: String, page: Int): List<UserItem> {
        val key = "search:user:$keyword:$page"
        val json = cachedJson(key, SEARCH_TTL) {
            val j = getJson(
                "https://api.bilibili.com/x/web-interface/search/type?search_type=bili_user" +
                    "&keyword=${BiliSign.encodeURIComponent(keyword)}&page=$page"
            )
            ensureCode(j)
            val d = j.optJSONObject("data")
            if (d != null && d.str("v_voucher").isNotEmpty()) {
                noteRateLimited()
                throw BiliException(-352, "搜索触发风控校验，已自动降速，请稍后重试")
            }
            j
        }
        val arr = json.optJSONObject("data")?.optJSONArray("result") ?: return emptyList()
        val out = ArrayList<UserItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val mid = o.long("mid")
            if (mid == 0L) continue
            val ov = o.optJSONObject("official_verify")
            val vType = ov?.optInt("type", -1) ?: -1
            out.add(
                UserItem(
                    mid = mid,
                    uname = stripTags(o.str("uname")),
                    face = normalizeUrl(o.str("upic")),
                    sign = o.str("usign"),
                    fans = o.long("fans"),
                    videos = o.long("videos"),
                    level = o.optInt("level", 0),
                    verifiedDesc = if (vType >= 0 && ov != null) ov.str("desc") else ""
                )
            )
        }
        return out
    }

    /**
     * 创作者（UP 主）投稿列表：x/space/wbi/arc/search。
     * 该接口风控最严，需 WBI + dm_img_* 参数 + bili_ticket + b_lsid（主文档 §3.2 / probe3.py 实测组合）。
     * 每页缓存 15 分钟（离线可回退 7 天）。
     */
    suspend fun userVideos(mid: Long, page: Int, ps: Int = 30, order: String = "pubdate"): List<FeedItem> {
        ensureLsid()
        ensureTicket()
        val key = "uservideos:$mid:$page:$ps:$order"
        val json = cachedJson(key, USER_VIDEO_TTL) {
            signedGet(
                "https://api.bilibili.com/x/space/wbi/arc/search",
                mapOf(
                    "mid" to mid.toString(),
                    "pn" to page.toString(),
                    "ps" to ps.toString(),
                    "order" to order,
                    "dm_img_list" to "[]",
                    "dm_img_str" to DM_IMG_STR,
                    "dm_cover_img_str" to DM_COVER_STR,
                    "dm_img_inter" to DM_IMG_INTER
                )
            )
        }
        val vlist = json.optJSONObject("data")?.optJSONObject("list")?.optJSONArray("vlist") ?: return emptyList()
        val out = ArrayList<FeedItem>(vlist.length())
        for (i in 0 until vlist.length()) {
            val o = vlist.optJSONObject(i) ?: continue
            val bvid = o.str("bvid")
            if (bvid.isEmpty()) continue
            out.add(
                FeedItem(
                    bvid = bvid,
                    title = stripTags(o.str("title")),
                    pic = normalizeUrl(o.str("pic")),
                    author = o.str("author"),
                    durationText = o.str("length"),
                    view = o.long("play"),
                    danmaku = o.long("video_review")
                )
            )
        }
        return out
    }

    // ------------------------------------------------------------ 创作者名片 / 关注关系

    /** 用户名片：x/web-interface/card（匿名可用），缓存 30 分钟。字段见 probe/p7_card.json。 */
    suspend fun card(mid: Long): UserCard {
        val json = cachedJson("card:$mid", CARD_TTL) {
            val j = getJson("https://api.bilibili.com/x/web-interface/card?mid=$mid&photo=false")
            ensureCode(j)
            j
        }
        val d = json.optJSONObject("data") ?: throw BiliException(-404, "用户不存在")
        val c = d.optJSONObject("card") ?: throw BiliException(-404, "用户不存在")
        val ov = c.optJSONObject("official_verify") ?: c.optJSONObject("Official")
        val vType = ov?.optInt("type", -1) ?: -1
        return UserCard(
            mid = c.long("mid").takeIf { it != 0L } ?: mid,
            name = c.str("name"),
            face = normalizeUrl(c.str("face")),
            sign = c.str("sign"),
            level = c.optJSONObject("level_info")?.optInt("current_level", 0) ?: 0,
            fans = d.long("follower").takeIf { it > 0 } ?: c.long("fans"),
            archiveCount = d.long("archive_count"),
            likeNum = d.long("like_num"),
            verifiedDesc = if (vType >= 0 && ov != null) ov.str("desc").ifEmpty { ov.str("title") } else ""
        )
    }

    /** 关注数：x/relation/stat（匿名可用），缓存 30 分钟。 */
    suspend fun followingCount(mid: Long): Long {
        val json = cachedJson("relstat:$mid", CARD_TTL) {
            val j = getJson("https://api.bilibili.com/x/relation/stat?vmid=$mid")
            ensureCode(j)
            j
        }
        return json.optJSONObject("data")?.long("following") ?: 0L
    }

    /**
     * 与某用户的关注关系：0 未关注 / 2 已关注 / 6 互关 / 128 拉黑；未登录或失败返回 0。
     * 仅登录后请求，缓存 60 秒（按当前登录 UID 隔离）。
     */
    suspend fun followState(mid: Long): Int {
        if (!isLoggedIn) return 0
        val key = "relattr:${uidKey()}:$mid"
        val hit = cache.get(key)
        if (hit != null && System.currentTimeMillis() - hit.savedAt <= STATE_TTL) return hit.text.toIntOrNull() ?: 0
        return try {
            val json = getJson("https://api.bilibili.com/x/relation?fid=$mid")
            if (json.optInt("code", -1) != 0) return hit?.text?.toIntOrNull() ?: 0
            val attr = json.optJSONObject("data")?.optInt("attribute", 0) ?: 0
            cache.put(key, attr.toString())
            attr
        } catch (e: Exception) {
            hit?.text?.toIntOrNull() ?: 0
        }
    }

    /** 关注 / 取关：POST x/relation/modify（act=1 关注 / act=2 取关，re_src=11）。 */
    suspend fun follow(mid: Long, on: Boolean) {
        val json = postForm(
            "https://api.bilibili.com/x/relation/modify",
            mapOf(
                "fid" to mid.toString(),
                "act" to if (on) "1" else "2",
                "re_src" to "11",
                "csrf" to csrf
            )
        )
        ensureCode(json)
        runCatching { cache.put("relattr:${uidKey()}:$mid", if (on) "2" else "0") }
    }


    // ------------------------------------------------------------ 视频详情 / 播放 / 弹幕

    /** 视频详情，缓存 30 分钟（离线可回退 7 天）。 */
    suspend fun view(bvid: String): VideoDetail {
        val json = cachedJson("view:$bvid", VIEW_TTL) {
            val j = getJson("https://api.bilibili.com/x/web-interface/view?bvid=$bvid")
            ensureCode(j)
            j
        }
        val d = json.getJSONObject("data")
        val owner = d.optJSONObject("owner") ?: JSONObject()
        val stat = d.optJSONObject("stat") ?: JSONObject()
        val pagesArr = d.optJSONArray("pages") ?: JSONArray()
        val pages = ArrayList<VideoPage>(pagesArr.length())
        for (i in 0 until pagesArr.length()) {
            val p = pagesArr.optJSONObject(i) ?: continue
            pages.add(
                VideoPage(
                    cid = p.long("cid"),
                    page = p.optInt("page", i + 1),
                    part = p.str("part"),
                    duration = p.long("duration")
                )
            )
        }
        return VideoDetail(
            bvid = d.str("bvid"),
            aid = d.long("aid"),
            cid = d.long("cid"),
            title = d.str("title"),
            desc = d.str("desc"),
            ownerName = owner.str("name"),
            ownerMid = owner.long("mid"),
            view = stat.long("view"),
            danmaku = stat.long("danmaku"),
            reply = stat.long("reply"),
            like = stat.long("like"),
            coin = stat.long("coin"),
            favorite = stat.long("favorite"),
            share = stat.long("share"),
            duration = d.long("duration"),
            pages = pages,
            ownerFace = normalizeUrl(owner.str("face"))
        )
    }

    /**
     * fnval=1 + platform=html5 走 durl(MP4) 渐进流，轻量版不生成 DASH MPD。
     * 播放地址带时效签名，缓存 10 分钟且不做过期回退（staleMs=0），避免拿到失效 URL。
     */
    suspend fun playurl(bvid: String, cid: Long, qn: Int): PlayInfo {
        val json = cachedJson("playurl:$bvid:$cid:$qn", PLAYURL_TTL, staleMs = 0L) {
            val url = "https://api.bilibili.com/x/player/playurl?bvid=$bvid&cid=$cid&qn=$qn" +
                "&fnval=1&fnver=0&fourk=0&platform=html5&high_quality=1"
            val j = getJson(url)
            ensureCode(j)
            j
        }
        val d = json.getJSONObject("data")
        val durl = d.optJSONArray("durl")
        val first = if (durl != null && durl.length() > 0) durl.getJSONObject(0) else null
        val main = first?.str("url") ?: throw BiliException(-404, "没有可播放的 MP4 流")
        val urls = ArrayList<String>()
        if (durl != null) {
            for (i in 0 until durl.length()) {
                val u = durl.optJSONObject(i)?.str("url") ?: continue
                if (u.isNotEmpty()) urls.add(normalizeUrl(u))
            }
        }
        val accept = ArrayList<Pair<Int, String>>()
        val sf = d.optJSONArray("support_formats")
        if (sf != null) {
            for (i in 0 until sf.length()) {
                val o = sf.optJSONObject(i) ?: continue
                val q = o.optInt("quality", 0)
                val desc = o.str("new_description").ifEmpty { o.str("display_desc") }
                if (q > 0) accept.add(q to desc)
            }
        }
        if (accept.isEmpty()) {
            val aq = d.optJSONArray("accept_quality")
            val ad = d.optJSONArray("accept_description")
            if (aq != null) {
                for (i in 0 until aq.length()) {
                    accept.add(aq.optInt(i) to (if (ad != null && i < ad.length()) ad.optString(i) else ""))
                }
            }
        }
        return PlayInfo(
            url = normalizeUrl(main),
            quality = d.optInt("quality", qn),
            accept = accept,
            urls = urls
        )
    }

    /** 弹幕段：6 分钟一段，最多取前 3 段；按段缓存 7 天（回退 30 天），重复看同一视频不再请求。 */
    suspend fun danmaku(cid: Long, aid: Long, durationSec: Long): List<DmItem> {
        val segments = ((durationSec + 359) / 360).coerceIn(1, 3).toInt()
        val all = ArrayList<DmItem>()
        for (seg in 1..segments) {
            val url = "https://api.bilibili.com/x/v2/dm/web/seg.so?type=1&oid=$cid&pid=$aid&segment_index=$seg"
            val bytes = runCatching { cachedBytes("dm:$cid:$seg", DM_TTL, DM_STALE) { getBytes(url) } }.getOrNull() ?: continue
            all.addAll(DmParser.parse(bytes))
        }
        return all
    }

    // ------------------------------------------------------------ 互动

    /** 点赞状态，缓存 60 秒（按登录 UID 隔离，不做过期回退）；点赞/取消后同步更新缓存。 */
    suspend fun likeState(aid: Long): Boolean {
        if (!isLoggedIn) return false
        val key = "like:${uidKey()}:$aid"
        val hit = cache.get(key)
        if (hit != null && System.currentTimeMillis() - hit.savedAt <= STATE_TTL) return hit.text == "1"
        val v = runCatching {
            val json = getJson("https://api.bilibili.com/x/web-interface/archive/has/like?aid=$aid")
            json.optInt("code", -1) == 0 && json.optInt("data", 0) == 1
        }.getOrNull()
        if (v == null) return hit?.text == "1"
        runCatching { cache.put(key, if (v) "1" else "0") }
        return v
    }

    /** 已投币数，缓存 60 秒。 */
    suspend fun coinState(aid: Long): Int {
        if (!isLoggedIn) return 0
        val key = "coin:${uidKey()}:$aid"
        val hit = cache.get(key)
        if (hit != null && System.currentTimeMillis() - hit.savedAt <= STATE_TTL) return hit.text.toIntOrNull() ?: 0
        val v = runCatching {
            val json = getJson("https://api.bilibili.com/x/web-interface/archive/coins?aid=$aid")
            if (json.optInt("code", -1) != 0) null
            else json.optJSONObject("data")?.optInt("multiply", 0) ?: 0
        }.getOrNull()
        if (v == null) return hit?.text?.toIntOrNull() ?: 0
        runCatching { cache.put(key, v.toString()) }
        return v
    }

    /** 收藏状态，缓存 60 秒。 */
    suspend fun favState(aid: Long): Boolean {
        if (!isLoggedIn) return false
        val key = "fav:${uidKey()}:$aid"
        val hit = cache.get(key)
        if (hit != null && System.currentTimeMillis() - hit.savedAt <= STATE_TTL) return hit.text == "1"
        val v = runCatching {
            val json = getJson("https://api.bilibili.com/x/v2/fav/video/favoured?aid=$aid")
            if (json.optInt("code", -1) != 0) null
            else json.optJSONObject("data")?.optBoolean("favoured", false) ?: false
        }.getOrNull()
        if (v == null) return hit?.text == "1"
        runCatching { cache.put(key, if (v) "1" else "0") }
        return v
    }

    suspend fun like(aid: Long, on: Boolean) {
        val json = postForm(
            "https://api.bilibili.com/x/web-interface/archive/like",
            mapOf("aid" to aid.toString(), "like" to if (on) "1" else "2", "csrf" to csrf)
        )
        ensureCode(json)
        runCatching { cache.put("like:${uidKey()}:$aid", if (on) "1" else "0") }
    }

    suspend fun coin(aid: Long) {
        val json = postForm(
            "https://api.bilibili.com/x/web-interface/coin/add",
            mapOf("aid" to aid.toString(), "multiply" to "1", "select_like" to "0", "csrf" to csrf)
        )
        ensureCode(json)
        runCatching { cache.put("coin:${uidKey()}:$aid", "1") }
    }

    private var cachedFavFolder: Long = 0L

    suspend fun fav(aid: Long, mid: Long, on: Boolean) {
        if (cachedFavFolder == 0L) {
            val json = getJson("https://api.bilibili.com/x/v3/fav/folder/created/list-all?up_mid=$mid&type=2&rid=$aid")
            ensureCode(json)
            val list = json.optJSONObject("data")?.optJSONArray("list")
            val id = if (list != null && list.length() > 0) list.getJSONObject(0).long("id") else 0L
            if (id == 0L) throw BiliException(-404, "未找到默认收藏夹")
            cachedFavFolder = id
        }
        val form = mapOf(
            "rid" to aid.toString(),
            "type" to "2",
            "add_media_ids" to if (on) cachedFavFolder.toString() else "",
            "del_media_ids" to if (on) "" else cachedFavFolder.toString(),
            "csrf" to csrf
        )
        val json = postForm("https://api.bilibili.com/medialist/gateway/coll/resource/deal", form)
        ensureCode(json)
        runCatching { cache.put("fav:${uidKey()}:$aid", if (on) "1" else "0") }
    }

    // ------------------------------------------------------------ 动态

    /**
     * 关注动态流：x/polymer/web-dynamic/v1/feed/all（登录态，匿名 -101）。
     * 实测 probe8/probe9：v1/feed 与 v2/feed 路径 404，v1/feed/all 匿名 -101、登录后可用。
     * 游标 offset 分页；缓存 5 分钟（离线回退 1 天），主动刷新强制回源。
     */
    suspend fun dynamicFeed(offset: String?, force: Boolean = false): DynamicPage {
        if (!isLoggedIn) throw BiliException(-101, "动态流需要登录，请到设置页扫码登录")
        val key = "dynamicfeed:${uidKey()}:${offset ?: ""}"
        val fetch: suspend () -> JSONObject = {
            val o = if (offset.isNullOrEmpty()) "" else
                "&offset=" + java.net.URLEncoder.encode(offset, "UTF-8")
            val j = getJson(
                "https://api.bilibili.com/x/polymer/web-dynamic/v1/feed/all" +
                    "?type=all$o&features=itemOpusStyle"
            )
            ensureCode(j)
            j
        }
        val json = if (force) refreshJson(key, DYNAMIC_STALE, fetch = fetch)
        else cachedJson(key, DYNAMIC_TTL, staleMs = DYNAMIC_STALE, fetch = fetch)
        val data = json.optJSONObject("data") ?: return DynamicPage(emptyList(), null, false)
        val arr = data.optJSONArray("items") ?: JSONArray()
        val out = ArrayList<DynamicItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val modules = o.optJSONObject("modules") ?: continue
            val au = modules.optJSONObject("module_author") ?: JSONObject()
            val dyn = modules.optJSONObject("module_dynamic") ?: JSONObject()
            val archive = dyn.optJSONObject("major")?.optJSONObject("archive")
            val video = if (archive != null && archive.str("bvid").isNotEmpty()) {
                DynamicVideo(
                    bvid = archive.str("bvid"),
                    aid = archive.long("aid"),
                    title = archive.str("title"),
                    pic = normalizeUrl(archive.str("pic")),
                    desc = archive.str("desc"),
                    durationText = archive.str("duration_text")
                )
            } else null
            val statObj = modules.optJSONObject("module_stat") ?: JSONObject()
            val likeObj = statObj.optJSONObject("like") ?: JSONObject()
            val type = o.str("type")
            val text = dyn.optJSONObject("desc")?.str("text") ?: ""
            // 纯转发/文字动态：正文兜底取 major 的文本或 forwarded 内容
            val finalText = text.ifEmpty {
                dyn.optJSONObject("major")?.optJSONObject("opus")?.str("summary")?.ifEmpty { "" } ?: ""
            }
            out.add(
                DynamicItem(
                    id = o.str("id_str").ifEmpty { o.str("id") },
                    type = type,
                    author = DynamicAuthor(
                        mid = au.long("mid"),
                        name = au.str("name"),
                        face = normalizeUrl(au.str("face")),
                        pubTs = au.long("pub_ts")
                    ),
                    text = finalText,
                    video = video,
                    stat = DynamicStat(
                        like = likeObj.long("count"),
                        comment = (statObj.optJSONObject("comment") ?: JSONObject()).long("count"),
                        forward = (statObj.optJSONObject("forward") ?: JSONObject()).long("count"),
                        liked = likeObj.optBoolean("is_liked", false)
                    )
                )
            )
        }
        val next = data.str("offset").ifEmpty { null }
        return DynamicPage(out, next, data.optBoolean("has_more", next != null))
    }

    /** 动态点赞 / 取消点赞：POST x/dynamic/feed/dyn/thumb（实测路径存在，匿名 -101）。 */
    suspend fun dynamicLike(dynamicId: String, on: Boolean) {
        if (!isLoggedIn) throw BiliException(-101, "账号未登录")
        val json = postForm(
            "https://api.bilibili.com/x/dynamic/feed/dyn/thumb",
            mapOf("dynamic_id" to dynamicId, "type" to if (on) "1" else "2", "csrf" to csrf)
        )
        ensureCode(json)
    }

    // ------------------------------------------------------------ 评论

    private fun parseReplyArray(data: JSONObject): List<ReplyItem> {
        val arr = data.optJSONArray("replies") ?: return emptyList()
        val items = ArrayList<ReplyItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val member = o.optJSONObject("member") ?: JSONObject()
            val content = o.optJSONObject("content") ?: JSONObject()
            items.add(
                ReplyItem(
                    rpid = o.long("rpid"),
                    uname = member.str("uname"),
                    avatar = normalizeUrl(member.str("avatar")),
                    message = content.str("message"),
                    like = o.optInt("like", 0),
                    ctime = o.long("ctime"),
                    rcount = o.optInt("rcount", 0)
                )
            )
        }
        return items
    }

    /** 楼中楼：x/v2/reply/reply（匿名可用，实测 code=0、11 条子评论）。每页缓存 3 分钟。 */
    suspend fun subReplies(aid: Long, root: Long, pn: Int = 1): ReplyPage {
        val key = "subreplies:$aid:$root:$pn"
        val json = cachedJson(key, REPLY_TTL, staleMs = REPLY_STALE) {
            val j = getJson(
                "https://api.bilibili.com/x/v2/reply/reply" +
                    "?type=1&oid=$aid&root=$root&ps=20&pn=$pn"
            )
            ensureCode(j)
            j
        }
        val data = json.optJSONObject("data") ?: return ReplyPage(emptyList(), null, true)
        val items = parseReplyArray(data)
        val next = if (items.size >= 20) (pn + 1).toString() else null
        return ReplyPage(items, next, next == null)
    }

    /**
     * 评论分页：按 aid+offset 缓存 3 分钟（回退 1 天）。
     * force=true 时强制回源并刷新缓存（发评论/回复后刷新首屏用）。
     */
    suspend fun replies(aid: Long, offset: String?, force: Boolean = false): ReplyPage {
        val pagination = JSONObject().put("offset", offset ?: "").toString()
        val key = "replies:$aid:${offset ?: ""}"
        val fetch: suspend () -> JSONObject = {
            signedGet(
                "https://api.bilibili.com/x/v2/reply/wbi/main",
                mapOf(
                    "type" to "1",
                    "oid" to aid.toString(),
                    "mode" to "3",
                    "pagination_str" to pagination,
                    "plat" to "1",
                    "web_location" to "1315875"
                )
            )
        }
        val json = if (force) refreshJson(key, staleMs = REPLY_STALE, fetch = fetch)
        else cachedJson(key, REPLY_TTL, staleMs = REPLY_STALE, fetch = fetch)
        val data = json.optJSONObject("data") ?: return ReplyPage(emptyList(), null, true)
        val items = parseReplyArray(data)
        val cursor = data.optJSONObject("cursor") ?: JSONObject()
        val nextOffset = cursor.optJSONObject("pagination_reply")?.str("next_offset")?.takeIf { it.isNotEmpty() }
        val isEnd = cursor.optBoolean("is_end", nextOffset == null)
        return ReplyPage(items, nextOffset, isEnd)
    }

    suspend fun replyLike(aid: Long, rpid: Long, on: Boolean) {
        val json = postForm(
            "https://api.bilibili.com/x/v2/reply/action",
            mapOf("type" to "1", "oid" to aid.toString(), "rpid" to rpid.toString(), "action" to if (on) "1" else "0", "csrf" to csrf)
        )
        ensureCode(json)
    }

    suspend fun replyAdd(aid: Long, message: String, root: Long = 0, parent: Long = 0) {
        val json = postForm(
            "https://api.bilibili.com/x/v2/reply/add",
            mapOf(
                "type" to "1",
                "oid" to aid.toString(),
                "message" to message,
                "root" to root.toString(),
                "parent" to parent.toString(),
                "csrf" to csrf
            )
        )
        ensureCode(json)
    }

    // ------------------------------------------------------------ 扫码登录

    suspend fun qrGenerate(): QrCodeInfo {
        val json = getJson("https://passport.bilibili.com/x/passport-login/web/qrcode/generate?source=main-fe-header&go_url=https%3A%2F%2Fwww.bilibili.com")
        ensureCode(json)
        val d = json.getJSONObject("data")
        return QrCodeInfo(url = d.str("url"), key = d.str("qrcode_key"))
    }

    /** 轮询扫码状态：data.code 0 成功 / 86101 未扫码 / 86090 已扫码未确认 / 86038 已失效。 */
    suspend fun qrPoll(key: String): QrPollResult {
        val json = getJson("https://passport.bilibili.com/x/passport-login/web/qrcode/poll?qrcode_key=$key&source=main-fe-header")
        val d = json.optJSONObject("data") ?: return QrPollResult(-1, json.str("message"))
        val code = d.optInt("code", -1)
        if (code == 0) {
            val url = d.str("url")
            if (url.isNotEmpty()) runCatching {
                withContext(Dispatchers.IO) {
                    client.newCall(Request.Builder().url(url).get().build()).execute().use { }
                }
            }
            runCatching {
                val u = url.toHttpUrl()
                for (name in listOf("SESSDATA", "bili_jct", "DedeUserID", "DedeUserID__ckMd5", "sid")) {
                    u.queryParameter(name)?.let { v -> if (jar.value(name).isNullOrEmpty()) jar.put(name, v) }
                }
            }
            lastNav = null
        }
        return QrPollResult(code, d.str("message"))
    }

    suspend fun logout() {
        val jct = jar.value("bili_jct")
        if (!jct.isNullOrEmpty()) {
            runCatching {
                postForm("https://passport.bilibili.com/login/exit/v2", mapOf("biliCSRF" to jct, "csrf" to jct))
            }
        }
        jar.clear()
        lastNav = null
        cachedFavFolder = 0L
        runCatching { cache.clear() }
    }

    // ------------------------------------------------------------ 工具

    companion object {
        const val UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        /** API 请求全局最小间隔（毫秒）：串行 + 间隔，避免短时间高频打服务器。 */
        const val MIN_GAP_MS = 320L
        private const val MAX_WAIT_MS = 15_000L

        // ---- 接口缓存 TTL（毫秒） ----
        private const val MINUTE = 60_000L
        private const val HOUR = 60 * MINUTE
        private const val DAY = 24 * HOUR
        private const val DEFAULT_STALE_MS = 7 * DAY
        const val RCMD_TTL = 10 * MINUTE
        const val RCMD_STALE = 3 * DAY
        private const val SEARCH_TTL = 30 * MINUTE
        private const val USER_VIDEO_TTL = 15 * MINUTE
        private const val VIEW_TTL = 30 * MINUTE
        private const val PLAYURL_TTL = 10 * MINUTE
        private const val DM_TTL = 7 * DAY
        private const val DM_STALE = 30 * DAY
        private const val CARD_TTL = 30 * MINUTE
        private const val STATE_TTL = 60_000L
        private const val REPLY_TTL = 3 * MINUTE
        private const val REPLY_STALE = 1 * DAY
        /** 动态流缓存：5 分钟，离线回退 1 天（登录后按 UID 隔离 key）。 */
        private const val DYNAMIC_TTL = 5 * MINUTE
        private const val DYNAMIC_STALE = 1 * DAY

        // space/wbi/arc/search 需要的 Web 指纹参数（与 probe3.py 实测组合一致）
        private const val DM_IMG_STR = "V2ViR0wgMS4wIChPcGVuR0wgRVMgMi4wIENocm9taXVtKQ"
        private const val DM_COVER_STR =
            "QU5HTEUgKE5WSURJQSwgTlZJRElBIEdlRm9yY2UgR1RYIDEwNjAgNkdCIERpcmVjdDNEMTEgdnNfNV8wIHBzXzVfMCwgRDNEMTEpR29vZ2xlIEluYy4gKE5WSURJQS)"
        private const val DM_IMG_INTER = "{\"ds\":[],\"wh\":[0,0,0],\"of\":[0,0,0]}"

        fun normalizeUrl(u: String): String = when {
            u.isEmpty() -> ""
            u.startsWith("//") -> "https:$u"
            u.startsWith("http://") -> "https://" + u.removePrefix("http://")
            else -> u
        }

        private val TAG_RE = Regex("<[^>]+>")

        fun stripTags(s: String): String = TAG_RE.replace(s, "")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'")

        fun formatCount(n: Long): String = when {
            n >= 100_000_000 -> String.format("%.1f亿", n / 100_000_000.0)
            n >= 10_000 -> String.format("%.1f万", n / 10_000.0)
            else -> n.toString()
        }

        fun formatDuration(sec: Long): String {
            val h = sec / 3600
            val m = (sec % 3600) / 60
            val s = sec % 60
            return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
        }
    }
}

private fun JSONObject.str(k: String): String {
    val v = opt(k)
    return if (v == null || v == JSONObject.NULL) "" else v.toString()
}

private fun JSONObject.long(k: String): Long {
    val v = opt(k)
    return when {
        v is Number -> v.toLong()
        v is String -> v.toLongOrNull() ?: 0L
        else -> 0L
    }
}
