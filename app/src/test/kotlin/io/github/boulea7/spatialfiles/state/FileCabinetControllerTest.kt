package io.github.boulea7.spatialfiles.state

import io.github.boulea7.spatialfiles.core.model.AppLocale
import io.github.boulea7.spatialfiles.core.model.AppSettings
import io.github.boulea7.spatialfiles.core.model.FontScale
import io.github.boulea7.spatialfiles.core.model.SortField
import io.github.boulea7.spatialfiles.core.smb.SmbConnectError
import io.github.boulea7.spatialfiles.core.smb.SmbIssueCode
import io.github.boulea7.spatialfiles.core.smb.SmbForm
import io.github.boulea7.spatialfiles.core.path.FileNameValidation
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FileCabinetController] 状态机与 W1/W2 共享语义的 JVM 测试（SPEC §12 验收中
 * 导航/返回、i18n 即时切换、CRUD 刷新、SMB 校验探针、传输状态接线）。
 * 控制器不依赖 Android Context；Compose snapshot 状态在纯 JUnit 下可读写。
 */
class FileCabinetControllerTest {

    /**
     * 状态机测试工厂：浏览取数注入 [Dispatchers.Unconfined]（Item 3），使
     * selectSource / enterEntry 后的 entries 同步就绪，保持既有同步断言确定性；
     * 传输复制协程仍走控制器 ioScope 的 Dispatchers.IO，异步终态用轮询等待。
     */
    private fun controller(): FileCabinetController = FileCabinetController().apply {
        browseDispatcher = Dispatchers.Unconfined
    }

    @Test
    fun hydrateEmptyProductionSourcesHasNoGazeDropDeadEnd() {
        // 首启死路修复：sources.json 为空（从未授权）时，不得追加 treeUri=null 的
        // GazeDrop 来源——它访问必抛 SecurityException，会把首启用户带进错误死路。
        val c = controller()
        var factoryCalls = 0
        c.attachRealSourceFactory { _, _ -> factoryCalls++; null }
        c.hydrateProductionSources(emptyList())

        assertTrue("no production sources should be hydrated on first launch", c.sources.isEmpty())
        assertNull(c.activeSourceId)
        assertFalse(c.guideCancelled)
        assertEquals("factory must not create any adapter without a persisted grant", 0, factoryCalls)
    }

    @Test
    fun safPickerCancellationSetsGuideCancelledAndClearResets() {
        val c = controller()
        assertFalse(c.guideCancelled)

        // 用户在系统 SAF 选择器点取消（null / 空 URI）：引导显示行内恢复提示。
        c.onSafTreeResult(null)
        assertTrue(c.guideCancelled)
        assertEquals(c.copy.statusSafCancelled, c.toast)

        // 再次点「选择文件夹」发起前清除标记。
        c.clearGuideCancelled()
        assertFalse(c.guideCancelled)

        // 空字符串同样视为取消。
        c.onSafTreeResult("   ")
        assertTrue(c.guideCancelled)

        // 成功授权后标记自动清除（非空结果路径）。
        c.attachRealSourceFactory { _, _ -> null }
        c.onSafTreeResult(
            "content://com.android.externalstorage.documents/tree/primary:Download",
            "Download",
        )
        assertFalse(c.guideCancelled)
    }

    @Test
    fun browseErrorStateIsSetAndRetryRecovers() {
        // Item 3：错误页状态机——showBrowseError 给出非空 browseError（UI 据此渲染
        // 重试 + 「重新选择文件夹」第二动作、计数占位「—」并禁用排序方向 / 新建文件夹）；
        // retryBrowse 清除错误并重新加载当前来源，条目恢复。
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        assertTrue(c.visibleEntries.size > 10)
        assertNull(c.browseError)

        c.showBrowseError()
        assertNotNull(c.browseError)
        assertEquals(c.copy.errorLoadBody, c.browseError)

        c.retryBrowse()
        assertNull(c.browseError)
        assertTrue("retryBrowse should reload the current source entries", c.visibleEntries.size > 10)
    }

