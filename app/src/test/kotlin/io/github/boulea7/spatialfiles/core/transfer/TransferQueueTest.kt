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
}
