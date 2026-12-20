package com.qlillil.app

import android.content.Context
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONObject
import java.util.Collections

/**
 * 持久化 CookieJar：只保存 *.bilibili.com 的 Cookie，写入应用私有 SharedPreferences。
 * 轻量版取舍：不引入 security-crypto，依赖应用沙箱隔离；正式版应改用 Android Keystore 加密存储。
 */
class PersistentCookieJar(context: Context) : CookieJar {

    private val prefs = context.getSharedPreferences("qlillil_cookies", Context.MODE_PRIVATE)
    private val cookies: MutableMap<String, Cookie> = Collections.synchronizedMap(LinkedHashMap())

    init {
        load()
    }

    private fun keyOf(c: Cookie): String = "${c.domain}|${c.path}|${c.name}"

    private fun isBili(host: String): Boolean = host == "bilibili.com" || host.endsWith(".bilibili.com")

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!isBili(url.host)) return
        var changed = false
        for (c in cookies) {
            if (c.domain.removePrefix(".").let { it == "bilibili.com" || it.endsWith(".bilibili.com") }) {
                this.cookies[keyOf(c)] = c
                changed = true
            }
        }
        if (changed) persist()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!isBili(url.host)) return emptyList()
        val now = System.currentTimeMillis()
        val snapshot = synchronized(cookies) { cookies.values.toList() }
        return snapshot.filter { it.matches(url) && (it.expiresAt == Long.MAX_VALUE || it.expiresAt > now) }
    }

    fun value(name: String): String? {
        val now = System.currentTimeMillis()
        return synchronized(cookies) {
            cookies.values.firstOrNull { it.name == name && (it.expiresAt == Long.MAX_VALUE || it.expiresAt > now) }?.value
        }
    }

    /** 手动写入 Cookie（例如从扫码成功后的跳转 URL 参数兜底提取）。 */
    fun put(name: String, value: String, domain: String = ".bilibili.com", path: String = "/", expiresAt: Long = Long.MAX_VALUE) {
        val c = Cookie.Builder()
            .name(name)
            .value(value)
            .domain(domain.removePrefix("."))
            .path(path)
            .expiresAt(if (expiresAt == Long.MAX_VALUE) 253402300799000L else expiresAt)
            .build()
        cookies[keyOf(c)] = c
        persist()
    }

    fun clear() {
        cookies.clear()
        prefs.edit().remove("cookies").apply()
    }

    private fun persist() {
        val arr = JSONArray()
        synchronized(cookies) {
            for (c in cookies.values) {
                arr.put(
                    JSONObject()
                        .put("name", c.name)
                        .put("value", c.value)
                        .put("domain", c.domain)
                        .put("path", c.path)
                        .put("expiresAt", c.expiresAt)
                        .put("secure", c.secure)
                        .put("httpOnly", c.httpOnly)
                )
            }
        }
        prefs.edit().putString("cookies", arr.toString()).apply()
    }

    private fun load() {
        val raw = prefs.getString("cookies", null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val expiresAt = o.optLong("expiresAt", 253402300799000L)
                if (expiresAt != Long.MAX_VALUE && expiresAt < System.currentTimeMillis()) continue
                val b = Cookie.Builder()
                    .name(o.getString("name"))
                    .value(o.getString("value"))
                    .domain(o.getString("domain").removePrefix("."))
                    .path(o.getString("path"))
                    .expiresAt(expiresAt)
                if (o.optBoolean("secure", true)) b.secure()
                if (o.optBoolean("httpOnly", false)) b.httpOnly()
                val c = b.build()
                cookies[keyOf(c)] = c
            }
        }
    }
}
