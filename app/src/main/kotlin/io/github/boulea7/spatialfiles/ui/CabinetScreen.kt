package io.github.boulea7.spatialfiles.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.design.TextFieldDefaults
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.*
import com.pico.spatial.ui.design.icons.filled.*
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import io.github.boulea7.spatialfiles.core.i18n.CoreI18n
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.model.SortField
import io.github.boulea7.spatialfiles.core.model.SourceAvailability
import io.github.boulea7.spatialfiles.core.model.SourceRuntime
import io.github.boulea7.spatialfiles.core.path.FileNameValidation
import io.github.boulea7.spatialfiles.core.path.PathUtils
import io.github.boulea7.spatialfiles.core.preview.PreviewKind
import io.github.boulea7.spatialfiles.core.preview.TypeRouter
import io.github.boulea7.spatialfiles.core.stats.ByteFormat
import io.github.boulea7.spatialfiles.icons.FilesIcons
import io.github.boulea7.spatialfiles.state.CabinetDialog
import io.github.boulea7.spatialfiles.state.CabinetRoute
import io.github.boulea7.spatialfiles.state.FileCabinetController
import io.github.boulea7.spatialfiles.state.FilesActions
import io.github.boulea7.spatialfiles.state.SourceTitles
import io.github.boulea7.spatialfiles.state.ViewMode
import io.github.boulea7.spatialfiles.tokens.SpatialTokens
import io.github.boulea7.spatialfiles.tokens.spatialGlassSurface
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * W1 文件柜主窗的完整内容树（生产 `DefaultWindowContainer` 与 JVM 截图测试共用；
 * Spatial 窗口宿主 / 导航 / 触觉音效 CompositionLocal 不进 JVM 树）。
 */
@Composable
internal fun CabinetScreen(
    controller: FileCabinetController,
    actions: FilesActions,
    modifier: Modifier = Modifier,
) {
    // W1 长按拖拽整理状态在根组合持有：根 Box 末尾的拖拽阴影 overlay 与
    // CabinetBrowse 内的来源栏 / 文件卡片共享同一份（同窗口 W1 DnD；跨窗 DnD skipped）。
    val w1Drag = remember { W1DragState() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(SpatialTokens.WindowPadding)
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusWindow),
                fill = SpatialTokens.GlassWindow,
                opaque = controller.opaqueSurfaces,
            )
            .padding(SpatialTokens.WindowPadding),
    ) {
        when (controller.route) {
            CabinetRoute.BROWSE -> CabinetBrowse(controller, actions, w1Drag)
            CabinetRoute.SMB_FORM -> SmbFormScreen(controller, actions)
            CabinetRoute.SETTINGS -> SettingsScreen(controller, actions)
        }
        CabinetOverlays(controller, actions)
        W1DragShadowOverlay(w1Drag)
    }
}

/**
 * W1 同窗口长按拖拽整理状态（交互 Q1+C2，依据 docs/SPEC.md:124 F6.2、:92 F2.3）。
 *
 * 仅覆盖「主窗口内长按非目录文件卡片 → 拖到左侧来源行 → 松手复制到该来源根」：
 * - [payload] 为被拖拽文件；[shadowOffset] 是拖拽阴影在根布局坐标系中的锚点；
 * - [overSourceId] 是当前命中的来源行 id（驱动来源栏 2dp Accent 落点高亮）；
 * - [cardBounds] / [sourceBounds] 记录卡片与来源行的 `boundsInRoot()` 矩形。
 *
 * 字段按任务约定：snapshot state 用 mutableStateOf，矩形表为普通 map（布局回调
 * 高频写入，不进 snapshot）。手势回调在 Compose 主线程更新；松手走
 * [FileCabinetController.confirmCopyMove] 的复制链路（move=false + RENAME），
 * 拖拽语义永远是跨来源复制，不触发移动删源。
 */
private class W1DragState {
    var payload by mutableStateOf<FileEntry?>(null)
    var shadowOffset by mutableStateOf(Offset.Zero)
    var overSourceId by mutableStateOf<String?>(null)

    val cardBounds = mutableMapOf<String, Rect>()
    val sourceBounds = mutableMapOf<String, Rect>()

    /** 长按起拖：记录载荷并把阴影锚点放到手指按下处（卡片本地坐标 + 卡片根坐标原点）。 */
    fun begin(entry: FileEntry, startLocal: Offset, cardTopLeftInRoot: Offset) {
        payload = entry
        shadowOffset = cardTopLeftInRoot + startLocal
        overSourceId = null
    }

    /** 拖动中：[pointerInRoot] 为 `卡片根原点 + change.position` 的根坐标系指针点。 */
    fun move(pointerInRoot: Offset) {
        shadowOffset = pointerInRoot
        overSourceId = hitTestSource(sourceBounds, pointerInRoot)
    }

    /** 松手：命中来源则建复制任务；无论是否命中都清空拖拽瞬态。 */
    fun finish(controller: FileCabinetController, actions: FilesActions) {
        val entry = payload
        val targetSourceId = overSourceId
        payload = null
        overSourceId = null
        if (entry != null && targetSourceId != null) {
            actions.commit()
            controller.confirmCopyMove(
                entry = entry,
                move = false,
                targetSourceId = targetSourceId,
                targetPath = "",
                policy = FileCabinetController.NamePolicy.RENAME,
            )
        }
    }

    /** 手势取消（如手势被父级拦截）：只清瞬态，不建任务。 */
    fun cancel() {
        payload = null
        overSourceId = null
    }
}

/** 拖拽阴影尺寸（dp）/ 放大 / 不透明度（任务约定 168dp、scale 1.05、alpha .96）。 */
private const val W1_DRAG_SHADOW_WIDTH_DP: Int = 168
private const val W1_DRAG_SHADOW_SCALE: Float = 1.05f
private const val W1_DRAG_SHADOW_ALPHA: Float = 0.96f

/**
 * 根 Box 末尾的拖拽阴影 overlay：[W1DragState.payload] 非空时在 [W1DragState.shadowOffset]
 * 渲染简化玻璃卡（类型瓷砖 + 文件名），不接点击 / 手势——拖拽手势仍由原卡片的
 * `detectDragGesturesAfterLongPress` 持有。容器铺满根 Box 内容区，用自身
 * `positionInRoot()` 把 boundsInRoot 坐标系的锚点换算成容器内偏移（根 Box 双层
 * WindowPadding 不影响定位正确性）。
 */
@Composable
private fun W1DragShadowOverlay(drag: W1DragState) {
    val entry = drag.payload ?: return
    var containerCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { containerCoordinates = it },
    ) {
        val originInRoot = containerCoordinates?.positionInRoot() ?: Offset.Zero
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (drag.shadowOffset.x - originInRoot.x).roundToInt(),
                        y = (drag.shadowOffset.y - originInRoot.y).roundToInt(),
                    )
                }
                .width(W1_DRAG_SHADOW_WIDTH_DP.dp)
                .graphicsLayer {
                    scaleX = W1_DRAG_SHADOW_SCALE
                    scaleY = W1_DRAG_SHADOW_SCALE
                    alpha = W1_DRAG_SHADOW_ALPHA
                }
                .clip(RoundedCornerShape(SpatialTokens.RadiusPanel))
                .spatialGlassSurface(
                    shape = RoundedCornerShape(SpatialTokens.RadiusPanel),
                    fill = SpatialTokens.GlassWindowStrong,
                    // 拖拽阴影是浮在列表上的瞬态卡：始终实底，避免与下方卡片叠色。
                    opaque = true,
                )
                .padding(SpatialTokens.Space3),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
            ) {
                FileTypeTile(entry, size = 40.dp)
                Text(
                    text = entry.name,
                    fontSize = SpatialTokens.BodySmSize,
                    fontWeight = SpatialTokens.StrongWeight,
                    color = SpatialTokens.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

// ----------------------------------------------------------------------
// 浏览主区：顶部品牌栏 + 左源导航 + 右文件区
// ----------------------------------------------------------------------

@Composable
private fun CabinetBrowse(controller: FileCabinetController, actions: FilesActions, w1Drag: W1DragState) {
    val copy = controller.copy
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin)) {
        CabinetHeader(controller, actions)
        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin)) {
            SourceRail(controller, actions, w1Drag)
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                val source = controller.activeSource
                if (source == null) {
                    FirstRunGuide(
                        controller = controller,
                        onChooseFolder = {
                            // 重新发起选择前清掉上一次「已取消」行内提示。
                            controller.clearGuideCancelled()
                            actions.commit()
                            val activity = context.findLaunchActivity()
                            if (activity != null) {
                                // 来源授权专用入口：选择器定位 Download + 持久权限 + 文档名解析 + 按类型替换来源。
                                activity.launchSourceTreePicker()
                            } else {
                                controller.onSafTreeResult(null)
                            }
                        },
                    )
                } else {
                    CabinetPane(controller, actions, w1Drag)
                }
            }
        }
    }
}

