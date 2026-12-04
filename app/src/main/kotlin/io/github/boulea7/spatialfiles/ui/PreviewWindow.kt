package io.github.boulea7.spatialfiles.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.*
import com.pico.spatial.ui.design.icons.filled.*
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import io.github.boulea7.spatialfiles.core.i18n.CoreCopy
import io.github.boulea7.spatialfiles.core.i18n.CoreI18n
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.model.TransferDirection
import io.github.boulea7.spatialfiles.core.model.TransferState
import io.github.boulea7.spatialfiles.core.model.TransferTask
import io.github.boulea7.spatialfiles.core.path.PathUtils
import io.github.boulea7.spatialfiles.core.preview.ImageSampling
import io.github.boulea7.spatialfiles.core.preview.PdfPageLogic
import io.github.boulea7.spatialfiles.core.preview.PreviewKind
import io.github.boulea7.spatialfiles.core.stats.ByteFormat
import io.github.boulea7.spatialfiles.core.zip.ZipTreeNode
import io.github.boulea7.spatialfiles.icons.FilesIcons
import io.github.boulea7.spatialfiles.platform.preview.PdfPageLoader
import io.github.boulea7.spatialfiles.state.FileCabinetController
import io.github.boulea7.spatialfiles.state.FilesActions
import io.github.boulea7.spatialfiles.state.SourceTitles
import io.github.boulea7.spatialfiles.tokens.SpatialTokens
import io.github.boulea7.spatialfiles.tokens.spatialGlassSurface

/**
 * PDF 逐页渲染端口（与 [io.github.boulea7.spatialfiles.ui.LocalImageBitmapLoader] 对称）：
 * 生产由 Main 的 PreviewWindowHost 注入 `AndroidPdfPageLoader`（PdfRenderer），
 * 截图测试注入 `StorePreviewPdfArt` 的确定性 A4 fake；未提供时 PdfStage 停留骨架。
 */
internal val LocalPdfPageLoader = staticCompositionLocalOf<PdfPageLoader?> { null }

/**
 * W2 独立第二窗口（固定 id `spatialfiles_preview`）的完整内容树：
 * 上半图片 / PDF / ZIP / 文本 / 外部类型预览（F4），下半传输任务列表（F7）。
 * 与 W1 共享同一个 [FileCabinetController]，W1 选文件 / 建任务后本窗即时同步。
 * Spatial 窗口宿主与导航 CompositionLocal 不进 JVM 截图树。
 */
@Composable
internal fun PreviewWindowContent(
    controller: FileCabinetController,
    actions: FilesActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    // 商店 ZIP 树焦点截图使用：只渲染标题行 + 预览舞台（ZIP 树占满剩余高度），
    // 不放置下半传输任务卡，保证整棵树在可视范围内完整展开、不截断半行。
    showTransferCard: Boolean = true,
) {
    DisposableEffect(Unit) {
        onDispose { controller.markPreviewWindowClosed() }
    }
    val openPreviewInfo: () -> Unit = {
        actions.select()
        controller.previewInfoOpen = true
    }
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
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
        ) {
            PreviewHeader(controller, onClose, onInfo = openPreviewInfo)
            val session = controller.preview
            if (session == null) {
                PreviewEmpty(controller, Modifier.weight(1f).fillMaxWidth())
            } else if (showTransferCard) {
                // ZIP 树需要更多纵向空间展示层级；其余舞台保持 1.15:1 与传输卡分配。
                val stageWeight = if (session.kind == PreviewKind.ZIP) 1.7f else 1.15f
                PreviewStage(controller, actions, session, Modifier.weight(stageWeight).fillMaxWidth())
                PreviewToolbar(controller, actions, session.kind)
            } else {
                // 焦点截图模式：舞台占满标题行以下的全部高度。
                PreviewStage(controller, actions, session, Modifier.weight(1f).fillMaxWidth())
            }
            if (showTransferCard) {
                TransferCard(controller, actions, Modifier.weight(1f).fillMaxWidth())
            }
        }
        if (controller.previewInfoOpen && controller.preview != null) {
            PreviewInfoCard(controller, controller.preview!!)
        }
    }
}

