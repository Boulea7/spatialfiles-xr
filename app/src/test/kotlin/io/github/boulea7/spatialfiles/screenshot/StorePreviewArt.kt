package io.github.boulea7.spatialfiles.screenshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.asImageBitmap
import io.github.boulea7.spatialfiles.platform.preview.ImageBitmapLoader
import java.io.File
import kotlin.math.roundToInt

/**
 * 商店截图 / Robolectric 测试用的确定性图片样图工厂（任务 ITEM 1 的截图 seam）。
 *
 * 生产链路（[io.github.boulea7.spatialfiles.platform.preview.AndroidImageBitmapLoader]）
 * 解码真实 content URI；截图宿主注入 [fakeImageLoader]，同步返回本对象用
 * Canvas/Paint 绘制的确定性样图，使 W1 瓷砖与 W2 图片舞台在 Roborazzi 终帧中
 * 呈现「真实图片内容」而非 120dp 紫色 Picture 占位图标。
 *
 * 所有几何按 1280 长边设计并随实际位图尺寸等比缩放；中文优先加载仓库自带
 * Noto Sans SC 可变字体（recordStoreScreens / test 的 workingDir 均为 app/），
 * 失败回退 [Typeface.DEFAULT]。不使用随机数，同一 name/maxEdge 永远得到同一画面。
 */
object StorePreviewArt {

    private const val MAX_ART_LONG_EDGE = 1280

    /** 同步返回确定性样图的加载器（suspend SAM 内无挂起点，立即返回终态）。 */
    fun fakeImageLoader(): ImageBitmapLoader = ImageBitmapLoader { entry, maxLongEdgePx ->
        artworkFor(entry.name, maxLongEdgePx).asImageBitmap()
    }

    /** 按文件名语义绘制样图；长边取 min(maxEdge, 1280)，宽高比按内容类型。 */
    fun artworkFor(name: String, maxEdge: Int): Bitmap {
        val longEdge = maxEdge.coerceAtLeast(1).coerceAtMost(MAX_ART_LONG_EDGE)
        val (width, height) = dimensionsFor(name, longEdge)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val font = cjkTypeface
        paint.typeface = font
        when {
            name.contains("海报初稿") -> drawPoster(canvas, width, height, paint)
            name.contains("GazeDrop-照片") -> drawWarmPhoto(canvas, width, height, paint, name)
            name.contains("GazeDrop-截图") -> drawWireframe(canvas, width, height, paint, name, variant = VARIANT_SCREEN)
            name.contains("架构图") -> drawWireframe(canvas, width, height, paint, name, variant = VARIANT_ARCH)
            name.contains("流程图") -> drawWireframe(canvas, width, height, paint, name, variant = VARIANT_FLOW)
            else -> drawGeneric(canvas, width, height, paint, name)
        }
        return bitmap
    }

    private fun dimensionsFor(name: String, longEdge: Int): Pair<Int, Int> = when {
        name.contains("界面稿") -> longEdge to (longEdge * 9f / 16f).roundToInt().coerceAtLeast(1)
        name.contains("GazeDrop-照片") -> longEdge to (longEdge * 3f / 4f).roundToInt().coerceAtLeast(1)
        name.contains("海报初稿") ||
            name.contains("GazeDrop-截图") ||
            name.contains("架构图") ||
            name.contains("流程图") ->
            longEdge to (longEdge * 9f / 16f).roundToInt().coerceAtLeast(1)
        else -> longEdge to (longEdge * 3f / 4f).roundToInt().coerceAtLeast(1)
    }

    // ------------------------------------------------------------------
    // 海报初稿：16:9 蓝紫渐变海报 + 白色标题条 + 圆形 / 山形几何
    // ------------------------------------------------------------------