@Composable
private fun CabinetHeader(controller: FileCabinetController, actions: FilesActions) {
    val copy = controller.copy
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(SpatialTokens.RadiusTile))
                .background(SpatialTokens.AccentSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(FilesIcons.Cabinet, contentDescription = null, tint = SpatialTokens.AccentInk, modifier = Modifier.size(30.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = copy.brandName,
                fontSize = SpatialTokens.TitleSize,
                fontWeight = SpatialTokens.StrongWeight,
                color = SpatialTokens.TextPrimary,
            )
            Text(
                text = copy.brandTagline,
                fontSize = SpatialTokens.MetaSize,
                fontWeight = SpatialTokens.RegularWeight,
                color = SpatialTokens.TextMuted,
                maxLines = 1,
            )
        }
        FilesButton(
            text = copy.langToggleShort,
            onClick = {
                actions.select()
                controller.toggleLocale()
            },
            tone = FilesTone.SECONDARY,
            leadingIcon = FilesIcons.Globe,
            contentDescription = copy.settingsLanguage,
        )
        FilesIconButton(
            icon = PicoIcons.Filled.Gear,
            contentDescription = copy.settingsEntry,
            onClick = {
                actions.select()
                controller.openRoute(CabinetRoute.SETTINGS)
            },
        )
    }
}

// ----------------------------------------------------------------------
// 左窗：源导航（本地 / GazeDrop / USB / SMB + 添加服务器 + 设置）
// ----------------------------------------------------------------------

@Composable
private fun SourceRail(controller: FileCabinetController, actions: FilesActions, w1Drag: W1DragState) {
    val copy = controller.copy
    Column(
        modifier = Modifier
            .width(SpatialTokens.RailWidth)
            .fillMaxHeight()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
    ) {
        Text(
            text = copy.navSources,
            modifier = Modifier.padding(horizontal = SpatialTokens.Space4, vertical = SpatialTokens.Space2),
            fontSize = SpatialTokens.MetaSize,
            fontWeight = SpatialTokens.StrongWeight,
            color = SpatialTokens.TextMuted,
        )
        controller.sources.forEach { runtime ->
            SourceRow(
                runtime = runtime,
                controller = controller,
                actions = actions,
                dropHighlight = w1Drag.overSourceId == runtime.config.id,
                onBoundsInRoot = { rect -> w1Drag.sourceBounds[runtime.config.id] = rect },
            )
        }
        Spacer(Modifier.height(SpatialTokens.Space2))
        // v1.1 预告弱提示（不可点）：SMB 表单 / 状态机代码保留为 v1.1 基础，
        // v1.0 界面没有 SMB 入口；只如实告知计划，不提供死路按钮。
        SmbComingHintRow(copy.navSmbComing)
        // v1.0 按 docs/SPEC.md §4.2 回退闸门移除「添加 SMB 服务器」入口（SMB 顺延 v1.1）；
        // SMB 表单与状态机代码保留在 SmbScreen / Controller 中作为 v1.1 预研。
        RailActionRow(
            icon = PicoIcons.Filled.Gear,
            label = copy.navSettings,
            onClick = {
                actions.select()
                controller.openRoute(CabinetRoute.SETTINGS)
            },
        )
    }
}

/** 来源栏底部的 SMB v1.1 计划弱提示：20dp 服务器线性图标 + MetaSize 弱化文案，不可点。 */
@Composable
private fun SmbComingHintRow(label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpatialTokens.Space4, vertical = SpatialTokens.Space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        Icon(
            FilesIcons.Server,
            contentDescription = null,
            tint = SpatialTokens.TextMuted,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            fontSize = SpatialTokens.MetaSize,
            fontWeight = SpatialTokens.RegularWeight,
            color = SpatialTokens.TextMuted,
        )
    }
}

@Composable
private fun SourceRow(
    runtime: SourceRuntime,
    controller: FileCabinetController,
    actions: FilesActions,
    dropHighlight: Boolean = false,
    onBoundsInRoot: (Rect) -> Unit = {},
) {
    val copy = controller.copy
    val selected = controller.activeSourceId == runtime.config.id
    val selectable = controller.isSourceSelectable(runtime)
    val displayName = SourceTitles.displayName(runtime.config, copy)
    val (tileBg, tileInk, icon) = sourceTile(runtime)
    val statusLabel = when (runtime.availability) {
        SourceAvailability.READY -> copy.sourceReady
        SourceAvailability.AUTHORIZATION_REQUIRED -> copy.sourceAuthRequired
        SourceAvailability.UNPLUGGED -> copy.sourceUnplugged
        SourceAvailability.OFFLINE -> copy.sourceOffline
        SourceAvailability.CREDENTIALS_UNAVAILABLE -> copy.sourceCredentialsUnavailable
        SourceAvailability.UNAVAILABLE -> copy.sourceOffline
    }
    val statusColor = when (runtime.availability) {
        SourceAvailability.READY -> SpatialTokens.StatusOnline
        SourceAvailability.AUTHORIZATION_REQUIRED -> SpatialTokens.StatusWarning
        SourceAvailability.UNPLUGGED -> SpatialTokens.StatusOffline
        SourceAvailability.OFFLINE, SourceAvailability.UNAVAILABLE -> SpatialTokens.StatusError
        SourceAvailability.CREDENTIALS_UNAVAILABLE -> SpatialTokens.StatusWarning
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusPanel),
                fill = if (selected) SpatialTokens.AccentSoft else SpatialTokens.GlassCard,
                opaque = controller.opaqueSurfaces,
            )
            // W1 拖拽落点高亮（Q1/C2）：命中来源行时在玻璃表面后叠 2dp Accent 描边，
            // 与 RadiusPanel 同圆角；不改变行尺寸 / 布局，无瞬态截图帧。
            .then(
                if (dropHighlight) {
                    Modifier.border(
                        width = 2.dp,
                        color = SpatialTokens.AccentSurface,
                        shape = RoundedCornerShape(SpatialTokens.RadiusPanel),
                    )
                } else {
                    Modifier
                },
            )
            // 记录来源行根坐标系矩形，供 hitTestSource 命中测试（拖拽阴影锚点同坐标系）。
            .onGloballyPositioned { coordinates ->
                onBoundsInRoot(coordinates.boundsInRoot())
            }
            .spatialHoverEffect()
            .clickable(
                enabled = selectable,
                role = Role.Tab,
                onClickLabel = displayName,
            ) {
                actions.select()
                controller.selectSource(runtime.config.id)
            }
            .padding(SpatialTokens.Space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) SpatialTokens.AccentSurface else Color.Transparent),
        )
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(SpatialTokens.RadiusIcon))
                .background(tileBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tileInk, modifier = Modifier.size(26.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = displayName,
                fontSize = SpatialTokens.BodySize,
                fontWeight = if (selected) SpatialTokens.StrongWeight else SpatialTokens.BodyWeight,
                color = if (selectable) SpatialTokens.TextPrimary else SpatialTokens.TextMuted,
                maxLines = 1,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(statusColor),
                )
                Text(
                    text = statusLabel,
                    fontSize = SpatialTokens.CaptionSize,
                    fontWeight = SpatialTokens.BodyWeight,
                    color = statusColor,
                    maxLines = 1,
                )
                runtime.fileCount?.let { count ->
                    Text(
                        text = "· " + FilesI18nFormat(copy.sourceFileCountPattern, count),
                        fontSize = SpatialTokens.CaptionSize,
                        color = SpatialTokens.TextMuted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private data class SourceTileStyle(val bg: Color, val ink: Color, val icon: ImageVector)

@Composable
private fun sourceTile(runtime: SourceRuntime): SourceTileStyle = when (runtime.config) {
    is io.github.boulea7.spatialfiles.core.model.SourceConfig.LocalTree ->
        SourceTileStyle(SpatialTokens.TileBlueBg, SpatialTokens.TileBlueInk, PicoIcons.Outlined.Folder)
    is io.github.boulea7.spatialfiles.core.model.SourceConfig.GazeDrop ->
        SourceTileStyle(SpatialTokens.TileVioletBg, SpatialTokens.TileVioletInk, FilesIcons.Inbox)
    is io.github.boulea7.spatialfiles.core.model.SourceConfig.UsbVolume ->
        SourceTileStyle(SpatialTokens.TileGreenBg, SpatialTokens.TileGreenInk, PicoIcons.Outlined.Usb)
    is io.github.boulea7.spatialfiles.core.model.SourceConfig.Smb ->
        SourceTileStyle(SpatialTokens.TileBlueBg, SpatialTokens.TileBlueInk, FilesIcons.Server)
}

@Composable
private fun RailActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SpatialTokens.HitMin)
            .clip(RoundedCornerShape(SpatialTokens.RadiusControl))
            .spatialHoverEffect()
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = SpatialTokens.Space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        Icon(icon, contentDescription = null, tint = SpatialTokens.AccentSurface, modifier = Modifier.size(24.dp))
        Text(label, fontSize = SpatialTokens.BodySize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.AccentSurface)
    }
}

