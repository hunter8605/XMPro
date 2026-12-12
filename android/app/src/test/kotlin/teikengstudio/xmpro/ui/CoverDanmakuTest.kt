package teikengstudio.xmpro.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import teikengstudio.xmpro.model.Comment

class CoverDanmakuTest {

    @Test
    fun `formatDanmakuText collapses whitespace and truncates long lines`() {
        assertEquals("", formatDanmakuText("   \n\t  "))
        assertEquals("这一段 讲得真好", formatDanmakuText("  这一段\n\n  讲得真好  "))
        val longText = "一二三四五六七八九十一二三四五六七八九十"
        val trimmed = formatDanmakuText(longText, maxChars = 10)
        assertEquals(10, trimmed.length)
        assertTrue(trimmed.endsWith("…"))
    }

    @Test
    fun `buildDanmakuEntries filters blanks deduplicates and marks hot comments`() {
        val list = listOf(
            Comment(id = "1", content = "   "),
            Comment(id = "2", content = "播音太绝了", likes = 5),
            Comment(id = "3", content = "播音太绝了\n", likes = 99),
            Comment(id = "4", content = "前面高能预警", likes = 32),
        )
        val entries = buildDanmakuEntries(list)
        assertEquals(2, entries.size)
        assertEquals("播音太绝了", entries[0].text)
        assertFalse(entries[0].highlighted)
        assertEquals("前面高能预警", entries[1].text)
        assertTrue(entries[1].highlighted)
    }

    @Test
    fun `DanmakuEngine spaces items across lanes without same-lane overlap and wraps around`() {
        val engine = DanmakuEngine(
            laneCount = 3,
            containerWidthPx = 600f,
            minGapPx = 40f,
            baseSpeedPxPerSec = 120f,
        )
        val entries = listOf(
            DanmakuEntry("1", "第一条评论"),
            DanmakuEntry("2", "第二条评论"),
            DanmakuEntry("3", "第三条评论"),
            DanmakuEntry("4", "第四条评论"),
        )
        engine.reset(entries)

        val seenIds = mutableSetOf<String>()
        var totalSpawns = 0
        var lastMaxUid = 0L
        // Simulate 16 seconds at 60fps.
        repeat(16 * 60) {
            engine.step(1f / 60f) { 180f }
            for (item in engine.active) {
                seenIds.add(item.entry.id)
                if (item.uid > lastMaxUid) {
                    lastMaxUid = item.uid
                    totalSpawns++
                }
            }
            // Verify no two active items on the same lane ever overlap.
            val byLane = engine.active.groupBy { it.lane }
            for ((_, laneItems) in byLane) {
                val sorted = laneItems.sortedBy { it.xPx }
                for (i in 0 until sorted.size - 1) {
                    val left = sorted[i]
                    val right = sorted[i + 1]
                    assertTrue(
                        left.xPx + left.widthPx <= right.xPx,
                        "Overlap on lane ${left.lane}: left end=${left.xPx + left.widthPx}, right start=${right.xPx}",
                    )
                }
            }
        }
        assertEquals(setOf("1", "2", "3", "4"), seenIds)
        assertTrue(totalSpawns > entries.size, "Expected danmaku to wrap around and continue spawning")
    }
}