    @Test
    fun defaultsToChineseAndTogglesEnglishInstantly() {
        val c = controller()
        assertEquals(AppLocale.ZH_CN, c.locale)
        assertEquals("空间文件柜", c.copy.brandName)
        c.toggleLocale()
        assertEquals(AppLocale.EN, c.locale)
        assertEquals("SpatialFiles", c.copy.brandName)
        c.toggleLocale()
        assertEquals(AppLocale.ZH_CN, c.locale)
    }

    @Test
    fun settingsChangesAreExposedAndPersistedViaSink() {
        val c = controller()
        val saved = mutableListOf<AppSettings>()
        c.attachSettingsPersistence { saved += it }
        c.setReduceTransparency(true)
        c.setFontScale(FontScale.XLARGE)
        c.setHapticsEnabled(false)
        c.setAudioEnabled(false)
        assertTrue(c.opaqueSurfaces)
        assertEquals(1.3f, c.fontScaleFactor, 0.001f)
        assertFalse(c.hapticsEnabled)
        assertFalse(c.audioEnabled)
        assertEquals(4, saved.size)
        assertTrue(saved.last().reduceTransparency)
        assertEquals(FontScale.XLARGE, saved.last().fontScale)
    }

    @Test
    fun selectingSourceLoadsSortedEntriesWithDirectoriesFirst() {
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        assertEquals(CabinetFixtures.localSourceId(), c.activeSourceId)
        val names = c.visibleEntries.map { it.name }
        // 目录排在文件之前（FileSorter 目录优先）。
        val firstFileIndex = names.indexOfFirst { it.endsWith(".pdf") || it.endsWith(".png") }
        val lastDirectoryIndex = names.indexOfLast { it == "空文件夹" || it == "归档" }
        assertTrue("directories should precede files: $names", lastDirectoryIndex < firstFileIndex)
        assertTrue(names.contains("空间文件柜-功能清单.pdf"))
        // 默认名称升序。
        assertEquals(SortField.NAME, c.sort.field)
    }

    @Test
    fun searchFiltersCurrentDirectoryBySubstring() {
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        c.setSearch("pdf")
        val names = c.visibleEntries.map { it.name }
        assertEquals(listOf("空间文件柜-功能清单.pdf"), names)
        c.setSearch("不存在的关键词xyz")
        assertTrue(c.visibleEntries.isEmpty())
        c.setSearch("")
        assertTrue(c.visibleEntries.size > 10)
    }

    @Test
    fun directoryDrilldownBreadcrumbsAndBackStackWork() {
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        val thesis = c.entries.first { it.name == "毕设资料" }
        c.enterEntry(thesis)
        assertEquals("毕设资料", c.currentPath)
        assertEquals(2, c.crumbs.size)
        assertTrue(c.entries.any { it.name == "开题报告.pdf" })
        // 再下钻一层。
        val data = c.entries.first { it.name == "数据" }
        c.enterEntry(data)
        assertEquals("毕设资料/数据", c.currentPath)
        assertEquals(3, c.crumbs.size)
        assertTrue(c.browseBack())
        assertEquals("毕设资料", c.currentPath)
        assertTrue(c.browseBack())
        assertEquals("", c.currentPath)
        assertEquals(1, c.crumbs.size)
        assertFalse(c.browseBack())
    }

    @Test
    fun jumpCrumbTruncatesStack() {
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        c.enterEntry(c.entries.first { it.name == "毕设资料" })
        c.enterEntry(c.entries.first { it.name == "数据" })
        c.jumpCrumb(0)
        assertEquals("", c.currentPath)
        assertEquals(1, c.crumbs.size)
    }

    @Test
    fun createFolderValidatesAndRefreshes() {
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        c.requestCreateFolder()
        assertTrue(c.dialog is CabinetDialog.CreateFolder)
        val invalid = c.submitCreateFolder("", "a/b")
        assertTrue(invalid is FileNameValidation.IllegalChars)
        // 校验失败不关对话框。
        assertNotNull(c.dialog)
        val valid = c.submitCreateFolder("", "测试新文件夹")
        assertEquals(FileNameValidation.Valid, valid)
        assertNull(c.dialog)
        assertTrue(c.entries.any { it.name == "测试新文件夹" && it.isDirectory })
    }

