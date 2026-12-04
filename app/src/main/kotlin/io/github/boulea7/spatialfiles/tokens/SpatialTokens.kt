package io.github.boulea7.spatialfiles.tokens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 截图捕获专用开关（仅 JVM Roborazzi 宿主提供 true）：Robolectric NATIVE 图形下，
 * `Modifier.shadow` 的 elevation GraphicsLayer 与半透明玻璃叠层会产生确定性的
 * 「残影胶囊」像素残留（见 StoreScreenScreenshotTest.assertNoGlassGhostResidual）。
 * 捕获模式下 [spatialGlassSurface] 跳过 elevation 阴影层（填充 / 面光 / 反光边
 * 与配色完全不变）；生产组合从不提供本 Local，渲染路径与真机一致。
 */
val LocalGlassCaptureSafe = staticCompositionLocalOf { false }

/**
 * SpatialFiles 白色液态玻璃主题令牌（docs/SPEC.md §1 / §9）。
 *
 * 由 `pico-design-lab/glass/v1/compose/GlassTokens.kt` 的材质层级、同心圆角、
 * 4dp 间距刻度、字号阶梯、反光边与动效曲线，落到本应用的**冷白 + 冷蓝边缘光**
 * 调色板（SPEC 锁定：高不透明度冷白玻璃、同心圆角 32/22/16dp、冷蓝边缘光、
 * 正文 #1F2430 置于白玻璃对比度 ≥4.5:1）。
 *
 * 硬约束（所有屏幕只通过本对象取值）：
 * - 可点热区 ≥ [HitMin]（60dp），相邻控件间距 ≥ [GapMin]（16dp），
 *   破坏性操作间隔 ≥ [DestructiveGap]（24dp）；
 * - 任何玻璃描边都是白色/浅蓝高光渐变 [EdgeLight]，**没有黑色或深灰实色描边**；
 * - 正文 ≥ 17sp Medium 基线（大字号由 `FilesTextDensity` 覆盖 LocalDensity.fontScale）；
 * - [spatialGlassSurface] 的 `opaque = true` 分支即「降低透明度」实白模式。
 */
object SpatialTokens {

    // ==================================================================
    // 1. 眼手工程几何（SP-ERG）
    // ==================================================================
    val HitMin: Dp = 60.dp
    /** 纯视觉小按钮（关闭等）的最小视觉尺寸；用透明 padding 把热区扩到 [HitMin]。 */
    val HitCompactVisual: Dp = 48.dp
    val GapMin: Dp = 16.dp
    val DestructiveGap: Dp = 24.dp
    val SectionGap: Dp = 24.dp

    val WindowPadding: Dp = 24.dp
    val PanelPadding: Dp = 24.dp
    val CardPadding: Dp = 20.dp
    val RailPadding: Dp = 16.dp
    val SubwindowWidth: Dp = 360.dp

    val RowMinHeight: Dp = 72.dp
    val SettingRowMinHeight: Dp = 76.dp
    val InputMinHeight: Dp = 60.dp
    val IconButtonSize: Dp = 60.dp
    val ButtonMinHeight: Dp = 60.dp

    val ModalMaxWidth: Dp = 560.dp
    val ToastMaxWidth: Dp = 460.dp
    val RailWidth: Dp = 288.dp
    val W2MinWidth: Dp = 560.dp
    val W2MinHeight: Dp = 560.dp

    // ==================================================================
    // 2. 4dp 间距刻度
    // ==================================================================
    val Space1: Dp = 4.dp
    val Space2: Dp = 8.dp
    val Space3: Dp = 12.dp
    val Space4: Dp = 16.dp
    val Space5: Dp = 20.dp
    val Space6: Dp = 24.dp
    val Space8: Dp = 32.dp
    val Space10: Dp = 40.dp
    val Space12: Dp = 48.dp

    // ==================================================================
    // 3. 同心圆角（外 = 内 +  inset：窗口 32 → 面板 22/24 → 行 18 → 控件 16）
    // ==================================================================
    val RadiusWindow: Dp = 32.dp
    val RadiusPanel: Dp = 22.dp
    val RadiusCard: Dp = 20.dp
    val RadiusRow: Dp = 18.dp
    val RadiusControl: Dp = 16.dp
    val RadiusIcon: Dp = 14.dp
    val RadiusTile: Dp = 15.dp
    val RadiusToast: Dp = 20.dp
    val RadiusModal: Dp = 28.dp
    val RadiusPill: Dp = 999.dp

