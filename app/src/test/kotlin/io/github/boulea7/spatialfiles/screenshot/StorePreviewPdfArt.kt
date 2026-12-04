package io.github.boulea7.spatialfiles.screenshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.asImageBitmap
import io.github.boulea7.spatialfiles.platform.preview.PdfPageLoader
import java.io.File

/**
 * PDF 截图 seam 的高保真 A4 样页工厂（任务 ITEM 2）：[fakePdfPageLoader]
 * 恒返回 12 页，[a4PageBitmap] 用 Canvas/Paint 绘制白底 A4 文档——蓝色标题栏、
 * 中文段落、蓝色表头表格与居中页码；第 2 页换标题 / 段落 / 表格内容，
 * 保证 `real-preview-pdf-zh.png`（第 1 页）与 `real-preview-pdf-page2-zh.png`
 * （第 2 页）内容可辨、页码正确。中文优先加载仓库自带 Noto Sans SC 字体，
 * 失败回退 [Typeface.DEFAULT]。几何全部确定，无随机数。
 */
object StorePreviewPdfArt {

    private const val PAGE_W = 1240
    private const val PAGE_H = 1754
    private const val MARGIN = 96f
    private const val CONTENT_W = PAGE_W - MARGIN * 2

    fun fakePdfPageLoader(): PdfPageLoader = object : PdfPageLoader {
        override suspend fun pageCount(entry: io.github.boulea7.spatialfiles.core.model.FileEntry): Int = 12

        override suspend fun renderPage(
            entry: io.github.boulea7.spatialfiles.core.model.FileEntry,
            page1Based: Int,
            targetWidthPx: Int,
        ) = a4PageBitmap(page1Based.coerceIn(1, 12)).asImageBitmap()
    }

