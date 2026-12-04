package io.github.boulea7.spatialfiles.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.IconButton
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.SwitchDefaults
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.*
import com.pico.spatial.ui.design.icons.filled.*
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import io.github.boulea7.spatialfiles.core.model.AppLocale
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.a11y.motionDurationMs
import io.github.boulea7.spatialfiles.core.preview.ImageSampling
import io.github.boulea7.spatialfiles.core.preview.PreviewKind
import io.github.boulea7.spatialfiles.core.preview.TypeRouter
import io.github.boulea7.spatialfiles.i18n.FilesCopy
import io.github.boulea7.spatialfiles.i18n.FilesI18n
import io.github.boulea7.spatialfiles.icons.FilesIcons
import io.github.boulea7.spatialfiles.platform.LaunchActivity
import io.github.boulea7.spatialfiles.platform.preview.ImageBitmapLoader
import io.github.boulea7.spatialfiles.state.FileCabinetController
import io.github.boulea7.spatialfiles.tokens.SpatialTokens
import io.github.boulea7.spatialfiles.tokens.spatialGlassSurface
import io.github.boulea7.spatialfiles.tokens.spatialHitTarget
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 「降低透明度」开关的全局传递：所有玻璃表面默认读取本 Local，确保开关贯穿
 * FilesSegmented / FilesSwitchRow / 对话框 / Toast / 各卡片（评审 Settings #3）。
 * 测试宿主未提供时默认 false（玻璃分支）。
 */
val LocalOpaqueSurfaces = staticCompositionLocalOf { false }

/**
 * 「减弱动效」开关的全局传递（SPEC §9：开启后过渡时长归零、状态变化保留）：
 * 所有仓库自管的 tween / 颜色过渡经 [motionDurationMs] 读取本 Local；
 * 测试宿主未提供时默认 false（正常动效）。生产由 [FilesTextDensity] 注入
 * `controller.reduceMotion`，设置页开关接线不变。
 */
val LocalReduceMotion = staticCompositionLocalOf { false }

/**
 * 真实位图加载端口（W1 网格/列表缩略图与 W2 大图舞台共用）：生产由 Main 两个根
 * 注入 `AndroidImageBitmapLoader`，截图测试注入同步确定性 fake；未提供时
 * [rememberLoadedImageBitmap] 返回 null，瓷砖 / 舞台回退原有类型图标与底色。
 */
val LocalImageBitmapLoader = staticCompositionLocalOf<ImageBitmapLoader?> { null }

/**
 * 按 [entry] 与长边上限 [maxLongEdgePx] 加载位图。条目 / 采样档 / loader 变化时
 * 重新加载；首帧与加载失败返回 null（调用方保留瓷砖底色与类型图标占位）。
 */
@Composable
fun rememberLoadedImageBitmap(entry: FileEntry, maxLongEdgePx: Int): ImageBitmap? {
    val loader = LocalImageBitmapLoader.current
    var bitmap by remember(entry.id, maxLongEdgePx) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(entry.id, maxLongEdgePx, loader) {
        val current = loader ?: return@LaunchedEffect
        bitmap = runCatching { current.loadImage(entry, maxLongEdgePx) }.getOrNull()
    }
    return bitmap
}

/** 当前语言的完整双语文案表（由 [FilesTextDensity] 按控制器 locale 提供）；
 *  通用覆盖层的无障碍标签等默认从这里取，避免硬编码英文（评审 FilesKit #19/#20）。 */
val LocalFilesCopy = staticCompositionLocalOf<FilesCopy> { FilesI18n.ZH_CN }

/** 三档字号通过 LocalDensity.fontScale 全局放大所有 sp（SPEC §9：1.0/1.15/1.3）；同时注入实底开关与文案表。 */
@Composable
fun FilesTextDensity(controller: FileCabinetController, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalDensity provides androidx.compose.ui.unit.Density(
            density = LocalDensity.current.density,
            fontScale = controller.fontScaleFactor,
        ),
        LocalOpaqueSurfaces provides controller.opaqueSurfaces,
        LocalReduceMotion provides controller.reduceMotion,
        LocalFilesCopy provides controller.copy,
    ) {
        content()
    }
}

