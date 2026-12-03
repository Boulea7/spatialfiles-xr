package io.github.boulea7.spatialfiles

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize
import com.pico.spatial.ui.foundation.dsl.WorldScale
import com.pico.spatial.ui.platform.LocalControllerHapticConfiguration
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.SpatialNavigator
import com.pico.spatial.ui.platform.resize.ContainerResizeType
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.spatial.SpatialAudioCuePlayer
import io.github.boulea7.spatialfiles.spatial.SpatialHapticFeedback
import io.github.boulea7.spatialfiles.spatial.ZeroHoverBuzzHapticConfiguration
import io.github.boulea7.spatialfiles.spatial.rememberSpatialAudioCuePlayer
import io.github.boulea7.spatialfiles.spatial.rememberSpatialHapticFeedback
import io.github.boulea7.spatialfiles.state.FileCabinetController
import io.github.boulea7.spatialfiles.state.FilesActions
import io.github.boulea7.spatialfiles.ui.CabinetScreen
import io.github.boulea7.spatialfiles.ui.FilesTextDensity
import io.github.boulea7.spatialfiles.ui.PreviewWindowContent
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** 独立第二窗口固定 id（SPEC §4.1-2：W2 幂等路由，禁止每次点击 new 容器）。 */
const val PREVIEW_WINDOW_ID: String = FileCabinetController.PREVIEW_WINDOW_ID

/**
 * SpatialFiles 窗口图（由 `SpatialApplication` 的 `launch(::mainApp)` 构建）：
 *
 * 1. [DefaultWindowContainer]：W1 文件柜主窗（Manifest meta `MainPlanarWindow`，
 *    1120×680dp Planar；SPEC 目标 1280×800 留待真机联调回写），承载源导航、
 *    文件网格/列表、面包屑、SMB 表单与设置全部 W1 内路由；
 * 2. [WindowContainer] id=[PREVIEW_WINDOW_ID]：W2 预览/传输独立 Planar 窗
 *    （920×780dp，最小 560×560），运行时由 W1 经 `LocalSpatialNavigator`
 *    幂等打开，与 W1 共享 [FileCabinetController.shared]，预览与传输实时同步。
 *
 * 两窗都注入 ZeroHoverBuzz 触觉配置（hover/press/step 全 None）与三档字号密度。
 */
fun mainApp(scope: SpatialAppScope) = with(scope) {
    DefaultWindowContainer {
        PicoTheme {
            CompositionLocalProvider(
                LocalControllerHapticConfiguration provides ZeroHoverBuzzHapticConfiguration,
            ) {
                FilesTextDensity(FileCabinetController.shared) {
                    FilesWorkspaceRoot()
                }
            }
        }
    }

    WindowContainer(
        id = PREVIEW_WINDOW_ID,
        resizeType = ContainerResizeType.Automatic,
        defaultSize = WindowContainerSize(width = 920.dp, height = 780.dp, depth = 0.dp),
        form = Form.Planar,
        worldScale = WorldScale.Dynamic,
        enableMaterialBackground = true,
    ) {
        PicoTheme {
            CompositionLocalProvider(
                LocalControllerHapticConfiguration provides ZeroHoverBuzzHapticConfiguration,
            ) {
                FilesTextDensity(FileCabinetController.shared) {
                    PreviewWindowHost()
                }
            }
        }
    }
}

/** W1 根：绑定触觉/音效/导航动作端口，注册系统返回所需的 W2 关闭钩子。 */
@Composable
private fun FilesWorkspaceRoot() {
    val controller = FileCabinetController.shared
    val haptic = rememberSpatialHapticFeedback()
    val audio = rememberSpatialAudioCuePlayer()
    val navigator = LocalSpatialNavigator.current
    val actions = remember(controller, haptic, audio, navigator) {
        ProductionFilesActions(controller, haptic, audio, navigator)
    }
    DisposableEffect(actions) {
        controller.previewWindowCloser = { actions.closePreviewWindow() }
        onDispose { controller.previewWindowCloser = null }
    }
    CabinetScreen(controller = controller, actions = actions)
}

/** W2 根：独立的触觉/音效/导航绑定，并启动 UI 切片的传输演示节拍。 */
@Composable
private fun PreviewWindowHost() {
    val controller = FileCabinetController.shared
    val haptic = rememberSpatialHapticFeedback()
    val audio = rememberSpatialAudioCuePlayer()
    val navigator = LocalSpatialNavigator.current
    val actions = remember(controller, haptic, audio, navigator) {
        ProductionFilesActions(controller, haptic, audio, navigator)
    }
    // 演示节拍仅在生产窗口运行；JVM 截图直接渲染 PreviewWindowContent，不启动。
    // 数据切片接入后由 TransferManager 的真实 IO 进度回调驱动。
    LaunchedEffect(Unit) {
        while (true) {
            delay(900)
            controller.advanceDemoTransfers()
        }
    }
    PreviewWindowContent(
        controller = controller,
        actions = actions,
        onClose = { actions.closePreviewWindow() },
    )
}

/**
 * 生产环境 [FilesActions]：把屏幕提交动作接到模板已验证的 Spatial 触觉 / 音效
 * 与 SpatialNavigator 窗口路由。触觉与音效各自受设置开关门控；音频统一走
 * 唯一的捏合确认音（SPEC §8：无第二音效、无 hover 声）。
 */
private class ProductionFilesActions(
    private val controller: FileCabinetController,
    private val haptic: SpatialHapticFeedback,
    private val audio: SpatialAudioCuePlayer,
    private val navigator: SpatialNavigator,
) : FilesActions {

    override fun commit() {
        if (controller.hapticsEnabled) haptic.commitPinch()
        if (controller.audioEnabled) audio.playCommitCue()
    }

    override fun select() {
        if (controller.hapticsEnabled) haptic.confirmSelection()
        if (controller.audioEnabled) audio.playCommitCue()
    }

    override fun destructive() {
        if (controller.hapticsEnabled) haptic.destructiveConfirm()
        if (controller.audioEnabled) audio.playCommitCue()
    }

    override fun close() {
        if (controller.hapticsEnabled) haptic.confirmSelection()
        if (controller.audioEnabled) audio.playCommitCue()
    }

    override fun openPreviewWindow() {
        runCatching {
            navigator.openWindowContainer(PREVIEW_WINDOW_ID, PREVIEW_WINDOW_ID, Bundle())
        }
    }

    override fun closePreviewWindow() {
        runCatching {
            navigator.closeWindowContainer(PREVIEW_WINDOW_ID, PREVIEW_WINDOW_ID)
        }
        controller.closePreview()
    }

    override fun openExternal(entry: FileEntry) {
        // F6.3 / §4.1-15：经 FileProvider（cache/shared、files/transfers）或 SAF
        // 持久 URI 生成 content:// + FLAG_GRANT_READ_URI_PERMISSION 发 ACTION_VIEW，
        // 优先 OpenStereoPlayer，无匹配弹系统选择器。数据切片接入；UI 已给状态行。
    }

    override fun diagnoseNetSight() {
        // F6.3：探测 dev.netsight.mr 并发约定 Intent；未安装时屏幕已展示自查清单。
        controller.showToast(controller.copy.smbNetSightUnavailable)
    }
}
