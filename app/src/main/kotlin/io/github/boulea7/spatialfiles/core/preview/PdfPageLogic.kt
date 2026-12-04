package io.github.boulea7.spatialfiles.core.preview

/**
 * PDF 逐页渲染的纯 JVM 逻辑（无 Android 依赖，便于单测锁定 SPEC §5.4/§6.2）：
 * 页码钳制与按目标宽度等比计算页位图高度。生产链路
 * （[io.github.boulea7.spatialfiles.platform.preview.AndroidPdfPageLoader]）
 * 用 android.graphics.pdf.PdfRenderer 按 [RENDER_TARGET_WIDTH_PX] 宽度逐页渲染。
 */
object PdfPageLogic {

    /** PDF 页位图渲染目标宽度（px）：W2 宽度约 920dp × xhdpi 2.0 再留余量，SPEC L54 要求按 W2 宽度 2×。 */
    const val RENDER_TARGET_WIDTH_PX: Int = 1600

    /**
     * 把 1-based 页码钳到 [1, pageCount]。
     * pageCount <= 0（渲染器尚未给出 / 打开失败）时回退到第 1 页。
     */
    fun clampPage(page: Int, pageCount: Int): Int {
        if (pageCount <= 0) return 1
        if (page < 1) return 1
        if (page > pageCount) return pageCount
        return page
    }

    /**
     * 按目标宽度等比计算页位图高度：`targetWidth * pageHeight / pageWidth`（截断取整，至少 1px）。
     * 页尺寸非法时按 A4 比例（1:1.414）回退。
     */
    fun scaledHeightPx(pageWidthPx: Int, pageHeightPx: Int, targetWidthPx: Int): Int {
        val target = targetWidthPx.coerceAtLeast(1)
        if (pageWidthPx <= 0 || pageHeightPx <= 0) {
            return (target * 1.414f).toInt().coerceAtLeast(1)
        }
        return (target * pageHeightPx.toFloat() / pageWidthPx).toInt().coerceAtLeast(1)
    }
}
