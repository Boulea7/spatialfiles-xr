package io.github.boulea7.spatialfiles.core.transfer

import io.github.boulea7.spatialfiles.core.model.TransferDirection
import io.github.boulea7.spatialfiles.core.model.TransferErrorCode
import io.github.boulea7.spatialfiles.core.model.TransferState
import io.github.boulea7.spatialfiles.core.model.TransferTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferQueueTest {

    private fun task(
        id: String,
        serialGroup: String? = null,
        total: Long = 1_000L,
        createdAt: Long = 1_000L,
        direction: TransferDirection = TransferDirection.DOWNLOAD,
    ) = TransferTask(
        id = id,
        direction = direction,
        sourceRef = "source/$id",
        targetRef = "target/$id",
        bytesTotal = total,
        serialGroup = serialGroup,
        createdAtEpochMs = createdAt,
    )

    private fun assertConcurrencyInvariants(queue: TransferQueue) {
        val running = queue.running()
        assertTrue("global running <= 2, was ${running.size}", running.size <= 2)
        running.mapNotNull { it.serialGroup }
            .groupingBy { it }
            .eachCount()
            .forEach { (group, count) ->
                assertTrue("serial group $group must have <=1 running, was $count", count <= 1)
            }
    }

    @Test
    fun stateMachineAllowsOnlySpecifiedTransitions() {
        assertTrue(TransferStateMachine.canTransition(TransferState.QUEUED, TransferState.RUNNING))
        assertTrue(TransferStateMachine.canTransition(TransferState.QUEUED, TransferState.CANCELLED))
        assertTrue(TransferStateMachine.canTransition(TransferState.RUNNING, TransferState.COMPLETED))
        assertTrue(TransferStateMachine.canTransition(TransferState.RUNNING, TransferState.FAILED))
        assertTrue(TransferStateMachine.canTransition(TransferState.RUNNING, TransferState.CANCELLED))
        assertTrue(TransferStateMachine.canTransition(TransferState.FAILED, TransferState.QUEUED))
        assertTrue(TransferStateMachine.canTransition(TransferState.CANCELLED, TransferState.QUEUED))

        assertFalse(TransferStateMachine.canTransition(TransferState.COMPLETED, TransferState.RUNNING))
        assertFalse(TransferStateMachine.canTransition(TransferState.COMPLETED, TransferState.QUEUED))
        assertFalse(TransferStateMachine.canTransition(TransferState.QUEUED, TransferState.COMPLETED))
        assertFalse(TransferStateMachine.canTransition(TransferState.FAILED, TransferState.RUNNING))
        assertFalse(TransferStateMachine.canTransition(TransferState.CANCELLED, TransferState.RUNNING))

        var threw = false
        try {
            TransferStateMachine.requireTransition(TransferState.COMPLETED, TransferState.RUNNING)
        } catch (e: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun globalConcurrencyCapTwoAndPerSmbServerSerial() {
        val queue = TransferQueue(maxConcurrent = 2)
        // t1–t3 同一 SMB 服务器（串行）；t4 另一台 SMB；t5 本地复制（无串行组）。
        queue.enqueue(task("t1", serialGroup = "smb:server-a"))
        queue.enqueue(task("t2", serialGroup = "smb:server-a"))
        queue.enqueue(task("t3", serialGroup = "smb:server-a"))
        queue.enqueue(task("t4", serialGroup = "smb:server-b"))
        queue.enqueue(task("t5", serialGroup = null, direction = TransferDirection.COPY))

        val firstWave = queue.claimAvailable(nowMs = 1_000L)
        assertEquals(setOf("t1", "t4"), firstWave.map { it.id }.toSet())
        assertConcurrencyInvariants(queue)
        assertEquals(2, queue.runningCount())
        // 全局已满，再领取为空。
        assertNull(queue.claimNext(nowMs = 1_001L))

        // t1 完成后，同组 t2 才能启动（t3 仍被 t2 阻塞）。
        queue.complete("t1", nowMs = 2_000L)
        val claimedAfterT1 = queue.claimNext(nowMs = 2_000L)
        assertEquals("t2", claimedAfterT1?.id)
        assertConcurrencyInvariants(queue)
        assertEquals(setOf("t2", "t4"), queue.running().map { it.id }.toSet())

        // t4 完成后，全局有空位：t3 被 smb:a 的 t2 阻塞，本地 t5 启动。
        queue.complete("t4", nowMs = 3_000L)
        val claimedAfterT4 = queue.claimNext(nowMs = 3_000L)
        assertEquals("t5", claimedAfterT4?.id)
        assertConcurrencyInvariants(queue)
        assertEquals(setOf("t2", "t5"), queue.running().map { it.id }.toSet())

        // t2 完成后 t3 启动；t5 仍在跑，全局不超过 2。
        queue.complete("t2", nowMs = 4_000L)
        val claimedAfterT2 = queue.claimNext(nowMs = 4_000L)
        assertEquals("t3", claimedAfterT2?.id)
        assertConcurrencyInvariants(queue)
        assertEquals(setOf("t3", "t5"), queue.running().map { it.id }.toSet())

        queue.complete("t5", nowMs = 5_000L)
        queue.complete("t3", nowMs = 6_000L)
        assertEquals(0, queue.runningCount())
        assertEquals(5, queue.snapshot().count { it.state == TransferState.COMPLETED })
    }

    @Test
    fun progressComputesFractionAndSpeed() {
        val queue = TransferQueue()
        queue.enqueue(task("big", total = 100_000_000L)) // 100 MB
        val started = queue.claimNext(nowMs = 0L)!!
        assertEquals(TransferState.RUNNING, started.state)
        assertNotNull(started.startedAtEpochMs)

        val p1 = queue.recordProgress("big", bytesDone = 10_000_000L, nowMs = 1_000L)!!
        assertEquals(10_000_000L, p1.speedBps) // 首样本瞬时速度 10 MB/s
        assertEquals(0.1f, p1.progressFraction, 1e-6f)

        val p2 = queue.recordProgress("big", bytesDone = 20_000_000L, nowMs = 2_000L)!!
        assertEquals(10_000_000L, p2.speedBps) // 稳态 EMA 保持 10 MB/s
        assertEquals(0.2f, p2.progressFraction, 1e-6f)

        // 越界进度被钳到 total。
        val p3 = queue.recordProgress("big", bytesDone = 150_000_000L, nowMs = 3_000L)!!
        assertEquals(100_000_000L, p3.bytesDone)

        val done = queue.complete("big", nowMs = 4_000L)!!
        assertEquals(TransferState.COMPLETED, done.state)
        assertEquals(100_000_000L, done.bytesDone)
        assertEquals(0L, done.speedBps)
        assertNotNull(done.finishedAtEpochMs)
        assertTrue(done.isTerminal)
    }

    @Test
    fun speedMeterIntervalAndEma() {
        assertEquals(1_000_000L, TransferSpeedMeter.intervalSpeedBps(5_000_000L, 5_000L))
        assertEquals(0L, TransferSpeedMeter.intervalSpeedBps(100L, 0L))

        val meter = TransferSpeedMeter()
        meter.start(0L, 0L)
        assertEquals(8_000_000L, meter.sample(8_000_000L, 1_000L))
        // 第二样本 2 MB/s：EMA = (8M*3 + 2M)/4 = 6.5M（整数除法 6_500_000）。
        assertEquals(6_500_000L, meter.sample(10_000_000L, 2_000L))
        // 时间不倒退时保持上一值。
        assertEquals(6_500_000L, meter.sample(12_000_000L, 1_500L))
    }

    @Test
    fun cancelRunningThenRetryRestartsFromZeroAndCompletes() {
        // 这是 MVP 的「恢复」语义：不做断点续传，取消后整文件重传。
        val queue = TransferQueue()
        queue.enqueue(task("move", total = 1_000L))
        queue.claimNext(nowMs = 0L)
        queue.recordProgress("move", bytesDone = 400L, nowMs = 100L)

        val cancelled = queue.cancel("move", nowMs = 200L)!!
        assertEquals(TransferState.CANCELLED, cancelled.state)
        assertEquals(TransferErrorCode.CANCELLED, cancelled.errorCode)
        assertNotNull(cancelled.finishedAtEpochMs)

        // 取消后的进度更新被忽略。
        val stale = queue.recordProgress("move", bytesDone = 900L, nowMs = 300L)!!
        assertEquals(TransferState.CANCELLED, stale.state)
        assertEquals(400L, stale.bytesDone)

        val retried = queue.retry("move", nowMs = 400L)!!
        assertEquals(TransferState.QUEUED, retried.state)
        assertEquals(0L, retried.bytesDone)
        assertEquals(0L, retried.speedBps)
        assertEquals(TransferErrorCode.NONE, retried.errorCode)
        assertNull(retried.startedAtEpochMs)
        assertNull(retried.finishedAtEpochMs)

        queue.claimNext(nowMs = 500L)
        queue.recordProgress("move", bytesDone = 1_000L, nowMs = 600L)
        val completed = queue.complete("move", nowMs = 600L)!!
        assertEquals(TransferState.COMPLETED, completed.state)
        assertEquals(1_000L, completed.bytesDone)
    }

    @Test
    fun failedTaskCanRetryAfterError() {
        val queue = TransferQueue()
        queue.enqueue(task("dl", total = 100L))
        queue.claimNext(nowMs = 0L)
        val failed = queue.fail("dl", TransferErrorCode.DISK_FULL, nowMs = 100L)!!
        assertEquals(TransferState.FAILED, failed.state)
        assertEquals(TransferErrorCode.DISK_FULL, failed.errorCode)

        // 终态失败不能直接被 claim（只认 QUEUED）。
        assertNull(queue.claimNext(nowMs = 150L))

        queue.retry("dl", nowMs = 200L)
        val restarted = queue.claimNext(nowMs = 200L)!!
        assertEquals("dl", restarted.id)
        assertEquals(TransferState.RUNNING, restarted.state)
        queue.complete("dl", nowMs = 300L)
        assertEquals(TransferState.COMPLETED, queue.get("dl")!!.state)
    }

    @Test
    fun queuedTaskCanBeCancelledAndRetried() {
        val queue = TransferQueue(maxConcurrent = 1)
        queue.enqueue(task("a", serialGroup = "g"))
        queue.enqueue(task("b", serialGroup = "g"))
        queue.claimNext(nowMs = 0L) // a 运行，b 排队（同组串行 + 全局 1）

        val cancelledB = queue.cancel("b", nowMs = 10L)!!
        assertEquals(TransferState.CANCELLED, cancelledB.state)

        // 已取消的 b 不参与调度。
        assertNull(queue.claimNext(nowMs = 20L))

        queue.retry("b", nowMs = 30L)
        // a 仍在运行且同组，b 即使回到 QUEUED 也不能启动。
        assertNull(queue.claimNext(nowMs = 40L))
        queue.complete("a", nowMs = 50L)
        val bStarted = queue.claimNext(nowMs = 50L)!!
        assertEquals("b", bStarted.id)
    }

    @Test
    fun retryAndCancelOnTerminalOrUnknownAreSafeNoOps() {
        val queue = TransferQueue()
        queue.enqueue(task("done"))
        queue.claimNext(nowMs = 0L)
        queue.complete("done", nowMs = 1L)

        // COMPLETED 上 retry/cancel 幂等返回原态。
        assertEquals(TransferState.COMPLETED, queue.retry("done", nowMs = 2L)!!.state)
        assertEquals(TransferState.COMPLETED, queue.cancel("done", nowMs = 2L)!!.state)
        // 未知 id 返回 null。
        assertNull(queue.get("missing"))
        assertNull(queue.cancel("missing", nowMs = 1L))
        assertNull(queue.recordProgress("missing", 1L, 1L))
    }

    @Test
    fun terminalHistoryIsBoundedAndOldestTerminalTasksAreEvicted() {
        // 浸泡审计修复：tasks/meters 两个 map 不得随 30 分钟会话无限增长。
        val queue = TransferQueue(maxConcurrent = 2, maxTerminalHistory = 5)
        repeat(10) { i ->
            val id = "hist-$i"
            queue.enqueue(task(id, createdAt = 1_000L + i))
            queue.claimNext(nowMs = 2_000L + i)
            queue.complete(id, nowMs = 3_000L + i)
        }

        val snapshot = queue.snapshot()
        assertEquals(5, snapshot.size)
        // 保留最近 5 条终态（hist-5..hist-9），最旧 5 条已淘汰。
        assertEquals(
            (5..9).map { "hist-$it" },
            snapshot.map { it.id },
        )
        assertNull(queue.get("hist-0"))
        assertNull(queue.get("hist-4"))
        assertNotNull(queue.get("hist-5"))
        assertNotNull(queue.get("hist-9"))
        assertEquals(0, queue.runningCount())
    }

    @Test
    fun activeTasksAreNeverEvictedWhenTerminalHistoryOverCap() {
        val queue = TransferQueue(maxConcurrent = 2, maxTerminalHistory = 3)
        // 6 条已完成：终态历史被裁剪到最近 3 条（hist-3..hist-5）。
        repeat(6) { i ->
            val id = "done-$i"
            queue.enqueue(task(id))
            queue.claimNext(nowMs = i.toLong())
            queue.complete(id, nowMs = i.toLong() + 1)
        }
        assertEquals(listOf("done-3", "done-4", "done-5"), queue.snapshot().map { it.id })

        // 新入队 / 运行中的任务即使让 map 总数超过历史上限也必须保留。
        queue.enqueue(task("queued-1"))
        queue.enqueue(task("running-1"))
        queue.claimAvailable(nowMs = 100L)
        assertEquals(2, queue.runningCount())
        assertNotNull(queue.get("queued-1"))
        assertNotNull(queue.get("running-1"))
        assertEquals(5, queue.snapshot().size)
        assertTrue(queue.snapshot().any { it.id == "done-3" && it.state == TransferState.COMPLETED })
    }

    @Test
    fun defaultHistoryCapIsNamedAndPositive() {
        assertEquals(100, TransferQueue.DEFAULT_MAX_TERMINAL_HISTORY)
        val queue = TransferQueue()
        repeat(TransferQueue.DEFAULT_MAX_TERMINAL_HISTORY + 25) { i ->
            val id = "bulk-$i"
            queue.enqueue(task(id))
            queue.claimNext(nowMs = i.toLong())
            queue.complete(id, nowMs = i.toLong() + 1)
        }
        // 100 条终态历史 + 0 活动；额外 25 条最旧终态被淘汰。
        assertEquals(TransferQueue.DEFAULT_MAX_TERMINAL_HISTORY, queue.snapshot().size)
        assertNull(queue.get("bulk-0"))
        assertNotNull(queue.get("bulk-${TransferQueue.DEFAULT_MAX_TERMINAL_HISTORY + 24}"))
    }
}