@Composable
private fun PreviewHeader(
    controller: FileCabinetController,
    onClose: () -> Unit,
    onInfo: () -> Unit,
) {
    val copy = controller.copy
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3)) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(SpatialTokens.RadiusTile))
                .background(SpatialTokens.TileBlueBg),
            contentAlignment = Alignment.Center,
        ) {
            // W2 头图标与 W1 顶栏统一为品牌三层抽屉柜 glyph（Item 1 / glass 问题 17）；
            // 砖底 / 蓝色 ink / 26dp 尺寸保持不变。
            Icon(FilesIcons.Cabinet, contentDescription = null, tint = SpatialTokens.TileBlueInk, modifier = Modifier.size(26.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(copy.w2Title, fontSize = SpatialTokens.TitleSize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextPrimary)
            controller.preview?.let {
                Text(it.entry.name, fontSize = SpatialTokens.MetaSize, fontWeight = SpatialTokens.RegularWeight, color = SpatialTokens.TextMuted, maxLines = 1)
            }
        }
        // 文件信息入口固定在标题行右侧（关闭按钮左边）：ZIP/文本等没有缩放工具栏
        // 的类型里，它不再孤零零悬在舞台与传输卡之间的空白行中央。
        FilesIconButton(
            icon = PicoIcons.Outlined.Info,
            contentDescription = copy.previewInfo,
            onClick = onInfo,
            tone = FilesTone.SECONDARY,
        )
        FilesIconButton(
            icon = FilesIcons.Close,
            contentDescription = copy.w2Close,
            onClick = onClose,
            tone = FilesTone.SECONDARY,
        )
    }
}

@Composable
private fun PreviewEmpty(controller: FileCabinetController, modifier: Modifier = Modifier) {
    val copy = controller.copy
    FilesStateView(
        icon = PicoIcons.Outlined.Picture,
        title = copy.previewEmptyTitle,
        body = copy.previewEmptyBody + "\n" + copy.w2DropHint,
        modifier = modifier,
    )
}

// ----------------------------------------------------------------------
// 预览舞台（按类型）
// ----------------------------------------------------------------------

@Composable
private fun PreviewStage(
    controller: FileCabinetController,
    actions: FilesActions,
    session: io.github.boulea7.spatialfiles.state.PreviewSession,
    modifier: Modifier = Modifier,
) {
    when (session.kind) {
        PreviewKind.IMAGE -> ImageStage(controller, session, modifier)
        PreviewKind.PDF -> PdfStage(controller, actions, session.entry, modifier)
        PreviewKind.ZIP -> ZipStage(controller, actions, modifier)
        PreviewKind.TEXT -> TextStage(session.entry, modifier)
        PreviewKind.VIDEO, PreviewKind.AUDIO, PreviewKind.EXTERNAL -> ExternalStage(controller, session.entry, actions, modifier)
    }
}