// ----------------------------------------------------------------------
// 首启授权引导（F1）
// ----------------------------------------------------------------------

@Composable
private fun FirstRunGuide(
    controller: FileCabinetController,
    onChooseFolder: () -> Unit,
) {
    val copy = controller.copy
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(SpatialTokens.Space8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(104.dp)
                .clip(RoundedCornerShape(SpatialTokens.RadiusWindow))
                .background(SpatialTokens.TileBlueBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(FilesIcons.Cabinet, contentDescription = null, tint = SpatialTokens.TileBlueInk, modifier = Modifier.size(56.dp))
        }
        Spacer(Modifier.height(SpatialTokens.GapMin))
        Text(copy.guideTitle, fontSize = SpatialTokens.DisplaySize * 0.62f, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextPrimary)
        Spacer(Modifier.height(SpatialTokens.Space4))
        Text(
            copy.guideBody,
            fontSize = SpatialTokens.BodySize,
            fontWeight = SpatialTokens.RegularWeight,
            color = SpatialTokens.TextSecondary,
        )
        Spacer(Modifier.height(SpatialTokens.Space3))
        // 三步操作指引：把「选哪里、点什么」写在首帧，消除首启死路（onboarding Q1/Q2）。
        Text(
            copy.guideSteps,
            fontSize = SpatialTokens.BodySmSize,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.TextPrimary,
        )
        Spacer(Modifier.height(SpatialTokens.SectionGap))
        FilesButton(
            text = copy.guideChooseFolder,
            onClick = onChooseFolder,
            tone = FilesTone.PRIMARY,
            leadingIcon = PicoIcons.Outlined.Folder,
            modifier = Modifier.widthIn(min = 280.dp),
        )
        Spacer(Modifier.height(SpatialTokens.Space3))
        Text(
            copy.guidePrivacyLine,
            fontSize = SpatialTokens.MetaSize,
            fontWeight = SpatialTokens.RegularWeight,
            color = SpatialTokens.TextMuted,
        )
        // 取消选择器后的行内恢复提示（WarnInk）：重新选择或走系统分享兜底。
        if (controller.guideCancelled) {
            Spacer(Modifier.height(SpatialTokens.Space2))
            Text(
                copy.guideCancelledInline,
                fontSize = SpatialTokens.BodySmSize,
                fontWeight = SpatialTokens.BodyWeight,
                color = SpatialTokens.WarnInk,
            )
        }
        Spacer(Modifier.height(SpatialTokens.GapMin))
        Text(
            copy.guideHint,
            fontSize = SpatialTokens.MetaSize,
            fontWeight = SpatialTokens.RegularWeight,
            color = SpatialTokens.TextMuted,
        )
    }
}

// ----------------------------------------------------------------------
// 右窗：面包屑 + 搜索排序工具条 + 文件网格/列表 + 状态
// ----------------------------------------------------------------------

@Composable
private fun CabinetPane(controller: FileCabinetController, actions: FilesActions, w1Drag: W1DragState) {
    val copy = controller.copy
    val source = controller.activeSource ?: return
    // Item 4：grid/list 滚动状态提升到 CabinetPane，供 W1 键盘滚动快捷键与
    // FileContent 的回顶 LaunchedEffect 共用同一状态。
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val searchFocusRequester = remember { FocusRequester() }
    val scrollScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val arrowScrollPx = with(density) { W1_ARROW_SCROLL_DP.dp.toPx() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            // W1 键盘兜底（Item 4）：归一化 Compose KeyEvent 后交给纯 Kotlin
            // resolveW1Shortcut；返回 true 表示事件已消费。子节点（搜索框等）已消费
            // 的按键不会冒泡到这里，故 W1KeyInput.consumed 固定 false。
            .onKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onKeyEvent false
                val native = keyEvent.nativeKeyEvent
                val shortcut = resolveW1Shortcut(
                    input = W1KeyInput(
                        keyCode = native.keyCode,
                        ctrlOrMeta = native.isCtrlPressed || native.isMetaPressed,
                        repeatCount = native.repeatCount,
                        consumed = false,
                    ),
                    hasDialog = controller.dialog != null,
                    hasContextMenu = controller.contextMenuEntry != null,
                ) ?: return@onKeyEvent false
                when (shortcut) {
                    W1Shortcut.FocusSearch -> {
                        searchFocusRequester.requestFocus()
                        true
                    }
                    W1Shortcut.Back -> controller.handleSpatialBack()
                    W1Shortcut.ScrollUp,
                    W1Shortcut.ScrollDown,
                    W1Shortcut.PageUp,
                    W1Shortcut.PageDown,
                    -> {
                        val forward = shortcut == W1Shortcut.ScrollDown || shortcut == W1Shortcut.PageDown
                        scrollScope.launch {
                            if (controller.viewMode == ViewMode.GRID) {
                                val delta = if (shortcut == W1Shortcut.ScrollUp || shortcut == W1Shortcut.ScrollDown) {
                                    arrowScrollPx * if (forward) 1f else -1f
                                } else {
                                    gridState.layoutInfo.viewportSize.height * W1_PAGE_RATIO * if (forward) 1f else -1f
                                }
                                gridState.scrollBy(delta)
                            } else {
                                val delta = if (shortcut == W1Shortcut.ScrollUp || shortcut == W1Shortcut.ScrollDown) {
                                    arrowScrollPx * if (forward) 1f else -1f
                                } else {
                                    listState.layoutInfo.viewportSize.height * W1_PAGE_RATIO * if (forward) 1f else -1f
                                }
                                listState.scrollBy(delta)
                            }
                        }
                        true
                    }
                    W1Shortcut.RenameFocused,
                    W1Shortcut.DeleteFocused,
                    -> {
                        // 上下文菜单打开时菜单条目优先；否则用卡片焦点上报的 keyboardFocusEntryId。
                        val target = controller.contextMenuEntry
                            ?: controller.entries.firstOrNull { it.id == controller.keyboardFocusEntryId }
                        if (target != null) {
                            if (shortcut == W1Shortcut.RenameFocused) {
                                controller.requestRename(target)
                            } else {
                                controller.requestDeleteConfirm(target)
                            }
                        }
                        true
                    }
                }
            },
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space3),
    ) {
        BreadcrumbRow(controller)
        SearchToolbar(controller, actions, searchFocusRequester)
        SortToolbar(controller)
        SourceBanners(controller, actions)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            FileContent(controller, actions, gridState, listState, w1Drag)
        }
    }
}

