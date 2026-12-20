package com.qlillil.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 轻量图片加载：OkHttp（独立客户端，不带 Cookie，避免把凭证发给 CDN）+ 内存 LruCache + 磁盘 Cache。
 * 对服务器友好：Dispatcher 限制总并发 4 / 单主机 2；磁盘缓存 32MB，重复封面不再回源。
 */
object ImageLoader {

    @Volatile private var httpCache: Cache? = null

    @Volatile private var client: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply { maxRequests = 4; maxRequestsPerHost = 2 })
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    /** 在 Application/Activity 启动时调用一次，启用磁盘缓存与并发限制。 */
    fun init(context: Context) {
        if (httpCache != null) return
        runCatching {
            val dir = File(context.applicationContext.cacheDir, "qlillil_img")
            val cache = Cache(dir, 32L * 1024 * 1024)
            httpCache = cache
            client = OkHttpClient.Builder()
                .dispatcher(Dispatcher().apply { maxRequests = 4; maxRequestsPerHost = 2 })
                .cache(cache)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
        }
    }

    private val memCache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    /** 清除图片缓存（内存 + 磁盘），设置页调用。 */
    fun clear() {
        memCache.evictAll()
        runCatching { httpCache?.evictAll() }
    }

    suspend fun load(rawUrl: String): Bitmap? = withContext(Dispatchers.IO) {
        val url = BiliApi.normalizeUrl(rawUrl)
        if (url.isEmpty()) return@withContext null
        memCache.get(url)?.let { return@withContext it }
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", BiliApi.UA)
                .header("Referer", "https://www.bilibili.com/")
                .build()
            val bytes = client.newCall(req).execute().use { it.body?.bytes() } ?: return@runCatching null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 1080 || bounds.outHeight / sample > 1080) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (bmp != null) memCache.put(url, bmp)
            bmp
        }.getOrNull()
    }
}