@Composable
private fun ImageStage(
    controller: FileCabinetController,
    session: io.github.boulea7.spatialfiles.state.PreviewSession,
    modifier: Modifier = Modifier,
) {
    val copy = controller.copy
    // 真实图片链路：W2 大图按 2048 长边采样经 LocalImageBitmapLoader 加载；
    // 加载首帧 / 失败时 previewBitmap 为 null，回退原 120dp Picture 图标。
    val previewBitmap = rememberLoadedImageBitmap(session.entry, ImageSampling.PREVIEW_MAX_LONG_EDGE_PX)
    val focusRequester = remember { FocusRequester() }
    // 手势帮助条默认收起：不常驻舞台、不进入商店主图；由舞台右上角帮助按钮打开。
    var showGestureHelp by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(SpatialTokens.RadiusPanel))
            .background(
                Brush.linearGradient(
                    colors = listOf(SpatialTokens.TileVioletBg, SpatialTokens.TileBlueBg, SpatialTokens.TileSlateBg),
                ),
            )
            .focusRequester(focusRequester)
            .focusTarget()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.Plus, Key.Equals -> { controller.zoomImageBy(1.15f); true }
                    Key.Minus -> { controller.zoomImageBy(1f / 1.15f); true }
                    Key.Zero -> { controller.resetImageView(); true }
                    Key.DirectionLeft -> { controller.previewStep(-1); true }
                    Key.DirectionRight -> { controller.previewStep(1); true }
                    else -> false
                }
            }
            .pointerInput(session.entry.id) {
                detectTransformGestures { _, panChange, zoomChange, _ ->
                    controller.zoomImageBy(zoomChange)
                    controller.panImageBy(panChange.x, panChange.y)
                }
            }
            .pointerInput(session.entry.id) {
                detectTapGestures(onDoubleTap = { controller.resetImageView() })
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
        ) {
            // 变换只作用于图片内容层（真实位图或占位大图标），
            // 文件名与元信息行固定在 Column 底部，不随捏合缩放 / 旋转 / 平移
            // （评审 PreviewWindow #4）。
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = session.entry.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp)
                            .clip(RoundedCornerShape(SpatialTokens.RadiusPanel))
                            .graphicsLayer(
                                scaleX = controller.imageZoom,
                                scaleY = controller.imageZoom,
                                rotationZ = controller.imageRotationDegrees.toFloat(),
                                translationX = controller.imagePanX,
                                translationY = controller.imagePanY,
                            ),
                    )
                } else {
                    Icon(
                        PicoIcons.Outlined.Picture,
                        contentDescription = null,
                        tint = SpatialTokens.TileVioletInk,
                        modifier = Modifier
                            .size(120.dp)
                            .graphicsLayer(
                                scaleX = controller.imageZoom,
                                scaleY = controller.imageZoom,
                                rotationZ = controller.imageRotationDegrees.toFloat(),
                                translationX = controller.imagePanX,
                                translationY = controller.imagePanY,
                            ),
                    )
                }
            }
            Text(
                session.entry.name,
                fontSize = SpatialTokens.TitleSmSize,
                fontWeight = SpatialTokens.StrongWeight,
                color = SpatialTokens.TextPrimary,
            )
            Text(
                imageMetaLine(session.entry),
                fontSize = SpatialTokens.MetaSize,
                fontWeight = SpatialTokens.RegularWeight,
                color = SpatialTokens.TextSecondary,
            )
        }

        // 手势帮助开关（舞台右上角，≥60dp 热区）。
        FilesIconButton(
            icon = FilesIcons.Help,
            contentDescription = copy.imageGestureHelp,
            onClick = { showGestureHelp = !showGestureHelp },
            modifier = Modifier.align(Alignment.TopEnd).padding(SpatialTokens.Space2),
            iconSize = 24,
            tone = FilesTone.SECONDARY,
        )

        // 可关闭的轻量手势引导条：仅在用户打开帮助时出现。
        if (showGestureHelp) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(0.92f)
                    .padding(SpatialTokens.Space3)
                    .spatialGlassSurface(
                        shape = RoundedCornerShape(SpatialTokens.RadiusPill),
                        fill = SpatialTokens.GlassPill,
                        opaque = controller.opaqueSurfaces,
                    )
                    .padding(start = SpatialTokens.Space4, end = SpatialTokens.Space2, top = SpatialTokens.Space2, bottom = SpatialTokens.Space2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
            ) {
                Text(
                    copy.previewImageHint,
                    modifier = Modifier.weight(1f),
                    fontSize = SpatialTokens.CaptionSize,
                    fontWeight = SpatialTokens.RegularWeight,
                    color = SpatialTokens.TextPrimary,
                )
                FilesIconButton(
                    icon = FilesIcons.Close,
                    contentDescription = copy.close,
                    onClick = { showGestureHelp = false },
                    iconSize = 18,
                )
            }
        }
    }
}

/** 图片舞台自然元信息：大小 · 格式 · 像素尺寸（如「4.0 MB · PNG · 2560×1440」）。 */
private fun imageMetaLine(entry: FileEntry): String {
    val parts = mutableListOf(ByteFormat.humanize(entry.sizeBytes))
    val format = PathUtils.extensionOf(entry.name).uppercase().take(5)
    if (format.isNotBlank()) parts += format
    if (entry.hasDimensions) parts += "${entry.widthPx}×${entry.heightPx}"
    return parts.joinToString(" · ")
}

