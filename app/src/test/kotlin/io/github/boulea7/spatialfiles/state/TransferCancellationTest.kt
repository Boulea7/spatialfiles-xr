package io.github.boulea7.spatialfiles.state

import io.github.boulea7.spatialfiles.core.browse.FileSource
import io.github.boulea7.spatialfiles.core.model.EntryKind
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.model.SourceConfig
import io.github.boulea7.spatialfiles.core.model.SourceKind
import io.github.boulea7.spatialfiles.core.model.TransferState
import io.github.boulea7.spatialfiles.core.persistence.PersistedSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers

/**
 * Item 2 传输取消协作化测试（交互 Q6 数据安全）：
 * - 移动任务在分块复制的闸门处被取消：协程经进度回调 ensureActive 中止、
 *   队列 CANCELLED、已写入的副本保留、源文件不被删除；
 * - 失败任务经 retryTransfer 用同一 CopyMoveOp 重新执行，第二次成功至 COMPLETED。
 *
 * 全部用真实控制器 + 真实 IO 协程 + 可控假 FileSource（闩锁闸门），
 * 轮询 / 闩锁带超时，避免睡眠竞态。
 */
class TransferCancellationTest {

    @Test
    fun cancelDuringChunkedMoveStopsCoroutineKeepsCopyAndNeverDeletesSource() {
        val source = ChunkedCancelSource("local:content://cancel-tree")
        val c = FileCabinetController().apply { browseDispatcher = Dispatchers.Unconfined }
        c.attachRealSourceFactory { _, _ -> source }
        c.hydrateProductionSources(
            listOf(
                PersistedSource(
                    PersistedSource.KIND_LOCAL,
                    "local:content://cancel-tree",
                    "Cancel Tree",
                    "content://cancel-tree",
                ),
            ),
        )
        c.selectSource("local:content://cancel-tree")

        val task = c.confirmCopyMove(
            entry = source.entry,
            move = true, // 移动语义：取消后绝不能删源
            targetSourceId = SourceConfig.GazeDrop.id,
            targetPath = "",
            policy = FileCabinetController.NamePolicy.RENAME,
        )

        // 复制协程进入 copyTo 并完成前两块、模拟副本字节落盘后阻塞在闸门。
        assertTrue("copyTo did not start", source.copyEntered.await(5, TimeUnit.SECONDS))
        assertTrue("copy work did not reach the blocking gate", source.copyWorkDone.await(5, TimeUnit.SECONDS))
        assertEquals(TransferState.RUNNING, c.transfers.first { it.id == task.id }.state)

        // 用户取消：队列先置 CANCELLED，随后 Job 被 cancel。
        c.cancelTransfer(task.id)
        assertEquals(TransferState.CANCELLED, c.transfers.first { it.id == task.id }.state)

        // 放行闸门：下一个进度回调的 ensureActive 必须抛 CancellationException 中止复制流。
        source.releaseAfterCancel.countDown()
        assertTrue("copyTo did not exit after cancellation", source.copyExited.await(5, TimeUnit.SECONDS))

        // 执行 Job 终止并从 transferJobs 移除（invokeOnCompletion 清理）。
        val jobDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (System.nanoTime() < jobDeadline && c.transferJobs[task.id] != null) {
            Thread.sleep(2)
        }
        assertEquals("transfer job must be removed after cancellation", null, c.transferJobs[task.id])

        // 数据安全断言：副本已写入（copyRecorded），源未删，队列保持 CANCELLED
        // （取消守卫 / CancellationException 路径都没有把它覆盖成 COMPLETED）。
        assertTrue("copied bytes should remain at target", source.copyRecorded.get())
        assertEquals("move cancellation must not delete the source", 0, source.deleteCalls.get())
        assertEquals(TransferState.CANCELLED, c.transfers.first { it.id == task.id }.state)

        c.shutdown()
    }

    @Test
    fun failedCopyRetryReusesOpAndRunsToCompleted() {
        val source = FlakyCopySource("local:content://retry-tree")
        val c = FileCabinetController().apply { browseDispatcher = Dispatchers.Unconfined }
        c.attachRealSourceFactory { _, _ -> source }
        c.hydrateProductionSources(
            listOf(
                PersistedSource(
                    PersistedSource.KIND_LOCAL,
                    "local:content://retry-tree",
                    "Retry Tree",
                    "content://retry-tree",
                ),
            ),
        )
        c.selectSource("local:content://retry-tree")

        val task = c.confirmCopyMove(
            entry = source.entry,
            move = false,
            targetSourceId = SourceConfig.GazeDrop.id,
            targetPath = "",
            policy = FileCabinetController.NamePolicy.RENAME,
        )

        awaitState(c, task.id, TransferState.FAILED)
        assertEquals(1, source.attempts.get())

        // 重试：队列 FAILED → QUEUED，控制器用同一 CopyMoveOp 重新执行 copyTo。
        c.retryTransfer(task.id)
        awaitState(c, task.id, TransferState.COMPLETED)

        assertEquals("retry must re-run the same op", 2, source.attempts.get())
        assertEquals(1, source.successfulCopies.get())
        assertEquals(TransferState.COMPLETED, c.transfers.first { it.id == task.id }.state)

        c.shutdown()
    }

