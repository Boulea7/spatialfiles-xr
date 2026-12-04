package io.github.boulea7.spatialfiles.state

import io.github.boulea7.spatialfiles.core.Clock
import io.github.boulea7.spatialfiles.core.browse.FileSource
import io.github.boulea7.spatialfiles.core.model.AppLocale
import io.github.boulea7.spatialfiles.core.model.AppSettings
import io.github.boulea7.spatialfiles.core.model.EntryKind
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.model.FontScale
import io.github.boulea7.spatialfiles.core.model.SortField
import io.github.boulea7.spatialfiles.core.model.SourceConfig
import io.github.boulea7.spatialfiles.core.model.SourceKind
import io.github.boulea7.spatialfiles.core.model.TransferState
import io.github.boulea7.spatialfiles.core.model.WindowGeometry
import io.github.boulea7.spatialfiles.core.path.FileNameValidation
import io.github.boulea7.spatialfiles.core.persistence.PersistedSource
import io.github.boulea7.spatialfiles.core.persistence.SettingsStore
import io.github.boulea7.spatialfiles.core.persistence.SourceStore
import io.github.boulea7.spatialfiles.core.smb.SmbConnectError
import io.github.boulea7.spatialfiles.core.smb.SmbForm
import io.github.boulea7.spatialfiles.core.transfer.TransferQueue
import io.github.boulea7.spatialfiles.core.zip.ZipTreeNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers

/**
 * 30 分钟崩溃-free 竞赛要求的 45 模拟分钟浸泡测试（ITEM 1）。
 *
 * 纯 JVM、确定性：
 * - [FakeClock] 注入 [FileCabinetController]，领域时间戳 / 任务 id / SMB 服务器时间全部走假时钟；
 * - [Random] 固定种子 [SOAK_SEED]，动作序列可逐位复现；
 * - 每个模拟秒派发一个带种子的真实控制器动作（导航 / 预览 / 语言切换 / 设置 / CRUD /
 *   复制移动 / 传输取消重试 / SMB 表单与探针 / SAF 授权 / 外部 Intent / 返回栈），
 *   每 ~7.5 模拟分钟切换一次会话（结束清理 + 重新选源 + 重新播种传输），
 *   每 ~4 模拟分钟插入 15 秒无操作暂停；
 * - 设置 / 来源变更经真实 [SettingsStore] / [SourceStore] 原子 JSON 落盘，
 *   周期与结尾做 save→load 相等断言。
 *
 * 每拍后校验状态机不变量与全部集合边界（上限见 [assertInvariants] 与 docs/SOAK_CHECKLIST.md）。
 * 真实协程延迟（SMB 四步 delay、IO 复制）不参与逻辑时钟；复制动作后用短轮询等终态，
 * 整个测试类应在 20 秒真实时间内完成。
 */
class SoakSimulationTest {

    @get:Rule
    val tempFolder: TemporaryFolder = TemporaryFolder()

    @Test
    fun fortyFiveMinuteSeededSoakIsCrashFreeAndAllCollectionsStayBounded() {
        val result = runSoak()
        // 任务书要求浸泡模拟本身 < 20s（纯 JVM、无 Robolectric）。
        assertTrue(
            "soak simulation took ${result.realElapsedMs}ms, expected < 20000ms; stats=${result.stats}",
            result.realElapsedMs < 20_000L,
        )
        // 至少 45 个模拟分钟（暂停额外加时）。
        assertTrue("simulated ms=${result.simulatedMs}", result.simulatedMs >= 45L * 60_000L)
        // 动作密度：约每模拟秒一个用户动作（扣除暂停节拍）。
        assertTrue("actions=${result.stats.actions}", result.stats.actions >= 2_400)
        // 关键路径都被实际驱动过。
        val s = result.stats
        assertTrue("locale switches=${s.localeSwitches}", s.localeSwitches >= 20)
        assertTrue("session starts=${s.sessionStarts}", s.sessionStarts >= 5)
        assertTrue("pauses=${s.pauses}", s.pauses >= 5)
        assertTrue("copy/move actions=${s.copies}", s.copies >= 30)
        assertTrue("smb actions=${s.smbActions}", s.smbActions >= 20)
        assertTrue("incoming intents=${s.incoming}", s.incoming >= 5)
        assertTrue("saf grants=${s.safGrants}", s.safGrants >= 5)
        println(
            "SOAK_SUMMARY seed=$SOAK_SEED simulatedMs=${result.simulatedMs} realElapsedMs=${result.realElapsedMs} " +
                "ticks=${s.ticks} actions=${s.actions} sessions=${s.sessionStarts}/${s.sessionEnds} pauses=${s.pauses} " +
                "localeSwitches=${s.localeSwitches} copies=${s.copies} smbActions=${s.smbActions} smbTests=${s.smbTests} " +
                "smbSaves=${s.smbSaves} incoming=${s.incoming} safGrants=${s.safGrants} previewOpens=${s.previewOpens} " +
                "crud=${s.crud} backPresses=${s.backPresses} maxTransfers=${s.maxTransfersSeen} " +
                "maxSources=${s.maxSourcesSeen} maxCrumbs=${s.maxCrumbsSeen}",
        )
    }