enum class FilesTone { PRIMARY, SECONDARY, DANGER, OK, WARN, GHOST }

private fun toneColors(tone: FilesTone): Pair<Color, Color> = when (tone) {
    FilesTone.PRIMARY -> SpatialTokens.AccentSurface to SpatialTokens.AccentInk
    FilesTone.SECONDARY -> SpatialTokens.GlassSurface to SpatialTokens.TextPrimary
    FilesTone.DANGER -> SpatialTokens.DangerSurface to SpatialTokens.DangerInk
    FilesTone.OK -> SpatialTokens.OkSurface to SpatialTokens.OkInk
    FilesTone.WARN -> SpatialTokens.WarnSurface to SpatialTokens.WarnInk
    FilesTone.GHOST -> Color.Transparent to SpatialTokens.TextPrimary
}

/** 主题主按钮：≥60dp 热区、同心 16dp 圆角、令牌配色，可选前置线性图标或自定义前置内容（如 busy spinner）。 */
@Composable
fun FilesButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: FilesTone = FilesTone.PRIMARY,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    contentDescription: String? = null,
) {
    val (container, ink) = toneColors(tone)
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = SpatialTokens.ButtonMinHeight)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = ink),
        shape = RoundedCornerShape(SpatialTokens.RadiusControl),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = SpatialTokens.Space6,
            vertical = SpatialTokens.Space3,
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
        ) {
            when {
                leadingContent != null -> leadingContent()
                leadingIcon != null -> Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = text,
                fontSize = SpatialTokens.BodySize,
                fontWeight = SpatialTokens.StrongWeight,
                color = ink,
            )
        }
    }
}

/**
 * 图标按钮：热区 ≥60dp。禁用态交给 PICO [IconButton] 原生 `enabled=false`
 * （原生处理点击吞掉、禁用语义 / 焦点与禁用视觉），图标 tint 仍按令牌压暗为
 * TextMuted，保持与玻璃家族一致的禁用可读性（Q7/Q8）。
 */
@Composable
fun FilesIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: FilesTone = FilesTone.SECONDARY,
    iconSize: Int = 24,
) {
    val (container, ink) = toneColors(tone)
    val iconTint = if (enabled) ink else SpatialTokens.TextMuted
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(SpatialTokens.IconButtonSize),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = ink),
        shape = RoundedCornerShape(SpatialTokens.RadiusControl),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(iconSize.dp),
        )
    }
}

/**
 * 卡片右上角 / 列表行尾的紧凑「更多」按钮：视觉仅 [OVERFLOW_VISUAL_SIZE]（36dp）
 * 的低对比省略号，外层透明盒保持 [SpatialTokens.HitMin]（60dp）眼手热区；
 * hover / 聚焦时浮出浅底并加深图标，平时不与类型图标争夺视觉权重。
 */
@Composable
fun FilesOverflowButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Int = 18,
    /** 36dp 视觉块在 60dp 透明热区内的对齐：卡片角标用 TopEnd 贴角，行尾用 Center。 */
    visualAlignment: Alignment = Alignment.Center,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val highlighted = hovered || focused
    // Item 2：减弱动效开启时 hover / focus 颜色过渡时长归零（直接落到目标色）。
    val reduceMotion = LocalReduceMotion.current
    val hoverTweenMs = motionDurationMs(SpatialTokens.DurFastMs, reduceMotion)
    val visualBg by animateColorAsState(
        targetValue = if (highlighted) SpatialTokens.GlassSurface else Color.Transparent,
        animationSpec = tween(durationMillis = hoverTweenMs),
        label = "overflowButtonBg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (highlighted) SpatialTokens.TextPrimary else SpatialTokens.TextMuted,
        animationSpec = tween(durationMillis = hoverTweenMs),
        label = "overflowButtonTint",
    )
    Box(
        modifier = modifier
            .size(SpatialTokens.HitMin)
            // Q7/Q8 + README hover 全覆盖：溢出钮补统一的 spatialHoverEffect 注视高亮；
            // 自管 interactionSource 的底色 / 图标动画保留（clickable 仍用同一 source）。
            .spatialHoverEffect()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = contentDescription,
            ) { onClick() },
        contentAlignment = visualAlignment,
    ) {
        Box(
            modifier = Modifier
                .size(OVERFLOW_VISUAL_SIZE)
                .clip(RoundedCornerShape(SpatialTokens.RadiusIcon))
                .background(visualBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = PicoIcons.Outlined.Ellipsis,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(iconSize.dp),
            )
        }
    }
}

