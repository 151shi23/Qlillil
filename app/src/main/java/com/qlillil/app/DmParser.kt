package com.qlillil.app

/**
 * 极简 protobuf wire 解析器，仅用于弹幕段 x/v2/dm/web/seg.so（DmSegMobileReply）。
 * 字段定义来自 bili_reverse/raw/mirror/grpc_api/bilibili/community/service/dm/v1/dm.proto：
 *   DmSegMobileReply: repeated DanmakuElem elems = 1
 *   DanmakuElem: 1 id(int64), 2 progress(int32 ms), 3 mode(int32), 4 fontsize, 5 color(uint32),
 *                6 midHash, 7 content(string), 8 ctime, 9 weight, 10 action, 11 pool, 12 idStr,
 *                13 attr, 22 animation, 24 colorful
 * 未定义的字段按 wire type 跳过，不臆造。
 */
object DmParser {

    fun parse(data: ByteArray): List<DmItem> {
        val out = ArrayList<DmItem>()
        var pos = 0
        while (pos < data.size) {
            val (tag, p1) = readVarint(data, pos) ?: break
            pos = p1
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            if (field == 1 && wire == 2) {
                val (len, p2) = readVarint(data, pos) ?: break
                val end = p2 + len.toInt()
                if (end > data.size) break
                parseElem(data, p2, end)?.let { out.add(it) }
                pos = end
            } else {
                pos = skip(data, pos, wire) ?: break
            }
        }
        return out
    }

    private fun parseElem(data: ByteArray, start: Int, end: Int): DmItem? {
        var pos = start
        var id = 0L
        var progress = 0L
        var mode = 1
        var color = 0xFFFFFF
        var content = ""
        var weight = 0
        while (pos < end) {
            val (tag, p1) = readVarint(data, pos) ?: break
            pos = p1
            val field = (tag ushr 3).toInt()
            val wire = (tag and 7L).toInt()
            when {
                wire == 0 -> {
                    val (v, p2) = readVarint(data, pos) ?: break
                    pos = p2
                    when (field) {
                        1 -> id = v
                        2 -> progress = v
                        3 -> mode = v.toInt()
                        5 -> color = v.toInt()
                        9 -> weight = v.toInt()
                    }
                }
                wire == 2 -> {
                    val (len, p2) = readVarint(data, pos) ?: break
                    val e = p2 + len.toInt()
                    if (e > end) break
                    if (field == 7) content = String(data, p2, len.toInt(), Charsets.UTF_8)
                    pos = e
                }
                else -> pos = skip(data, pos, wire) ?: break
            }
        }
        if (content.isEmpty()) return null
        return DmItem(id = id, progressMs = progress, mode = mode, color = color, content = content, weight = weight)
    }

    /** 返回 (value, nextPos)；数据不足返回 null。 */
    private fun readVarint(data: ByteArray, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var pos = start
        while (pos < data.size && shift < 64) {
            val b = data[pos++].toInt() and 0xff
            result = result or ((b and 0x7f).toLong() shl shift)
            if (b and 0x80 == 0) return result to pos
            shift += 7
        }
        return null
    }

    private fun skip(data: ByteArray, start: Int, wire: Int): Int? {
        return when (wire) {
            0 -> readVarint(data, start)?.second
            1 -> if (start + 8 <= data.size) start + 8 else null
            2 -> {
                val (len, p) = readVarint(data, start) ?: return null
                val e = p + len.toInt()
                if (e <= data.size) e else null
            }
            5 -> if (start + 4 <= data.size) start + 4 else null
            else -> null
        }
    }
}