    @Test
    fun settingsAndSourcesRoundTripThroughRealJsonStores() {
        val settingsDir = tempFolder.newFolder("roundtrip-settings")
        val settings = AppSettings(
            language = AppLocale.EN,
            reduceTransparency = true,
            fontScale = FontScale.XLARGE,
            reduceMotion = true,
            hapticsEnabled = false,
            audioEnabled = false,
            transferConcurrency = AppSettings.MAX_TRANSFER_CONCURRENCY,
            onboardingCompleted = true,
            lastSourceId = "usb:1A2B-3C4D",
        )
        SettingsStore(settingsDir).save(settings)
        assertEquals(settings.normalized(), SettingsStore(settingsDir).load())

        val sourcesDir = tempFolder.newFolder("roundtrip-sources")
        val records = listOf(
            PersistedSource(
                PersistedSource.KIND_LOCAL,
                "local:content://com.android.externalstorage.documents/tree/primary%3ADownload",
                "Download",
                "content://com.android.externalstorage.documents/tree/primary%3ADownload",
            ),
            PersistedSource(
                PersistedSource.KIND_USB,
                "usb:1A2B-3C4D",
                "USB-A",
                "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3A",
                "1A2B-3C4D",
            ),
        )
        SourceStore(sourcesDir).save(records)
        assertEquals(records, SourceStore(sourcesDir).load())
    }

    @Test
    fun injectedClockAndSequenceMakeCopyIdsUniqueAndShutdownCancelsScopes() {
        val clock = FakeClock(1_700_000_000_000L)
        val c = FileCabinetController(clock = clock).apply { browseDispatcher = Dispatchers.Unconfined }
        assertTrue(c.scopesActiveForTest())
        c.selectSource(CabinetFixtures.localSourceId())
        val entry = c.entries.first { it.name == "README.md" }

        // 每个模拟秒一个复制：时钟不同 + 序列不同，id 全部唯一。
        val idsAcrossSeconds = (1..6).map {
            clock.now += 1_000L
            c.confirmCopyMove(
                entry, false, CabinetFixtures.gazedropSourceId(), "",
                FileCabinetController.NamePolicy.RENAME,
            ).id
        }
        assertEquals(6, idsAcrossSeconds.toSet().size)

        // 同一假时钟毫秒内连续确认 4 次同一条目：单调序列兜底，不撞 id（旧实现会覆盖队列任务）。
        val idsSameMs = (1..4).map {
            c.confirmCopyMove(
                entry, false, CabinetFixtures.usbSourceId(), "",
                FileCabinetController.NamePolicy.RENAME,
            ).id
        }
        assertEquals(4, idsSameMs.toSet().size)
        idsSameMs.forEach { id -> assertTrue(c.transfers.any { it.id == id }) }

        c.shutdown()
        assertFalse("shutdown must cancel controller/io scopes", c.scopesActiveForTest())
    }

