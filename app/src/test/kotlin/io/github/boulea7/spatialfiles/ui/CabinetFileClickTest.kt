package io.github.boulea7.spatialfiles.ui

import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.state.CabinetFixtures
import io.github.boulea7.spatialfiles.state.FileCabinetController
import io.github.boulea7.spatialfiles.state.FilesActions
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * [handleFileClick] 外部打开分支的成败反馈测试（Item 3 / interaction Q17 /
 * SPEC §4.1-15、F6.3）：夹具「产品演示.mp4」路由为 EXTERNAL（VIDEO，非内置预览），
 * 假 [FilesActions] 分别返回 false / true，断言控制器 toast 为
 * 「没有可用的应用打开…」或「正在用其他应用打开…」，且 openExternal 恰好调用一次。
 *
 * 纯 JVM：控制器 Compose snapshot 状态在 JUnit 下可读写（与 FileCabinetControllerTest 同）。
 */
class CabinetFileClickTest {

    private fun controller(): FileCabinetController = FileCabinetController().apply {
        // 与截图 / 控制器测试同一工厂：Unconfined 使 selectSource 后 entries 同步就绪。
        browseDispatcher = Dispatchers.Unconfined
        selectSource(CabinetFixtures.localSourceId())
    }

    /** 记录 openExternal 调用并按 [externalResult] 返回成败的最小 Actions 假实现。 */
    private class FakeExternalActions(private val externalResult: Boolean) : FilesActions {
        var externalCalls: Int = 0
            private set
        var lastExternalEntry: FileEntry? = null
            private set

        override fun commit() = Unit
        override fun select() = Unit
        override fun destructive() = Unit
        override fun close() = Unit
        override fun openPreviewWindow() = Unit
        override fun closePreviewWindow() = Unit

        override fun openExternal(entry: FileEntry): Boolean {
            externalCalls += 1
            lastExternalEntry = entry
            return externalResult
        }

        override fun diagnoseNetSight() = Unit
    }

    @Test
    fun externalClickFailureShowsUnavailableToastWithoutFakeSuccess() {
        val c = controller()
        val mp4 = c.entries.first { it.name == "产品演示.mp4" }
        val actions = FakeExternalActions(externalResult = false)

        handleFileClick(mp4, c, actions)

        assertEquals("openExternal must be invoked exactly once", 1, actions.externalCalls)
        assertSame(mp4, actions.lastExternalEntry)
        assertEquals(
            FilesI18nFormat(c.copy.statusExternalUnavailablePattern, mp4.name),
            c.toast,
        )
        // 失败文案不得是「正在用其他应用打开」的假成功提示。
        assertEquals("没有可用的应用打开「产品演示.mp4」", c.toast)
    }

    @Test
    fun externalClickSuccessShowsRequestedToast() {
        val c = controller()
        val mp4 = c.entries.first { it.name == "产品演示.mp4" }
        val actions = FakeExternalActions(externalResult = true)

        handleFileClick(mp4, c, actions)

        assertEquals(1, actions.externalCalls)
        assertSame(mp4, actions.lastExternalEntry)
        assertEquals(
            FilesI18nFormat(c.copy.statusExternalRequestedPattern, mp4.name),
            c.toast,
        )
        assertEquals("正在用其他应用打开「产品演示.mp4」…", c.toast)
    }
}