    private fun drawPoster(canvas: Canvas, w: Int, h: Int, p: Paint) {
        val s = w / DESIGN_W.toFloat()
        p.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(0xFF2F54EB.toInt(), 0xFF7C3AED.toInt(), 0xFFB45CF0.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        p.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null

        // 装饰圆与暖色太阳。
        drawCircle(canvas, p, w * 0.87f, h * 0.16f, w * 0.15f, 0x26FFFFFF)
        drawCircle(canvas, p, w * 0.10f, h * 0.88f, w * 0.20f, 0x1FFFFFFF)
        drawCircle(canvas, p, w * 0.70f, h * 0.30f, w * 0.075f, 0xFFFFD66B.toInt())

        // 山形几何（两层白色剪影）。
        val back = Path().apply {
            moveTo(0f, h.toFloat())
            lineTo(w * 0.26f, h * 0.60f)
            lineTo(w * 0.46f, h * 0.80f)
            lineTo(w * 0.62f, h * 0.66f)
            lineTo(w.toFloat(), h * 0.86f)
            lineTo(w.toFloat(), h.toFloat())
            close()
        }
        p.color = 0x2EFFFFFF
        canvas.drawPath(back, p)
        val front = Path().apply {
            moveTo(0f, h.toFloat())
            lineTo(w * 0.18f, h * 0.80f)
            lineTo(w * 0.40f, h * 0.94f)
            lineTo(w * 0.66f, h * 0.74f)
            lineTo(w * 0.88f, h * 0.92f)
            lineTo(w.toFloat(), h * 0.84f)
            lineTo(w.toFloat(), h.toFloat())
            close()
        }
        p.color = 0x3DFFFFFF
        canvas.drawPath(front, p)

        // 白色标题条（中心内容，保证 W1 方形 Crop 后文字仍在可视带内）。
        val barW = w * 0.74f
        val barH = h * 0.20f
        val bar = RectF(w / 2f - barW / 2f, h * 0.40f - barH / 2f, w / 2f + barW / 2f, h * 0.40f + barH / 2f)
        p.color = Color.WHITE
        canvas.drawRoundRect(bar, h * 0.045f, h * 0.045f, p)

        drawCenteredText(
            canvas, p, "海报初稿 · 2560×1440",
            cx = w / 2f, baselineY = bar.centerY() + h * 0.028f,
            sizePx = h * 0.078f, color = 0xFF2B2350.toInt(), bold = true,
        )
        drawCenteredText(
            canvas, p, "SPATIALFILES · 商店首图初稿",
            cx = w / 2f, baselineY = bar.bottom - barH * 0.16f,
            sizePx = h * 0.030f * (0.85f + 0.15f * s).coerceAtMost(1f),
            color = 0xFF7C6BD8.toInt(), bold = false,
        )
    }

    // ------------------------------------------------------------------
    // GazeDrop 照片：4:3 暖色日落照片样图
    // ------------------------------------------------------------------

    private fun drawWarmPhoto(canvas: Canvas, w: Int, h: Int, p: Paint, name: String) {
        p.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(0xFFFFD86F.toInt(), 0xFFFF8A5C.toInt(), 0xFFD4507A.toInt()),
            null,
            Shader.TileMode.CLAMP,
        )
        p.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null

        drawCircle(canvas, p, w * 0.62f, h * 0.40f, h * 0.16f, 0x55FFF3C4)
        drawCircle(canvas, p, w * 0.62f, h * 0.40f, h * 0.105f, 0xFFFFF3C4.toInt())

        val ridgeBack = Path().apply {
            moveTo(0f, h * 0.66f)
            lineTo(w * 0.18f, h * 0.56f)
            lineTo(w * 0.38f, h * 0.64f)
            lineTo(w * 0.58f, h * 0.52f)
            lineTo(w * 0.80f, h * 0.63f)
            lineTo(w.toFloat(), h * 0.57f)
            lineTo(w.toFloat(), h.toFloat())
            lineTo(0f, h.toFloat())
            close()
        }
        p.color = 0xFFB04A6B.toInt()
        canvas.drawPath(ridgeBack, p)

        val ridgeFront = Path().apply {
            moveTo(0f, h * 0.80f)
            lineTo(w * 0.22f, h * 0.72f)
            lineTo(w * 0.45f, h * 0.82f)
            lineTo(w * 0.70f, h * 0.70f)
            lineTo(w.toFloat(), h * 0.80f)
            lineTo(w.toFloat(), h.toFloat())
            lineTo(0f, h.toFloat())
            close()
        }
        p.color = 0xFF7A2E52.toInt()
        canvas.drawPath(ridgeFront, p)

        p.color = 0xFF5C2347.toInt()
        canvas.drawRect(0f, h * 0.90f, w.toFloat(), h.toFloat(), p)

        // 底部文件名条（半透明，保证任何 Crop 比例下都有照片语义）。
        val barH = h * 0.10f
        p.color = 0x99000000.toInt()
        canvas.drawRect(0f, h - barH, w.toFloat(), h.toFloat(), p)
        drawText(
            canvas, p, name,
            x = w * 0.04f, baselineY = h - barH * 0.32f,
            sizePx = h * 0.042f, color = Color.WHITE, bold = true,
        )
    }