    @Test
    fun burstCopiesNeverExceedGlobalConcurrencyCap() {
        val c = FileCabinetController().apply { browseDispatcher = Dispatchers.Unconfined }
        val gate = CopyGate()
        c.attachRealSourceFactory { config, _ -> GateFileSource(config.id, gate) }
        c.hydrateProductionSources(
            listOf(
                PersistedSource(
                    PersistedSource.KIND_LOCAL,
                    "local:content://burst-tree",
                    "Burst",
                    "content://burst-tree",
                ),
            ),
        )
        c.selectSource("local:content://burst-tree")
        assertEquals(4, c.entries.size)

        val tasks = c.entries.map { entry ->
            c.confirmCopyMove(
                entry,
                move = false,
                targetSourceId = SourceConfig.GazeDrop.id,
                targetPath = "",
                policy = FileCabinetController.NamePolicy.RENAME,
            )
        }

        // 信号量容量 2：恰好两个复制进入阻塞 copyTo，其余在闸门上排队（任务仍 QUEUED）。
        assertTrue("two copies should enter the concurrency gate", gate.twoEntered.await(5, TimeUnit.SECONDS))
        val runningDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (System.nanoTime() < runningDeadline &&
            c.transfers.count { it.state == TransferState.RUNNING } < 2
        ) {
            Thread.sleep(2)
        }
        assertEquals(2, c.transfers.count { it.state == TransferState.RUNNING })
        assertTrue("peak concurrent copyTo=${gate.peak.get()}", gate.peak.get() <= AppSettings.MAX_TRANSFER_CONCURRENCY)

        gate.release.countDown()
        assertTrue("all four copies should finish", gate.allFinished.await(10, TimeUnit.SECONDS))
        tasks.forEach { awaitTerminal(c, it.id) }
        assertTrue("peak concurrent copyTo after drain=${gate.peak.get()}", gate.peak.get() <= 2)
        assertEquals(4, c.transfers.count { it.state == TransferState.COMPLETED })
        c.shutdown()
    }

    // ------------------------------------------------------------------
    // 45 分钟浸泡驱动
    // ------------------------------------------------------------------

    private fun runSoak(): SoakResult {
        val dataDir = tempFolder.newFolder("soak-data")
        val sourceDir = tempFolder.newFolder("soak-sources")
        val settingsStore = SettingsStore(dataDir)
        val sourceStore = SourceStore(sourceDir)
        val clock = FakeClock(CabinetFixtures.FIXED_NOW_MS)
        val rng = Random(SOAK_SEED)
        val stats = SoakStats()

        // 浸泡驱动要求每拍读到的 entries 确定就绪：浏览取数注入 Unconfined
        // （生产仍为 IO 协程 + 代际取消）；传输复制依旧走真实 IO 作用域并轮询终态。
        val c = FileCabinetController(clock = clock).apply { browseDispatcher = Dispatchers.Unconfined }
        c.attachSettingsPersistence { settings ->
            // 与生产 Application 一样把每次设置变更落盘；测试用同步 sink 保证断言时已持久化。
            settingsStore.save(settings)
        }
        var lastSourceRecords: List<PersistedSource> = emptyList()
        c.attachSourcePersistence { records ->
            lastSourceRecords = records
            sourceStore.save(records)
        }

        // 第一个会话开始：选主来源 + 播种五态传输列表。
        c.selectSource(CabinetFixtures.localSourceId())
        stats.sessionStarts++
        c.seedTransfers()

        val realStartNs = System.nanoTime()
        val startClock = clock.now
        var sessionSeconds = 0
        val createdDirs = mutableListOf<FileEntry>()

        while (clock.now - startClock < SIMULATED_MS) {
            // 每个模拟秒一个节拍。
            clock.now += 1_000L
            stats.ticks++
            sessionSeconds++

            // 每 240 个模拟秒插入 15 秒无操作暂停（佩戴者放下头显 / 应用挂起）。
            if (stats.ticks % PAUSE_EVERY_TICKS == 0) {
                repeat(PAUSE_SECONDS) {
                    clock.now += 1_000L
                    stats.ticks++
                    sessionSeconds++
                }
                stats.pauses++
                assertInvariants(c, stats)
                continue
            }

            // 每 450 模拟秒（7.5 分钟）结束当前会话并开始新会话。
            if (sessionSeconds >= SESSION_SECONDS) {
                endSession(c, stats)
                startSession(c, stats)
                sessionSeconds = 0
            }

            dispatchAction(c, rng, stats, createdDirs, clock)
            stats.actions++
            assertInvariants(c, stats)

            // 周期性从磁盘重新加载设置，验证 save→load 往返相等。
            if (stats.ticks % PERSIST_CHECK_EVERY_TICKS == 0) {
                assertEquals(c.settings, SettingsStore(dataDir).load())
            }
        }

        val realElapsedMs = (System.nanoTime() - realStartNs) / 1_000_000L
        val simulatedMs = clock.now - startClock

        // 结尾完整持久化往返：设置与来源都从新 store 实例读回并与最后写入载荷相等。
        assertEquals(c.settings, SettingsStore(dataDir).load())
        assertEquals(lastSourceRecords, SourceStore(sourceDir).load())

        c.shutdown()
        return SoakResult(realElapsedMs, simulatedMs, stats)
    }

