package io.github.boulea7.spatialfiles.core.time

import io.github.boulea7.spatialfiles.core.i18n.CoreI18n
import io.github.boulea7.spatialfiles.core.model.AppLocale
import io.github.boulea7.spatialfiles.core.model.FileEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 按天分组桶（文件列表「今天 / 昨天 / 更早」分组与 GazeDrop 接收时间展示）。 */
enum class DayBucket { TODAY, YESTERDAY, EARLIER }

data class DayGroup(
    val bucket: DayBucket,
    val label: String,
    val day: LocalDate,
    val entries: List<FileEntry>,
)

/**
 * 跨天分组纯规则。「今天/昨天」按注入时区的本地日历日判定（测试用固定 UTC
 * 与固定 nowMs 覆盖午夜边界）；更早的组用本地化日期模式作为标签。
 */
object DayGrouper {

    fun bucketOf(epochMs: Long, nowMs: Long, zone: ZoneId): DayBucket {
        val day = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return when (day) {
            today -> DayBucket.TODAY
            today.minusDays(1) -> DayBucket.YESTERDAY
            else -> DayBucket.EARLIER
        }
    }

    fun dayLabel(
        epochMs: Long,
        nowMs: Long,
        zone: ZoneId,
        locale: AppLocale = AppLocale.ZH_CN,
    ): String {
        val copy = CoreI18n.forLocale(locale)
        return when (bucketOf(epochMs, nowMs, zone)) {
            DayBucket.TODAY -> copy.dayToday
            DayBucket.YESTERDAY -> copy.dayYesterday
            DayBucket.EARLIER -> formatDate(epochMs, zone, locale, copy.datePattern)
        }
    }

    fun formatDate(
        epochMs: Long,
        zone: ZoneId,
        locale: AppLocale,
        pattern: String? = null,
    ): String {
        val resolvedPattern = pattern ?: CoreI18n.forLocale(locale).datePattern
        val javaLocale = if (locale == AppLocale.ZH_CN) Locale.SIMPLIFIED_CHINESE else Locale.ENGLISH
        val formatter = DateTimeFormatter.ofPattern(resolvedPattern, javaLocale)
        return Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate().format(formatter)
    }

    /**
     * 把条目按修改时间（或 [timeSelector] 指定的时间字段）分到三个桶，
     * 桶顺序固定 TODAY → YESTERDAY → EARLIER；桶内按时间倒序。
     * 空桶不返回。
     */
    fun groupByDay(
        entries: List<FileEntry>,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: AppLocale = AppLocale.ZH_CN,
        timeSelector: (FileEntry) -> Long = { it.modifiedEpochMs },
    ): List<DayGroup> {
        val copy = CoreI18n.forLocale(locale)
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val buckets = linkedMapOf<DayBucket, MutableList<FileEntry>>(
            DayBucket.TODAY to mutableListOf(),
            DayBucket.YESTERDAY to mutableListOf(),
            DayBucket.EARLIER to mutableListOf(),
        )
        val dayOf = HashMap<FileEntry, LocalDate>()

        for (entry in entries) {
            val epoch = timeSelector(entry)
            val day = Instant.ofEpochMilli(epoch).atZone(zone).toLocalDate()
            dayOf[entry] = day
            val bucket = when (day) {
                today -> DayBucket.TODAY
                today.minusDays(1) -> DayBucket.YESTERDAY
                else -> DayBucket.EARLIER
            }
            buckets.getValue(bucket) += entry
        }

        return DayBucket.entries.mapNotNull { bucket ->
            val list = buckets[bucket].orEmpty()
            if (list.isEmpty()) return@mapNotNull null
            val sorted = list.sortedByDescending { timeSelector(it) }
            val label = when (bucket) {
                DayBucket.TODAY -> copy.dayToday
                DayBucket.YESTERDAY -> copy.dayYesterday
                DayBucket.EARLIER -> {
                    // 更早桶可能跨多个日期：标签取桶内最新日期。
                    val latestDay = sorted.maxOf { dayOf.getValue(it) }
                    latestDay.format(
                        DateTimeFormatter.ofPattern(
                            copy.datePattern,
                            if (locale == AppLocale.ZH_CN) Locale.SIMPLIFIED_CHINESE else Locale.ENGLISH,
                        ),
                    )
                }
            }
            DayGroup(bucket = bucket, label = label, day = today, entries = sorted)
        }
    }
}
