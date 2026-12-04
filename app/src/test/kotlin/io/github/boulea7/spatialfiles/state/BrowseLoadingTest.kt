package io.github.boulea7.spatialfiles.state

import io.github.boulea7.spatialfiles.core.browse.FileSource
import io.github.boulea7.spatialfiles.core.model.EntryKind
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.model.SourceAvailability
import io.github.boulea7.spatialfiles.core.model.SourceKind
import io.github.boulea7.spatialfiles.core.persistence.PersistedSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers

/**
 * Item 3 浏览取数离主线程 + 代际取消测试（Q4 ANR）：
 * - 快速连续加载时旧代际结果被丢弃，只保留最新一次 children 结果；
 * - children 抛 SecurityException → AUTHORIZATION_REQUIRED + 本地化错误文案；
 * - retryBrowse 清错误并重新加载，来源恢复 READY 与条目。
 *
 * 代际用例故意使用默认 Dispatchers.IO（旧加载阻塞在闸门上，新加载立即返回），
 * 错误 / 重试用例注入 Dispatchers.Unconfined 做同步确定性断言。
 */
class BrowseLoadingTest {

    @Test
    fun staleGenerationResultIsDroppedWhenNewerLoadCompletesFirst() {
        val source = GenerationFakeSource()
        // 不注入 Unconfined：browseDispatcher 默认 IO，第一次加载在后台线程阻塞。
        val c = FileCabinetController()
        c.attachRealSourceFactory { _, _ -> source }
        c.hydrateProductionSources(
            listOf(
                PersistedSource(
                    PersistedSource.KIND_LOCAL,
                    "local:content://gen-tree",
                    "Gen Tree",
                    "content://gen-tree",
                ),
            ),
        )

        c.selectSource("local:content://gen-tree") // gen=1：children 第 1 次调用阻塞在闸门
        assertTrue("first children call did not start", source.firstEntered.await(5, TimeUnit.SECONDS))

        // 快速再次加载（模拟快速切目录 / 刷新）：gen=2，第 2 次 children 立即返回 fresh。
        c.loadCurrent()
        awaitEntriesNamed(c, "fresh.txt")
        assertEquals(listOf("fresh.txt"), c.entries.map { it.name })

        // 放行旧加载：它返回 stale 后必须因代际过期被丢弃。
        source.releaseFirst.countDown()
        assertTrue("stale children call did not return", source.firstReturned.await(5, TimeUnit.SECONDS))
        // 给旧协程的代际守卫回填一点调度时间；守卫本身是回填前的同步检查。
        repeat(20) {
            Thread.sleep(10)
            assertEquals("stale generation result must never overwrite fresh entries",
                listOf("fresh.txt"), c.entries.map { it.name })
        }
        assertEquals(2, source.childrenCalls.get())

        c.shutdown()
    }

    @Test
    fun securityExceptionDuringBrowseSetsAuthorizationRequiredAndError() {
        val c = FileCabinetController().apply { browseDispatcher = Dispatchers.Unconfined }
        c.attachRealSourceFactory { _, _ -> ThrowingBrowseSource("local:content://sec-tree") }
        c.hydrateProductionSources(
            listOf(
                PersistedSource(
                    PersistedSource.KIND_LOCAL,
                    "local:content://sec-tree",
                    "Sec Tree",
                    "content://sec-tree",
                ),
            ),
        )

        c.selectSource("local:content://sec-tree")

        assertEquals(SourceAvailability.AUTHORIZATION_REQUIRED, c.activeSource?.availability)
        assertEquals(c.copy.errorLoadBody, c.browseError)
        assertTrue(c.entries.isEmpty())
    }

    @Test
    fun retryBrowseReloadsEntriesAndRestoresReady() {
        val source = ToggleBrowseSource("local:content://retry-browse")
        val c = FileCabinetController().apply { browseDispatcher = Dispatchers.Unconfined }
        c.attachRealSourceFactory { _, _ -> source }
        c.hydrateProductionSources(
            listOf(
                PersistedSource(
                    PersistedSource.KIND_LOCAL,
                    "local:content://retry-browse",
                    "Retry Browse Tree",
                    "content://retry-browse",
                ),
            ),
        )

        c.selectSource("local:content://retry-browse")
        assertNotNull(c.browseError)
        assertEquals(SourceAvailability.AUTHORIZATION_REQUIRED, c.activeSource?.availability)

        c.retryBrowse()

        assertNull(c.browseError)
        assertEquals(SourceAvailability.READY, c.activeSource?.availability)
        assertEquals(listOf("recovered.txt"), c.entries.map { it.name })
        assertEquals(2, source.childrenCalls.get())
    }