    private fun dispatchAction(
        c: FileCabinetController,
        rng: Random,
        stats: SoakStats,
        createdDirs: MutableList<FileEntry>,
        clock: FakeClock,
    ) {
        val bucket = rng.nextInt(100)
        try {
            when (bucket) {
                in 0..14 -> browseAction(c, rng, stats)
                in 15..29 -> previewAction(c, rng, stats)
                in 30..41 -> settingsAction(c, rng, stats)
                in 42..55 -> fileMutationAction(c, rng, stats, createdDirs)
                in 56..69 -> transferAction(c, rng, stats, clock)
                in 70..80 -> smbAction(c, rng, stats)
                in 81..88 -> incomingIntentAction(c, rng, stats)
                in 89..94 -> safGrantAction(c, rng, stats)
                else -> backAction(c, stats)
            }
        } catch (t: Throwable) {
            throw AssertionError(
                "Soak action failed at tick=${stats.ticks} bucket=$bucket " +
                    "route=${c.route} path=${c.currentPath} preview=${c.preview?.entry?.name}",
                t,
            )
        }
    }

    private fun browseAction(c: FileCabinetController, rng: Random, stats: SoakStats) {
        when (rng.nextInt(6)) {
            0 -> {
                val dirs = c.entries.filter { it.isDirectory }
                if (dirs.isNotEmpty()) c.enterEntry(dirs[rng.nextInt(dirs.size)]) else c.retryBrowse()
            }
            1 -> if (!c.browseBack()) c.jumpCrumb(0)
            2 -> c.jumpCrumb(rng.nextInt(c.crumbs.size))
            3 -> c.setSortField(SortField.entries[rng.nextInt(SortField.entries.size)])
            4 -> c.toggleSortDirection()
            else -> {
                c.viewMode = if (c.viewMode == ViewMode.GRID) ViewMode.LIST else ViewMode.GRID
                val query = SEARCH_TERMS[rng.nextInt(SEARCH_TERMS.size)]
                c.setSearch(if (rng.nextBoolean()) query else "不存在的关键词-${rng.nextInt(99_999)}")
            }
        }
    }

    private fun previewAction(c: FileCabinetController, rng: Random, stats: SoakStats) {
        val files = c.entries.filter { !it.isDirectory }
        if (files.isEmpty()) {
            c.closePreview()
            return
        }
        val entry = files[rng.nextInt(files.size)]
        when (rng.nextInt(9)) {
            0 -> {
                c.openPreview(entry)
                stats.previewOpens++
            }
            1 -> c.previewStep(rng.nextInt(3) - 1)
            2 -> {
                c.zoomImageBy(0.8f + rng.nextFloat() * 0.7f)
                c.panImageBy(rng.nextFloat() * 60f - 30f, rng.nextFloat() * 60f - 30f)
            }
            3 -> c.resetImageView()
            4 -> c.rotateImage()
            5 -> {
                c.applyPdfPageCount(1 + rng.nextInt(30))
                repeat(rng.nextInt(6)) { c.pdfNextPage() }
                c.pdfPrevPage()
            }
            6 -> {
                c.zoomPdfBy(0.9f + rng.nextFloat() * 0.6f)
                c.resetPdfZoom()
            }
            7 -> {
                c.zipResult?.root?.let { root ->
                    val paths = collectZipPaths(root)
                    if (paths.isNotEmpty()) c.toggleZipNode(paths[rng.nextInt(paths.size)])
                }
            }
            else -> c.closePreview()
        }
    }

    private fun settingsAction(c: FileCabinetController, rng: Random, stats: SoakStats) {
        when (rng.nextInt(7)) {
            0 -> {
                c.toggleLocale()
                stats.localeSwitches++
            }
            1 -> {
                c.setLocale(if (rng.nextBoolean()) AppLocale.ZH_CN else AppLocale.EN)
                stats.localeSwitches++
            }
            2 -> c.setReduceTransparency(rng.nextBoolean())
            3 -> c.setFontScale(FontScale.entries[rng.nextInt(FontScale.entries.size)])
            4 -> c.setReduceMotion(rng.nextBoolean())
            5 -> c.setHapticsEnabled(rng.nextBoolean())
            else -> c.setAudioEnabled(rng.nextBoolean())
        }
    }

