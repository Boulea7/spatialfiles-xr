package io.github.boulea7.spatialfiles.core.transfer

import io.github.boulea7.spatialfiles.core.model.AppSettings
import io.github.boulea7.spatialfiles.core.model.TransferErrorCode
import io.github.boulea7.spatialfiles.core.model.TransferState
import io.github.boulea7.spatialfiles.core.model.TransferTask

/**
 * 传输任务状态机（SPEC §7：排队/进行中/完成/失败/已取消；F7：失败可重试，
 * MVP 不做断点续传，重试整文件重传）。
 *
 * 合法迁移：
 * - QUEUED → RUNNING（调度领取）/ CANCELLED（排队中取消）
 * - RUNNING → COMPLETED / FAILED / CANCELLED
 * - FAILED / CANCELLED → QUEUED（重试，进度清零）
 * - COMPLETED 为终态
 */
object TransferStateMachine {

    fun canTransition(from: TransferState, to: TransferState): Boolean = when (from) {
        TransferState.QUEUED ->
            to == TransferState.RUNNING || to == TransferState.CANCELLED

        TransferState.RUNNING ->
            to == TransferState.COMPLETED ||
                to == TransferState.FAILED ||
                to == TransferState.CANCELLED

        TransferState.FAILED, TransferState.CANCELLED ->
            to == TransferState.QUEUED

        TransferState.COMPLETED -> false
    }

    fun requireTransition(from: TransferState, to: TransferState) {
        require(canTransition(from, to)) { "Illegal transfer transition: $from -> $to" }
    }
}

/**
 * 传输速度采样：以相邻进度采样的区间速度做指数平滑（EMA，权重 1/4 新样本），
 * 首样本直接采用区间瞬时速度。时间与字节均由调用方注入，便于确定性测试。
 */
class TransferSpeedMeter {
    private var lastBytes: Long = 0L
    private var lastMs: Long = 0L
    private var emaBps: Long = 0L
    private var started: Boolean = false

    fun start(bytesDone: Long, nowMs: Long) {
        lastBytes = bytesDone
        lastMs = nowMs
        emaBps = 0L
        started = true
    }

    /** 返回平滑后的字节/秒；时间不倒退、字节不回退。 */
    fun sample(bytesDone: Long, nowMs: Long): Long {
        if (!started) start(bytesDone, nowMs)
        val elapsed = nowMs - lastMs
        if (elapsed <= 0L) return emaBps
        val delta = (bytesDone - lastBytes).coerceAtLeast(0L)
        val instantBps = delta * 1000L / elapsed
        emaBps = if (emaBps <= 0L) {
            instantBps
        } else {
            (emaBps * 3L + instantBps) / 4L
        }
        lastBytes = bytesDone
        lastMs = nowMs
        return emaBps
    }

    companion object {
        /** 纯区间速度：[bytesDelta] 字节在 [elapsedMs] 毫秒内的字节/秒。 */
        fun intervalSpeedBps(bytesDelta: Long, elapsedMs: Long): Long =
            if (elapsedMs <= 0L) 0L else bytesDelta * 1000L / elapsedMs
    }
}

/**
 * 纯 Kotlin 传输队列与并发调度（SPEC F7 / §7）：
 * - 全局并发上限 [maxConcurrent]（固定 2）；
 * - 同一 [TransferTask.serialGroup]（SMB 为 `smb:<serverId>`）最多 1 个 RUNNING，
 *   即每服务器单连接串行；
 * - 状态迁移全部经过 [TransferStateMachine]；
 * - 进度/速度由 [TransferSpeedMeter] 计算；取消与失败后 [retry] 清零回队。
 *
 * 本类不含协程/线程：应用级 `TransferManager`（Day6）在应用 Scope 中用
 * Dispatchers.IO 驱动 `claimNext` → 执行字节流 → `recordProgress/complete/fail`。
 * 所有公开方法 `@Synchronized`，可被多线程调用。
 */