@Composable
private fun PdfStage(
    controller: FileCabinetController,
    actions: FilesActions,
    entry: FileEntry,
    modifier: Modifier = Modifier,
) {
    val copy = controller.copy
    val loader = LocalPdfPageLoader.current
    var pageBitmap by remember(entry.id, controller.pdfPage) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(entry.id) { mutableStateOf(false) }

    // 真实页数由 PdfRenderer 回填控制器（删除按文件名硬编码 12/30 的旧逻辑）。
    LaunchedEffect(entry.id, loader) {
        val current = loader ?: return@LaunchedEffect
        val count = current.pageCount(entry)
        if (count != null) controller.applyPdfPageCount(count) else failed = true
    }
    // 首次打开 / 翻页渲染当前页；截图 fake 同步返回高保真 A4 样页。
    LaunchedEffect(entry.id, controller.pdfPage, loader) {
        val current = loader ?: return@LaunchedEffect
        val bitmap = current.renderPage(entry, controller.pdfPage, PdfPageLogic.RENDER_TARGET_WIDTH_PX)
        pageBitmap = bitmap
        failed = bitmap == null
    }
    // 旧页位图在页码切换 / 离开舞台时回收；当前正在显示的位图不在本次回收范围内。
    DisposableEffect(pageBitmap) {
        val current = pageBitmap
        onDispose {
            current?.let { runCatching { it.asAndroidBitmap().recycle() } }
        }
    }

    // 页码 / 翻页 / 缩放统一由 PreviewToolbar 提供（避免舞台内与工具栏重复控件）。
    // 舞台高度由外层 weight 固定：页位图以 ContentScale.Fit 完整适配卡片可视区，
    // 保证 A4 整页（蓝标题栏 / 中文段落 / 表格 / 页码）在 W2 帧内完整可见、
    // 不被滚动视口折叠裁切；真机放大后的滚动 / 平移阅读由 Day9 真机矩阵验收。
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight()
                .graphicsLayer(scaleX = controller.pdfZoom, scaleY = controller.pdfZoom)
                .clip(RoundedCornerShape(SpatialTokens.RadiusPanel))
                .background(SpatialTokens.GlassWindowStrong)
                .border(
                    width = SpatialTokens.RimWidth,
                    brush = SpatialTokens.EdgeLight,
                    shape = RoundedCornerShape(SpatialTokens.RadiusPanel),
                )
                .padding(SpatialTokens.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space3),
        ) {
            val bitmap = pageBitmap
            when {
                bitmap != null -> Image(
                    bitmap = bitmap,
                    contentDescription = FilesI18nFormat(
                        copy.previewPagePattern,
                        controller.pdfPage,
                        controller.pdfPageCount,
                    ),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(8.dp)),
                )
                failed -> FilesStateView(
                    icon = PicoIcons.Outlined.Article,
                    title = copy.previewPdfErrorTitle,
                    body = copy.previewPdfErrorBody,
                    modifier = Modifier.fillMaxWidth(),
                    primaryLabel = copy.previewOpenExternal,
                    onPrimary = {
                        actions.commit()
                        // PDF 渲染失败后的「用其他应用打开」：失败也要给无应用反馈。
                        val opened = actions.openExternal(entry)
                        if (!opened) {
                            controller.showToast(
                                FilesI18nFormat(copy.statusExternalUnavailablePattern, entry.name),
                            )
                        }
                    },
                )
                else -> PdfPageSkeleton()
            }
        }
    }
}

/** PDF 首帧 / 翻页加载中的骨架：原 1 条深色标题条 + 9 条灰线 mock 原样保留。 */
@Composable
private fun PdfPageSkeleton() {
    Box(
        modifier = Modifier
            .fillMaxWidth(0.55f)
            .height(18.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(SpatialTokens.TextPrimary.copy(alpha = 0.78f)),
    )
    repeat(9) { index ->
        Box(
            modifier = Modifier
                .fillMaxWidth(if (index % 4 == 3) 0.62f else 1f)
                .height(12.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(SpatialTokens.HairlineStrong),
        )
    }
}

@Composable
private fun ZipStage(controller: FileCabinetController, actions: FilesActions, modifier: Modifier = Modifier) {
    val copy = controller.copy
    val result = controller.zipResult
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(SpatialTokens.RadiusPanel))
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusPanel),
                fill = SpatialTokens.GlassCard,
                opaque = controller.opaqueSurfaces,
            )
            .padding(SpatialTokens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space3),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3)) {
            Icon(FilesIcons.Copy, contentDescription = null, tint = SpatialTokens.TileAmberInk, modifier = Modifier.size(24.dp))
            Text(
                if (result != null) "${copy.previewZipTitle} · ${FilesI18nFormat(copy.previewZipEntriesPattern, result.acceptedEntries)}"
                else copy.previewZipTitle,
                modifier = Modifier.weight(1f),
                fontSize = SpatialTokens.BodySize,
                fontWeight = SpatialTokens.StrongWeight,
                color = SpatialTokens.TextPrimary,
            )
            FilesButton(
                text = copy.previewZipExtractAll,
                onClick = {
                    actions.commit()
                    val activity = context.findLaunchActivity()
                    if (activity != null) {
                        activity.launchOpenDocumentTree { uri -> controller.onZipTargetPicked(uri?.toString()) }
                    } else {
                        controller.onZipTargetPicked(null)
                    }
                },
                tone = FilesTone.PRIMARY,
                leadingIcon = PicoIcons.Outlined.Download,
            )
        }
        if (result == null) {
            Text(zipFallbackText(controller), fontSize = SpatialTokens.BodySmSize, color = SpatialTokens.TextMuted)
        } else {
            // 树区是独立滚动视口：外包 Box 叠 24dp 底部渐隐，末行（含「预览/提取」按钮）
            // 半切时收进渐变而不是被卡片圆角硬切（glass 升级点②）。
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                ) {
                    ZipNodeRow(result.root, depth = 0, controller = controller, actions = actions)
                }
                ZipTreeBottomFade(Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

/** ZIP 树滚动视口底部渐隐条（与 W1 文件列表同款：24dp，透明 → 窗口玻璃色）。 */
@Composable
private fun ZipTreeBottomFade(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp)
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, SpatialTokens.GlassWindow),
                ),
            ),
    )
}