/** [FilesOverflowButton] 的纯视觉尺寸；热区由外层 60dp 盒承担。 */
private val OVERFLOW_VISUAL_SIZE: Dp = 36.dp

/** 设置行：标题 + 说明 + 品牌色 Switch（热区 ≥60dp）。 */
@Composable
fun FilesSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    opaque: Boolean? = null,
) {
    val opaqueEnabled = opaque ?: LocalOpaqueSurfaces.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusPanel),
                fill = SpatialTokens.GlassCard,
                opaque = opaqueEnabled,
            )
            .padding(SpatialTokens.CardPadding)
            .semantics { contentDescription = title },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(SpatialTokens.RadiusTile))
                    .background(SpatialTokens.TileBlueBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = SpatialTokens.TileBlueInk, modifier = Modifier.size(26.dp))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                fontSize = SpatialTokens.BodySize,
                fontWeight = SpatialTokens.StrongWeight,
                color = SpatialTokens.TextPrimary,
            )
            Text(
                text = description,
                fontSize = SpatialTokens.BodySmSize,
                fontWeight = SpatialTokens.RegularWeight,
                color = SpatialTokens.TextSecondary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.spatialHitTarget(),
            colors = SwitchDefaults.switchColors(
                checkedTrackColor = SpatialTokens.AccentSurface,
                checkedThumbColor = SpatialTokens.AccentInk,
                uncheckedTrackColor = SpatialTokens.Track,
                uncheckedThumbColor = SpatialTokens.GlassWindowStrong,
            ),
        )
    }
}

/** 分段选择（语言 / 字号 / 排序 / 同名策略）：等宽玻璃胶囊，选中为品牌实底。 */
@Composable
fun <T> FilesSegmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    opaque: Boolean? = null,
) {
    val opaqueEnabled = opaque ?: LocalOpaqueSurfaces.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space4),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            // Item 4（glass 问题 8/10，组件语言统一）：选中段用与 FilesButton 主 CTA
            // 同族的纯 AccentSurface 平填 + RadiusControl 同心圆角，不再经过
            // spatialGlassSurface——后者会叠 FaceLight 渐变 / EdgeLight 反光边 /
            // elevation 阴影，正是评审裁剪到的「蓝渐变 + rim + 柔影」来源。未选中段
            // 维持 GlassCard 玻璃胶囊；spatialHoverEffect / clickable / padding 保留。
            val segmentSurface = if (isSelected) {
                Modifier
                    .clip(RoundedCornerShape(SpatialTokens.RadiusControl))
                    .background(SpatialTokens.AccentSurface)
            } else {
                Modifier.spatialGlassSurface(
                    shape = RoundedCornerShape(SpatialTokens.RadiusControl),
                    fill = SpatialTokens.GlassCard,
                    opaque = opaqueEnabled,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = SpatialTokens.HitMin)
                    .then(segmentSurface)
                    .spatialHoverEffect()
                    .clickable(
                        role = androidx.compose.ui.semantics.Role.Button,
                        onClickLabel = label(option),
                    ) { onSelect(option) }
                    .padding(horizontal = SpatialTokens.Space4, vertical = SpatialTokens.Space3),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(option),
                    fontSize = SpatialTokens.BodySmSize,
                    fontWeight = if (isSelected) SpatialTokens.StrongWeight else SpatialTokens.BodyWeight,
                    color = if (isSelected) SpatialTokens.AccentInk else SpatialTokens.TextPrimary,
                )
            }
        }
    }
}