/** W1 方向键单次滚动距离（dp，约一个文件行高的舒适步长）。 */
private const val W1_ARROW_SCROLL_DP: Int = 76

/** PageUp/PageDown 每次滚动视口高度的比例。 */
private const val W1_PAGE_RATIO: Float = 0.9f

@Composable
private fun BreadcrumbRow(controller: FileCabinetController) {
    val copy = controller.copy
    val crumbs = controller.crumbs
    // 紧凑标题 / 面包屑条：当前目录名即末级面包屑，不再用 60dp 最小高把文字顶在
    // 行首、在标题与搜索栏之间留出约 100px 死白；可点祖先 crumb 靠内边距保持舒适热区。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        crumbs.forEachIndexed { index, crumb ->
            if (index > 0) {
                Icon(
                    FilesIcons.ChevronRight,
                    contentDescription = null,
                    tint = SpatialTokens.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            val isLast = index == crumbs.lastIndex
            // 根面包屑始终按当前来源配置的本地化显示名渲染（语言切换即时更新）。
            val crumbText = if (index == 0) {
                controller.activeSource?.let { SourceTitles.displayName(it.config, copy) } ?: crumb.name
            } else {
                crumb.name
            }
            Text(
                text = crumbText,
                modifier = Modifier
                    .clip(RoundedCornerShape(SpatialTokens.RadiusControl))
                    .spatialHoverEffect()
                    .clickable(enabled = !isLast, role = Role.Button) { controller.jumpCrumb(index) }
                    .padding(horizontal = SpatialTokens.Space3, vertical = SpatialTokens.Space2),
                fontSize = SpatialTokens.BodySize,
                fontWeight = if (isLast) SpatialTokens.StrongWeight else SpatialTokens.BodyWeight,
                color = if (isLast) SpatialTokens.TextPrimary else SpatialTokens.AccentSurface,
            )
        }
    }
}

@Composable
private fun SearchToolbar(
    controller: FileCabinetController,
    actions: FilesActions,
    focusRequester: FocusRequester,
) {
    val copy = controller.copy
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = SpatialTokens.InputMinHeight)
                .spatialGlassSurface(
                    shape = RoundedCornerShape(SpatialTokens.RadiusControl),
                    fill = SpatialTokens.GlassInput,
                    opaque = controller.opaqueSurfaces,
                )
                .padding(horizontal = SpatialTokens.Space4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
        ) {
            Icon(PicoIcons.Outlined.Search, contentDescription = null, tint = SpatialTokens.TextMuted, modifier = Modifier.size(22.dp))
            TextField(
                value = controller.searchQuery,
                onValueChange = controller::setSearch,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                colors = brandedTextFieldColors(),
                placeholder = {
                    Text(copy.searchPlaceholder, fontSize = SpatialTokens.BodySize, color = SpatialTokens.TextPlaceholder)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
            if (controller.searchQuery.isNotEmpty()) {
                FilesIconButton(
                    icon = FilesIcons.Close,
                    contentDescription = copy.searchClear,
                    onClick = { controller.setSearch("") },
                    iconSize = 18,
                )
            }
        }
        FilesIconButton(
            icon = if (controller.viewMode == ViewMode.GRID) PicoIcons.Outlined.List else PicoIcons.Outlined.Grid,
            contentDescription = if (controller.viewMode == ViewMode.GRID) copy.viewList else copy.viewGrid,
            onClick = {
                actions.select()
                controller.viewMode = if (controller.viewMode == ViewMode.GRID) ViewMode.LIST else ViewMode.GRID
            },
        )
        FilesIconButton(
            icon = FilesIcons.CircularArrow,
            contentDescription = copy.refresh,
            onClick = {
                actions.select()
                controller.retryBrowse()
            },
        )
        FilesButton(
            text = copy.newFolder,
            onClick = {
                actions.commit()
                controller.requestCreateFolder()
            },
            tone = FilesTone.PRIMARY,
            leadingIcon = PicoIcons.Outlined.Plus,
            // 浏览加载失败时条目不可信，禁止在错误态新建文件夹（先重试 / 重选来源）。
            enabled = controller.browseError == null,
        )
    }
}

@Composable
private fun SortToolbar(controller: FileCabinetController) {
    val copy = controller.copy
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3),
    ) {
        Icon(PicoIcons.Outlined.ListSortDown, contentDescription = null, tint = SpatialTokens.TextMuted, modifier = Modifier.size(22.dp))
        Text(copy.sortLabel, fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextSecondary)
        FilesSegmented(
            options = listOf(SortField.NAME, SortField.MODIFIED_TIME, SortField.SIZE),
            selected = controller.sort.field,
            label = { field ->
                when (field) {
                    SortField.NAME -> copy.sortName
                    SortField.MODIFIED_TIME -> copy.sortModified
                    SortField.SIZE -> copy.sortSize
                }
            },
            onSelect = controller::setSortField,
            modifier = Modifier.weight(1f),
        )
        FilesIconButton(
            icon = if (controller.sort.direction == io.github.boulea7.spatialfiles.core.model.SortDirection.ASC)
                PicoIcons.Outlined.ArrowUp else PicoIcons.Outlined.ArrowDown,
            contentDescription = if (controller.sort.direction == io.github.boulea7.spatialfiles.core.model.SortDirection.ASC)
                copy.sortAsc else copy.sortDesc,
            onClick = controller::toggleSortDirection,
            iconSize = 22,
            // 错误态没有可信条目，排序方向切换无意义；排序字段分段保持不变。
            enabled = controller.browseError == null,
        )
        Text(
            // 错误态条目数未知：用「—」占位，避免把空列表的 0 项误报成真实数量。
            text = if (controller.browseError != null) {
                "—"
            } else {
                FilesI18nFormat(copy.itemCountPattern, controller.visibleEntries.size)
            },
            fontSize = SpatialTokens.MetaSize,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.TextMuted,
            modifier = Modifier.widthIn(min = 88.dp),
        )
    }
}

@Composable
private fun SourceBanners(controller: FileCabinetController, actions: FilesActions) {
    val copy = controller.copy
    val source = controller.activeSource ?: return
    val context = LocalContext.current
    when (source.availability) {
        SourceAvailability.AUTHORIZATION_REQUIRED -> StatusBanner(
            text = copy.bannerAuthRequired,
            tone = BannerTone.WARNING,
            actionLabel = copy.sourceReauthorize,
            onAction = {
                actions.commit()
                context.findLaunchActivity()?.launchSourceTreePicker()
            },
        )
        SourceAvailability.UNPLUGGED -> StatusBanner(text = copy.bannerUsbUnplugged, tone = BannerTone.WARNING)
        SourceAvailability.OFFLINE, SourceAvailability.UNAVAILABLE -> StatusBanner(
            text = copy.bannerOffline,
            tone = BannerTone.ERROR,
            actionLabel = copy.retry,
            onAction = { actions.commit(); controller.retryBrowse() },
        )
        SourceAvailability.CREDENTIALS_UNAVAILABLE -> StatusBanner(
            text = copy.bannerCredentials,
            tone = BannerTone.WARNING,
        )
        SourceAvailability.READY -> Unit
    }
    // 浏览加载错误不在此重复横幅：FileContent 的完整错误态（图标 + 中文原因 + 重试）
    // 是唯一错误呈现，避免横幅 + 状态页叠加挤压可视高度。
}