    /** 反光边宽度（Glass v1 为 1.5dp；冷白面板在 JVM 截图与真机上 1dp 已清晰）。 */
    val RimWidth: Dp = 1.dp

    // ==================================================================
    // 4. 冷白液态玻璃材质层级（高基线不透明度，适配彩色透视房间）
    // ==================================================================
    val GlassWindow: Color = Color(0xF8FFFFFF)
    val GlassWindowStrong: Color = Color(0xFFFFFFFF)
    val GlassSurface: Color = Color(0xFFF2F5FA)
    val GlassCard: Color = Color(0xCCFFFFFF)
    val GlassElevated: Color = Color(0xF7FFFFFF)
    val GlassPill: Color = Color(0xCCFFFFFF)
    val GlassInput: Color = Color(0xE6FFFFFF)
    val GlassScrim: Color = Color(0x521B2A4A)

    /** 左上柔光箱 + 右下弱冷蓝反弹的面光。 */
    val FaceLight: Brush = Brush.linearGradient(
        0f to Color.White.copy(alpha = .42f),
        .42f to Color.Transparent,
        .76f to Color.Transparent,
        1f to Color(0x22DCEBFF),
    )

    /** 138° 反光描边：左上硬高光 → 中部近透明 → 右下冷蓝捕捉光；绝无黑边。 */
    val EdgeLight: Brush = Brush.linearGradient(
        0f to Color.White,
        .16f to Color.White.copy(alpha = .85f),
        .40f to Color.White.copy(alpha = .12f),
        .56f to Color.Transparent,
        .75f to Color.Transparent,
        1f to Color(0x90C9DEFF),
    )

    /** 分隔线 / 轨道：冷蓝低透明发丝线。 */
    val Hairline: Color = Color(0x1F2E4A6B)
    val HairlineStrong: Color = Color(0x332E4A6B)
    val Track: Color = Color(0x142E4A6B)

    // ==================================================================
    // 5. 语义前景与高对比动作色板
    // ==================================================================
    val TextPrimary: Color = Color(0xFF1F2430)
    val TextSecondary: Color = Color(0xFF4A5160)
    val TextMuted: Color = Color(0xFF66707F)
    val TextPlaceholder: Color = Color(0xFF8A93A3)
    val TextOnAccent: Color = Color(0xFFFFFFFF)

    val AccentSurface: Color = Color(0xFF2E5BFF)
    val AccentSurfacePressed: Color = Color(0xFF1F47D6)
    val AccentSoft: Color = Color(0x1F2E5BFF)
    val AccentInk: Color = Color(0xFFFFFFFF)
    val FocusRing: Color = Color(0xFF7FA0FF)

    val OkSurface: Color = Color(0xFFE3F2E8)
    val OkInk: Color = Color(0xFF2F6B45)
    val OkStrong: Color = Color(0xFF255C3A)

    val WarnSurface: Color = Color(0xFFFBF1DC)
    val WarnInk: Color = Color(0xFF8A5E16)

    val DangerSurface: Color = Color(0xFFF7E7E3)
    val DangerInk: Color = Color(0xFF96392F)
    val DangerStrong: Color = Color(0xFF7E2E26)

    // 语义图标瓷砖（52dp 软底）：来源/类型/状态分类用。
    val TileBlueBg: Color = Color(0xFFE7EEFF)
    val TileBlueInk: Color = Color(0xFF2E5BFF)
    val TileGreenBg: Color = Color(0xFFE3F2E8)
    val TileGreenInk: Color = Color(0xFF2F6B45)
    val TileAmberBg: Color = Color(0xFFFBF1DC)
    val TileAmberInk: Color = Color(0xFF8A5E16)
    val TileRoseBg: Color = Color(0xFFF7E7E3)
    val TileRoseInk: Color = Color(0xFF96392F)
    val TileSlateBg: Color = Color(0xFFE9EDF3)
    val TileSlateInk: Color = Color(0xFF4A5160)
    val TileVioletBg: Color = Color(0xFFEFE9FF)
    val TileVioletInk: Color = Color(0xFF5B44C9)