@Composable
private fun ZipNodeRow(
    node: ZipTreeNode,
    depth: Int,
    controller: FileCabinetController,
    actions: FilesActions,
) {
    if (node.name.isEmpty()) {
        node.children.forEach { child -> ZipNodeRow(child, depth, controller, actions) }
        return
    }
    val expanded = node.path in controller.zipExpanded
    if (node.isDirectory) {
        // 目录整行可点切换展开 / 折叠；chevron 只是行内指示，不再是唯一热区（评审 ZIP #8）。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SpatialTokens.HitMin)
                .padding(start = (depth * 18).dp)
                .clip(RoundedCornerShape(SpatialTokens.RadiusControl))
                .spatialHoverEffect()
                .clickable(role = Role.Button, onClickLabel = node.name) {
                    actions.select()
                    controller.toggleZipNode(node.path)
                }
                .padding(end = SpatialTokens.Space2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
        ) {
            Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                Icon(
                    if (expanded) FilesIcons.ChevronDown else FilesIcons.ChevronRight,
                    contentDescription = null,
                    tint = SpatialTokens.TextMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
            Icon(PicoIcons.Outlined.Folder, contentDescription = null, tint = SpatialTokens.TileBlueInk, modifier = Modifier.size(22.dp))
            Text(
                node.name,
                modifier = Modifier.weight(1f),
                fontSize = SpatialTokens.BodySmSize,
                fontWeight = SpatialTokens.BodyWeight,
                color = SpatialTokens.TextPrimary,
                maxLines = 1,
            )
        }
        if (expanded) {
            node.children.forEach { child -> ZipNodeRow(child, depth + 1, controller, actions) }
        }
    } else {
        // 文件节点整行可点 = 预览；尾部提供「预览 / 提取」单条目动作（接通既有双语键）。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SpatialTokens.HitMin)
                .padding(start = (depth * 18).dp)
                .clip(RoundedCornerShape(SpatialTokens.RadiusControl))
                .spatialHoverEffect()
                .clickable(role = Role.Button, onClickLabel = node.name) {
                    actions.commit()
                    controller.previewZipEntry(node)
                }
                .padding(end = SpatialTokens.Space2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
        ) {
            Spacer(Modifier.size(44.dp))
            Icon(PicoIcons.Outlined.Article, contentDescription = null, tint = SpatialTokens.TextMuted, modifier = Modifier.size(22.dp))
            Text(
                node.name,
                modifier = Modifier.weight(1f),
                fontSize = SpatialTokens.BodySmSize,
                fontWeight = SpatialTokens.BodyWeight,
                color = SpatialTokens.TextPrimary,
                maxLines = 1,
            )
            if (node.entry != null) {
                Text(ByteFormat.humanize(node.entry.sizeBytes), fontSize = SpatialTokens.CaptionSize, color = SpatialTokens.TextMuted)
            }
            FilesButton(
                text = controller.copy.previewZipPreviewEntry,
                onClick = { actions.commit(); controller.previewZipEntry(node) },
                tone = FilesTone.SECONDARY,
                modifier = Modifier.heightIn(min = 48.dp),
            )
            FilesIconButton(
                icon = PicoIcons.Outlined.Download,
                contentDescription = controller.copy.previewZipExtractEntry,
                onClick = { actions.select(); controller.extractZipEntry(node) },
                iconSize = 20,
            )
        }
    }
}

@Composable
private fun TextStage(entry: FileEntry, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(SpatialTokens.RadiusPanel))
            .spatialGlassSurface(shape = RoundedCornerShape(SpatialTokens.RadiusPanel), fill = SpatialTokens.GlassWindowStrong)
            .padding(SpatialTokens.SectionGap)
            .verticalScroll(rememberScrollState()),
    ) {
        Text(
            io.github.boulea7.spatialfiles.state.CabinetFixtures.sampleText(
                entry,
                SourceTitles.kindLabel(entry.sourceKind, LocalFilesCopy.current),
            ),
            fontSize = SpatialTokens.BodySize,
            fontWeight = SpatialTokens.RegularWeight,
            color = SpatialTokens.TextPrimary,
        )
    }
}