    private fun awaitEntriesNamed(c: FileCabinetController, name: String) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (System.nanoTime() < deadline) {
            if (c.entries.any { it.name == name }) return
            Thread.sleep(2)
        }
        throw AssertionError("entries never contained $name; last=${c.entries.map { it.name }}")
    }

    private fun fileEntry(sourceId: String, name: String): FileEntry = FileEntry(
        id = "$sourceId::$name",
        name = name,
        path = name,
        kind = EntryKind.FILE,
        sizeBytes = 128L,
        mimeHint = "text/plain",
        sourceKind = SourceKind.LOCAL_TREE,
    )

    /** 第一次 children 阻塞闸门并返回 stale；第二次起立即返回 fresh。 */
    private inner class GenerationFakeSource : FileSource {
        override val sourceId: String = "local:content://gen-tree"

        val childrenCalls = AtomicInteger(0)
        val firstEntered = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val firstReturned = CountDownLatch(1)

        private val stale = listOf(fileEntry("local:content://gen-tree", "stale.txt"))
        private val fresh = listOf(fileEntry("local:content://gen-tree", "fresh.txt"))

        override fun children(path: String): List<FileEntry> {
            val call = childrenCalls.incrementAndGet()
            if (call == 1) {
                firstEntered.countDown()
                if (!releaseFirst.await(10, TimeUnit.SECONDS)) {
                    throw IllegalStateException("generation gate timeout")
                }
                firstReturned.countDown()
                return stale
            }
            return fresh
        }

        override fun rename(entry: FileEntry, newName: String): FileEntry? = null
        override fun createFolder(parentPath: String, name: String): FileEntry =
            throw UnsupportedOperationException()
        override fun delete(entry: FileEntry): Boolean = false
        override fun copyTo(
            entry: FileEntry,
            target: FileSource,
            targetPath: String,
            newName: String,
            onProgress: (Long, Long) -> Unit,
        ): Boolean = false
    }

    private class ThrowingBrowseSource(override val sourceId: String) : FileSource {
        override fun children(path: String): List<FileEntry> =
            throw SecurityException("permission revoked")
        override fun rename(entry: FileEntry, newName: String): FileEntry? = null
        override fun createFolder(parentPath: String, name: String): FileEntry =
            throw SecurityException("permission revoked")
        override fun delete(entry: FileEntry): Boolean = false
        override fun copyTo(
            entry: FileEntry,
            target: FileSource,
            targetPath: String,
            newName: String,
            onProgress: (Long, Long) -> Unit,
        ): Boolean = false
    }

    /** 第一次浏览抛 SecurityException；重试（第二次）返回恢复条目。 */
    private class ToggleBrowseSource(override val sourceId: String) : FileSource {
        val childrenCalls = AtomicInteger(0)
        private val recovered = listOf(
            FileEntry(
                id = "$sourceId::recovered",
                name = "recovered.txt",
                path = "recovered.txt",
                kind = EntryKind.FILE,
                sizeBytes = 64L,
                mimeHint = "text/plain",
                sourceKind = SourceKind.LOCAL_TREE,
            ),
        )

        override fun children(path: String): List<FileEntry> {
            if (childrenCalls.incrementAndGet() == 1) throw SecurityException("permission revoked")
            return recovered
        }

        override fun rename(entry: FileEntry, newName: String): FileEntry? = null
        override fun createFolder(parentPath: String, name: String): FileEntry =
            throw UnsupportedOperationException()
        override fun delete(entry: FileEntry): Boolean = false
        override fun copyTo(
            entry: FileEntry,
            target: FileSource,
            targetPath: String,
            newName: String,
            onProgress: (Long, Long) -> Unit,
        ): Boolean = false
    }
}