    private fun fileMutationAction(
        c: FileCabinetController,
        rng: Random,
        stats: SoakStats,
        createdDirs: MutableList<FileEntry>,
    ) {
        when (rng.nextInt(5)) {
            0 -> {
                val name = "浸泡目录-${stats.ticks}-${rng.nextInt(10_000)}"
                val validation = c.submitCreateFolder(c.currentPath, name)
                if (validation is FileNameValidation.Valid) {
                    c.entries.firstOrNull { it.name == name && it.isDirectory }?.let { createdDirs += it }
                    stats.crud++
                }
            }
            1 -> {
                // 非法名称必须被领域校验拒绝且不产生条目 / 不崩溃。
                val validation = c.submitCreateFolder(c.currentPath, "a/b")
                assertTrue("illegal folder name rejected: $validation", validation !is FileNameValidation.Valid)
                c.dismissDialog()
            }
            2 -> {
                val target = c.entries.firstOrNull { !it.isDirectory && it.name.endsWith(".txt") }
                    ?: c.entries.firstOrNull { !it.isDirectory }
                if (target != null) {
                    val newName = "浸泡改名-${stats.ticks}.txt"
                    c.submitRename(target, newName)
                    stats.crud++
                }
            }
            3 -> {
                val dir = createdDirs.removeFirstOrNull()
                if (dir != null) {
                    c.confirmDelete(dir)
                    stats.crud++
                }
            }
            else -> {
                val target = c.entries.firstOrNull { !it.isDirectory }
                if (target != null) {
                    c.requestDeleteConfirm(target)
                    assertTrue(c.dialog is CabinetDialog.DeleteConfirm)
                    c.dismissDialog()
                }
            }
        }
    }

    private fun transferAction(c: FileCabinetController, rng: Random, stats: SoakStats, clock: FakeClock) {
        when (rng.nextInt(7)) {
            0, 1, 2 -> {
                val files = c.entries.filter { !it.isDirectory }
                if (files.isEmpty()) {
                    c.advanceDemoTransfers(clock.now)
                    return
                }
                val entry = files[rng.nextInt(files.size)]
                val targetId = listOf(
                    CabinetFixtures.localSourceId(),
                    CabinetFixtures.gazedropSourceId(),
                    CabinetFixtures.usbSourceId(),
                ).filter { it != c.activeSourceId }.random(rng)
                val policy = FileCabinetController.NamePolicy.entries[rng.nextInt(FileCabinetController.NamePolicy.entries.size)]
                val task = c.confirmCopyMove(
                    entry = entry,
                    move = rng.nextInt(4) == 0, // 约 1/4 走移动语义
                    targetSourceId = targetId,
                    targetPath = "",
                    policy = policy,
                )
                stats.copies++
                // 夹具复制是内存瞬时操作；轮询等终态，保证后续不变量断言时无在途复制。
                awaitTerminal(c, task.id)
            }
            3 -> {
                // 取消一个排队 / 运行中的任务（若有）。
                c.transfers.firstOrNull { !it.isTerminal }?.let { c.cancelTransfer(it.id) }
            }
            4 -> {
                // 重试一个失败 / 已取消任务。
                c.transfers.firstOrNull {
                    it.state == TransferState.FAILED || it.state == TransferState.CANCELLED
                }?.let { c.retryTransfer(it.id) }
            }
            else -> c.advanceDemoTransfers(clock.now)
        }
    }

    private fun smbAction(c: FileCabinetController, rng: Random, stats: SoakStats) {
        stats.smbActions++
        when (rng.nextInt(5)) {
            0 -> {
                c.openSmbFormForAdd()
                c.updateSmbForm {
                    it.copy(
                        host = "nas-${rng.nextInt(5)}.demo",
                        share = "公共",
                        username = "demo",
                        remark = "浸泡 NAS-${stats.ticks}",
                    )
                }
                c.showSmbValidation()
                assertTrue(c.smbIssues.isEmpty())
                c.backToBrowse()
            }
            1 -> {
                c.openSmbFormForAdd()
                c.updateSmbForm { SmbForm(host = "nas。demo", portText = "445", share = "公共") }
                c.replaceFullWidthPeriod()
                assertEquals("nas.demo", c.smbForm.host)
                c.backToBrowse()
            }
            2 -> {
                // 启动四步确定性探针后立即经路由离开取消：协程不得回填（既有生命周期测试覆盖延迟结果）。
                c.openSmbFormForAdd()
                c.updateSmbForm { it.copy(host = "timeout.demo", share = "公共") }
                assertTrue(c.startSmbTest())
                stats.smbTests++
                assertTrue(c.popRoute())
                assertEquals(CabinetRoute.BROWSE, c.route)
            }
            3 -> {
                c.openSmbFormForAdd()
                val remark = "浸泡服务器-${stats.ticks}"
                c.updateSmbForm {
                    it.copy(
                        host = "soak-nas-${stats.ticks}.demo",
                        share = "share",
                        username = "alice",
                        remark = remark,
                    )
                }
                val saved = c.saveSmbServer()
                assertNotNull(saved)
                stats.smbSaves++
                val server = saved!!
                assertTrue(c.smbSavedServers.any { it.id == server.id })
                // 立即删除，保持已保存服务器列表有界（1 台夹具 demo + 瞬时新增）。
                c.confirmDeleteSmbServer(server)
                assertFalse(c.smbSavedServers.any { it.id == server.id })
                c.selectSource(CabinetFixtures.localSourceId())
            }
            else -> {
                val host = listOf("no-net", "timeout", "smb1", "nas-ok").random(rng)
                val error = c.simulateSmbOutcome(
                    SmbForm(
                        host = host,
                        username = if (rng.nextBoolean()) "wrong" else "demo",
                        share = if (rng.nextBoolean()) "missing-share" else "公共",
                    ),
                ) ?: SmbConnectError.NETWORK_UNAVAILABLE
                c.showSmbAdvicePreview(error)
                c.backToBrowse()
            }
        }
    }