/** 空/错误态在有限内容高度内居中；超高（特大字号/长文案）时可滚动而不被玻璃裁剪。 */
@Composable
private fun StateScrollBox(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        content()
    }
}

@Composable
private fun FileContent(
    controller: FileCabinetController,
    actions: FilesActions,
    gridState: LazyGridState,
    listState: LazyListState,
    w1Drag: W1DragState,
) {
    val copy = controller.copy
    val entries = controller.visibleEntries
    // 错误态的「重新选择文件夹」与 SourceBanners 同一接线：取当前 Activity 发起
    // SAF 来源选择器（JVM 截图宿主里没有 LaunchActivity，findLaunchActivity 返回 null）。
    val context = LocalContext.current
    when {
        controller.browseError != null -> StateScrollBox {
            FilesStateView(
                icon = FilesIcons.Warning,
                title = copy.errorLoadTitle,
                body = copy.errorLoadBody,
                iconTone = SpatialTokens.DangerInk,
                iconBg = SpatialTokens.DangerSurface,
                primaryLabel = copy.retry,
                onPrimary = { actions.commit(); controller.retryBrowse() },
                primaryIcon = FilesIcons.CircularArrow,
                // Item 3：错误页第二主动作——重新走 SAF 选文件夹（定位 Download），
                // 与错误文案「仍然失败，请重新选择文件夹」闭环。
                secondaryLabel = copy.sourceReauthorize,
                onSecondary = {
                    actions.commit()
                    context.findLaunchActivity()?.launchSourceTreePicker()
                },
            )
        }
        entries.isEmpty() -> StateScrollBox { EmptyBrowseState(controller, actions) }
        controller.viewMode == ViewMode.GRID -> {
            // 切换来源 / 目录后回顶，避免新目录停在上一目录的滚动偏移（交互 Q 滚动一致性）。
            LaunchedEffect(controller.activeSourceId, controller.currentPath) {
                gridState.scrollToItem(0)
            }
            Box(modifier = Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(156.dp),
                    modifier = Modifier.fillMaxSize(),
                    // 底部留 Space6：滚动到列表末尾时最后一张卡与视口底边保持 24dp；
                    // 初始视口外的折叠行由 LazyBottomFade 柔和收边而不是硬切。
                    contentPadding = PaddingValues(
                        start = SpatialTokens.Space2,
                        end = SpatialTokens.Space2,
                        top = SpatialTokens.Space2,
                        bottom = SpatialTokens.Space6,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
                    verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
                ) {
                    gridItems(entries, key = { it.id }) { entry ->
                        FileGridCard(entry, controller, actions, w1Drag)
                    }
                }
                LazyBottomFade(Modifier.align(Alignment.BottomCenter))
            }
        }
        else -> {
            LaunchedEffect(controller.activeSourceId, controller.currentPath) {
                listState.scrollToItem(0)
            }
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = SpatialTokens.Space2,
                        end = SpatialTokens.Space2,
                        top = SpatialTokens.Space2,
                        bottom = SpatialTokens.Space6,
                    ),
                    verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
                ) {
                    items(entries, key = { it.id }) { entry ->
                        FileRow(entry, controller, actions, w1Drag)
                    }
                }
                LazyBottomFade(Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

/**
 * 懒列表底部 24dp 渐隐条：透明 → 窗口玻璃色，把末行半切收进渐变而不是硬切；
 * 列表仍可滚动，回顶 / 滚动位置由各自 Lazy state 持有。纯绘制层，不消费触摸。
 * 调用方在 [Box] 作用域内传入 `Modifier.align(Alignment.BottomCenter)`。
 */
@Composable
private fun LazyBottomFade(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(FADE_HEIGHT)
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, SpatialTokens.GlassWindow),
                ),
            ),
    )
}

private val FADE_HEIGHT = 24.dp

@Composable
private fun EmptyBrowseState(controller: FileCabinetController, actions: FilesActions) {
    val copy = controller.copy
    val source = controller.activeSource
    when {
        controller.isSearching -> FilesStateView(
            icon = PicoIcons.Outlined.Search,
            title = copy.emptySearchTitle,
            body = FilesI18nFormat(copy.searchNoMatchPattern, controller.searchQuery.trim()) + "\n" + copy.searchNoMatchHint,
            primaryLabel = copy.searchClear,
            onPrimary = { actions.select(); controller.setSearch("") },
            primaryIcon = FilesIcons.Close,
        )
        source?.config is io.github.boulea7.spatialfiles.core.model.SourceConfig.GazeDrop -> FilesStateView(
            icon = FilesIcons.Inbox,
            title = copy.emptyGazeTitle,
            body = copy.emptyGazeBody,
        )
        else -> FilesStateView(
            icon = PicoIcons.Outlined.Folder,
            title = copy.emptyFolderTitle,
            body = copy.emptyFolderBody,
            primaryLabel = copy.newFolder,
            onPrimary = { actions.commit(); controller.requestCreateFolder() },
            primaryIcon = PicoIcons.Outlined.Plus,
        )
    }
}

// ----------------------------------------------------------------------
// 文件行 / 网格卡
// ----------------------------------------------------------------------

private fun fileMeta(entry: FileEntry, controller: FileCabinetController, compact: Boolean = false): String {
    val core = CoreI18n.forLocale(controller.locale)
    val kindLabel = if (entry.isDirectory) {
        controller.copy.kindFolder
    } else {
        when (TypeRouter.route(entry.name, entry.mimeHint)) {
            PreviewKind.IMAGE -> core.kindImage
            PreviewKind.PDF -> core.kindPdf
            PreviewKind.ZIP -> core.kindZip
            PreviewKind.TEXT -> core.kindText
            PreviewKind.VIDEO -> core.kindVideo
            PreviewKind.AUDIO -> core.kindAudio
            PreviewKind.EXTERNAL -> core.kindExternal
        }
    }
    if (compact) {
        // 网格卡宽度有限：目录给「类型 · 短日期」，文件给「类型 · 大小」，
        // 完整日期/大小在列表行与信息对话框中展示，避免单行截断。
        return if (entry.isDirectory) {
            listOf(kindLabel, formatEpochShort(entry.modifiedEpochMs, controller.locale))
                .filter { it.isNotBlank() }
                .joinToString(" · ")
        } else {
            listOf(kindLabel, if (entry.sizeBytes > 0) ByteFormat.humanize(entry.sizeBytes) else "")
                .filter { it.isNotBlank() }
                .joinToString(" · ")
        }
    }
    val parts = mutableListOf(kindLabel)
    if (!entry.isDirectory && entry.sizeBytes > 0) parts += ByteFormat.humanize(entry.sizeBytes)
    if (entry.modifiedEpochMs > 0) parts += formatEpoch(entry.modifiedEpochMs, controller.locale)
    return parts.joinToString(" · ")
}

