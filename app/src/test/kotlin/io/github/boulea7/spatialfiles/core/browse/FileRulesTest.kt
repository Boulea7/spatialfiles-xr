package io.github.boulea7.spatialfiles.core.browse

import io.github.boulea7.spatialfiles.core.model.EntryKind
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.model.FileSort
import io.github.boulea7.spatialfiles.core.model.Page
import io.github.boulea7.spatialfiles.core.model.SortDirection
import io.github.boulea7.spatialfiles.core.model.SortField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileRulesTest {

    private fun file(
        id: String,
        name: String,
        modified: Long = 0L,
        size: Long = 0L,
        kind: EntryKind = EntryKind.FILE,
    ) = FileEntry(
        id = id,
        name = name,
        path = name,
        kind = kind,
        sizeBytes = size,
        modifiedEpochMs = modified,
    )

    private fun sampleEntries(): List<FileEntry> = listOf(
        file("f1", "报告.pdf", modified = 1000L, size = 100L),
        file("d1", "文档", modified = 500L, kind = EntryKind.DIRECTORY),
        file("f2", "Report-Final.PDF", modified = 2000L, size = 300L),
        file("f3", "照片/旅行.jpg", modified = 3000L, size = 200L),
        file("d2", "Photos", modified = 4000L, kind = EntryKind.DIRECTORY),
        file("f4", "笔记.txt", modified = 1500L, size = 10L),
    )

    @Test
    fun chineseSubstringSearchIsCaseInsensitiveAndInstant() {
        val entries = sampleEntries()
        val hit = FileFilter.filter(entries, "报告")
        assertEquals(listOf("报告.pdf"), hit.map { it.name })

        val english = FileFilter.filter(entries, "report")
        // 搜索是文件名子串匹配：中文名「报告.pdf」不含拉丁词 report，不命中。
        assertEquals(listOf("Report-Final.PDF"), english.map { it.name })

        val blank = FileFilter.filter(entries, "   ")
        assertEquals(entries.size, blank.size)

        val noMatch = FileFilter.filter(entries, "不存在的文件xyz")
        assertTrue(noMatch.isEmpty())
    }

    @Test
    fun sortAlwaysPutsDirectoriesFirstThenByName() {
        val sorted = FileSorter.sort(sampleEntries(), FileSort.DEFAULT)
        // 两个目录在前，名称小写排序：Photos < 文档（Unicode 序 ASCII 先于中文）。
        assertEquals(listOf("Photos", "文档"), sorted.take(2).map { it.name })
        val files = sorted.drop(2)
        // 名称按小写 Unicode 序：ASCII 的 Report 在前；中文按码位 报(U+62A5) < 照(U+7167) < 笔(U+7B14)。
        assertEquals(
            listOf("Report-Final.PDF", "报告.pdf", "照片/旅行.jpg", "笔记.txt"),
            files.map { it.name },
        )
    }

    @Test
    fun sortByModifiedTimeDescendingAndAscending() {
        val desc = FileSorter.sort(sampleEntries(), FileSort(SortField.MODIFIED_TIME, SortDirection.DESC))
        // 目录仍优先；目录组内按时间：Photos(4000) > 文档(500)。
        assertEquals(listOf("Photos", "文档"), desc.take(2).map { it.name })
        val filesDesc = desc.drop(2).map { it.name }
        assertEquals(listOf("照片/旅行.jpg", "Report-Final.PDF", "笔记.txt", "报告.pdf"), filesDesc)

        val asc = FileSorter.sort(sampleEntries(), FileSort(SortField.MODIFIED_TIME, SortDirection.ASC))
        val filesAsc = asc.drop(2).map { it.name }
        assertEquals(listOf("报告.pdf", "笔记.txt", "Report-Final.PDF", "照片/旅行.jpg"), filesAsc)
    }

    @Test
    fun sortBySizeDescending() {
        val sorted = FileSorter.sort(sampleEntries(), FileSort(SortField.SIZE, SortDirection.DESC))
        val files = sorted.dropWhile { it.isDirectory }
        assertEquals(listOf("Report-Final.PDF", "照片/旅行.jpg", "报告.pdf", "笔记.txt"), files.map { it.name })
    }

    @Test
    fun sortFieldCyclingUsesSensibleDefaultDirection() {
        val nameAsc = FileSort.DEFAULT
        val nameDesc = nameAsc.withField(SortField.NAME)
        assertEquals(SortDirection.DESC, nameDesc.direction)
        val timeDesc = nameDesc.withField(SortField.MODIFIED_TIME)
        assertEquals(SortField.MODIFIED_TIME, timeDesc.field)
        assertEquals(SortDirection.DESC, timeDesc.direction)
        val sizeAsc = timeDesc.withField(SortField.SIZE).withField(SortField.SIZE)
        assertEquals(SortDirection.ASC, sizeAsc.direction)
    }

    @Test
    fun queryNormalizationClampsPageSizeTo200() {
        assertEquals(200, FileQuery(pageSize = 9999).normalized().pageSize)
        assertEquals(1, FileQuery(pageSize = 0).normalized().pageSize)
        assertEquals(1, FileQuery(pageSize = -5).normalized().pageSize)
        assertEquals("关键词", FileQuery(search = "  关键词  ").normalized().search)
        assertEquals(100, FileQuery().normalized().pageSize)
    }

    @Test
    fun applyQueryCombinesFilterAndSort() {
        val result = BrowseRules.apply(
            sampleEntries(),
            FileQuery(search = ".pdf", sort = FileSort(SortField.MODIFIED_TIME, SortDirection.DESC)),
        )
        // 搜索 ".pdf" 命中两个 PDF（Report-Final.PDF 含 ".PDF"，ignoreCase）。
        assertEquals(listOf("Report-Final.PDF", "报告.pdf"), result.map { it.name })
    }

    @Test
    fun pageAccumulatorMerges2000ItemsAcrossPagesWithoutDuplicatesOrLoss() {
        val total = 2000
        val pageSize = 200
        val all = (1..total).map { i -> file("id-$i", "file_$i.txt", modified = i.toLong()) }
        val accumulator = PageAccumulator<FileEntry> { it.id }

        for (pageIndex in 0 until total / pageSize) {
            val chunk = all.drop(pageIndex * pageSize).take(pageSize)
            val page = Page(chunk, pageIndex, pageSize, hasMore = pageIndex < total / pageSize - 1)
            val added = accumulator.append(page)
            assertEquals(pageSize, added.size)
        }
        assertEquals(total, accumulator.size)
        assertEquals(total, accumulator.items.map { it.id }.toSet().size)

        // 重叠页（重复返回第一页）不产生重复。
        val overlap = Page(all.take(50), pageIndex = 0, pageSize, hasMore = true)
        assertEquals(0, accumulator.append(overlap).size)
        assertEquals(total, accumulator.size)

        accumulator.reset()
        assertEquals(0, accumulator.size)
    }

    @Test
    fun pageAccumulatorKeepsFirstOccurrenceOnDuplicateKey() {
        val acc = PageAccumulator<FileEntry> { it.id }
        val first = file("x", "old-name")
        val updated = file("x", "new-name")
        acc.append(Page(listOf(first), 0, 1, false))
        acc.append(Page(listOf(updated), 1, 1, false))
        assertEquals(1, acc.size)
        assertEquals("old-name", acc.items.first().name)
    }

    @Test
    fun directoryNavigationDrillBackAndJump() {
        val nav = DirectoryNavigation()
        assertEquals("文件", nav.current.name)
        assertFalse(nav.canBack)
        assertNull(nav.back())

        val downloads = Crumb("src-download", "下载", "Download")
        val gaze = Crumb("gazedrop", "GazeDrop", "Download/GazeDrop")
        val sub = Crumb("sub", "2026", "Download/GazeDrop/2026")

        assertTrue(nav.enter(downloads))
        assertTrue(nav.enter(gaze))
        assertTrue(nav.enter(sub))
        assertEquals(3, nav.depth)
        assertEquals(listOf("文件", "下载", "GazeDrop", "2026"), nav.breadcrumbs.map { it.name })

        // 同节点幂等。
        assertFalse(nav.enter(sub))
        assertEquals(3, nav.depth)

        assertEquals("GazeDrop", nav.back()?.name)
        assertEquals("下载", nav.back()?.name)
        assertEquals("文件", nav.back()?.name) // 第三次返回根
        assertEquals("文件", nav.current.name)
        assertNull(nav.back())

        // 重新下钻后 jumpTo 截断。
        nav.enter(downloads)
        nav.enter(gaze)
        nav.enter(sub)
        val jumped = nav.jumpTo(1)
        assertEquals("下载", jumped?.name)
        assertEquals(1, nav.depth)
        assertEquals("下载", nav.current.name)
        assertNull(nav.jumpTo(99))
        assertNull(nav.jumpTo(-1))
    }
}