    private fun incomingIntentAction(c: FileCabinetController, rng: Random, stats: SoakStats) {
        val before = c.openWindowTick
        c.openIncomingUri(
            uriString = "content://soak-inbox/${stats.ticks}-${rng.nextInt(100_000)}.jpg",
            displayName = "投递文件-${stats.ticks}.jpg",
            sizeBytes = 1_000L + rng.nextLong(5_000_000L),
            mime = "image/jpeg",
        )
        stats.incoming++
        assertTrue(c.openWindowTick > before)
        assertNotNull(c.preview)
        c.closePreview()
    }

    private fun safGrantAction(c: FileCabinetController, rng: Random, stats: SoakStats) {
        val uris = listOf(
            "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3A",
            "content://com.android.externalstorage.documents/tree/5E6F-7G8H%3A",
            "content://com.android.externalstorage.documents/tree/primary%3ADownload",
        )
        c.onSafTreeResult(uris[rng.nextInt(uris.size)], displayTitle = null)
        stats.safGrants++
        // 本测试不注入真实工厂：新卷无适配器走空列表 / 错误态，规范 Download 回落夹具适配器。
        c.selectSource(CabinetFixtures.localSourceId())
    }

    private fun backAction(c: FileCabinetController, stats: SoakStats) {
        // 统一返回优先级链：任何状态下都不得抛异常。
        c.handleSpatialBack()
        stats.backPresses++
    }

    private fun endSession(c: FileCabinetController, stats: SoakStats) {
        c.dismissDialog()
        c.dismissContextMenu()
        c.closePreview()
        c.backToBrowse()
        stats.sessionEnds++
    }

    private fun startSession(c: FileCabinetController, stats: SoakStats) {
        c.selectSource(CabinetFixtures.localSourceId())
        // 重新播种五态传输：固定 id 覆盖重置，验证重复会话不累积重复任务。
        c.seedTransfers()
        stats.sessionStarts++
    }