@Composable
private fun FileRow(entry: FileEntry, controller: FileCabinetController, actions: FilesActions, w1Drag: W1DragState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusRow),
                fill = SpatialTokens.GlassCard,
                opaque = controller.opaqueSurfaces,
            )
            .spatialHoverEffect()
            .clickable(role = Role.Button, onClickLabel = entry.name) {
                handleFileClick(entry, controller, actions)
            }
            // Item 4：键盘 / 焦点落到该行时上报条目 id，供 F2 / Delete 快捷键定位。
            .onFocusChanged { focusState ->
                if (focusState.isFocused) controller.setKeyboardFocusEntry(entry.id)
            }
            // W1 长按拖拽整理（Q1/C2）：仅非目录文件挂长按拖拽；目录保留点按下钻。
            .w1LongPressDrag(entry, w1Drag, actions, controller)
            .padding(horizontal = SpatialTokens.Space4, vertical = SpatialTokens.Space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        FileTypeTile(entry, size = 52.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.name,
                fontSize = SpatialTokens.BodySize,
                fontWeight = SpatialTokens.BodyWeight,
                color = SpatialTokens.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = fileMeta(entry, controller),
                fontSize = SpatialTokens.CaptionSize,
                fontWeight = SpatialTokens.RegularWeight,
                color = SpatialTokens.TextMuted,
                maxLines = 1,
            )
        }
        FilesOverflowButton(
            contentDescription = controller.copy.actionMore,
            onClick = {
                actions.select()
                controller.showContextMenu(entry)
            },
        )
    }
}

@Composable
private fun FileGridCard(entry: FileEntry, controller: FileCabinetController, actions: FilesActions, w1Drag: W1DragState) {
    // 卡片本体可点（打开 / 下钻）；「…」是右上角独立的紧凑溢出按钮（60dp 透明热区），
    // 不再与类型瓷砖并排成为两个等大色块。
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusPanel),
                fill = SpatialTokens.GlassCard,
                opaque = controller.opaqueSurfaces,
            )
            .spatialHoverEffect()
            .clickable(role = Role.Button, onClickLabel = entry.name) {
                handleFileClick(entry, controller, actions)
            }
            // Item 4：键盘 / 焦点落到该卡片时上报条目 id，供 F2 / Delete 快捷键定位。
            .onFocusChanged { focusState ->
                if (focusState.isFocused) controller.setKeyboardFocusEntry(entry.id)
            }
            // W1 长按拖拽整理（Q1/C2）：仅非目录文件挂长按拖拽；目录卡片保留点按下钻。
            .w1LongPressDrag(entry, w1Drag, actions, controller)
            // glass 升级点② 密度收口：固定两行名后卡片变高，网格卡内边距 16→12dp，
            // 压缩卡片纵向密度、减小第二行在 680dp 视口的折叠量；商店 GazeDrop 焦点帧
            // 另用 1120x760dp 加高 qualifier（见 StoreScreenFixtures）让 ZIP 卡 meta
            // 与下圆角完整入镜，生产网格仍可滚动并由底部渐隐收边。
            .padding(SpatialTokens.Space3),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space2)) {
            // 类型图标是卡片主体（略放大），右上角留给小尺寸溢出按钮。
            FileTypeTile(entry, size = 60.dp)
            Text(
                text = entry.name,
                fontSize = SpatialTokens.BodySmSize,
                fontWeight = SpatialTokens.StrongWeight,
                color = SpatialTokens.TextPrimary,
                // 固定两行高 + 省略：单行名也占两行，卡片 meta 行位置齐平，
                // 长名在第二行省略而不是把 meta 挤出卡片 / 裁掉下圆角（glass 升级点②）。
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = fileMeta(entry, controller, compact = true),
                fontSize = SpatialTokens.CaptionSize,
                fontWeight = SpatialTokens.RegularWeight,
                color = SpatialTokens.TextMuted,
                maxLines = 1,
            )
        }
        FilesOverflowButton(
            contentDescription = controller.copy.actionMore,
            onClick = {
                actions.select()
                controller.showContextMenu(entry)
            },
            modifier = Modifier.align(Alignment.TopEnd),
            visualAlignment = Alignment.TopEnd,
        )
    }
}

/**
 * W1 长按拖拽整理手势（Q1/C2，SPEC F6.2）：记录卡片根坐标系矩形，仅对
 * `!entry.isDirectory` 挂 `detectDragGesturesAfterLongPress`——长按起拖后
 * 跟随阴影 + 来源栏落点高亮，松手经 [W1DragState.finish] 建跨来源复制任务，
 * 取消则清空瞬态。快速点按仍由卡片自身的 `clickable` 处理（预览 / 下钻不变）。
 *
 * 坐标约定（与任务接线一致）：`change.position` 是指针在卡片节点本地坐标系的
 * 位置，加上 `cardBounds[entry.id].topLeft`（boundsInRoot）得到根坐标系锚点；
 * 来源行矩形同为 boundsInRoot，[hitTestSource] 直接比较。
 */
private fun Modifier.w1LongPressDrag(
    entry: FileEntry,
    drag: W1DragState,
    actions: FilesActions,
    controller: FileCabinetController,
): Modifier = this
    .onGloballyPositioned { coordinates ->
        drag.cardBounds[entry.id] = coordinates.boundsInRoot()
    }
    .then(
        if (!entry.isDirectory) {
            Modifier.pointerInput(entry.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { startOffset ->
                        drag.begin(
                            entry = entry,
                            startLocal = startOffset,
                            cardTopLeftInRoot = drag.cardBounds[entry.id]?.topLeft ?: Offset.Zero,
                        )
                        actions.commit()
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val cardTopLeft = drag.cardBounds[entry.id]?.topLeft ?: Offset.Zero
                        drag.move(cardTopLeft + change.position)
                    },
                    onDragEnd = { drag.finish(controller, actions) },
                    onDragCancel = { drag.cancel() },
                )
            }
        } else {
            Modifier
        },
    )

/** 点按文件：目录下钻；内置类型开 W2 预览；视频/音频/其他交外部应用。 */
internal fun handleFileClick(entry: FileEntry, controller: FileCabinetController, actions: FilesActions) {
    if (entry.isDirectory) {
        actions.select()
        controller.enterEntry(entry)
        return
    }
    val kind = TypeRouter.route(entry.name, entry.mimeHint)
    actions.commit()
    if (kind.builtIn) {
        controller.openPreview(entry)
        actions.openPreviewWindow()
    } else {
        // Item 3（Q17 / SPEC §4.1-15、F6.3）：先发起外部打开并按返回成败给反馈；
        // 失败（无 content/file URI、无可用应用或启动异常）提示无可用应用，
        // 不再先弹「正在用其他应用打开」的假成功 toast。
        val opened = actions.openExternal(entry)
        controller.showToast(
            FilesI18nFormat(
                if (opened) controller.copy.statusExternalRequestedPattern
                else controller.copy.statusExternalUnavailablePattern,
                entry.name,
            ),
        )
    }
}

@Composable
internal fun brandedTextFieldColors() = TextFieldDefaults.textFieldColors(
    textColor = SpatialTokens.TextPrimary,
    backgroundColor = androidx.compose.ui.graphics.Color.Transparent,
    focusedColor = SpatialTokens.AccentSurface,
    placeholderColor = SpatialTokens.TextPlaceholder,
    errorColor = SpatialTokens.DangerInk,
)

/** 占位符格式化的本地别名（避免在每个调用点写 FilesI18n.format）。 */
internal fun FilesI18nFormat(template: String, vararg args: Any?): String =
    io.github.boulea7.spatialfiles.i18n.FilesI18n.format(template, *args)

// ----------------------------------------------------------------------
// 覆盖层：上下文菜单 + 对话框 + Toast
// ----------------------------------------------------------------------