    /** 在线状态点（同时有文字/图标表达，不只靠颜色）。 */
    val StatusOnline: Color = Color(0xFF3A9D63)
    val StatusOffline: Color = Color(0xFF9AA3B2)
    val StatusBusy: Color = Color(0xFF2E5BFF)
    val StatusWarning: Color = Color(0xFFC08A2D)
    val StatusError: Color = Color(0xFFC0493C)

    // 进度条
    val ProgressTrack: Color = Color(0x1A2E4A6B)
    val ProgressFill: Color = AccentSurface
    val ProgressFillOk: Color = StatusOnline
    val ProgressFillError: Color = StatusError

    // ==================================================================
    // 6. 空间阅读字号阶梯（arm's-length；基线正文 17sp Medium）
    //    大字号档由 FilesTextDensity 以 fontScale 1.0/1.15/1.3 全局放大。
    // ==================================================================
    val DisplaySize = 34.sp
    val TitleSize = 22.sp
    val TitleSmSize = 19.sp
    val BodySize = 17.sp
    val BodySmSize = 15.sp
    val MetaSize = 15.sp
    val CaptionSize = 13.sp
    val BadgeSize = 12.sp

    val BodyWeight: FontWeight = FontWeight.Medium
    val StrongWeight: FontWeight = FontWeight.SemiBold
    val RegularWeight: FontWeight = FontWeight.Normal
    val BoldWeight: FontWeight = FontWeight.Bold

    // ==================================================================
    // 7. 动效（Glass v1 曲线/时长；「减弱动效」时界面改用 0ms 过渡）
    // ==================================================================
    val EaseOut: CubicBezierEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val EaseInOut: CubicBezierEasing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

    const val DurFastMs: Int = 150
    const val DurBaseMs: Int = 260
    const val DurSlowMs: Int = 460
    const val DurPressMs: Int = 90

    val GazeScale: Float = 1.02f
    val PressScale: Float = 0.97f

    /** 无过冲内容/路由过渡弹簧。 */
    fun <T> contentSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    /** 捏合/按压反馈弹簧（轻微过冲）。 */
    fun <T> pressSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium,
    )
}

/** Enforces the 60.dp x 60.dp eye-gaze + pinch minimum hit target on interactive controls. */
fun Modifier.spatialHitTarget(): Modifier =
    this.sizeIn(minWidth = SpatialTokens.HitMin, minHeight = SpatialTokens.HitMin)

/**
 * 白色液态玻璃表面：冷色 elevation 阴影 + 裁剪 + 高不透明度冷白填充 + 面光 +
 * 1dp 白色/浅蓝反光渐变描边（无黑边）。
 *
 * @param opaque 「降低透明度」模式：直接近不透明实白，不叠玻璃面光与反光边之外的透明层。
 */
fun Modifier.spatialGlassSurface(
    shape: Shape = RoundedCornerShape(SpatialTokens.RadiusPanel),
    fill: Color = SpatialTokens.GlassSurface,
    opaque: Boolean = false,
): Modifier = composed {
    // 截图宿主（LocalGlassCaptureSafe=true）跳过 elevation 阴影层，规避 Roborazzi
    // 半透明叠层残影；生产环境该 Local 为 false，阴影 / 材质层级保持不变。
    val captureSafe = LocalGlassCaptureSafe.current
    if (opaque) {
        return@composed this
            .then(
                if (captureSafe) {
                    Modifier
                } else {
                    Modifier.shadow(1.dp, shape, clip = false, ambientColor = Color(0x141B2A4A), spotColor = Color(0x181B2A4A))
                },
            )
            .clip(shape)
            .background(fill.compositeOver(Color.White))
            .border(width = SpatialTokens.RimWidth, brush = SpatialTokens.EdgeLight, shape = shape)
    }
    return@composed this
        .then(
            if (captureSafe) {
                Modifier
            } else {
                Modifier.shadow(2.dp, shape, clip = false, ambientColor = Color(0x221B2A4A), spotColor = Color(0x2A1B2A4A))
            },
        )
        .clip(shape)
        .background(fill)
        .background(SpatialTokens.FaceLight)
        .border(width = SpatialTokens.RimWidth, brush = SpatialTokens.EdgeLight, shape = shape)
}