    /** 每拍不变量 + 集合边界断言（上限名称与 docs/SOAK_CHECKLIST.md 审计表一致）。 */
    private fun assertInvariants(c: FileCabinetController, stats: SoakStats) {
        val settings = c.settings
        // 设置钳制：并发 1..2、几何 480..4096dp、字号因子为正。
        assertTrue(settings.transferConcurrency in 1..AppSettings.MAX_TRANSFER_CONCURRENCY)
        assertTrue(settings.w1.widthDp in WindowGeometry.MIN_DP..WindowGeometry.MAX_DP)
        assertTrue(settings.w1.heightDp in WindowGeometry.MIN_DP..WindowGeometry.MAX_DP)
        assertTrue(settings.w2.widthDp in WindowGeometry.MIN_DP..WindowGeometry.MAX_DP)
        assertTrue(settings.fontScale.factor > 0f)

        // 路由栈：只有 3 个枚举路由，且 openRoute 不重复压同顶 → 深度 ≤ 3。
        assertTrue("routeStack=${c.routeStack}", c.routeStack.size <= 3)
        assertTrue(c.routeStack.all { it in CabinetRoute.entries })
        assertEquals(c.currentPath, c.crumbs.last().path)
        stats.maxCrumbsSeen = maxOf(stats.maxCrumbsSeen, c.crumbs.size)
        // 夹具树最深 root/毕设资料/数据（3 个 crumb）+ 浸泡在当前目录新建文件夹再进入的余量。
        assertTrue("crumbs=${c.crumbs.size}", c.crumbs.size <= MAX_CRUMBS)

        // 当前目录条目受 SPEC 分页上限 200 约束（夹具宇宙每目录 ≤ 26，浸泡新增少量目录）。
        assertTrue("entries=${c.entries.size}", c.entries.size <= MAX_ENTRIES_PER_DIR)
        assertTrue(c.visibleEntries.size <= c.entries.size)

        // 传输列表 = TransferQueue 快照：终态历史上限 100 + 活动任务保留余量。
        val transfers = c.transfers
        stats.maxTransfersSeen = maxOf(stats.maxTransfersSeen, transfers.size)
        assertTrue(
            "transfers size=${transfers.size} exceeds history cap + active reserve",
            transfers.size <= TransferQueue.DEFAULT_MAX_TERMINAL_HISTORY + MAX_ACTIVE_RESERVE,
        )
        var running = 0
        transfers.forEach { task ->
            assertTrue("bytesDone negative: ${task.id}", task.bytesDone >= 0L)
            assertTrue(
                "bytesDone=${task.bytesDone} > total=${task.bytesTotal} for ${task.id}",
                task.bytesTotal <= 0L || task.bytesDone <= task.bytesTotal,
            )
            assertTrue("speedBps negative: ${task.id}", task.speedBps >= 0L)
            assertTrue("progressFraction out of [0,1]: ${task.id}", task.progressFraction in 0f..1f)
            assertTrue("createdAt negative: ${task.id}", task.createdAtEpochMs >= 0L)
            if (task.state == TransferState.RUNNING) running++
        }
        // 队列全局并发上限 2（claim 调度与控制器复制信号量两条路径都满足）。
        assertTrue("running=$running", running <= AppSettings.MAX_TRANSFER_CONCURRENCY)

        // 来源列表：3 个夹具源 + 2 个轮换 U 盘卷 + 瞬时 SMB 源（保存后即删），去重后有界。
        stats.maxSourcesSeen = maxOf(stats.maxSourcesSeen, c.sources.size)
        assertTrue("sources=${c.sources.size}", c.sources.size <= MAX_SOURCES)
        // 已保存 SMB 服务器：1 台夹具 demo + 每个浸泡新增都在同一动作内删除。
        assertTrue("smbServers=${c.smbSavedServers.size}", c.smbSavedServers.size <= MAX_SMB_SERVERS)

        // 单调计数器与变换钳制：永不负数 / 溢出（2700 拍远低于 Int 上限）。
        assertTrue(c.openWindowTick >= 0)
        assertTrue(c.imageZoom in 0.5f..4f)
        assertTrue(c.pdfZoom in 1f..2.5f)
        assertTrue(c.imageRotationDegrees in 0..359 && c.imageRotationDegrees % 90 == 0)
        assertTrue(c.pdfPageCount >= 1)
        assertTrue("pdfPage=${c.pdfPage} count=${c.pdfPageCount}", c.pdfPage in 1..c.pdfPageCount)

        // ZIP 展开集合是树节点路径子集，不可能超过节点总数。
        c.zipResult?.let { result ->
            assertTrue(c.zipExpanded.size <= countZipNodes(result.root))
        }
    }

    private fun collectZipPaths(node: ZipTreeNode): List<String> {
        val paths = mutableListOf<String>()
        fun walk(n: ZipTreeNode) {
            if (n.name.isNotEmpty()) paths += n.path
            n.children.forEach { walk(it) }
        }
        walk(node)
        return paths
    }

    private fun countZipNodes(node: ZipTreeNode): Int {
        var count = if (node.name.isEmpty()) 0 else 1
        node.children.forEach { count += countZipNodes(it) }
        return count
    }

