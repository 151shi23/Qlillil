package com.qlillil.app

import android.content.Context
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 一条接口缓存：原文 + 写入时间（毫秒）。 */
class CacheEntry(val text: String, val savedAt: Long)

/**
 * 接口响应缓存（v0.5.0）：
 *  - 磁盘：`cacheDir/qlillil_api/<md5(key)>`，文件首行是 savedAt，其后是原文；
 *  - 内存：LruCache 96 条热数据，避免重复读盘；
 *  - 容量：总大小上限 40MB，超限按最后访问时间（文件 mtime）LRU 淘汰到 28MB 以下；
 *  - 读取时刷新文件 mtime，用于 LRU 排序；
 *  - 所有磁盘操作在 Dispatchers.IO 上执行，失败静默降级（缓存不可用不影响主流程）。
 */
class ApiCache(context: Context) {

    private val dir: File = File(context.applicationContext.cacheDir, "qlillil_api").apply { mkdirs() }
    private val mem = LruCache<String, CacheEntry>(96)
    private val lock = Any()

    private fun fileOf(key: String): File = File(dir, BiliSign.md5Hex(key))

    suspend fun get(key: String): CacheEntry? = withContext(Dispatchers.IO) {
        mem.get(key)?.let { return@withContext it }
        synchronized(lock) {
            val f = fileOf(key)
            if (!f.exists()) return@withContext null
            runCatching {
                val raw = f.readText()
                val nl = raw.indexOf('\n')
                if (nl <= 0) return@runCatching null
                val savedAt = raw.substring(0, nl).toLongOrNull() ?: return@runCatching null
                val entry = CacheEntry(raw.substring(nl + 1), savedAt)
                f.setLastModified(System.currentTimeMillis())
                mem.put(key, entry)
                entry
            }.getOrNull()
        }
    }

    suspend fun put(key: String, text: String) = withContext(Dispatchers.IO) {
        val entry = CacheEntry(text, System.currentTimeMillis())
        mem.put(key, entry)
        synchronized(lock) {
            runCatching {
                fileOf(key).writeText("${entry.savedAt}\n$text")
                trimLocked()
            }
        }
    }

    suspend fun remove(key: String) = withContext(Dispatchers.IO) {
        mem.remove(key)
        synchronized(lock) { runCatching { fileOf(key).delete() } }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        mem.evictAll()
        synchronized(lock) {
            runCatching { dir.listFiles()?.forEach { it.delete() } }
        }
    }

    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) {
        synchronized(lock) { dir.listFiles()?.sumOf { it.length() } ?: 0L }
    }

    private fun trimLocked() {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_BYTES) return
        val sorted = files.sortedBy { it.lastModified() }
        for (f in sorted) {
            if (total <= TARGET_BYTES) break
            val len = f.length()
            if (f.delete()) total -= len
        }
    }

    companion object {
        private const val MAX_BYTES = 40L * 1024 * 1024
        private const val TARGET_BYTES = 28L * 1024 * 1024
    }
}