@Composable
private fun ExternalStage(
    controller: FileCabinetController,
    entry: FileEntry,
    actions: FilesActions,
    modifier: Modifier = Modifier,
) {
    val copy = controller.copy
    val kind = io.github.boulea7.spatialfiles.core.preview.TypeRouter.route(entry.name, entry.mimeHint)
    val icon = when (kind) {
        PreviewKind.VIDEO -> PicoIcons.Outlined.PlayerPlay
        PreviewKind.AUDIO -> FilesIcons.MusicNote
        else -> PicoIcons.Outlined.Article
    }
    FilesStateView(
        icon = icon,
        title = copy.previewExternalTitle,
        body = FilesI18nFormat(copy.previewExternalBodyPattern, entry.name),
        modifier = modifier,
        primaryLabel = copy.previewOpenExternal,
        onPrimary = {
            actions.commit()
            // Item 3：与 W1 handleFileClick 同一成败口径，失败时提示无可用应用。
            val opened = actions.openExternal(entry)
            controller.showToast(
                FilesI18nFormat(
                    if (opened) copy.statusExternalRequestedPattern
                    else copy.statusExternalUnavailablePattern,
                    entry.name,
                ),
            )
        },
    )
}

@Composable
private fun PreviewToolbar(controller: FileCabinetController, actions: FilesActions, kind: PreviewKind) {
    val copy = controller.copy
    // 文件信息入口已移到 PreviewHeader 标题行右侧。TEXT / ZIP 自带滚动与解压
    // 动作，VIDEO/AUDIO/EXTERNAL 的外部打开在舞台态内，都没有缩放/翻页控件：
    // 直接返回、不发射空 Row，避免在舞台与传输卡之间留下一个孤零零的居中按钮
    // 和额外的 spacedBy 间距。
    if (kind != PreviewKind.IMAGE && kind != PreviewKind.PDF) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (kind) {
            PreviewKind.IMAGE -> {
                FilesIconButton(
                    icon = PicoIcons.Outlined.ArrowLeft,
                    contentDescription = copy.previewPrev,
                    onClick = { actions.select(); controller.previewStep(-1) },
                )
                FilesIconButton(
                    icon = PicoIcons.Outlined.ZoomOut,
                    contentDescription = copy.previewZoomOut,
                    onClick = { actions.select(); controller.zoomImageBy(1f / 1.2f) },
                )
                FilesIconButton(
                    icon = FilesIcons.CircularArrow,
                    contentDescription = copy.previewReset,
                    onClick = { actions.select(); controller.resetImageView() },
                )
                FilesIconButton(
                    icon = PicoIcons.Outlined.ZoomIn,
                    contentDescription = copy.previewZoomIn,
                    onClick = { actions.select(); controller.zoomImageBy(1.2f) },
                )
                FilesIconButton(
                    icon = FilesIcons.Rotate,
                    contentDescription = copy.previewRotate,
                    onClick = { actions.select(); controller.rotateImage() },
                )
                FilesIconButton(
                    icon = PicoIcons.Outlined.ArrowRight,
                    contentDescription = copy.previewNext,
                    onClick = { actions.select(); controller.previewStep(1) },
                )
            }
            PreviewKind.PDF -> {
                FilesIconButton(
                    icon = PicoIcons.Outlined.ArrowLeft,
                    contentDescription = copy.previewPrev,
                    onClick = { actions.select(); controller.pdfPrevPage() },
                    enabled = controller.pdfPage > 1,
                )
                Text(
                    FilesI18nFormat(copy.previewPagePattern, controller.pdfPage, controller.pdfPageCount),
                    modifier = Modifier.padding(horizontal = SpatialTokens.GapMin),
                    fontSize = SpatialTokens.BodySize,
                    fontWeight = SpatialTokens.StrongWeight,
                    color = SpatialTokens.TextPrimary,
                )
                FilesIconButton(
                    icon = PicoIcons.Outlined.ArrowRight,
                    contentDescription = copy.previewNext,
                    onClick = { actions.select(); controller.pdfNextPage() },
                    enabled = controller.pdfPage < controller.pdfPageCount,
                )
                Spacer(Modifier.width(SpatialTokens.GapMin))
                FilesIconButton(
                    icon = PicoIcons.Outlined.ZoomOut,
                    contentDescription = copy.previewZoomOut,
                    onClick = { actions.select(); controller.zoomPdfBy(1f / 1.2f) },
                )
                FilesIconButton(
                    icon = FilesIcons.CircularArrow,
                    contentDescription = copy.previewReset,
                    onClick = { actions.select(); controller.resetPdfZoom() },
                )
                FilesIconButton(
                    icon = PicoIcons.Outlined.ZoomIn,
                    contentDescription = copy.previewZoomIn,
                    onClick = { actions.select(); controller.zoomPdfBy(1.2f) },
                )
            }
            // 其余类型在函数开头已提前返回；这里的 else 仅为 when 穷尽性保留。
            else -> Unit
        }
    }
}

