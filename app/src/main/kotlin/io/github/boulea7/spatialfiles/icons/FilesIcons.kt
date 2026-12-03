package io.github.boulea7.spatialfiles.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * SpatialFiles 原创线性图标集（docs/SPEC.md §1/§9：图标统一线性 VectorDrawable 风格、
 * 圆角端点、1.8–2dp 描边；禁止 emoji 当图标；描边颜色在使用点由 `Icon(tint=…)`
 * 经主题令牌着色，矢量内的占位色会被 tint 覆盖）。
 *
 * 通用操作（搜索/文件夹/删除/编辑/缩放/播放等）直接使用 PICO Spatial SDK 设计系统
 * `PicoIcons.Outlined/Filled`；本对象只收录 PICO 图标集缺失或需要保持文件柜
 * 品牌一致性的字形（关闭、刷新、复制、上传、服务器、GazeDrop 收件箱、警告、
 * 语言、对比度、字号、减弱动效、触觉、音效、双窗文件柜品牌标、音符、chevron）。
 * 全部为项目原创路径，随 Apache-2.0 发布，登记于 `ASSET_CREDITS.md`。
 */
object FilesIcons {

    /** 用统一描边参数构建单路径图标。 */
    private fun strokeIcon(
        name: String,
        strokeWidth: Float = 1.8f,
        buildPath: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).path(
        fill = null,
        stroke = SolidColor(Color(0xFF1F2430)),
        strokeLineWidth = strokeWidth,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = buildPath,
    ).build()

    /** 圆角矩形子路径（顺时针，圆角半径 r）。 */
    private fun PathBuilder.roundRect(x0: Float, y0: Float, x1: Float, y1: Float, r: Float) {
        moveTo(x0 + r, y0)
        lineTo(x1 - r, y0)
        arcTo(r, r, 0f, false, true, x1, y0 + r)
        lineTo(x1, y1 - r)
        arcTo(r, r, 0f, false, true, x1 - r, y1)
        lineTo(x0 + r, y1)
        arcTo(r, r, 0f, false, true, x0, y1 - r)
        lineTo(x0, y0 + r)
        arcTo(r, r, 0f, false, true, x0 + r, y0)
        close()
    }