    private fun awaitTerminal(c: FileCabinetController, id: String) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (System.nanoTime() < deadline) {
            val task = c.transfers.firstOrNull { it.id == id }
            if (task != null && task.isTerminal) return
            Thread.sleep(2)
        }
        throw AssertionError(
            "transfer $id did not reach terminal state; last=${c.transfers.firstOrNull { it.id == id }}",
        )
    }

    private class FakeClock(var now: Long) : Clock {
        override fun nowMillis(): Long = now
    }

    private class SoakStats {
        var ticks: Int = 0
        var actions: Int = 0
        var sessionStarts: Int = 0
        var sessionEnds: Int = 0
        var pauses: Int = 0
        var localeSwitches: Int = 0
        var copies: Int = 0
        var smbActions: Int = 0
        var smbTests: Int = 0
        var smbSaves: Int = 0
        var incoming: Int = 0
        var safGrants: Int = 0
        var previewOpens: Int = 0
        var crud: Int = 0
        var backPresses: Int = 0
        var maxTransfersSeen: Int = 0
        var maxSourcesSeen: Int = 0
        var maxCrumbsSeen: Int = 0
        override fun toString(): String =
            "ticks=$ticks actions=$actions sessions=$sessionStarts/$sessionEnds pauses=$pauses " +
                "locale=$localeSwitches copies=$copies smb=$smbActions(tests=$smbTests,saves=$smbSaves) " +
                "incoming=$incoming saf=$safGrants preview=$previewOpens crud=$crud back=$backPresses " +
                "maxTransfers=$maxTransfersSeen maxSources=$maxSourcesSeen maxCrumbs=$maxCrumbsSeen"
    }

    private data class SoakResult(
        val realElapsedMs: Long,
        val simulatedMs: Long,
        val stats: SoakStats,
    )

    /** 并发闸门测试用：所有假复制共享同一组闩锁与峰值计数。 */
    private class CopyGate {
        val twoEntered = CountDownLatch(2)
        val allFinished = CountDownLatch(4)
        val release = CountDownLatch(1)
        val active = AtomicInteger(0)
        val peak = AtomicInteger(0)
    }

    /** 阻塞在闩锁上的假 FileSource，用于断言复制并发永不超过 2。 */
    private class GateFileSource(
        override val sourceId: String,
        private val gate: CopyGate,
    ) : FileSource {
        private val burstEntries: List<FileEntry> = (1..4).map { i ->
            FileEntry(
                id = "$sourceId::burst-$i",
                name = "burst-${i}.txt",
                path = "burst-$i.txt",
                kind = EntryKind.FILE,
                sizeBytes = 128L,
                mimeHint = "text/plain",
                sourceKind = SourceKind.LOCAL_TREE,
            )
        }

        override fun children(path: String): List<FileEntry> = burstEntries

        override fun rename(entry: FileEntry, newName: String): FileEntry? = null

        override fun createFolder(parentPath: String, name: String): FileEntry =
            throw UnsupportedOperationException("gate source is read-only")

        override fun delete(entry: FileEntry): Boolean = false

        override fun copyTo(
            entry: FileEntry,
            target: FileSource,
            targetPath: String,
            newName: String,
            onProgress: (Long, Long) -> Unit,
        ): Boolean {
            val current = gate.active.incrementAndGet()
            gate.peak.updateAndGet { maxOf(it, current) }
            gate.twoEntered.countDown()
            if (!gate.release.await(10, TimeUnit.SECONDS)) {
                throw IllegalStateException("copy gate release timeout")
            }
            gate.active.decrementAndGet()
            onProgress(128L, 128L)
            gate.allFinished.countDown()
            return true
        }
    }

    companion object {
        /** 固定随机种子：动作序列跨机器 / 跨运行可复现。 */
        private const val SOAK_SEED: Long = 2026_1204L

        /** 45 模拟分钟（竞赛 30 分钟 crash-free 要求的 1.5 倍余量）。 */
        private const val SIMULATED_MS: Long = 45L * 60L * 1_000L

        /** 每 240 个模拟秒插入一次暂停节拍。 */
        private const val PAUSE_EVERY_TICKS: Int = 240
        private const val PAUSE_SECONDS: Int = 15

        /** 每 450 模拟秒（7.5 分钟）切换一次会话；45 分钟共 6 个会话段。 */
        private const val SESSION_SECONDS: Int = 450

        /** 每 250 拍做一次持久化重载往返。 */
        private const val PERSIST_CHECK_EVERY_TICKS: Int = 250

        /** 集合边界（与生产常量 / SPEC 对齐；超出即测试失败）。 */
        private const val MAX_CRUMBS: Int = 6
        private const val MAX_ENTRIES_PER_DIR: Int = 200 // SPEC Page 每页 ≤ 200
        private const val MAX_ACTIVE_RESERVE: Int = 16 // 终态历史 100 之外允许的活动任务余量
        private const val MAX_SOURCES: Int = 12
        private const val MAX_SMB_SERVERS: Int = 2

        private val SEARCH_TERMS: List<String> = listOf("pdf", "png", "资料", "报告", "数据", "zip", "")
    }
}