@Composable
private fun CabinetOverlays(controller: FileCabinetController, actions: FilesActions) {
    val copy = controller.copy
    val menuEntry = controller.contextMenuEntry
    if (menuEntry != null) {
        ContextMenuCard(menuEntry, controller, actions)
    }
    when (val dialog = controller.dialog) {
        is CabinetDialog.Rename -> RenameDialog(dialog.entry, controller, actions)
        is CabinetDialog.CreateFolder -> CreateFolderDialog(dialog.parentPath, controller, actions)
        is CabinetDialog.DeleteConfirm -> DeleteConfirmDialog(dialog.entry, controller, actions)
        is CabinetDialog.Info -> InfoDialog(dialog.entry, controller)
        is CabinetDialog.CopyMove -> CopyMoveDialog(dialog.entry, dialog.move, controller, actions)
        is CabinetDialog.SmbDelete -> SmbDeleteDialog(dialog.server, controller, actions)
        null -> Unit
    }
    val toast = controller.toast
    if (toast != null) {
        LaunchedEffect(toast) {
            kotlinx.coroutines.delay(3200)
            controller.dismissToast()
        }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            FilesToast(
                message = toast,
                onDismiss = controller::dismissToast,
                dismissContentDescription = copy.toastDismiss,
                modifier = Modifier.padding(bottom = SpatialTokens.Space4),
            )
        }
    }
}

@Composable
private fun ContextMenuCard(entry: FileEntry, controller: FileCabinetController, actions: FilesActions) {
    val copy = controller.copy
    // Q7/Q8：上下文菜单覆盖层打开即把焦点放到容器（可点击 scrim 本身是焦点节点），
    // 手柄 / 键盘随后可在菜单行之间移动；Back / 点 scrim 关闭的既有链路不变。
    val menuFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { menuFocus.requestFocus() } }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(menuFocus)
            .background(SpatialTokens.GlassScrim)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = controller::dismissContextMenu,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth(0.92f)
                .spatialGlassSurface(
                    shape = RoundedCornerShape(SpatialTokens.RadiusModal),
                    fill = SpatialTokens.GlassWindowStrong,
                    opaque = controller.opaqueSurfaces,
                )
                .padding(SpatialTokens.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin)) {
                FileTypeTile(entry, size = 48.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(entry.name, fontSize = SpatialTokens.BodySize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextPrimary, maxLines = 2)
                    Text(fileMeta(entry, controller), fontSize = SpatialTokens.CaptionSize, color = SpatialTokens.TextMuted, maxLines = 1)
                }
                FilesIconButton(
                    icon = FilesIcons.Close,
                    contentDescription = copy.close,
                    onClick = controller::dismissContextMenu,
                    iconSize = 20,
                )
            }
            MenuRow(PicoIcons.Outlined.ArrowRight, copy.actionOpen) {
                controller.dismissContextMenu()
                handleFileClick(entry, controller, actions)
            }
            if (TypeRouter.isBuiltInPreview(entry.name, entry.mimeHint)) {
                MenuRow(PicoIcons.Outlined.Eye, copy.actionPreview) {
                    controller.dismissContextMenu()
                    actions.commit()
                    controller.openPreview(entry)
                    actions.openPreviewWindow()
                }
            }
            MenuRow(PicoIcons.Outlined.Edit, copy.actionRename) { controller.requestRename(entry) }
            MenuRow(FilesIcons.Copy, copy.actionCopyTo) { controller.requestCopyMove(entry, move = false) }
            MenuRow(PicoIcons.Outlined.Folder2, copy.actionMoveTo) { controller.requestCopyMove(entry, move = true) }
            MenuRow(PicoIcons.Outlined.Info, copy.actionInfo) { controller.requestInfo(entry) }
            Spacer(Modifier.height(SpatialTokens.Space2))
            MenuRow(
                PicoIcons.Outlined.Delete,
                copy.actionDelete,
                tint = SpatialTokens.DangerInk,
                background = SpatialTokens.DangerSurface,
                onClick = { controller.requestDeleteConfirm(entry) },
            )
        }
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color = SpatialTokens.TextPrimary,
    background: androidx.compose.ui.graphics.Color? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SpatialTokens.HitMin)
            .clip(RoundedCornerShape(SpatialTokens.RadiusControl))
            .then(if (background != null) Modifier.background(background) else Modifier)
            .spatialHoverEffect()
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = SpatialTokens.Space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Text(label, fontSize = SpatialTokens.BodySize, fontWeight = SpatialTokens.BodyWeight, color = tint)
    }
}