    @Test
    fun renameUpdatesEntryAndRejectsIllegalName() {
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        val note = c.entries.first { it.name == "会议纪要-1204.txt" }
        c.requestRename(note)
        val blank = c.submitRename(note, "   ")
        assertTrue(blank is FileNameValidation.Blank)
        val ok = c.submitRename(note, "会议纪要-1205.txt")
        assertEquals(FileNameValidation.Valid, ok)
        assertTrue(c.entries.any { it.name == "会议纪要-1205.txt" })
        assertFalse(c.entries.any { it.name == "会议纪要-1204.txt" })
    }

    @Test
    fun deleteRemovesEntryAfterConfirm() {
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        val target = c.entries.first { it.name == "README.md" }
        c.requestDeleteConfirm(target)
        assertTrue(c.dialog is CabinetDialog.DeleteConfirm)
        c.confirmDelete(target)
        assertNull(c.dialog)
        assertFalse(c.entries.any { it.id == target.id })
        assertEquals("已永久删除", c.toast)
    }

    @Test
    fun backNavigationPriorityDialogMenuPreviewRouteThenRoot() {
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        val pdf = c.entries.first { it.name == "空间文件柜-功能清单.pdf" }

        // 对话框优先。
        c.requestDeleteConfirm(pdf)
        assertTrue(c.handleSpatialBack())
        assertNull(c.dialog)

        // 上下文菜单次之。
        c.showContextMenu(pdf)
        assertTrue(c.handleSpatialBack())
        assertNull(c.contextMenuEntry)

        // W2 打开时 Back 先关 W2（经注册的 closer）。
        c.openPreview(pdf)
        assertTrue(c.previewWindowOpen)
        var closed = false
        c.previewWindowCloser = { closed = true; c.closePreview() }
        assertTrue(c.handleSpatialBack())
        assertTrue(closed)
        assertNull(c.preview)
        assertFalse(c.previewWindowOpen)
        c.previewWindowCloser = null

        // W1 子路由回退。
        c.openRoute(CabinetRoute.SMB_FORM)
        assertEquals(CabinetRoute.SMB_FORM, c.route)
        assertTrue(c.handleSpatialBack())
        assertEquals(CabinetRoute.BROWSE, c.route)

        // 根页（源根目录、路由根）返回 false，由 Activity finish。
        assertFalse(c.handleSpatialBack())
    }

    @Test
    fun previewInfoCardBackClosesCardBeforeWindow() {
        // Item 1（interaction Q20 / glass 问题 17）：W2 信息卡打开时，首次返回只关
        // 信息卡（previewInfoOpen=false），W2 窗口与注册 closer 都不动；第二次返回
        // 才经 previewWindowCloser 关窗。
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        val pdf = c.entries.first { it.name == "空间文件柜-功能清单.pdf" }
        c.openPreview(pdf)
        assertTrue(c.previewWindowOpen)
        c.previewInfoOpen = true
        var closed = false
        c.previewWindowCloser = { closed = true; c.closePreview() }

        assertTrue(c.handleSpatialBack())
        assertFalse(c.previewInfoOpen)
        assertFalse("first back must not close the W2 window", closed)
        assertTrue(c.previewWindowOpen)
        assertNotNull(c.preview)

        assertTrue(c.handleSpatialBack())
        assertTrue("second back must invoke the registered window closer", closed)
        assertFalse(c.previewWindowOpen)
        assertNull(c.preview)
        c.previewWindowCloser = null
    }

    @Test
    fun smbFullWidthPeriodIsDetectedAndReplaced() {
        val c = controller()
        c.openSmbFormForAdd()
        c.updateSmbForm { SmbForm(host = "nas。demo", portText = "445", share = "公共") }
        c.showSmbValidation()
        assertTrue(c.smbIssues.any { it.code == SmbIssueCode.HOST_FULL_WIDTH_PERIOD })
        c.replaceFullWidthPeriod()
        assertEquals("nas.demo", c.smbForm.host)
        assertTrue(c.smbIssues.none { it.code == SmbIssueCode.HOST_FULL_WIDTH_PERIOD })
    }

