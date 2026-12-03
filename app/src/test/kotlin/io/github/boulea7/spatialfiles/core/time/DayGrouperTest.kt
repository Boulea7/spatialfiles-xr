package io.github.boulea7.spatialfiles.core.time

import io.github.boulea7.spatialfiles.core.model.AppLocale
import io.github.boulea7.spatialfiles.core.model.EntryKind
import io.github.boulea7.spatialfiles.core.model.FileEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * 跨天边界测试：固定 UTC 时区与固定 now，覆盖午夜前后、昨天、更早分组，
 * 以及中英日期标签。
 */
class DayGrouperTest {

    private val utc: ZoneId = ZoneId.of("UTC")

    // 2026-12-04T00:30:00Z = 1796344200000? 用 LocalDate 显式构造避免手算。
    private val nowMs: Long = java.time.LocalDateTime.of(2026, 12, 4, 0, 30)
        .toInstant(java.time.ZoneOffset.UTC).toEpochMilli()

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        java.time.LocalDateTime.of(2026, 12, day, hour, minute)
            .toInstant(java.time.ZoneOffset.UTC).toEpochMilli()

    private fun entry(id: String, modified: Long) = FileEntry(
        id = id,
        name = id,
        path = id,
        kind = EntryKind.FILE,
        modifiedEpochMs = modified,
    )

    @Test
    fun bucketClassificationAcrossMidnight() {
        // now = 12-04 00:30 UTC。
        assertEquals(DayBucket.TODAY, DayGrouper.bucketOf(at(4, 0, 0), nowMs, utc))
        assertEquals(DayBucket.TODAY, DayGrouper.bucketOf(at(4, 0, 29), nowMs, utc))
        // 午夜前 1 小时属于昨天（跨天关键边界）。
        assertEquals(DayBucket.YESTERDAY, DayGrouper.bucketOf(at(3, 23, 30), nowMs, utc))
        assertEquals(DayBucket.YESTERDAY, DayGrouper.bucketOf(at(3, 0, 0), nowMs, utc))
        assertEquals(DayBucket.EARLIER, DayGrouper.bucketOf(at(2, 23, 59), nowMs, utc))
        assertEquals(DayBucket.EARLIER, DayGrouper.bucketOf(at(1, 12, 0), nowMs, utc))
    }

    @Test
    fun dayLabelsChineseAndEnglish() {
        assertEquals("今天", DayGrouper.dayLabel(at(4, 10), nowMs, utc, AppLocale.ZH_CN))
        assertEquals("昨天", DayGrouper.dayLabel(at(3, 10), nowMs, utc, AppLocale.ZH_CN))
        val earlierZh = DayGrouper.dayLabel(at(1, 10), nowMs, utc, AppLocale.ZH_CN)
        assertTrue("earlier zh label: $earlierZh", earlierZh.contains("2026年12月1日"))

        assertEquals("Today", DayGrouper.dayLabel(at(4, 10), nowMs, utc, AppLocale.EN))
        assertEquals("Yesterday", DayGrouper.dayLabel(at(3, 10), nowMs, utc, AppLocale.EN))
        val earlierEn = DayGrouper.dayLabel(at(1, 10), nowMs, utc, AppLocale.EN)
        assertTrue("earlier en label: $earlierEn", earlierEn.contains("Dec 1, 2026"))
    }

    @Test
    fun groupByDayProducesOrderedBucketsWithTimeDesc() {
        val entries = listOf(
            entry("old-12-01", at(1, 9)),
            entry("yesterday-night", at(3, 23)),
            entry("today-early", at(4, 0, 5)),
            entry("today-late", at(4, 0, 20)),
            entry("yesterday-morning", at(3, 8)),
            entry("old-12-02", at(2, 15)),
        )
        val groups = DayGrouper.groupByDay(entries, nowMs, utc, AppLocale.ZH_CN)

        assertEquals(listOf(DayBucket.TODAY, DayBucket.YESTERDAY, DayBucket.EARLIER), groups.map { it.bucket })
        val today = groups[0]
        assertEquals("今天", today.label)
        // 桶内按修改时间倒序。
        assertEquals(listOf("today-late", "today-early"), today.entries.map { it.id })

        val yesterday = groups[1]
        assertEquals("昨天", yesterday.label)
        assertEquals(listOf("yesterday-night", "yesterday-morning"), yesterday.entries.map { it.id })

        val earlier = groups[2]
        // 更早桶标签取桶内最新日期 12-02。
        assertTrue(earlier.label.contains("2026年12月2日"))
        assertEquals(listOf("old-12-02", "old-12-01"), earlier.entries.map { it.id })
    }

    @Test
    fun emptyInputProducesNoGroups() {
        assertTrue(DayGrouper.groupByDay(emptyList(), nowMs, utc).isEmpty())
    }

    @Test
    fun receivedTimeSelectorSupportsGazeDropTimestamps() {
        // GazeDrop 收件箱可用 receivedAtEpochMs 分组而非修改时间。
        val gaze = FileEntry(
            id = "g1", name = "投来的照片.jpg", path = "Download/GazeDrop/投来的照片.jpg",
            kind = EntryKind.FILE, modifiedEpochMs = at(1, 0), receivedAtEpochMs = at(4, 0, 10),
        )
        val groups = DayGrouper.groupByDay(
            listOf(gaze), nowMs, utc, AppLocale.ZH_CN,
            timeSelector = { it.receivedAtEpochMs ?: it.modifiedEpochMs },
        )
        assertEquals(DayBucket.TODAY, groups.single().bucket)
    }
}