@Composable
private fun RenameDialog(entry: FileEntry, controller: FileCabinetController, actions: FilesActions) {
    val copy = controller.copy
    val core = CoreI18n.forLocale(controller.locale)
    val stem = PathUtils.fileNameWithoutExtension(entry.name)
    var value by remember(entry.id) {
        mutableStateOf(TextFieldValue(text = stem, selection = TextRange(0, stem.length)))
    }
    var error by remember(entry.id) { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    fun submit() {
        val result = controller.submitRename(entry, value.text)
        error = when (result) {
            FileNameValidation.Valid -> null
            is FileNameValidation.Blank -> core.nameEmpty
            is FileNameValidation.IllegalChars -> FilesI18nFormat(core.nameIllegalChars, result.chars.joinToString(" "))
            is FileNameValidation.Reserved -> FilesI18nFormat(core.nameReserved, result.name)
            FileNameValidation.TrailingDotOrSpace -> core.nameTrailingDotOrSpace
        }
        if (result is FileNameValidation.Valid) actions.commit()
    }
    ModalGlassDialog(
        title = copy.renameTitle,
        onDismiss = { actions.close(); controller.dismissDialog() },
        content = {
            Text(
                copy.renameFieldLabel,
                fontSize = SpatialTokens.BodySmSize,
                color = SpatialTokens.TextSecondary,
                modifier = Modifier.padding(bottom = SpatialTokens.Space2),
            )
            TextField(
                value = value,
                onValueChange = { value = it; error = null },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                colors = brandedTextFieldColors(),
                singleLine = true,
                isError = error != null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
            if (error != null) {
                Text(error!!, fontSize = SpatialTokens.BodySmSize, color = SpatialTokens.DangerInk)
            }
        },
        actions = {
            FilesButton(copy.cancel, { actions.close(); controller.dismissDialog() }, tone = FilesTone.SECONDARY)
            FilesButton(copy.renameConfirm, onClick = { submit() }, tone = FilesTone.PRIMARY, leadingIcon = PicoIcons.Outlined.Check)
        },
    )
}

@Composable
private fun CreateFolderDialog(parentPath: String, controller: FileCabinetController, actions: FilesActions) {
    val copy = controller.copy
    val core = CoreI18n.forLocale(controller.locale)
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    fun submit() {
        val result = controller.submitCreateFolder(parentPath, name)
        error = when (result) {
            FileNameValidation.Valid -> null
            is FileNameValidation.Blank -> core.nameEmpty
            is FileNameValidation.IllegalChars -> FilesI18nFormat(core.nameIllegalChars, result.chars.joinToString(" "))
            is FileNameValidation.Reserved -> FilesI18nFormat(core.nameReserved, result.name)
            FileNameValidation.TrailingDotOrSpace -> core.nameTrailingDotOrSpace
        }
        if (result is FileNameValidation.Valid) actions.commit()
    }
    ModalGlassDialog(
        title = copy.createFolderTitle,
        onDismiss = { actions.close(); controller.dismissDialog() },
        content = {
            Text(
                copy.createFolderFieldLabel,
                fontSize = SpatialTokens.BodySmSize,
                color = SpatialTokens.TextSecondary,
                modifier = Modifier.padding(bottom = SpatialTokens.Space2),
            )
            TextField(
                value = name,
                onValueChange = { name = it; error = null },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                colors = brandedTextFieldColors(),
                singleLine = true,
                isError = error != null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
            if (error != null) Text(error!!, fontSize = SpatialTokens.BodySmSize, color = SpatialTokens.DangerInk)
        },
        actions = {
            FilesButton(copy.cancel, { actions.close(); controller.dismissDialog() }, tone = FilesTone.SECONDARY)
            FilesButton(copy.createFolderConfirm, onClick = { submit() }, tone = FilesTone.PRIMARY, leadingIcon = PicoIcons.Outlined.Plus)
        },
    )
}

@Composable
private fun DeleteConfirmDialog(entry: FileEntry, controller: FileCabinetController, actions: FilesActions) {
    val copy = controller.copy
    // Q7/Q8 模态默认焦点：破坏性确认框打开时首焦落在「取消」安全动作上
    // （ModalGlassDialog 的 initialFocusRequester；PICO Compose 分叉无 focusGroup）。
    val cancelFocus = remember { FocusRequester() }
    ModalGlassDialog(
        title = copy.deleteTitle,
        onDismiss = { actions.close(); controller.dismissDialog() },
        initialFocusRequester = cancelFocus,
        content = {
            Row(horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin), verticalAlignment = Alignment.CenterVertically) {
                FileTypeTile(entry, size = 56.dp)
                Text(
                    FilesI18nFormat(copy.deleteBodyPattern, entry.name),
                    fontSize = SpatialTokens.BodySize,
                    fontWeight = SpatialTokens.RegularWeight,
                    color = SpatialTokens.TextPrimary,
                )
            }
        },
        actions = {
            FilesButton(
                text = copy.cancel,
                onClick = { actions.close(); controller.dismissDialog() },
                tone = FilesTone.SECONDARY,
                modifier = Modifier.focusRequester(cancelFocus),
            )
            FilesButton(
                text = copy.deleteConfirm,
                onClick = {
                    actions.destructive()
                    controller.confirmDelete(entry)
                },
                tone = FilesTone.DANGER,
                leadingIcon = PicoIcons.Outlined.Delete,
            )
        },
    )
}

@Composable
private fun InfoDialog(entry: FileEntry, controller: FileCabinetController) {
    val copy = controller.copy
    ModalGlassDialog(
        title = copy.infoTitle,
        onDismiss = controller::dismissDialog,
        content = {
            InfoRow(copy.infoName, entry.name)
            InfoRow(copy.infoType, fileMeta(entry, controller))
            if (!entry.isDirectory) InfoRow(copy.infoSize, ByteFormat.humanize(entry.sizeBytes))
            if (entry.modifiedEpochMs > 0) InfoRow(copy.infoModified, formatEpoch(entry.modifiedEpochMs, controller.locale))
            entry.receivedAtEpochMs?.let { InfoRow(copy.infoReceived, formatEpoch(it, controller.locale)) }
            InfoRow(copy.infoSource, SourceTitles.kindLabel(entry.sourceKind, copy))
        },
        actions = {
            FilesButton(copy.done, controller::dismissDialog, tone = FilesTone.PRIMARY)
        },
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin)) {
        Text(label, modifier = Modifier.width(96.dp), fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextMuted)
        Text(value, modifier = Modifier.weight(1f), fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.BodyWeight, color = SpatialTokens.TextPrimary)
    }
}

@Composable
private fun CopyMoveDialog(entry: FileEntry, move: Boolean, controller: FileCabinetController, actions: FilesActions) {
    val copy = controller.copy
    val readySources = controller.sources.filter { it.availability == SourceAvailability.READY }
    var targetSourceId by remember { mutableStateOf(controller.activeSourceId ?: readySources.firstOrNull()?.config?.id ?: "") }
    var targetPath by remember { mutableStateOf("") }
    var policy by remember { mutableStateOf(FileCabinetController.NamePolicy.RENAME) }
    ModalGlassDialog(
        title = if (move) copy.moveTitle else copy.copyTitle,
        onDismiss = { actions.close(); controller.dismissDialog() },
        content = {
            Text(copy.targetSourceLabel, fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextSecondary)
            FilesSegmented(
                options = readySources.map { it.config.id },
                selected = targetSourceId,
                label = { id ->
                    readySources.firstOrNull { it.config.id == id }
                        ?.let { SourceTitles.displayName(it.config, copy) } ?: id
                },
                onSelect = { targetSourceId = it; targetPath = "" },
            )
            Text(copy.targetFolderLabel, fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextSecondary)
            TargetFolderPicker(controller, targetSourceId, targetPath, onSelect = { targetPath = it })
            Text(copy.namePolicyLabel, fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextSecondary)
            FilesSegmented(
                options = FileCabinetController.NamePolicy.entries,
                selected = policy,
                label = { p ->
                    when (p) {
                        FileCabinetController.NamePolicy.RENAME -> copy.policyRename
                        FileCabinetController.NamePolicy.OVERWRITE -> copy.policyOverwrite
                        FileCabinetController.NamePolicy.SKIP -> copy.policySkip
                    }
                },
                onSelect = { policy = it },
            )
            if (policy == FileCabinetController.NamePolicy.OVERWRITE) {
                Text(copy.policyOverwriteWarn, fontSize = SpatialTokens.CaptionSize, color = SpatialTokens.DangerInk)
            }
        },
        actions = {
            FilesButton(copy.cancel, { actions.close(); controller.dismissDialog() }, tone = FilesTone.SECONDARY)
            FilesButton(
                text = if (move) copy.moveStart else copy.copyStart,
                onClick = {
                    actions.commit()
                    controller.confirmCopyMove(entry, move, targetSourceId, targetPath, policy)
                    actions.openPreviewWindow()
                },
                tone = FilesTone.PRIMARY,
                leadingIcon = if (move) PicoIcons.Outlined.Folder2 else FilesIcons.Copy,
            )
        },
    )
}

@Composable
private fun TargetFolderPicker(
    controller: FileCabinetController,
    sourceId: String,
    selectedPath: String,
    onSelect: (String) -> Unit,
) {
    // 根 + 该来源根目录文件夹（UI 切片夹具；真实层由 FileSource.list 提供）。
    val rootFolders = remember(sourceId) { controller.rootFolderPaths(sourceId) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
    ) {
        TargetFolderChip(
            label = controller.copy.breadcrumbRoot,
            selected = selectedPath == "",
            opaque = controller.opaqueSurfaces,
            onClick = { onSelect("") },
        )
        rootFolders.forEach { path ->
            TargetFolderChip(
                label = PathUtils.baseName(path),
                selected = selectedPath == path,
                opaque = controller.opaqueSurfaces,
                onClick = { onSelect(path) },
            )
        }
    }
}

@Composable
private fun TargetFolderChip(label: String, selected: Boolean, opaque: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = SpatialTokens.HitMin)
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusPill),
                fill = if (selected) SpatialTokens.AccentSurface else SpatialTokens.GlassCard,
                opaque = opaque,
            )
            .spatialHoverEffect()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = SpatialTokens.Space4, vertical = SpatialTokens.Space2),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = SpatialTokens.BodySmSize,
            fontWeight = if (selected) SpatialTokens.StrongWeight else SpatialTokens.BodyWeight,
            color = if (selected) SpatialTokens.AccentInk else SpatialTokens.TextPrimary,
        )
    }
}

@Composable
private fun SmbDeleteDialog(server: io.github.boulea7.spatialfiles.core.model.SmbServerConfig, controller: FileCabinetController, actions: FilesActions) {
    val copy = controller.copy
    ModalGlassDialog(
        title = copy.smbDeleteTitle,
        onDismiss = { actions.close(); controller.dismissDialog() },
        content = {
            Text(FilesI18nFormat(copy.smbDeleteBodyPattern, server.displayName), fontSize = SpatialTokens.BodySize, color = SpatialTokens.TextPrimary)
        },
        actions = {
            FilesButton(copy.cancel, { actions.close(); controller.dismissDialog() }, tone = FilesTone.SECONDARY)
            FilesButton(
                copy.smbDelete,
                onClick = { actions.destructive(); controller.confirmDeleteSmbServer(server) },
                tone = FilesTone.DANGER,
                leadingIcon = PicoIcons.Outlined.Delete,
            )
        },
    )
}