    @Test
    fun smbOutcomeClassifierMapsDemoKeywordsToAdviceCategories() {
        val c = controller()
        fun outcome(host: String = "", user: String = "", share: String = "", password: String = "") =
            c.simulateSmbOutcome(SmbForm(host = host, username = user, share = share, password = password))
        assertEquals(SmbConnectError.NETWORK_UNAVAILABLE, outcome(host = "no-net.local"))
        assertEquals(SmbConnectError.TCP_UNREACHABLE_OR_TIMEOUT, outcome(host = "nas-off.local"))
        assertEquals(SmbConnectError.TCP_UNREACHABLE_OR_TIMEOUT, outcome(host = "timeout.demo"))
        assertEquals(SmbConnectError.NEGOTIATION_FAILED, outcome(host = "smb1.nas"))
        assertEquals(SmbConnectError.AUTH_FAILED, outcome(host = "nas.demo", user = "wrong"))
        assertEquals(SmbConnectError.AUTH_FAILED, outcome(host = "nas.demo", password = "wrong"))
        assertEquals(SmbConnectError.SHARE_NOT_FOUND, outcome(host = "nas.demo", share = "missing-share"))
        assertNull(outcome(host = "nas.demo", share = "公共", user = "demo"))
    }

    @Test
    fun smbSaveAddsServerAndSourceAndReturnsToBrowse() {
        val c = controller()
        c.openSmbFormForAdd()
        c.updateSmbForm {
            it.copy(host = "new-nas.demo", share = "share", username = "alice", remark = "测试 NAS")
        }
        val saved = c.saveSmbServer()
        assertNotNull(saved)
        assertEquals("测试 NAS", saved!!.remark)
        assertTrue(c.smbSavedServers.any { it.id == saved.id })
        assertTrue(c.sources.any { it.config.id == "smb:${saved.id}" })
        assertEquals(CabinetRoute.BROWSE, c.route)
        assertEquals("smb:${saved.id}", c.activeSourceId)
    }

    @Test
    fun transfersSeedCancelRetryAndDemoProgress() {
        val c = controller()
        c.seedTransfers()
        assertEquals(5, c.transfers.size)
        val queued = c.transfers.first { it.id == "tr-dl-mp4" }
        assertEquals(io.github.boulea7.spatialfiles.core.model.TransferState.QUEUED, queued.state)
        c.cancelTransfer("tr-dl-mp4")
        assertEquals(
            io.github.boulea7.spatialfiles.core.model.TransferState.CANCELLED,
            c.transfers.first { it.id == "tr-dl-mp4" }.state,
        )
        val failed = c.transfers.first { it.id == "tr-copy-pdf" }
        assertEquals(io.github.boulea7.spatialfiles.core.model.TransferState.FAILED, failed.state)
        c.retryTransfer("tr-copy-pdf")
        val retried = c.transfers.first { it.id == "tr-copy-pdf" }
        assertEquals(io.github.boulea7.spatialfiles.core.model.TransferState.QUEUED, retried.state)
        assertEquals(0L, retried.bytesDone)

        // 演示节拍推进 RUNNING 任务直至完成。
        var now = CabinetFixtures.FIXED_NOW_MS
        repeat(8) {
            now += 900
            c.advanceDemoTransfers(now)
        }
        val pdfDownload = c.transfers.first { it.id == "tr-dl-pdf" }
        assertEquals(io.github.boulea7.spatialfiles.core.model.TransferState.COMPLETED, pdfDownload.state)
        assertEquals(pdfDownload.bytesTotal, pdfDownload.bytesDone)
    }

    @Test
    fun copyMoveConfirmEnqueuesCopyTransferAndClosesDialog() {
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        val entry = c.entries.first { it.name == "README.md" }
        c.requestCopyMove(entry, move = false)
        assertTrue(c.dialog is CabinetDialog.CopyMove)
        val task = c.confirmCopyMove(
            entry = entry,
            move = false,
            targetSourceId = CabinetFixtures.gazedropSourceId(),
            targetPath = "",
            policy = FileCabinetController.NamePolicy.RENAME,
        )
        assertEquals(io.github.boulea7.spatialfiles.core.model.TransferDirection.COPY, task.direction)
        assertTrue(task.targetRef.startsWith(CabinetFixtures.gazedropSourceId()))
        assertNull(c.dialog)
        assertTrue(c.transfers.any { it.id == task.id })
    }