/** 文件类型瓷砖：目录/图片/视频/音频用线性图标，PDF/ZIP/其他文档用扩展名徽标。 */
@Composable
fun FileTypeTile(
    entry: FileEntry,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    val kind = TypeRouter.route(entry.name, entry.mimeHint)
    // 图片类型瓷砖接入真实缩略图（320px 采样档）；加载中 / 失败时 thumb 为 null，
    // 保留外层瓷砖底色与原有 Picture 图标分支。CabinetScreen 的四个调用点
    // （FileRow 52dp / FileGridCard 60dp 等）无需改动即全部获得缩略图。
    val thumb = if (kind == PreviewKind.IMAGE) {
        rememberLoadedImageBitmap(entry, ImageSampling.THUMBNAIL_LONG_EDGE_PX)
    } else {
        null
    }
    val (bg, ink, icon, badge) = when {
        entry.isDirectory -> TileStyle(SpatialTokens.TileBlueBg, SpatialTokens.TileBlueInk, PicoIcons.Outlined.Folder, null)
        kind == PreviewKind.IMAGE -> TileStyle(SpatialTokens.TileVioletBg, SpatialTokens.TileVioletInk, PicoIcons.Outlined.Picture, null)
        kind == PreviewKind.VIDEO -> TileStyle(SpatialTokens.TileRoseBg, SpatialTokens.TileRoseInk, PicoIcons.Outlined.PlayerPlay, null)
        kind == PreviewKind.AUDIO -> TileStyle(SpatialTokens.TileGreenBg, SpatialTokens.TileGreenInk, FilesIcons.MusicNote, null)
        kind == PreviewKind.TEXT -> TileStyle(SpatialTokens.TileGreenBg, SpatialTokens.TileGreenInk, PicoIcons.Outlined.Text, null)
        kind == PreviewKind.PDF -> TileStyle(SpatialTokens.TileRoseBg, SpatialTokens.TileRoseInk, PicoIcons.Outlined.Article, "PDF")
        kind == PreviewKind.ZIP -> TileStyle(SpatialTokens.TileAmberBg, SpatialTokens.TileAmberInk, PicoIcons.Outlined.Article, "ZIP")
        else -> {
            val ext = io.github.boulea7.spatialfiles.core.path.PathUtils.extensionOf(entry.name)
                .uppercase().take(4)
            TileStyle(SpatialTokens.TileSlateBg, SpatialTokens.TileSlateInk, PicoIcons.Outlined.Article, ext.ifBlank { "FILE" })
        }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(SpatialTokens.RadiusIcon))
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(SpatialTokens.RadiusIcon)),
            )
        } else if (badge != null) {
            Text(
                text = badge,
                fontSize = (size.value * 0.26f).sp,
                fontWeight = FontWeight.Bold,
                color = ink,
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(size * 0.52f),
            )
        }
    }
}

private data class TileStyle(val bg: Color, val ink: Color, val icon: ImageVector, val badge: String?)

/** 线性进度条（自绘，避免依赖 material3；圆角轨道 + 令牌填充）。 */
@Composable
fun FilesProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = SpatialTokens.ProgressFill,
    trackColor: Color = SpatialTokens.ProgressTrack,
    height: Dp = 10.dp,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(SpatialTokens.RadiusPill))
            .background(trackColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(height)
                .clip(RoundedCornerShape(SpatialTokens.RadiusPill))
                .background(color),
        )
    }
}

enum class BannerTone { INFO, WARNING, ERROR, OK }

