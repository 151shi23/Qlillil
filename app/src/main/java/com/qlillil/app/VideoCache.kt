package com.qlillil.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/** 缓存任务：status 0 排队 / 1 缓存中 / 3 失败（失败项保留 message 供重试提示）。 */
data class CacheTask(
    val bvid: String,
    val title: String,
    val progress: Float,
    val status: Int,
    val message: String = ""
)

/** 一条已缓存视频：元数据 + 本地 MP4 + 弹幕。 */
data class CachedVideo(
    val detail: VideoDetail,
    val file: File,
    val qn: Int,
    val qualityLabel: String,
    val dms: List<DmItem>,
    val savedAt: Long,
    val sizeBytes: Long
)

/**
 * 视频离线缓存（v0.6.0）：
 *  - 目录 `filesDir/qlillil_videos/<bvid>/{video.mp4, meta.json, dms.json}`；
 *  - 单线程串行队列（Dispatchers.IO.limitedParallelism(1)），下载客户端并发 1/1，一次只缓存一个视频；
 *  - 先写 `video.mp4.part`，全部下载完再原子重命名为 `video.mp4`，中断/失败不留半成品；
 *  - 仅 Wi-Fi 缓存（默认开）、自动预缓存（默认关，Wi-Fi 下缓存首页前 3 个 480P）；
 *  - 总容量上限 2GB，超限拒绝新任务并提示清理；
 *  - `version` / `tasks` 为 Compose 状态，界面读取即可自动刷新进度与「已缓存」标记。
 */
class VideoCache private constructor(context: Context) {

    private val app = context.applicationContext
    private val root = File(app.filesDir, "qlillil_videos")
    private val prefs = app.getSharedPreferences("qlillil_session", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val lock = Any()
    private val jobs = HashMap<String, Job>()
    private val cachedIds = HashSet<String>()

    @Volatile private var lastBytes: Long = 0L

    private val dlClient = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply {
            maxRequests = 1
            maxRequestsPerHost = 1
        })
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** 缓存版本号：完成 / 删除 / 清空时 +1，Compose 读取后自动重组。 */
    var version by mutableIntStateOf(0)
        private set

    /** 进行中 / 失败的任务（bvid → 任务），进度变化自动触发重组。 */
    val tasks = mutableStateMapOf<String, CacheTask>()

    init {
        root.mkdirs()
        scope.launch {
            refreshIds()
            lastBytes = computeBytes()
        }
    }

    // ------------------------------------------------------------ 设置项

    fun wifiOnly(): Boolean = prefs.getBoolean("cache_wifi_only", true)

    fun setWifiOnly(on: Boolean) {
        prefs.edit().putBoolean("cache_wifi_only", on).apply()
    }

    fun autoCache(): Boolean = prefs.getBoolean("cache_auto", false)

    fun setAutoCache(on: Boolean) {
        prefs.edit().putBoolean("cache_auto", on).apply()
    }