@Composable
private fun PreviewInfoCard(controller: FileCabinetController, session: io.github.boulea7.spatialfiles.state.PreviewSession) {
    val copy = controller.copy
    ModalGlassDialog(
        title = copy.infoTitle,
        onDismiss = { controller.previewInfoOpen = false },
        content = {
            InfoLine(copy.infoName, session.entry.name)
            InfoLine(
                copy.infoType,
                SourceTitles.previewKindLabel(session.kind, CoreI18n.forLocale(controller.locale)),
            )
            if (session.entry.sizeBytes > 0) InfoLine(copy.infoSize, ByteFormat.humanize(session.entry.sizeBytes))
            if (session.entry.modifiedEpochMs > 0) InfoLine(copy.infoModified, formatEpoch(session.entry.modifiedEpochMs, controller.locale))
        },
        actions = {
            FilesButton(copy.done, { controller.previewInfoOpen = false }, tone = FilesTone.PRIMARY)
        },
    )
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin)) {
        Text(label, modifier = Modifier.width(96.dp), fontSize = SpatialTokens.BodySmSize, fontWeight = FontWeight.SemiBold, color = SpatialTokens.TextMuted)
        Text(value, modifier = Modifier.weight(1f), fontSize = SpatialTokens.BodySmSize, color = SpatialTokens.TextPrimary)
    }
}

// ----------------------------------------------------------------------
// 传输列表（W2 下半部，F7）
// ----------------------------------------------------------------------

@Composable
internal fun TransferCard(controller: FileCabinetController, actions: FilesActions, modifier: Modifier = Modifier) {
    val copy = controller.copy
    val core = CoreI18n.forLocale(controller.locale)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(SpatialTokens.RadiusWindow))
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusWindow),
                fill = SpatialTokens.GlassWindow,
                opaque = controller.opaqueSurfaces,
            )
            .padding(SpatialTokens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3)) {
            Text(
                copy.w2TransfersSection,
                modifier = Modifier.weight(1f),
                fontSize = SpatialTokens.TitleSmSize,
                fontWeight = SpatialTokens.StrongWeight,
                color = SpatialTokens.TextPrimary,
            )
            Text(
                FilesI18nFormat(
                    copy.transfersSummaryPattern,
                    controller.transfers.count { !it.isTerminal },
                    controller.transfers.size,
                ),
                fontSize = SpatialTokens.MetaSize,
                fontWeight = SpatialTokens.BodyWeight,
                color = SpatialTokens.TextMuted,
            )
        }
        if (controller.transfers.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(SpatialTokens.Space4),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
            ) {
                Icon(PicoIcons.Outlined.Download, contentDescription = null, tint = SpatialTokens.TextMuted, modifier = Modifier.size(36.dp))
                Text(copy.w2TransferEmpty, fontSize = SpatialTokens.BodySize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextSecondary)
                Text(copy.w2TransferEmptyHint, fontSize = SpatialTokens.BodySmSize, color = SpatialTokens.TextMuted)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
            ) {
                items(controller.transfers, key = { it.id }) { task ->
                    TransferRow(task, controller, actions, core)
                }
            }
        }
    }
}