/** 状态条：语义软底 + 线性图标 + 完整中文句子 + 可选动作（重授/重试）。 */
@Composable
fun StatusBanner(
    text: String,
    modifier: Modifier = Modifier,
    tone: BannerTone = BannerTone.INFO,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val (bg, ink, defaultIcon) = when (tone) {
        BannerTone.INFO -> Triple(SpatialTokens.TileBlueBg, SpatialTokens.TileBlueInk, FilesIcons.Server)
        BannerTone.WARNING -> Triple(SpatialTokens.WarnSurface, SpatialTokens.WarnInk, FilesIcons.Warning)
        BannerTone.ERROR -> Triple(SpatialTokens.DangerSurface, SpatialTokens.DangerInk, FilesIcons.Warning)
        BannerTone.OK -> Triple(SpatialTokens.OkSurface, SpatialTokens.OkInk, PicoIcons.Outlined.CheckCircle)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(SpatialTokens.RadiusPanel))
            .background(bg)
            .padding(horizontal = SpatialTokens.CardPadding, vertical = SpatialTokens.Space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        Icon(
            imageVector = icon ?: defaultIcon,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(26.dp),
        )
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            fontSize = SpatialTokens.BodySmSize,
            fontWeight = SpatialTokens.BodyWeight,
            color = ink,
        )
        if (actionLabel != null && onAction != null) {
            FilesButton(
                text = actionLabel,
                onClick = onAction,
                tone = FilesTone.SECONDARY,
                modifier = Modifier.heightIn(min = 52.dp),
            )
        }
    }
}

/** 空状态 / 错误态统一布局：大图标瓷砖 + 标题 + 说明 + 可选主动作。 */
@Composable
fun FilesStateView(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    iconTone: Color = SpatialTokens.TileBlueInk,
    iconBg: Color = SpatialTokens.TileBlueBg,
    primaryLabel: String? = null,
    onPrimary: (() -> Unit)? = null,
    primaryIcon: ImageVector? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SpatialTokens.Space4, vertical = SpatialTokens.Space3),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space3),
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(RoundedCornerShape(SpatialTokens.RadiusPanel))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = iconTone, modifier = Modifier.size(40.dp))
        }
        Text(
            text = title,
            fontSize = SpatialTokens.TitleSize,
            fontWeight = SpatialTokens.StrongWeight,
            color = SpatialTokens.TextPrimary,
        )
        Text(
            text = body,
            fontSize = SpatialTokens.BodySize,
            fontWeight = SpatialTokens.RegularWeight,
            color = SpatialTokens.TextSecondary,
        )
        if (primaryLabel != null && onPrimary != null) {
            FilesButton(
                text = primaryLabel,
                onClick = onPrimary,
                tone = FilesTone.PRIMARY,
                leadingIcon = primaryIcon,
            )
        }
        if (secondaryLabel != null && onSecondary != null) {
            FilesButton(
                text = secondaryLabel,
                onClick = onSecondary,
                tone = FilesTone.SECONDARY,
            )
        }
    }
}

/** 自绘模态玻璃对话框（不依赖 Android Dialog 窗口，JVM 截图可渲染）。 */
@Composable
fun ModalGlassDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissOnScrim: Boolean = true,
    /** 关闭按钮的本地化无障碍描述；null 时取 [LocalFilesCopy].close。 */
    closeContentDescription: String? = null,
    opaque: Boolean? = null,
    /**
     * 对话框打开后请求焦点的控件（Q7 模态默认焦点）：破坏性确认框传「取消」按钮的
     * FocusRequester，让手柄 / 键盘首焦落在安全动作；null 时只建立 focusGroup，
     * 不主动抢焦（重命名 / 新建文件夹等输入框自行请求焦点）。
     */
    initialFocusRequester: FocusRequester? = null,
    content: @Composable ColumnScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val opaqueEnabled = opaque ?: LocalOpaqueSurfaces.current
    val closeLabel = closeContentDescription ?: LocalFilesCopy.current.close
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SpatialTokens.GlassScrim)
            .clickable(
                interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = { if (dismissOnScrim) onDismiss() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = modifier
                .widthIn(max = SpatialTokens.ModalMaxWidth)
                .fillMaxWidth(0.92f)
                // 注：任务书要求的 Modifier.focusGroup() 在本仓 PICO Spatial 自带的
                // Compose 分叉（com.pico.spatial.ui:ui:2.2.3，build.gradle 排除了
                // 官方 androidx.compose.ui:ui 聚合件）中不存在该公开符号；最近等价
                // 做法是 initialFocusRequester 把首焦显式放到安全动作，对话框内
                // PICO Button / IconButton 本身都是可聚焦节点，手柄方向键可在组内遍历。
                .spatialGlassSurface(
                    shape = RoundedCornerShape(SpatialTokens.RadiusModal),
                    fill = SpatialTokens.GlassWindowStrong,
                    opaque = opaqueEnabled,
                )
                .padding(SpatialTokens.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
        ) {
            LaunchedEffect(Unit) {
                // JVM 截图宿主 / 焦点系统未就绪时 requestFocus 可能抛异常，与
                // RenameDialog 等既有焦点请求一致用 runCatching 兜底。
                runCatching { initialFocusRequester?.requestFocus() }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    fontSize = SpatialTokens.TitleSize,
                    fontWeight = SpatialTokens.StrongWeight,
                    color = SpatialTokens.TextPrimary,
                )
                FilesIconButton(
                    icon = FilesIcons.Close,
                    contentDescription = closeLabel,
                    onClick = onDismiss,
                    iconSize = 20,
                )
            }
            content()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpatialTokens.DestructiveGap, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions()
            }
        }
    }
}