    val Close: ImageVector by lazy {
        strokeIcon("FilesClose", strokeWidth = 2f) {
            moveTo(6f, 6f); lineTo(18f, 18f)
            moveTo(18f, 6f); lineTo(6f, 18f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("FilesChevronRight") {
            moveTo(9.5f, 5f); lineTo(16.5f, 12f); lineTo(9.5f, 19f)
        }
    }

    val ChevronDown: ImageVector by lazy {
        strokeIcon("FilesChevronDown") {
            moveTo(5f, 9f); lineTo(12f, 16f); lineTo(19f, 9f)
        }
    }

    /** 顺时针环形箭头（刷新 / 旋转共用，语义由按钮文字区分）。 */
    val CircularArrow: ImageVector by lazy {
        strokeIcon("FilesCircularArrow") {
            // 约 300° 开口环，缺口在右上。
            moveTo(18.2f, 6.6f)
            arcTo(8f, 8f, 0f, true, false, 6.2f, 17.6f)
            // 箭头头部（位于缺口上端）。
            moveTo(18.6f, 3.4f); lineTo(18.6f, 7.6f); lineTo(14.4f, 7.6f)
        }
    }

    val Copy: ImageVector by lazy {
        strokeIcon("FilesCopy") {
            roundRect(8.5f, 8.5f, 20f, 20f, 2f)
            roundRect(4f, 4f, 15.5f, 15.5f, 2f)
        }
    }

    /**
     * 顺时针旋转 90°（图片预览）：约 270° 环 + 右上箭头 L，
     * 与 [CircularArrow]（刷新/复位环，缺口与箭头位置不同）区分。
     */
    val Rotate: ImageVector by lazy {
        strokeIcon("FilesRotate", strokeWidth = 1.9f) {
            moveTo(21f, 12f)
            arcTo(9f, 9f, 0f, true, false, 12f, 3f)
            // 顶部缺口右侧的短曲线，把环尾引到箭头拐角。
            quadTo(15.2f, 3.1f, 18.7f, 5.7f)
            lineTo(21f, 8f)
            // 箭头头部（右上 L）。
            moveTo(21f, 3f)
            lineTo(21f, 8f)
            lineTo(16f, 8f)
        }
    }

    val Upload: ImageVector by lazy {
        strokeIcon("FilesUpload") {
            moveTo(12f, 15.5f); lineTo(12f, 4.5f)
            moveTo(7.5f, 9f); lineTo(12f, 4.5f); lineTo(16.5f, 9f)
            moveTo(4.5f, 15.5f); lineTo(4.5f, 18.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 6f, 20f)
            lineTo(18f, 20f)
            arcTo(1.5f, 1.5f, 0f, false, true, 19.5f, 18.5f)
            lineTo(19.5f, 15.5f)
        }
    }

    /** NAS/SMB 服务器：两层机架 + 状态点。 */
    val Server: ImageVector by lazy {
        ImageVector.Builder(
            name = "FilesServer",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(
            fill = null,
            stroke = SolidColor(Color(0xFF1F2430)),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            roundRect(3.5f, 4f, 20.5f, 10.5f, 2f)
            roundRect(3.5f, 13.5f, 20.5f, 20f, 2f)
            // 状态点（圆头零长度线段）。
            moveTo(7.2f, 7.25f); lineTo(7.3f, 7.25f)
            moveTo(7.2f, 16.75f); lineTo(7.3f, 16.75f)
            moveTo(11f, 7.25f); lineTo(16.5f, 7.25f)
            moveTo(11f, 16.75f); lineTo(16.5f, 16.75f)
        }.build()
    }

    /** GazeDrop 收件箱：托盘 + 向下投递箭头。 */
    val Inbox: ImageVector by lazy {
        strokeIcon("FilesInbox") {
            // 向下箭头。
            moveTo(12f, 4f); lineTo(12f, 9.5f)
            moveTo(9.4f, 7.2f); lineTo(12f, 9.8f); lineTo(14.6f, 7.2f)
            // 托盘外沿。
            moveTo(3.5f, 12.5f); lineTo(5.6f, 5.8f)
            lineTo(18.4f, 5.8f); lineTo(20.5f, 12.5f)
            lineTo(20.5f, 18f)
            arcTo(1.5f, 1.5f, 0f, false, true, 19f, 19.5f)
            lineTo(5f, 19.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 3.5f, 18f)
            lineTo(3.5f, 12.5f)
            // 托盘内唇。
            moveTo(3.5f, 12.5f); lineTo(8.6f, 12.5f)
            lineTo(10.6f, 15.6f); lineTo(13.4f, 15.6f)
            lineTo(15.4f, 12.5f); lineTo(20.5f, 12.5f)
        }
    }

    val Warning: ImageVector by lazy {
        strokeIcon("FilesWarning", strokeWidth = 1.9f) {
            moveTo(12f, 4.2f)
            lineTo(21.2f, 19.2f)
            arcTo(1.2f, 1.2f, 0f, false, true, 20.2f, 20.8f)
            lineTo(3.8f, 20.8f)
            arcTo(1.2f, 1.2f, 0f, false, true, 2.8f, 19.2f)
            close()
            moveTo(12f, 10f); lineTo(12f, 14.2f)
            moveTo(12f, 17.2f); lineTo(12.05f, 17.2f)
        }
    }

    val Globe: ImageVector by lazy {
        strokeIcon("FilesGlobe") {
            moveTo(3.2f, 12f)
            arcTo(8.8f, 8.8f, 0f, false, true, 20.8f, 12f)
            arcTo(8.8f, 8.8f, 0f, false, true, 3.2f, 12f)
            close()
            moveTo(12f, 3.2f)
            arcTo(4.1f, 8.8f, 0f, false, true, 12f, 20.8f)
            arcTo(4.1f, 8.8f, 0f, false, true, 12f, 3.2f)
            close()
            moveTo(3.6f, 12f); lineTo(20.4f, 12f)
        }
    }

    /** 半实半圆对比（降低透明度）。 */
    val Contrast: ImageVector by lazy {
        ImageVector.Builder(
            name = "FilesContrast",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(
            fill = null,
            stroke = SolidColor(Color(0xFF1F2430)),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 3.5f)
            arcTo(8.5f, 8.5f, 0f, false, true, 12f, 20.5f)
            arcTo(8.5f, 8.5f, 0f, false, true, 12f, 3.5f)
            close()
        }.path(
            fill = SolidColor(Color(0xFF1F2430)),
        ) {
            moveTo(12f, 3.5f)
            arcTo(8.5f, 8.5f, 0f, false, false, 12f, 20.5f)
            close()
        }.build()
    }

    /** 字号：大写 A。 */
    val TypeSize: ImageVector by lazy {
        strokeIcon("FilesTypeSize") {
            moveTo(4.5f, 19.5f); lineTo(9.8f, 4.5f); lineTo(15.1f, 19.5f)
            moveTo(6.6f, 14.2f); lineTo(13f, 14.2f)
        }
    }

    /** 减弱动效：速度线。 */
    val ReduceMotion: ImageVector by lazy {
        strokeIcon("FilesReduceMotion") {
            moveTo(4f, 8f); lineTo(13f, 8f)
            moveTo(4f, 12f); lineTo(18f, 12f)
            moveTo(4f, 16f); lineTo(11f, 16f)
            moveTo(16.5f, 15.5f)
            arcTo(2.5f, 2.5f, 0f, false, true, 19f, 18f)
            arcTo(2.5f, 2.5f, 0f, false, true, 16.5f, 20.5f)
            arcTo(2.5f, 2.5f, 0f, false, true, 14f, 18f)
            arcTo(2.5f, 2.5f, 0f, false, true, 16.5f, 15.5f)
            close()
        }
    }

    /** 触觉：手机 + 两侧震动弧。 */
    val Haptic: ImageVector by lazy {
        strokeIcon("FilesHaptic") {
            roundRect(8.5f, 3.5f, 15.5f, 20.5f, 2.2f)
            moveTo(11f, 17.5f); lineTo(13f, 17.5f)
            moveTo(4.5f, 9f); lineTo(2.8f, 12f); lineTo(4.5f, 15f)
            moveTo(19.5f, 9f); lineTo(21.2f, 12f); lineTo(19.5f, 15f)
        }
    }

    /** 音效：扬声器 + 声波。 */
    val Sound: ImageVector by lazy {
        strokeIcon("FilesSound") {
            moveTo(4f, 9.5f); lineTo(8f, 9.5f); lineTo(12.5f, 5.5f)
            lineTo(12.5f, 18.5f); lineTo(8f, 14.5f); lineTo(4f, 14.5f)
            close()
            moveTo(15.5f, 9.2f)
            arcTo(4f, 4f, 0f, false, true, 15.5f, 14.8f)
            moveTo(18f, 6.8f)
            arcTo(7.4f, 7.4f, 0f, false, true, 18f, 17.2f)
        }
    }

    /** 双窗文件柜品牌标：三层抽屉柜。 */
    val Cabinet: ImageVector by lazy {
        strokeIcon("FilesCabinet", strokeWidth = 1.9f) {
            roundRect(3.5f, 4f, 20.5f, 20f, 2.6f)
            moveTo(4.2f, 10.6f); lineTo(19.8f, 10.6f)
            moveTo(4.2f, 15.2f); lineTo(19.8f, 15.2f)
            moveTo(11.5f, 7.3f); lineTo(12.5f, 7.3f)
            moveTo(11.5f, 12.9f); lineTo(12.5f, 12.9f)
            moveTo(11.5f, 17.7f); lineTo(12.5f, 17.7f)
        }
    }

    /** 人像 / 账户（SMB 用户名等账户字段；PICO 图标集无干净的单线人像）。 */
    val User: ImageVector by lazy {
        strokeIcon("FilesUser", strokeWidth = 1.9f) {
            // 头部圆（上下两个半弧拼成整圆）。
            moveTo(12f, 4.6f)
            arcTo(3.4f, 3.4f, 0f, false, true, 12f, 11.4f)
            arcTo(3.4f, 3.4f, 0f, false, true, 12f, 4.6f)
            close()
            // 肩线：从左肩经颈下到右肩的圆弧。
            moveTo(4.6f, 20f)
            quadTo(4.8f, 14.6f, 12f, 14.6f)
            quadTo(19.2f, 14.6f, 19.4f, 20f)
        }
    }

    /** 音乐音符（音频类型）。 */
    val MusicNote: ImageVector by lazy {
        strokeIcon("FilesMusicNote") {
            moveTo(9f, 18.5f); lineTo(9f, 6f); lineTo(19f, 4f); lineTo(19f, 16.5f)
            // 两个音符头（小圆）。
            moveTo(9f, 18.5f)
            arcTo(2.6f, 2.6f, 0f, false, true, 6.4f, 15.9f)
            arcTo(2.6f, 2.6f, 0f, false, true, 9f, 18.5f)
            close()
            moveTo(19f, 16.5f)
            arcTo(2.6f, 2.6f, 0f, false, true, 16.4f, 13.9f)
            arcTo(2.6f, 2.6f, 0f, false, true, 19f, 16.5f)
            close()
        }
    }

    /** 帮助 / 手势说明（圆圈问号，原创线性）。 */
    val Help: ImageVector by lazy {
        strokeIcon("FilesHelp", strokeWidth = 1.9f) {
            moveTo(12f, 3.6f)
            arcTo(8.4f, 8.4f, 0f, false, true, 12f, 20.4f)
            arcTo(8.4f, 8.4f, 0f, false, true, 12f, 3.6f)
            close()
            moveTo(9.4f, 9.4f)
            quadTo(9.6f, 6.4f, 12f, 6.4f)
            quadTo(14.6f, 6.4f, 14.6f, 9.1f)
            quadTo(14.6f, 11.3f, 12f, 11.7f)
            lineTo(12f, 13.6f)
            moveTo(11.6f, 16.6f)
            lineTo(12.4f, 16.6f)
        }
    }
}