    private fun awaitState(c: FileCabinetController, id: String, expected: TransferState) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (System.nanoTime() < deadline) {
            val state = c.transfers.firstOrNull { it.id == id }?.state
            if (state == expected) return
            Thread.sleep(2)
        }
        throw AssertionError(
            "transfer $id did not reach $expected; last=${c.transfers.firstOrNull { it.id == id }}",
        )
    }

    /**
     * 分块复制假来源：前两块进度正常回报，随后在闸门上阻塞；测试取消并放行后，
     * 下一次进度回调进入控制器的 ensureActive 协作取消探针。记录副本已写入与删除调用。
     */
    private class ChunkedCancelSource(override val sourceId: String) : FileSource {
        val entry: FileEntry = FileEntry(
            id = "$sourceId::big-move",
            name = "big-move.bin",
            path = "big-move.bin",
            kind = EntryKind.FILE,
            sizeBytes = 4L * 64 * 1024,
            mimeHint = "application/octet-stream",
            sourceKind = SourceKind.LOCAL_TREE,
        )

        val copyEntered = CountDownLatch(1)
        val copyWorkDone = CountDownLatch(1)
        val releaseAfterCancel = CountDownLatch(1)
        val copyExited = CountDownLatch(1)
        val copyRecorded = AtomicBoolean(false)
        val deleteCalls = AtomicInteger(0)

        override fun children(path: String): List<FileEntry> = listOf(entry)

        override fun rename(entry: FileEntry, newName: String): FileEntry? = null

        override fun createFolder(parentPath: String, name: String): FileEntry =
            throw UnsupportedOperationException("cancel source is read-only")

        override fun delete(entry: FileEntry): Boolean {
            deleteCalls.incrementAndGet()
            return true
        }

        override fun copyTo(
            entry: FileEntry,
            target: FileSource,
            targetPath: String,
            newName: String,
            onProgress: (Long, Long) -> Unit,
        ): Boolean {
            copyEntered.countDown()
            val total = entry.sizeBytes.coerceAtLeast(1L)
            val chunk = total / 4
            try {
                onProgress(chunk, total)
                onProgress(chunk * 2, total)
                // 模拟字节流已写到目标（真实 SAF 下目标文件已存在），随后在块间闸门等待。
                copyRecorded.set(true)
                copyWorkDone.countDown()
                if (!releaseAfterCancel.await(10, TimeUnit.SECONDS)) {
                    throw IllegalStateException("cancel gate release timeout")
                }
                // 放行后第一块进度即触发控制器 ensureActive → CancellationException。
                onProgress(chunk * 3, total)
                onProgress(total, total)
                return true
            } finally {
                copyExited.countDown()
            }
        }
    }

    /** 第一次复制返回 false（控制器映射 FAILED），第二次成功；用于 op 重试断言。 */
    private class FlakyCopySource(override val sourceId: String) : FileSource {
        val entry: FileEntry = FileEntry(
            id = "$sourceId::retry-file",
            name = "retry-file.bin",
            path = "retry-file.bin",
            kind = EntryKind.FILE,
            sizeBytes = 128L,
            mimeHint = "application/octet-stream",
            sourceKind = SourceKind.LOCAL_TREE,
        )

        val attempts = AtomicInteger(0)
        val successfulCopies = AtomicInteger(0)

        override fun children(path: String): List<FileEntry> = listOf(entry)

        override fun rename(entry: FileEntry, newName: String): FileEntry? = null

        override fun createFolder(parentPath: String, name: String): FileEntry =
            throw UnsupportedOperationException("retry source is read-only")

        override fun delete(entry: FileEntry): Boolean = false

        override fun copyTo(
            entry: FileEntry,
            target: FileSource,
            targetPath: String,
            newName: String,
            onProgress: (Long, Long) -> Unit,
        ): Boolean {
            val attempt = attempts.incrementAndGet()
            onProgress(entry.sizeBytes, entry.sizeBytes.coerceAtLeast(1L))
            if (attempt == 1) return false
            successfulCopies.incrementAndGet()
            return true
        }
    }
}