/** 底部轻提示（玻璃胶囊 + 文案 + 关闭）。 */
@Composable
fun FilesToast(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissContentDescription: String? = null,
    opaque: Boolean? = null,
) {
    val opaqueEnabled = opaque ?: LocalOpaqueSurfaces.current
    val dismissLabel = dismissContentDescription ?: LocalFilesCopy.current.toastDismiss
    Row(
        modifier = modifier
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusPill),
                fill = SpatialTokens.GlassPill,
                opaque = opaqueEnabled,
            )
            .padding(start = SpatialTokens.Space5, end = SpatialTokens.Space2, top = SpatialTokens.Space2, bottom = SpatialTokens.Space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3),
    ) {
        Text(
            text = message,
            modifier = Modifier.widthIn(max = SpatialTokens.ToastMaxWidth),
            fontSize = SpatialTokens.BodySmSize,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.TextPrimary,
        )
        FilesIconButton(
            icon = FilesIcons.Close,
            contentDescription = dismissLabel,
            onClick = onDismiss,
            iconSize = 18,
        )
    }
}

/** W1 内子路由（SMB 表单 / 设置）的顶部返回栏：≥60dp 返回热区 + 标题 + 说明。 */
@Composable
fun SubRouteHeader(title: String, subtitle: String? = null, backLabel: String, onBack: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3),
    ) {
        FilesIconButton(
            icon = PicoIcons.Outlined.ArrowLeft,
            contentDescription = backLabel,
            onClick = onBack,
            iconSize = 26,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = SpatialTokens.TitleSize,
                fontWeight = SpatialTokens.StrongWeight,
                color = SpatialTokens.TextPrimary,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    fontSize = SpatialTokens.MetaSize,
                    fontWeight = SpatialTokens.RegularWeight,
                    color = SpatialTokens.TextMuted,
                )
            }
        }
    }
}

/** 时间戳按语言格式化（java.time，minSdk 32 原生可用）。 */
fun formatEpoch(epochMs: Long, locale: AppLocale): String {
    if (epochMs <= 0L) return ""
    val pattern = if (locale == AppLocale.EN) "MMM d, yyyy HH:mm" else "yyyy年M月d日 HH:mm"
    return DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
        .format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
}

/** 网格卡等窄空间用短日期：中文「M月d日」，英文「MMM d」。 */
fun formatEpochShort(epochMs: Long, locale: AppLocale): String {
    if (epochMs <= 0L) return ""
    val pattern = if (locale == AppLocale.EN) "MMM d" else "M月d日"
    return DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
        .format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
}

/** 从 Compose LocalContext 解包到承载 Composition 的 [LaunchActivity]。 */
tailrec fun Context.findLaunchActivity(): LaunchActivity? = when (this) {
    is LaunchActivity -> this
    is ContextWrapper -> baseContext.findLaunchActivity()
    else -> null
}