class TransferQueue(
    private val maxConcurrent: Int = AppSettings.MAX_TRANSFER_CONCURRENCY,
    /**
     * 终态历史保留上限：COMPLETED / FAILED / CANCELLED 任务最多保留最近
     * [maxTerminalHistory] 条（按入队顺序淘汰最旧的终态）；QUEUED / RUNNING
     * 等非终态任务永不淘汰。30 分钟浸泡中每次复制 / 取消 / 重试都会产生任务，
     * 没有本上限时 [tasks] 与 [meters] 两个 LinkedHashMap 随会话无限增长
     * （SoakSimulationTest 断言该边界）。
     */
    private val maxTerminalHistory: Int = DEFAULT_MAX_TERMINAL_HISTORY,
) {
    private val tasks = LinkedHashMap<String, TransferTask>()
    private val meters = HashMap<String, TransferSpeedMeter>()

    @Synchronized
    fun enqueue(task: TransferTask): TransferTask {
        tasks[task.id] = task
        meters[task.id] = TransferSpeedMeter()
        evictTerminalHistoryLocked()
        return task
    }

    @Synchronized
    fun get(id: String): TransferTask? = tasks[id]

    @Synchronized
    fun snapshot(): List<TransferTask> = tasks.values.toList()

    @Synchronized
    fun queued(): List<TransferTask> = tasks.values.filter { it.state == TransferState.QUEUED }

    @Synchronized
    fun running(): List<TransferTask> = tasks.values.filter { it.state == TransferState.RUNNING }

    @Synchronized
    fun runningCount(): Int = tasks.values.count { it.state == TransferState.RUNNING }

    /**
     * 领取一个可启动的排队任务：全局未满且其串行组当前无运行任务。
     * 按入队顺序扫描（FIFO）。无可用任务返回 null。
     */
    @Synchronized
    fun claimNext(nowMs: Long): TransferTask? {
        if (runningCount() >= maxConcurrent) return null

        val runningSerialCounts = tasks.values
            .filter { it.state == TransferState.RUNNING }
            .mapNotNull { it.serialGroup }
            .groupingBy { group -> group }
            .eachCount()

        for (candidate in tasks.values) {
            if (candidate.state != TransferState.QUEUED) continue
            val group = candidate.serialGroup
            if (group != null && (runningSerialCounts[group] ?: 0) >= 1) continue

            TransferStateMachine.requireTransition(candidate.state, TransferState.RUNNING)
            val started = candidate.copy(
                state = TransferState.RUNNING,
                errorCode = TransferErrorCode.NONE,
                startedAtEpochMs = candidate.startedAtEpochMs ?: nowMs,
                updatedAtEpochMs = nowMs,
            )
            tasks[candidate.id] = started
            meters[candidate.id]?.start(candidate.bytesDone, nowMs)
            return started
        }
        return null
    }

    /** 一次性领取当前所有可启动任务（调度循环用）。 */
    @Synchronized
    fun claimAvailable(nowMs: Long): List<TransferTask> {
        val claimed = ArrayList<TransferTask>()
        while (true) {
            val next = claimNext(nowMs) ?: break
            claimed += next
        }
        return claimed
    }

    /**
     * 直接启动指定任务（控制器为单次复制/移动建立的执行协程使用）：
     * 校验 QUEUED → RUNNING 合法迁移与串行组约束，返回更新后的任务；
     * 任务不存在或状态不可启动时返回 null。
     */
    @Synchronized
    fun beginTask(id: String, nowMs: Long): TransferTask? {
        val candidate = tasks[id] ?: return null
        if (candidate.state != TransferState.QUEUED) return candidate
        val group = candidate.serialGroup
        if (group != null && running().any { it.serialGroup == group }) return null
        TransferStateMachine.requireTransition(candidate.state, TransferState.RUNNING)
        val started = candidate.copy(
            state = TransferState.RUNNING,
            errorCode = TransferErrorCode.NONE,
            startedAtEpochMs = candidate.startedAtEpochMs ?: nowMs,
            updatedAtEpochMs = nowMs,
        )
        tasks[id] = started
        meters[id]?.start(candidate.bytesDone, nowMs)
        return started
    }

    /** 更新进度并刷新平滑速度；非 RUNNING 任务原样返回。 */
    @Synchronized
    fun recordProgress(id: String, bytesDone: Long, nowMs: Long): TransferTask? {
        val task = tasks[id] ?: return null
        if (task.state != TransferState.RUNNING) return task

        val meter = meters.getOrPut(id) { TransferSpeedMeter() }
        val clampedDone = if (task.bytesTotal > 0L) {
            bytesDone.coerceIn(0L, task.bytesTotal)
        } else {
            bytesDone.coerceAtLeast(0L)
        }
        val speed = meter.sample(clampedDone, nowMs)
        val updated = task.copy(
            bytesDone = clampedDone,
            speedBps = speed,
            updatedAtEpochMs = nowMs,
        )
        tasks[id] = updated
        return updated
    }

    @Synchronized
    fun complete(id: String, nowMs: Long): TransferTask? {
        val task = tasks[id] ?: return null
        if (task.state != TransferState.RUNNING) return task
        TransferStateMachine.requireTransition(task.state, TransferState.COMPLETED)
        val finished = task.copy(
            state = TransferState.COMPLETED,
            bytesDone = if (task.bytesTotal > 0L) task.bytesTotal else task.bytesDone,
            speedBps = 0L,
            errorCode = TransferErrorCode.NONE,
            updatedAtEpochMs = nowMs,
            finishedAtEpochMs = nowMs,
        )
        tasks[id] = finished
        evictTerminalHistoryLocked()
        return finished
    }

    @Synchronized
    fun fail(id: String, errorCode: TransferErrorCode, nowMs: Long): TransferTask? {
        val task = tasks[id] ?: return null
        if (task.state != TransferState.RUNNING) return task
        TransferStateMachine.requireTransition(task.state, TransferState.FAILED)
        val failed = task.copy(
            state = TransferState.FAILED,
            speedBps = 0L,
            errorCode = errorCode,
            updatedAtEpochMs = nowMs,
            finishedAtEpochMs = nowMs,
        )
        tasks[id] = failed
        evictTerminalHistoryLocked()
        return failed
    }

    /**
     * 取消：排队中直接 → CANCELLED；进行中 → CANCELLED（IO 层负责中断协程/流）；
     * 终态任务幂等返回原样。
     */
    @Synchronized
    fun cancel(id: String, nowMs: Long): TransferTask? {
        val task = tasks[id] ?: return null
        if (task.isTerminal) return task
        TransferStateMachine.requireTransition(task.state, TransferState.CANCELLED)
        val cancelled = task.copy(
            state = TransferState.CANCELLED,
            speedBps = 0L,
            errorCode = TransferErrorCode.CANCELLED,
            updatedAtEpochMs = nowMs,
            finishedAtEpochMs = nowMs,
        )
        tasks[id] = cancelled
        evictTerminalHistoryLocked()
        return cancelled
    }

    /**
     * 重试失败/已取消任务：整文件重传语义——进度与速度清零、错误码清除、
     * 时间戳重置，回到 QUEUED 等待调度。COMPLETED/运行中/排队中调用为幂等 no-op。
     */
    @Synchronized
    fun retry(id: String, nowMs: Long): TransferTask? {
        val task = tasks[id] ?: return null
        if (task.state != TransferState.FAILED && task.state != TransferState.CANCELLED) {
            return task
        }
        TransferStateMachine.requireTransition(task.state, TransferState.QUEUED)
        val reset = task.copy(
            state = TransferState.QUEUED,
            bytesDone = 0L,
            speedBps = 0L,
            errorCode = TransferErrorCode.NONE,
            startedAtEpochMs = null,
            finishedAtEpochMs = null,
            updatedAtEpochMs = nowMs,
        )
        tasks[id] = reset
        meters[id] = TransferSpeedMeter()
        return reset
    }

    /**
     * 淘汰最旧的终态任务，直到终态数 ≤ [maxTerminalHistory]。
     * 调用方已持有本队列锁（所有公开方法均 `@Synchronized`）。非终态任务一律保留，
     * 因此 `tasks.size` 的上界 = [maxTerminalHistory] + 当前非终态任务数。
     */
    private fun evictTerminalHistoryLocked() {
        if (maxTerminalHistory <= 0) return
        val terminalIds = tasks.entries
            .filter { it.value.isTerminal }
            .map { it.key }
        val excess = terminalIds.size - maxTerminalHistory
        if (excess <= 0) return
        terminalIds.subList(0, excess).forEach { id ->
            tasks.remove(id)
            meters.remove(id)
        }
    }

    companion object {
        /** W2 传输列表 / 队列保留的最近终态任务数；超出后淘汰最旧终态，活动任务不淘汰。 */
        const val DEFAULT_MAX_TERMINAL_HISTORY: Int = 100
    }
}