    @Test
    fun w1DragDropEquivalentCopyRunsRealFixtureCopyToGazeDrop() {
        // Item 1 W1 长按拖拽整理的控制器等价路径：拖拽松手 =
        // confirmCopyMove(move=false, targetSourceId=GazeDrop, targetPath="", RENAME)。
        // 必须产生 COPY 任务，且复用真实复制链路把 README.md → README-copy.md
        // 复制进 GazeDrop 夹具来源；拖拽是复制语义，源文件保留在本地来源。
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        val entry = c.entries.first { it.name == "README.md" }

        val task = c.confirmCopyMove(
            entry = entry,
            move = false,
            targetSourceId = CabinetFixtures.gazedropSourceId(),
            targetPath = "",
            policy = FileCabinetController.NamePolicy.RENAME,
        )

        assertEquals(io.github.boulea7.spatialfiles.core.model.TransferDirection.COPY, task.direction)
        awaitTransferTerminal(c, task.id)
        assertEquals(
            io.github.boulea7.spatialfiles.core.model.TransferState.COMPLETED,
            c.transfers.first { it.id == task.id }.state,
        )

        c.selectSource(CabinetFixtures.gazedropSourceId())
        assertTrue(
            "drag copy should land as README-copy.md in GazeDrop root",
            c.entries.any { it.name == "README-copy.md" },
        )

        c.selectSource(CabinetFixtures.localSourceId())
        assertTrue("copy (not move) must keep the source file", c.entries.any { it.name == "README.md" })
        c.shutdown()
    }

    /** 轮询等待传输任务进入终态（夹具复制在 IO 协程异步执行）；超时抛断言。 */
    private fun awaitTransferTerminal(c: FileCabinetController, id: String) {
        val deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10)
        while (System.nanoTime() < deadline) {
            val task = c.transfers.firstOrNull { it.id == id }
            if (task != null && task.isTerminal) return
            Thread.sleep(2)
        }
        throw AssertionError("transfer $id did not reach terminal state; last=${c.transfers.firstOrNull { it.id == id }}")
    }

    @Test
    fun previewRoutingAndImageZoomBounds() {
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        val image = c.entries.first { it.name == "海报初稿.png" }
        c.openPreview(image)
        assertEquals(io.github.boulea7.spatialfiles.core.preview.PreviewKind.IMAGE, c.preview!!.kind)
        c.zoomImageBy(10f)
        assertEquals(4f, c.imageZoom, 0.001f)
        c.zoomImageBy(0.01f)
        assertEquals(0.5f, c.imageZoom, 0.001f)
        c.resetImageView()
        assertEquals(1f, c.imageZoom, 0.001f)
        c.rotateImage()
        assertEquals(90, c.imageRotationDegrees)
        c.closePreview()
        assertNull(c.preview)
    }

    @Test
    fun pdfPageCountComesFromRendererAndClamps() {
        val c = controller()
        c.selectSource(CabinetFixtures.localSourceId())
        val pdf = c.entries.first { it.name == "空间文件柜-功能清单.pdf" }
        c.openPreview(pdf)
        // 旧的文件名硬编码（含「30」→30，否则 12）已删除：打开时页数为 1，等待渲染器回填。
        assertEquals(1, c.pdfPageCount)

        c.applyPdfPageCount(12)
        assertEquals(12, c.pdfPageCount)
        c.pdfNextPage()
        assertEquals(2, c.pdfPage)
        repeat(10) { c.pdfNextPage() }
        assertEquals(12, c.pdfPage)
        // 到达末页后再翻保持 12。
        c.pdfNextPage()
        assertEquals(12, c.pdfPage)
        c.pdfPrevPage()
        assertEquals(11, c.pdfPage)

        // 真实页数回填变小（如只有 3 页）时，当前页被钳到合法区间。
        c.applyPdfPageCount(3)
        assertEquals(3, c.pdfPageCount)
        assertEquals(3, c.pdfPage)
    }
}
