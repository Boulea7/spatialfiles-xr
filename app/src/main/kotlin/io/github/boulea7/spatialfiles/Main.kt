package io.github.boulea7.spatialfiles

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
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
import io.github.boulea7.spatialfiles.ui.LocalImageBitmapLoader
import io.github.boulea7.spatialfiles.ui.LocalPdfPageLoader
import io.github.boulea7.spatialfiles.ui.PreviewWindowContent
import io.github.boulea7.spatialfiles.platform.preview.AndroidImageBitmapLoader
import io.github.boulea7.spatialfiles.platform.preview.AndroidPdfPageLoader
import androidx.compose.ui.unit.dp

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
    val context = LocalContext.current
    val actions = remember(controller, haptic, audio, navigator, context) {
        ProductionFilesActions(controller, haptic, audio, navigator, context)
    }
    DisposableEffect(actions) {
        controller.previewWindowCloser = { actions.closePreviewWindow() }
        onDispose { controller.previewWindowCloser = null }
    }
    // 外部 VIEW/SEND Intent（GazeDrop / 分享直达）在控制器置 openWindowTick 后，
    // 由 W1 根组合幂等打开固定 id W2（冷启动首帧也会执行一次）。
    LaunchedEffect(controller.openWindowTick) {
        if (controller.openWindowTick > 0) actions.openPreviewWindow()
    }
    // W1 网格/列表缩略图走真实 ContentResolver 位图链路（IO 采样 + LruCache）。
    val imageLoader = remember(context) { AndroidImageBitmapLoader(context.applicationContext) }
    CompositionLocalProvider(LocalImageBitmapLoader provides imageLoader) {
        CabinetScreen(controller = controller, actions = actions)
    }
}

/** W2 根：独立的触觉/音效/导航绑定；传输进度由控制器真实复制协程 / TransferQueue 驱动。 */
@Composable
private fun PreviewWindowHost() {
    val controller = FileCabinetController.shared
    val haptic = rememberSpatialHapticFeedback()
    val audio = rememberSpatialAudioCuePlayer()
    val navigator = LocalSpatialNavigator.current
    val context = LocalContext.current
    val actions = remember(controller, haptic, audio, navigator, context) {
        ProductionFilesActions(controller, haptic, audio, navigator, context)
    }
    // W2 大图舞台共用真实位图加载端口；PDF 舞台共用 PdfRenderer 逐页加载端口。
    val imageLoader = remember(context) { AndroidImageBitmapLoader(context.applicationContext) }
    val pdfLoader = remember(context) { AndroidPdfPageLoader(context.applicationContext) }
    CompositionLocalProvider(
        LocalImageBitmapLoader provides imageLoader,
        LocalPdfPageLoader provides pdfLoader,
    ) {
        PreviewWindowContent(
            controller = controller,
            actions = actions,
            onClose = { actions.closePreviewWindow() },
        )
    }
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
    private val context: Context,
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

    override fun openExternal(entry: FileEntry): Boolean {
        // F6.3 / §4.1-15：真实 SAF 条目 id 即 DocumentFile content URI（应用持有持久授权，
        // 可转发临时读授权）；transfers/cache 桥接文件未来经 FileProvider authority 生成
        // content://。带 FLAG_GRANT_READ_URI_PERMISSION 发 ACTION_VIEW，系统选择器列出
        // 兼容播放器（含 OpenStereoPlayer，若已安装）；无匹配时由系统提示。
        // Item 3：URI 无法解析或 startActivity 抛异常时返回 false，由 UI 给
        // 「没有可用的应用打开…」反馈，不再无条件显示「正在用其他应用打开」。
        val uri = resolveExternalUri(entry) ?: return false
        val mime = entry.mimeHint
            ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()
            ?: "*/*"
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(viewIntent, controller.copy.actionOpenExternal).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    /** 把条目解析为可授予读权限的 content/file URI；夹具演示条目无真实 backing 文件时返回 null。 */
    private fun resolveExternalUri(entry: FileEntry): Uri? {
        val id = entry.id
        return when {
            id.startsWith("content://") || id.startsWith("file://") -> Uri.parse(id)
            else -> null
        }
    }

    override fun diagnoseNetSight() {
        // F6.3：探测 dev.netsight.mr 并发约定 Intent；未安装时屏幕已展示自查清单。
        controller.showToast(controller.copy.smbNetSightUnavailable)
    }
}
