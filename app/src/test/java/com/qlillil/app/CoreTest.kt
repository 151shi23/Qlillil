package com.qlillil.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CoreTest {

    @Test
    fun wbiMixinAndSignMatchDocVector() {
        val img = "7cd084941338484aae1ad9425b84077c"
        val sub = "4932caff0ff746eab6f01bf08b70ac45"
        assertEquals("ea1db124af3c7062474693fa704f4ff8", BiliSign.mixinKey(img, sub))
        val q = BiliSign.wbiSign(
            mapOf("bar" to "514", "foo" to "114", "zab" to "1919810"),
            img, sub, 1702204169L
        )
        assertEquals(
            "bar=514&foo=114&wts=1702204169&zab=1919810&w_rid=8f6f2b5b3d485fe1886cec6a0be8c5d4",
            q
        )
    }

    @Test
    fun bv2avMatchesCoreSelfTest() {
        assertEquals(117800198801024L, BiliSign.bv2av("BV1XAmRz1EQy"))
    }

    @Test
    fun biliTicketHexsignMatchesHmacVector() {
        // 与 Python hmac.new(b"XgwSnGZ1p", b"ts1700000000", sha256).hexdigest() 对照
        assertEquals(
            "bb79f0d980ffbb51597aa1a3e8b55603025cc1322ac766f4c1a98852e6182514",
            BiliSign.biliTicketHexsign(1700000000L)
        )
    }

    @Test
    fun dmParserReadsRealSegment() {
        val f = File("../../bili_reverse/probe/dm_seg.bin")
        assertTrue("样本文件不存在：${f.absolutePath}", f.exists())
        val items = DmParser.parse(f.readBytes())
        assertEquals(639, items.size)
        assertTrue(items.all { it.content.isNotEmpty() })
        val first = items.first()
        assertTrue(first.progressMs >= 0)
        assertTrue(first.mode in 1..9)
        println("dm first: $first")
        println("dm colors distinct: ${items.map { it.color }.distinct().size}, modes: ${items.groupingBy { it.mode }.eachCount()}")
    }
}
