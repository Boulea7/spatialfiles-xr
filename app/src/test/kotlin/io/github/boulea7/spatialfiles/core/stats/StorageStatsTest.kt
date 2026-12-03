package io.github.boulea7.spatialfiles.core.stats

import io.github.boulea7.spatialfiles.core.model.EntryKind
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.preview.PreviewKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageStatsTest {

    private fun entry(name: String, size: Long, kind: EntryKind = EntryKind.FILE, mime: String? = null) =
        FileEntry(id = name, name = name, path = name, kind = kind, sizeBytes = size, mimeHint = mime)

    @Test
    fun summarizesCountsBytesAndKindBuckets() {
        val entries = listOf(
            entry("a.jpg", 1_000),
            entry("b.PNG", 2_000),
            entry("c.pdf", 5_000),
            entry("d.zip", 10_000),
            entry("notes.txt", 100),
            entry("movie.mp4", 100_000),
            entry("文件夹", 0, EntryKind.DIRECTORY),
            entry("sub", 0, EntryKind.DIRECTORY),
        )
        val summary = StorageAnalyzer.summarize(entries)

        assertEquals(8, summary.totalEntries)
        assertEquals(6, summary.fileCount)
        assertEquals(2, summary.directoryCount)
        assertEquals(118_100L, summary.totalBytes)

        assertEquals(2, summary.countOfKind(PreviewKind.IMAGE))
        assertEquals(3_000L, summary.bytesOfKind(PreviewKind.IMAGE))
        assertEquals(1, summary.countOfKind(PreviewKind.PDF))
        assertEquals(5_000L, summary.bytesOfKind(PreviewKind.PDF))
        assertEquals(1, summary.countOfKind(PreviewKind.ZIP))
        assertEquals(1, summary.countOfKind(PreviewKind.TEXT))
        assertEquals(1, summary.countOfKind(PreviewKind.VIDEO))

        // 扩展名维度（小写归一）。
        assertEquals(2, summary.byExtension["jpg"]!!.count + summary.byExtension["png"]!!.count)
        assertEquals(2_000L, summary.byExtension["png"]!!.bytes)
        assertEquals(1, summary.byExtension["mp4"]!!.count)

        // 最大文件 Top N。
        assertEquals(listOf("movie.mp4", "d.zip", "c.pdf"), summary.largestFiles.map { it.name }.take(3))
    }

    @Test
    fun emptyDirectorySummaryIsZero() {
        val summary = StorageAnalyzer.summarize(emptyList())
        assertEquals(0, summary.totalEntries)
        assertEquals(0L, summary.totalBytes)
        assertTrue(summary.byKind.isEmpty())
        assertTrue(summary.largestFiles.isEmpty())
    }

    @Test
    fun negativeOrUnknownSizesAreCoerced() {
        val summary = StorageAnalyzer.summarize(listOf(entry("x.bin", -50)))
        assertEquals(0L, summary.totalBytes)
    }

    @Test
    fun humanizeByteBoundaries() {
        assertEquals("0 B", ByteFormat.humanize(0L))
        assertEquals("0 B", ByteFormat.humanize(-10L))
        assertEquals("512 B", ByteFormat.humanize(512L))
        assertEquals("1023 B", ByteFormat.humanize(1023L))
        assertEquals("1.0 KB", ByteFormat.humanize(1024L))
        assertEquals("1.5 KB", ByteFormat.humanize(1536L))
        assertEquals("1.0 MB", ByteFormat.humanize(1L shl 20))
        assertEquals("2.5 MB", ByteFormat.humanize(2L * (1L shl 20) + (1L shl 19)))
        assertEquals("1.0 GB", ByteFormat.humanize(1L shl 30))
        assertEquals("100.0 GB", ByteFormat.humanize(100L shl 30))
        assertEquals("1.0 TB", ByteFormat.humanize(1L shl 40))
    }
}
