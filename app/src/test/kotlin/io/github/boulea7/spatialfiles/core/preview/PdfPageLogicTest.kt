package io.github.boulea7.spatialfiles.core.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PdfPageLogic] 页码钳制与等比页高计算锁定（任务 ITEM 2 用例）。
 * 注：任务草案中 A4 595×842@1600 的期望值写作 2263；按
 * `1600 * 842 / 595 = 2264.20…` 截断取整的正确结果为 2264（差 1 为草案算术笔误），
 * 此处锁定实现的确定值。
 */
class PdfPageLogicTest {

    @Test
    fun clampPageKeepsValidPage() {
        assertEquals(1, PdfPageLogic.clampPage(1, 12))
        assertEquals(12, PdfPageLogic.clampPage(12, 12))
        assertEquals(5, PdfPageLogic.clampPage(5, 12))
    }

    @Test
    fun clampPageClampsOutOfRangePages() {
        assertEquals(12, PdfPageLogic.clampPage(13, 12))
        assertEquals(1, PdfPageLogic.clampPage(0, 12))
        assertEquals(1, PdfPageLogic.clampPage(-3, 12))
    }

    @Test
    fun clampPageWithUnknownPageCountFallsBackToFirst() {
        assertEquals(1, PdfPageLogic.clampPage(5, 0))
        assertEquals(1, PdfPageLogic.clampPage(5, -1))
    }

    @Test
    fun scaledHeightForA4At1600WidthIsProportional() {
        // 595×842 pt（A4）→ 1600×2264（截断取整）。
        assertEquals(2264, PdfPageLogic.scaledHeightPx(595, 842, PdfPageLogic.RENDER_TARGET_WIDTH_PX))
    }

    @Test
    fun scaledHeightForSquareIsTargetWidth() {
        assertEquals(1600, PdfPageLogic.scaledHeightPx(1000, 1000, 1600))
    }

    @Test
    fun scaledHeightWithInvalidDimensionsFallsBackToA4Ratio() {
        // 1600 * 1.414 = 2262.4 → 2262。
        assertEquals(2262, PdfPageLogic.scaledHeightPx(0, 842, 1600))
        assertEquals(2262, PdfPageLogic.scaledHeightPx(595, 0, 1600))
        assertTrue(PdfPageLogic.scaledHeightPx(0, 0, 1600) >= 1)
    }
}