@Composable
private fun TransferRow(task: TransferTask, controller: FileCabinetController, actions: FilesActions, core: CoreCopy) {
    val copy = controller.copy
    val directionLabel = when (task.direction) {
        TransferDirection.DOWNLOAD -> core.transferDirectionDownload
        TransferDirection.UPLOAD -> core.transferDirectionUpload
        TransferDirection.COPY -> core.transferDirectionCopy
    }
    val stateLabel = when (task.state) {
        TransferState.QUEUED -> core.transferStateQueued
        TransferState.RUNNING -> core.transferStateRunning
        TransferState.COMPLETED -> core.transferStateCompleted
        TransferState.FAILED -> core.transferStateFailed
        TransferState.CANCELLED -> core.transferStateCancelled
    }
    val (tileBg, tileInk, directionIcon) = when (task.direction) {
        TransferDirection.DOWNLOAD -> Triple(SpatialTokens.TileBlueBg, SpatialTokens.TileBlueInk, PicoIcons.Outlined.Download)
        TransferDirection.UPLOAD -> Triple(SpatialTokens.TileGreenBg, SpatialTokens.TileGreenInk, FilesIcons.Upload)
        TransferDirection.COPY -> Triple(SpatialTokens.TileVioletBg, SpatialTokens.TileVioletInk, FilesIcons.Copy)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusRow),
                fill = SpatialTokens.GlassCard,
                opaque = controller.opaqueSurfaces,
            )
            .padding(horizontal = SpatialTokens.Space4, vertical = SpatialTokens.Space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(SpatialTokens.RadiusIcon))
                .background(tileBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(directionIcon, contentDescription = null, tint = tileInk, modifier = Modifier.size(24.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space2)) {
                Text(
                    task.sourceName ?: task.sourceRef,
                    modifier = Modifier.weight(1f),
                    fontSize = SpatialTokens.BodySmSize,
                    fontWeight = SpatialTokens.StrongWeight,
                    color = SpatialTokens.TextPrimary,
                    maxLines = 1,
                )
                Text(
                    directionLabel + " · " + stateLabel,
                    fontSize = SpatialTokens.CaptionSize,
                    fontWeight = SpatialTokens.BodyWeight,
                    color = when (task.state) {
                        TransferState.COMPLETED -> SpatialTokens.OkInk
                        TransferState.FAILED, TransferState.CANCELLED -> SpatialTokens.DangerInk
                        TransferState.RUNNING -> SpatialTokens.AccentSurface
                        TransferState.QUEUED -> SpatialTokens.TextMuted
                    },
                    maxLines = 1,
                )
            }
            FilesProgressBar(
                fraction = task.progressFraction,
                color = when (task.state) {
                    TransferState.COMPLETED -> SpatialTokens.ProgressFillOk
                    TransferState.FAILED, TransferState.CANCELLED -> SpatialTokens.ProgressFillError
                    else -> SpatialTokens.ProgressFill
                },
                height = 8.dp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3)) {
                Text(
                    FilesI18nFormat(copy.transferPercentPattern, (task.progressFraction * 100).toInt()),
                    fontSize = SpatialTokens.CaptionSize,
                    color = SpatialTokens.TextMuted,
                )
                if (task.state == TransferState.RUNNING && task.speedBps > 0) {
                    Text(
                        FilesI18nFormat(copy.transferSpeedPattern, ByteFormat.humanize(task.speedBps)),
                        fontSize = SpatialTokens.CaptionSize,
                        color = SpatialTokens.TextMuted,
                    )
                }
                if (task.state == TransferState.COMPLETED) {
                    Text(copy.transferCompletedLine, fontSize = SpatialTokens.CaptionSize, color = SpatialTokens.OkInk)
                }
            }
        }
        when (task.state) {
            TransferState.QUEUED, TransferState.RUNNING -> FilesIconButton(
                icon = FilesIcons.Close,
                contentDescription = copy.transferCancel,
                onClick = { actions.destructive(); controller.cancelTransfer(task.id) },
                tone = FilesTone.SECONDARY,
                iconSize = 20,
            )
            TransferState.FAILED, TransferState.CANCELLED -> FilesIconButton(
                icon = FilesIcons.CircularArrow,
                contentDescription = copy.transferRetry,
                onClick = { actions.commit(); controller.retryTransfer(task.id) },
                tone = FilesTone.PRIMARY,
                iconSize = 22,
            )
            TransferState.COMPLETED -> Icon(
                PicoIcons.Outlined.Check,
                contentDescription = copy.transferCompletedLine,
                tint = SpatialTokens.OkInk,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

/** ZIP 面板无树结果时的兜底文案（核心双语文案）。 */
@Composable
private fun zipFallbackText(controller: FileCabinetController): String =
    CoreI18n.forLocale(controller.locale).zipEncryptedUnsupported