    fun a4PageBitmap(page: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(PAGE_W, PAGE_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.typeface = cjkTypeface ?: Typeface.DEFAULT

        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawRect(0f, 0f, PAGE_W.toFloat(), PAGE_H.toFloat(), paint)

        // 顶部蓝色标题栏。
        val titleBar = RectF(MARGIN, 84f, PAGE_W - MARGIN, 224f)
        paint.color = TITLE_BLUE
        canvas.drawRoundRect(titleBar, 18f, 18f, paint)
        val title = if (page == 2) "功能清单（续）· 第 2 页" else "空间文件柜 · 功能清单"
        drawText(canvas, paint, title, titleBar.centerX(), titleBar.centerY() + 20f, 50f, Color.WHITE, true, Paint.Align.CENTER)

        // 副标题。
        drawText(
            canvas, paint,
            "SpatialFiles 功能说明 · 第 $page / 12 页",
            MARGIN, 292f, 30f, SUBTITLE_GRAY, false,
        )

        // 中文段落（每页 12 行、分三段，行宽自然变化）。
        val lines = if (page == 2) PAGE_TWO_LINES else PAGE_ONE_LINES
        var y = 372f
        lines.forEachIndexed { index, line ->
            if (index == 4 || index == 8) y += 26f // 段间距
            drawText(canvas, paint, line, MARGIN, y, 30f, BODY_INK, false)
            y += 52f
        }

        // 表格小标题 + 蓝色表头 / 4 行数据。
        val tableTop = y + 30f
        drawText(canvas, paint, if (page == 2) "权限与管线一览" else "核心功能一览", MARGIN, tableTop - 18f, 32f, TITLE_INK, true)
        val headers = listOf("模块", "格式 / 方式", "说明")
        val rows = if (page == 2) PAGE_TWO_ROWS else PAGE_ONE_ROWS
        drawTable(canvas, paint, MARGIN, tableTop, CONTENT_W, headers, rows)

        // 底部居中页码。
        drawText(
            canvas, paint, "第 $page / 12 页",
            PAGE_W / 2f, PAGE_H - 78f, 30f, PAGE_FOOTER_GRAY, false, Paint.Align.CENTER,
        )
        return bitmap
    }

    private fun drawTable(
        canvas: Canvas, paint: Paint,
        left: Float, top: Float, width: Float,
        headers: List<String>, rows: List<List<String>>,
    ) {
        val col1 = width * 0.24f
        val col2 = width * 0.30f
        val colX = listOf(left, left + col1, left + col1 + col2)
        val headerH = 76f
        val rowH = 70f
        val radius = 12f

        // 表头蓝底（顶部圆角）。
        val headerRect = RectF(left, top, left + width, top + headerH)
        paint.style = Paint.Style.FILL
        paint.color = TITLE_BLUE
        canvas.drawRoundRect(headerRect, radius, radius, paint)
        canvas.drawRect(left, top + headerH - radius, left + width, top + headerH, paint)
        headers.forEachIndexed { i, h ->
            drawText(
                canvas, paint, h,
                colX[i] + 26f, top + headerH / 2f + 11f,
                29f, Color.WHITE, true,
            )
        }

        // 数据行：交替浅蓝底 + 细边框。
        rows.forEachIndexed { r, row ->
            val ry = top + headerH + r * rowH
            val rowRect = RectF(left, ry, left + width, ry + rowH)
            paint.style = Paint.Style.FILL
            paint.color = if (r % 2 == 0) ROW_ALT else Color.WHITE
            canvas.drawRect(rowRect, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            paint.color = BORDER_GRAY
            canvas.drawRect(rowRect, paint)
            row.forEachIndexed { c, cell ->
                drawText(
                    canvas, paint, cell,
                    colX[c] + 26f, ry + rowH / 2f + 10f,
                    27f, BODY_INK, c == 0,
                )
            }
        }
        // 外框与列分隔线。
        val tableBottom = top + headerH + rows.size * rowH
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = BORDER_GRAY
        canvas.drawRoundRect(RectF(left, top, left + width, tableBottom), radius, radius, paint)
        paint.strokeWidth = 1.5f
        canvas.drawLine(colX[1], top + headerH, colX[1], tableBottom, paint)
        canvas.drawLine(colX[2], top + headerH, colX[2], tableBottom, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawText(
        canvas: Canvas, paint: Paint, text: String,
        x: Float, baselineY: Float, sizePx: Float, color: Int, bold: Boolean,
        align: Paint.Align = Paint.Align.LEFT,
    ) {
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.textAlign = align
        paint.textSize = sizePx
        paint.color = color
        paint.isFakeBoldText = bold
        canvas.drawText(text, x, baselineY, paint)
        paint.isFakeBoldText = false
        paint.textAlign = Paint.Align.LEFT
    }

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

    private val PAGE_ONE_LINES = listOf(
        "空间文件柜是一款面向 PICO 头显的原生文件管理工具，",
        "支持浏览本机下载目录、U 盘外接存储与 GazeDrop 收件箱。",
        "所有文件访问均基于用户授权的文件夹，",
        "不申请系统「所有文件」权限，最小化隐私边界。",
        "图片在网格与列表中显示真实缩略图，",
        "大图舞台按长边采样解码，支持缩放、旋转与平移。",
        "PDF 使用系统 PdfRenderer 逐页渲染，",
        "页码、翻页与缩放控件与真实页数自动同步。",
        "ZIP 压缩包以目录树展开，可预览或提取单个条目；",
        "文本与 Markdown 直接在窗内阅读，",
        "视频、音频与其他文档可转交系统应用打开。",
        "传输进度、速度与完成状态在预览窗实时可见。",
    )

    private val PAGE_TWO_LINES = listOf(
        "本页继续说明权限、传输与商店物料的实现方式。",
        "主窗口与预览窗口共享同一个控制器状态，",
        "在 W1 选择文件后，W2 即时打开对应预览会话。",
        "预览窗口使用固定 id 幂等打开，不重复创建容器。",
        "位图解码在 IO 调度器执行，两遍采样控制内存；",
        "缩略图长边 320px，预览长边上限 2048px。",
        "PDF 首页按宽度 1600px 渲染，页位图用后回收。",
        "损坏文件显示双语错误态，并可转交其他应用。",
        "商店截图由 Roborazzi 在 JVM 上渲染真实 Compose；",
        "海报与详情图由 tools/make_poster.py 离线合成。",
        "全部文案提供简中与英文两套，",
        "截图样图为确定性 Canvas 绘制，便于回归比对。",
    )

    private val PAGE_ONE_ROWS = listOf(
        listOf("图片预览", "JPEG / PNG", "缩略图 + 大图变换"),
        listOf("PDF 阅读", "PDF", "逐页渲染 · 翻页缩放"),
        listOf("ZIP 解压", "ZIP", "目录树 · 单条提取"),
        listOf("传输管理", "复制 / 下载", "五态进度实时显示"),
    )

    private val PAGE_TWO_ROWS = listOf(
        listOf("权限模型", "SAF 授权", "仅访问用户选择的文件夹"),
        listOf("双语", "ZH / EN", "即时切换并持久化"),
        listOf("截图管线", "Roborazzi", "真实 Compose 渲染"),
        listOf("物料合成", "Pillow", "海报与四张详情图"),
    )

    private const val TITLE_BLUE = 0xFF2E5BFF.toInt()
    private const val TITLE_INK = 0xFF1F2A44.toInt()
    private const val BODY_INK = 0xFF3A4358.toInt()
    private const val SUBTITLE_GRAY = 0xFF8A97B5.toInt()
    private const val PAGE_FOOTER_GRAY = 0xFF9AA6C0.toInt()
    private const val BORDER_GRAY = 0xFFD7E0F2.toInt()
    private const val ROW_ALT = 0xFFF4F8FF.toInt()
}
