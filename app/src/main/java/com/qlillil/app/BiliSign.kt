package com.qlillil.app

import java.math.BigInteger
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * B 站 Web 协议签名算法（移植自 bili_reverse/android_core/BiliCore.java，已通过 23 项自检）。
 * 仅包含轻量版用到的部分：WBI、bvid→aid、encodeURIComponent、md5。
 */
object BiliSign {

    private val MIXIN_KEY_ENC_TAB = intArrayOf(
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35, 27, 43, 5, 49,
        33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13, 37, 48, 7, 16, 24, 55, 40,
        61, 26, 17, 0, 1, 60, 51, 30, 4, 22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11,
        36, 20, 34, 44, 52
    )

    private const val HEX = "0123456789abcdef"

    private fun hex(data: ByteArray): String {
        val out = CharArray(data.size * 2)
        for (i in data.indices) {
            val v = data[i].toInt() and 0xff
            out[i * 2] = HEX[v ushr 4]
            out[i * 2 + 1] = HEX[v and 0x0f]
        }
        return String(out)
    }

    fun md5Hex(s: String): String =
        hex(MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8)))

    /** bili_ticket 签名：hex(HMAC_SHA256(key="XgwSnGZ1p", msg="ts"+ts))，见主文档 §2.5。 */
    fun biliTicketHexsign(ts: Long): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec("XgwSnGZ1p".toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return hex(mac.doFinal("ts$ts".toByteArray(Charsets.UTF_8)))
    }

    /** 等价于 JS encodeURIComponent：仅保留 A-Z a-z 0-9 - _ . ! ~ * ' ( )，空格编码为 %20。 */
    fun encodeURIComponent(s: String): String {
        val sb = StringBuilder()
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xff
            val ch = c.toChar()
            if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '-' || ch == '_' || ch == '.' ||
                ch == '!' || ch == '~' || ch == '*' || ch == '\'' || ch == '(' || ch == ')'
            ) {
                sb.append(ch)
            } else {
                sb.append('%')
                    .append(HEX[c ushr 4].uppercaseChar())
                    .append(HEX[c and 0x0f].uppercaseChar())
            }
        }
        return sb.toString()
    }

    /** raw = img_key + sub_key，按 MIXIN_KEY_ENC_TAB 取前 32 位。 */
    fun mixinKey(imgKey: String, subKey: String): String {
        val raw = imgKey + subKey
        require(raw.length >= 64) { "wbi key too short" }
        val sb = StringBuilder(32)
        for (i in 0 until 32) sb.append(raw[MIXIN_KEY_ENC_TAB[i]])
        return sb.toString()
    }

    /** 从 img_url / sub_url 截取文件名（去目录与扩展名）。 */
    fun keyFromUrl(url: String): String {
        val name = url.substring(url.lastIndexOf('/') + 1)
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(0, dot) else name
    }

    private fun filterValue(v: String): String {
        val sb = StringBuilder(v.length)
        for (c in v) {
            if (c != '!' && c != '\'' && c != '(' && c != ')' && c != '*') sb.append(c)
        }
        return sb.toString()
    }

    /**
     * 生成带 w_rid 与 wts 的完整 query（key 升序，RFC3986 编码，值过滤 !'()*）。
     * 返回值可直接拼在 "?" 之后。
     */
    fun wbiSign(params: Map<String, String>, imgKey: String, subKey: String, wtsSeconds: Long): String {
        val mixin = mixinKey(imgKey, subKey)
        val sorted = sortedMapOf<String, String>()
        for ((k, v) in params) {
            if (k == "w_rid" || k == "wts") continue
            sorted[k] = filterValue(v)
        }
        sorted["wts"] = wtsSeconds.toString()
        val q = StringBuilder()
        for ((k, v) in sorted) {
            if (q.isNotEmpty()) q.append('&')
            q.append(encodeURIComponent(k)).append('=').append(encodeURIComponent(v))
        }
        val wRid = md5Hex(q.toString() + mixin)
        return "$q&w_rid=$wRid"
    }

    // ---------------------------------------------------------------- bvid → aid

    private val XOR_CODE = BigInteger.valueOf(23442827791579L)
    private val MASK_CODE = BigInteger.valueOf(2251799813685247L)
    private val BASE58 = BigInteger.valueOf(58)
    private const val BVID_TABLE = "FcwAPNKTMug3GV5Lj7EJnHpWsx4tb8haYeviqBz6rkCy12mUSDQX9RdoZf"

    fun bv2av(bvid: String): Long {
        require(bvid.length == 12 && bvid.startsWith("BV1")) { "bad bvid: $bvid" }
        val a = bvid.toCharArray()
        swap(a, 3, 9)
        swap(a, 4, 7)
        var tmp = BigInteger.ZERO
        for (i in 3 until a.size) {
            val v = BVID_TABLE.indexOf(a[i])
            require(v >= 0) { "bad bvid char: ${a[i]}" }
            tmp = tmp.multiply(BASE58).add(BigInteger.valueOf(v.toLong()))
        }
        return tmp.and(MASK_CODE).xor(XOR_CODE).toLong()
    }

    private fun swap(a: CharArray, i: Int, j: Int) {
        val t = a[i]; a[i] = a[j]; a[j] = t
    }
}