    // ------------------------------------------------------------------
    // 浅色线框图表：方框 + 连线 + 箭头（架构图 / 流程图 / 截图线框）
    // ------------------------------------------------------------------

    private fun drawWireframe(canvas: Canvas, w: Int, h: Int, p: Paint, name: String, variant: Int) {
        val s = w / DESIGN_W.toFloat()
        p.style = Paint.Style.FILL
        p.color = 0xFFF4F7FC.toInt()
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)

        // 浅网格底纹。
        p.style = Paint.Style.STROKE
        p.strokeWidth = maxOf(1f, 1.2f * s)
        p.color = 0xFFE4EBF6.toInt()
        val gridStep = w / 32f
        var gx = gridStep
        while (gx < w) {
            canvas.drawLine(gx, 0f, gx, h.toFloat(), p)
            gx += gridStep
        }
        var gy = gridStep * 0.75f
        while (gy < h) {
            canvas.drawLine(0f, gy, w.toFloat(), gy, p)
            gy += gridStep * 0.75f
        }

        drawText(
            canvas, p, name.removeSuffix(".png").removeSuffix(".jpg"),
            x = w * 0.055f, baselineY = h * 0.105f,
            sizePx = h * 0.062f, color = 0xFF1F2A44.toInt(), bold = true,
        )
        drawText(
            canvas, p, "SpatialFiles · 结构示意（确定性样图）",
            x = w * 0.058f, baselineY = h * 0.155f,
            sizePx = h * 0.028f, color = 0xFF8A97B5.toInt(), bold = false,
        )

