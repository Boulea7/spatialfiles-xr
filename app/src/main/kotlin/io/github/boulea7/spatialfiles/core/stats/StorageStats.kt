package io.github.boulea7.spatialfiles.core.stats

import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.preview.PreviewKind
import io.github.boulea7.spatialfiles.core.preview.TypeRouter
import java.util.Locale

/** 某一分类的条目数与字节数。 */
data class StorageBucket(val count: Int, val bytes: Long)

/**
 * 源容量/文件数统计（SPEC F1.3：授权后源导航显示容量/文件数；§7 统计）。
 * 按 [PreviewKind] 与扩展名两个维度聚合，并列最大的若干文件。
 */
data class StorageSummary(
    val totalEntries: Int,
    val fileCount: Int,
    val directoryCount: Int,
    val totalBytes: Long,
    val byKind: Map<PreviewKind, StorageBucket>,
    val byExtension: Map<String, StorageBucket>,
    val largestFiles: List<FileEntry>,
) {
    fun bytesOfKind(kind: PreviewKind): Long = byKind[kind]?.bytes ?: 0L
    fun countOfKind(kind: PreviewKind): Int = byKind[kind]?.count ?: 0
}

object StorageAnalyzer {

    fun summarize(entries: List<FileEntry>, topLargest: Int = 5): StorageSummary {
        val files = entries.filter { !it.isDirectory }
        val directoryCount = entries.count { it.isDirectory }
        val totalBytes = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }

        val byKind = LinkedHashMap<PreviewKind, StorageBucket>()
        val byExtension = LinkedHashMap<String, StorageBucket>()

        for (file in files) {
            val kind = TypeRouter.route(file.name, file.mimeHint)
            byKind.merge(kind, StorageBucket(1, file.sizeBytes.coerceAtLeast(0L))) { a, b ->
                StorageBucket(a.count + b.count, a.bytes + b.bytes)
            }
            val ext = io.github.boulea7.spatialfiles.core.path.PathUtils.extensionOf(file.name)
                .ifEmpty { "(no-extension)" }
            byExtension.merge(ext, StorageBucket(1, file.sizeBytes.coerceAtLeast(0L))) { a, b ->
                StorageBucket(a.count + b.count, a.bytes + b.bytes)
            }
        }

        val largest = files
            .sortedWith(compareByDescending<FileEntry> { it.sizeBytes }.thenBy { it.id })
            .take(topLargest.coerceAtLeast(0))

        return StorageSummary(
            totalEntries = entries.size,
            fileCount = files.size,
            directoryCount = directoryCount,
            totalBytes = totalBytes,
            byKind = byKind,
            byExtension = byExtension,
            largestFiles = largest,
        )
    }
}

/** 人类可读字节数（B/KB/MB/GB/TB/PB，1024 进制，保留一位小数）。 */
object ByteFormat {
    private val UNITS = arrayOf("B", "KB", "MB", "GB", "TB", "PB")

    fun humanize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        var value = bytes.toDouble()
        var unitIndex = 0
        while (value >= 1024.0 && unitIndex < UNITS.lastIndex) {
            value /= 1024.0
            unitIndex++
        }
        return if (unitIndex == 0) {
            "$bytes ${UNITS[0]}"
        } else {
            val number = String.format(Locale.US, "%.1f", value)
            "$number ${UNITS[unitIndex]}"
        }
    }
}