    fun isWifi(): Boolean {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    // ------------------------------------------------------------ 状态查询

    fun isCached(bvid: String): Boolean = synchronized(lock) { bvid in cachedIds }

    fun taskOf(bvid: String): CacheTask? = tasks[bvid]

    fun count(): Int = synchronized(lock) { cachedIds.size }

    suspend fun totalBytes(): Long = withContext(Dispatchers.IO) { computeBytes() }

    private fun computeBytes(): Long {
        var sum = 0L
        root.listFiles()?.forEach { d ->
            if (d.isDirectory) d.listFiles()?.forEach { f -> if (f.isFile) sum += f.length() }
        }
        return sum
    }

    private fun refreshIds() {
        val ids = HashSet<String>()
        root.listFiles()?.forEach { d ->
            if (d.isDirectory && File(d, "video.mp4").let { it.exists() && it.length() > 0 } && File(d, "meta.json").exists()) {
                ids.add(d.name)
            }
        }
        synchronized(lock) {
            cachedIds.clear()
            cachedIds.addAll(ids)
        }
    }

    // ------------------------------------------------------------ 入队 / 取消 / 删除

    /**
     * 加入缓存队列。返回 null 表示已开始；否则返回给用户看的原因（正在缓存 / 已缓存 / 非 Wi-Fi / 空间满）。
     */
    fun enqueue(api: BiliApi, bvid: String, qn: Int, titleHint: String, label: String = ""): String? {
        val cur = tasks[bvid]
        if (cur != null && (cur.status == 0 || cur.status == 1)) return "正在缓存中"
        if (isCached(bvid)) return "已缓存，可离线观看"
        if (wifiOnly() && !isWifi()) return "已开启仅 Wi-Fi 缓存，请连接 Wi-Fi 后再试"
        if (lastBytes > MAX_BYTES) return "缓存空间已满（上限 2GB），请先清理"
        tasks[bvid] = CacheTask(bvid, titleHint, 0f, 0)
        jobs[bvid] = scope.launch { runTask(api, bvid, qn, titleHint, label) }
        return null
    }

    fun cancel(bvid: String) {
        jobs[bvid]?.cancel()
        jobs.remove(bvid)
        val cur = tasks[bvid]
        if (cur != null && (cur.status == 0 || cur.status == 1)) tasks.remove(bvid)
    }

    fun delete(bvid: String) {
        cancel(bvid)
        tasks.remove(bvid)
        val dir = File(root, bvid)
        dir.listFiles()?.forEach { it.delete() }
        dir.delete()
        synchronized(lock) { cachedIds.remove(bvid) }
        scope.launch { lastBytes = computeBytes() }
        version++
    }

    fun clearAll() {
        synchronized(jobs) {
            jobs.values.forEach { it.cancel() }
            jobs.clear()
        }
        tasks.clear()
        root.listFiles()?.forEach { d ->
            if (d.isDirectory) {
                d.listFiles()?.forEach { it.delete() }
                d.delete()
            }
        }
        synchronized(lock) { cachedIds.clear() }
        lastBytes = 0L
        version++
    }

    // ------------------------------------------------------------ 任务执行

    private suspend fun runTask(api: BiliApi, bvid: String, qn: Int, titleHint: String, label: String) {
        val dir = File(root, bvid)
        val part = File(dir, "video.mp4.part")
        try {
            tasks[bvid] = CacheTask(bvid, titleHint, 0.02f, 1, "获取视频信息")
            val detail = api.view(bvid)
            val cid = detail.cid
            val title = detail.title.ifEmpty { titleHint }
            val pi = api.playurl(bvid, cid, qn)
            val urls = (if (pi.urls.isNotEmpty()) pi.urls else listOf(pi.url)).filter { it.startsWith("http") }
            if (urls.isEmpty()) throw BiliException(-404, "没有可下载的视频流")
            val dms = runCatching { api.danmaku(cid, detail.aid, detail.duration) }.getOrDefault(emptyList())
            val qualityLabel = label.ifEmpty {
                pi.accept.firstOrNull { it.first == pi.quality }?.second?.substringBefore(" ") ?: "${pi.quality}P"
            }
            dir.mkdirs()
            tasks[bvid] = CacheTask(bvid, title, 0.05f, 1, "下载视频")
            downloadSegments(urls, part) { frac ->
                tasks[bvid] = CacheTask(bvid, title, (0.05f + frac * 0.93f).coerceIn(0f, 0.99f), 1, "下载视频")
            }
            val video = File(dir, "video.mp4")
            if (video.exists()) video.delete()
            if (!part.renameTo(video)) {
                part.copyTo(video, overwrite = true)
                part.delete()
            }
            tasks[bvid] = CacheTask(bvid, title, 0.99f, 1, "写入缓存信息")
            writeMeta(dir, detail, cid, qn, qualityLabel, dms, video.length())
            tasks.remove(bvid)
            synchronized(lock) { cachedIds.add(bvid) }
            lastBytes += video.length()
            version++
        } catch (e: CancellationException) {
            runCatching { part.delete() }
            tasks.remove(bvid)
            throw e
        } catch (e: Exception) {
            runCatching { part.delete() }
            tasks[bvid] = CacheTask(bvid, titleHint, 0f, 3, e.message ?: "缓存失败")
        } finally {
            synchronized(jobs) { jobs.remove(bvid) }
        }
    }

    private fun downloadSegments(urls: List<String>, part: File, onProgress: (Float) -> Unit) {
        val n = urls.size
        if (part.exists()) part.delete()
        FileOutputStream(part, false).use { out ->
            for ((i, url) in urls.withIndex()) {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", BiliApi.UA)
                    .header("Referer", "https://www.bilibili.com/")
                    .build()
                dlClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw BiliException(-resp.code, "视频下载失败（HTTP ${resp.code}）")
                    val body = resp.body ?: throw BiliException(-1, "视频下载失败")
                    val total = body.contentLength()
                    var read = 0L
                    var lastNotify = 0L
                    body.byteStream().use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val r = input.read(buf)
                            if (r < 0) break
                            out.write(buf, 0, r)
                            read += r
                            val now = System.currentTimeMillis()
                            if (now - lastNotify >= 250) {
                                lastNotify = now
                                val frac = if (total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else 0f
                                onProgress((i + frac) / n)
                            }
                        }
                    }
                    onProgress((i + 1f) / n)
                }
            }
            out.flush()
        }
    }

    private fun writeMeta(
        dir: File,
        detail: VideoDetail,
        cid: Long,
        qn: Int,
        label: String,
        dms: List<DmItem>,
        sizeBytes: Long
    ) {
        val pages = JSONArray()
        for (p in detail.pages) {
            pages.put(
                JSONObject()
                    .put("cid", p.cid)
                    .put("page", p.page)
                    .put("part", p.part)
                    .put("duration", p.duration)
            )
        }
        val meta = JSONObject()
            .put("bvid", detail.bvid)
            .put("aid", detail.aid)
            .put("cid", cid)
            .put("title", detail.title)
            .put("ownerName", detail.ownerName)
            .put("ownerMid", detail.ownerMid)
            .put("ownerFace", detail.ownerFace)
            .put("duration", detail.duration)
            .put("view", detail.view)
            .put("danmaku", detail.danmaku)
            .put("reply", detail.reply)
            .put("like", detail.like)
            .put("coin", detail.coin)
            .put("favorite", detail.favorite)
            .put("share", detail.share)
            .put("qn", qn)
            .put("quality", label)
            .put("savedAt", System.currentTimeMillis())
            .put("sizeBytes", sizeBytes)
            .put("pages", pages)
        File(dir, "meta.json").writeText(meta.toString())
        val arr = JSONArray()
        for (d in dms) {
            arr.put(
                JSONObject()
                    .put("id", d.id)
                    .put("p", d.progressMs)
                    .put("m", d.mode)
                    .put("c", d.color)
                    .put("t", d.content)
                    .put("w", d.weight)
            )
        }
        File(dir, "dms.json").writeText(arr.toString())
    }

    // ------------------------------------------------------------ 读取（离线播放用）

    suspend fun load(bvid: String): CachedVideo? = withContext(Dispatchers.IO) {
        val dir = File(root, bvid)
        val video = File(dir, "video.mp4")
        val metaF = File(dir, "meta.json")
        if (!video.exists() || video.length() <= 0 || !metaF.exists()) return@withContext null
        runCatching {
            val m = JSONObject(metaF.readText())
            val pages = ArrayList<VideoPage>()
            val pa = m.optJSONArray("pages")
            if (pa != null) {
                for (i in 0 until pa.length()) {
                    val o = pa.optJSONObject(i) ?: continue
                    pages.add(
                        VideoPage(
                            cid = o.optLong("cid"),
                            page = o.optInt("page", i + 1),
                            part = o.optString("part"),
                            duration = o.optLong("duration")
                        )
                    )
                }
            }
            val detail = VideoDetail(
                bvid = m.optString("bvid", bvid),
                aid = m.optLong("aid"),
                cid = m.optLong("cid"),
                title = m.optString("title"),
                desc = "",
                ownerName = m.optString("ownerName"),
                ownerMid = m.optLong("ownerMid"),
                view = m.optLong("view"),
                danmaku = m.optLong("danmaku"),
                reply = m.optLong("reply"),
                like = m.optLong("like"),
                coin = m.optLong("coin"),
                favorite = m.optLong("favorite"),
                share = m.optLong("share"),
                duration = m.optLong("duration"),
                pages = pages,
                ownerFace = m.optString("ownerFace")
            )
            val dms = ArrayList<DmItem>()
            val df = File(dir, "dms.json")
            if (df.exists()) {
                val arr = JSONArray(df.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    dms.add(
                        DmItem(
                            id = o.optLong("id"),
                            progressMs = o.optLong("p"),
                            mode = o.optInt("m"),
                            color = o.optInt("c"),
                            content = o.optString("t"),
                            weight = o.optInt("w")
                        )
                    )
                }
            }
            CachedVideo(
                detail = detail,
                file = video,
                qn = m.optInt("qn", 80),
                qualityLabel = m.optString("quality"),
                dms = dms,
                savedAt = m.optLong("savedAt"),
                sizeBytes = m.optLong("sizeBytes", video.length())
            )
        }.getOrNull()
    }

    companion object {
        /** 视频缓存总容量上限：2GB。 */
        private const val MAX_BYTES = 2L * 1024 * 1024 * 1024

        @Volatile private var inst: VideoCache? = null

        fun get(context: Context): VideoCache =
            inst ?: synchronized(this) {
                inst ?: VideoCache(context).also { inst = it }
            }

        fun formatSize(bytes: Long): String = when {
            bytes >= 1024L * 1024 * 1024 -> String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024))
            bytes >= 1024L * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024))
            bytes >= 1024L -> String.format("%.0f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