        when (variant) {
            VARIANT_ARCH -> drawArchDiagram(canvas, w, h, p, s)
            VARIANT_FLOW -> drawFlowDiagram(canvas, w, h, p, s)
            else -> drawScreenWireframe(canvas, w, h, p, s)
        }
    }

    private fun drawArchDiagram(canvas: Canvas, w: Int, h: Int, p: Paint, s: Float) {
        val stroke = maxOf(2f, 3f * s)
        val boxW = w * 0.24f
        val boxH = h * 0.13f
        val top = roundRect(canvas, p, w / 2f - boxW / 2f, h * 0.24f, boxW, boxH, "头显 W2 预览窗", stroke)
        val midY = h * 0.47f
        val mids = listOf(w * 0.16f to "W1 文件柜", w * 0.50f to "预览 / 缩略图", w * 0.84f to "传输队列")
        val midRects = mids.map { (cx, label) ->
            roundRect(canvas, p, cx - boxW / 2f, midY - boxH / 2f, boxW, boxH, label, stroke)
        }
        val botY = h * 0.74f
        val bots = listOf(w * 0.32f to "SAF / 本地树", w * 0.68f to "SMB / GazeDrop")
        val botRects = bots.map { (cx, label) ->
            roundRect(canvas, p, cx - boxW / 2f, botY - boxH / 2f, boxW, boxH, label, stroke)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = stroke
        p.color = 0xFF7C93C3.toInt()
        // 顶层到中层。
        midRects.forEach { r -> arrow(canvas, p, w / 2f, top.bottom, r.centerX(), r.top) }
        // 中层到底层（相邻汇聚）。
        arrow(canvas, p, midRects[0].centerX(), midRects[0].bottom, botRects[0].centerX(), botRects[0].top)
        arrow(canvas, p, midRects[1].centerX(), midRects[1].bottom, botRects[0].centerX(), botRects[0].top)
        arrow(canvas, p, midRects[1].centerX(), midRects[1].bottom, botRects[1].centerX(), botRects[1].top)
        arrow(canvas, p, midRects[2].centerX(), midRects[2].bottom, botRects[1].centerX(), botRects[1].top)
    }

    private fun drawFlowDiagram(canvas: Canvas, w: Int, h: Int, p: Paint, s: Float) {
        val stroke = maxOf(2f, 3f * s)
        val boxW = w * 0.30f
        val boxH = h * 0.105f
        val cx = w * 0.34f
        val labels = listOf("打开文件", "类型路由", "采样 / 解码", "舞台渲染")
        val ys = listOf(0.24f, 0.40f, 0.56f, 0.72f)
        val rects = labels.zip(ys).map { (label, yf) ->
            roundRect(canvas, p, cx - boxW / 2f, h * yf - boxH / 2f, boxW, boxH, label, stroke)
        }
        p.style = Paint.Style.STROKE
        p.strokeWidth = stroke
        p.color = 0xFF7C93C3.toInt()
        for (i in 0 until rects.lastIndex) {
            arrow(canvas, p, cx, rects[i].bottom, cx, rects[i + 1].top)
        }
        // 判定菱形 + 外部应用分支。
        val diamondCx = w * 0.72f
        val diamondCy = h * 0.40f
        val dw = w * 0.20f
        val dh = h * 0.16f
        val diamond = Path().apply {
            moveTo(diamondCx, diamondCy - dh / 2)
            lineTo(diamondCx + dw / 2, diamondCy)
            lineTo(diamondCx, diamondCy + dh / 2)
            lineTo(diamondCx - dw / 2, diamondCy)
            close()
        }
        p.style = Paint.Style.FILL
        p.color = Color.WHITE
        canvas.drawPath(diamond, p)
        p.style = Paint.Style.STROKE
        p.color = 0xFF3B6FE0.toInt()
        p.strokeWidth = stroke
        canvas.drawPath(diamond, p)
        drawCenteredText(canvas, p, "可内置预览?", diamondCx, diamondCy + h * 0.012f, h * 0.030f, 0xFF2B3A55.toInt(), true)
        arrow(canvas, p, rects[1].right, rects[1].centerY(), diamondCx - dw / 2, diamondCy)
        val ext = roundRect(canvas, p, diamondCx - w * 0.13f, h * 0.70f - boxH / 2f, w * 0.26f, boxH, "其他应用打开", stroke)
        arrow(canvas, p, diamondCx, diamondCy + dh / 2, ext.centerX(), ext.top)
        drawText(canvas, p, "否", diamondCx + dw * 0.18f, diamondCy + dh * 0.72f, h * 0.028f, 0xFF3B6FE0.toInt(), true)
        drawText(canvas, p, "是", rects[1].right + w * 0.01f, rects[1].centerY() - h * 0.02f, h * 0.028f, 0xFF3B6FE0.toInt(), true)
    }

    private fun drawScreenWireframe(canvas: Canvas, w: Int, h: Int, p: Paint, s: Float) {
        val stroke = maxOf(2f, 3f * s)
        val frame = RectF(w * 0.06f, h * 0.22f, w * 0.94f, h * 0.92f)
        p.style = Paint.Style.FILL
        p.color = Color.WHITE
        canvas.drawRoundRect(frame, h * 0.02f, h * 0.02f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = stroke
        p.color = 0xFFC6D2EA.toInt()
        canvas.drawRoundRect(frame, h * 0.02f, h * 0.02f, p)
        // 窗口标题栏（蓝色）。
        val titleBar = RectF(frame.left, frame.top, frame.right, frame.top + h * 0.09f)
        p.style = Paint.Style.FILL
        p.color = 0xFF3B6FE0.toInt()
        canvas.drawRoundRect(titleBar, h * 0.02f, h * 0.02f, p)
        canvas.drawRect(frame.left, frame.top + h * 0.045f, frame.right, frame.top + h * 0.09f, p)
        drawText(canvas, p, "GazeDrop 收件箱", frame.left + w * 0.02f, frame.top + h * 0.062f, h * 0.034f, Color.WHITE, true)
        // 侧栏条目。
        p.color = 0xFFEAF0FB.toInt()
        repeat(4) { i ->
            val ry = frame.top + h * (0.14f + i * 0.075f)
            canvas.drawRoundRect(RectF(frame.left + w * 0.02f, ry, frame.left + w * 0.16f, ry + h * 0.045f), 6f * s, 6f * s, p)
        }
        // 内容卡片网格（2×2 图片占位框 + 线条）。
        val cardX0 = frame.left + w * 0.20f
        val cardW = (frame.right - cardX0 - w * 0.04f) / 2f
        val cardH = h * 0.24f
        repeat(2) { row ->
            repeat(2) { col ->
                val cx = cardX0 + col * (cardW + w * 0.03f)
                val cy = frame.top + h * (0.15f + row * 0.30f)
                val card = RectF(cx, cy, cx + cardW, cy + cardH)
                p.style = Paint.Style.FILL
                p.color = 0xFFF2F6FD.toInt()
                canvas.drawRoundRect(card, 10f * s, 10f * s, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = stroke
                p.color = 0xFFC6D2EA.toInt()
                canvas.drawRoundRect(card, 10f * s, 10f * s, p)
                // 图片山形占位。
                val mountain = Path().apply {
                    moveTo(card.left + cardW * 0.12f, card.bottom - cardH * 0.18f)
                    lineTo(card.left + cardW * 0.42f, card.top + cardH * 0.42f)
                    lineTo(card.left + cardW * 0.62f, card.bottom - cardH * 0.30f)
                    lineTo(card.left + cardW * 0.82f, card.top + cardH * 0.55f)
                    lineTo(card.right - cardW * 0.08f, card.bottom - cardH * 0.18f)
                    close()
                }
                p.style = Paint.Style.FILL
                p.color = 0xFFB9CCF2.toInt()
                canvas.drawPath(mountain, p)
                p.color = 0xFFD7E1F5.toInt()
                canvas.drawRoundRect(
                    RectF(card.left + cardW * 0.08f, card.bottom - cardH * 0.12f, card.right - cardW * 0.08f, card.bottom - cardH * 0.05f),
                    4f * s, 4f * s, p,
                )
            }
        }
    }

    private fun drawGeneric(canvas: Canvas, w: Int, h: Int, p: Paint, name: String) {
        p.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(0xFF0EA5E9.toInt(), 0xFF6366F1.toInt(), 0xFF8B5CF6.toInt()),
            null,
            Shader.TileMode.CLAMP,
        )
        p.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        drawCircle(canvas, p, w * 0.82f, h * 0.24f, w * 0.18f, 0x26FFFFFF)
        drawCircle(canvas, p, w * 0.16f, h * 0.82f, w * 0.14f, 0x1FFFFFFF)
        val bar = RectF(w * 0.08f, h * 0.38f, w * 0.92f, h * 0.62f)
        p.color = 0xCCFFFFFF.toInt()
        canvas.drawRoundRect(bar, h * 0.05f, h * 0.05f, p)
        drawCenteredText(
            canvas, p, name,
            cx = w / 2f, baselineY = bar.centerY() + h * 0.02f,
            sizePx = h * 0.075f, color = 0xFF1E2A5A.toInt(), bold = true,
        )
    }

    // ------------------------------------------------------------------
    // 绘制小工具
    // ------------------------------------------------------------------

    private fun drawCircle(canvas: Canvas, p: Paint, cx: Float, cy: Float, r: Float, color: Int) {
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = color
        canvas.drawCircle(cx, cy, r, p)
    }

    /** 画圆角方框 + 居中文字，返回方框 RectF 供连线使用。 */
    private fun roundRect(
        canvas: Canvas, p: Paint,
        left: Float, top: Float, width: Float, height: Float,
        label: String, strokeWidth: Float,
    ): RectF {
        val rect = RectF(left, top, left + width, top + height)
        p.style = Paint.Style.FILL
        p.color = Color.WHITE
        canvas.drawRoundRect(rect, 10f, 10f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = strokeWidth
        p.color = 0xFF3B6FE0.toInt()
        canvas.drawRoundRect(rect, 10f, 10f, p)
        val textSize = minOf(height * 0.34f, width / (label.length + 1.2f))
        drawCenteredText(canvas, p, label, rect.centerX(), rect.centerY() + textSize * 0.35f, textSize, 0xFF2B3A55.toInt(), true)
        return rect
    }

    private fun arrow(canvas: Canvas, p: Paint, x1: Float, y1: Float, x2: Float, y2: Float) {
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(x1, y1, x2, y2, p)
        val angle = Math.atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
        val len = maxOf(10f, p.strokeWidth * 3.2f)
        val head = Path().apply {
            moveTo(x2, y2)
            lineTo(
                (x2 - len * kotlin.math.cos(angle - 0.42)).toFloat(),
                (y2 - len * kotlin.math.sin(angle - 0.42)).toFloat(),
            )
            lineTo(
                (x2 - len * kotlin.math.cos(angle + 0.42)).toFloat(),
                (y2 - len * kotlin.math.sin(angle + 0.42)).toFloat(),
            )
            close()
        }
        p.style = Paint.Style.FILL
        p.color = p.color
        canvas.drawPath(head, p)
        p.style = Paint.Style.STROKE
    }

    private fun drawText(
        canvas: Canvas, p: Paint, text: String,
        x: Float, baselineY: Float, sizePx: Float, color: Int, bold: Boolean,
        align: Paint.Align = Paint.Align.LEFT,
    ) {
        p.style = Paint.Style.FILL
        p.shader = null
        p.textAlign = align
        p.textSize = sizePx
        p.color = color
        p.isFakeBoldText = bold
        canvas.drawText(text, x, baselineY, p)
        p.isFakeBoldText = false
        p.textAlign = Paint.Align.LEFT
    }

    private fun drawCenteredText(
        canvas: Canvas, p: Paint, text: String,
        cx: Float, baselineY: Float, sizePx: Float, color: Int, bold: Boolean,
    ) = drawText(canvas, p, text, cx, baselineY, sizePx, color, bold, Paint.Align.CENTER)

    private fun RectF.centerX(): Float = (left + right) / 2f
    private fun RectF.centerY(): Float = (top + bottom) / 2f

    /** 优先仓库自带 Noto Sans SC 可变字体；任何失败回退系统默认（Robolectric 仍可绘制 CJK）。 */
    private val cjkTypeface: Typeface? by lazy {
        runCatching {
            val candidates = listOf(
                File("../tools/fonts/NotoSansSC-VF.ttf"),
                File("tools/fonts/NotoSansSC-VF.ttf"),
                File(System.getProperty("user.dir") ?: ".", "../tools/fonts/NotoSansSC-VF.ttf"),
                File(System.getProperty("user.dir") ?: ".", "tools/fonts/NotoSansSC-VF.ttf"),
            )
            val fontFile = candidates.firstOrNull { it.isFile && it.length() > 1_000_000L }
                ?: return@runCatching null
            Typeface.createFromFile(fontFile)
        }.getOrNull()
    }

    private const val DESIGN_W = 1280f
    private const val VARIANT_ARCH = 1
    private const val VARIANT_FLOW = 2
    private const val VARIANT_SCREEN = 3
}
