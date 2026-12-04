package io.github.boulea7.spatialfiles.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [hitTestSource] 纯函数测试（Item 1 W1 长按拖拽整理）：来源行矩形命中 / 行间隙 /
 * 栏外 / 空表。矩形坐标与生产中 SourceRow `boundsInRoot()` 同坐标系（测试用
 * 2240x1360 xhdpi 风格的根像素矩形，行高约 140px、行间留 20px 间隙）。
 */
class W1DragHitTestTest {

    private val sourceRects: Map<String, Rect> = mapOf(
        "local:content://primary-download" to Rect(left = 48f, top = 220f, right = 624f, bottom = 360f),
        "gazedrop" to Rect(left = 48f, top = 380f, right = 624f, bottom = 520f),
        "usb:demo-usb-01" to Rect(left = 48f, top = 540f, right = 624f, bottom = 680f),
    )

    @Test
    fun returnsSourceIdWhenPointIsInsideRowRect() {
        assertEquals("gazedrop", hitTestSource(sourceRects, Offset(336f, 450f)))
        // Compose Rect.contains 为半开区间 [left,right) x [top,bottom)：
        // 最小边（左上）含，最大边（右下）不含；内侧近边点正常命中。
        assertEquals("local:content://primary-download", hitTestSource(sourceRects, Offset(48f, 220f)))
        assertEquals("usb:demo-usb-01", hitTestSource(sourceRects, Offset(623f, 679f)))
    }

    @Test
    fun excludesMaxEdgesOfHalfOpenRect() {
        // 恰好落在 USB 行右下角最大边（right/bottom）上：Rect.contains 判定在外。
        assertNull(hitTestSource(sourceRects, Offset(624f, 680f)))
        assertNull(hitTestSource(sourceRects, Offset(624f, 600f)))
        assertNull(hitTestSource(sourceRects, Offset(300f, 680f)))
    }

    @Test
    fun returnsNullInRowGapsAndOutsideRail() {
        // 相邻行之间的间隙（360..380、520..540）不命中任何来源。
        assertNull(hitTestSource(sourceRects, Offset(336f, 370f)))
        assertNull(hitTestSource(sourceRects, Offset(336f, 530f)))
        // 来源栏左右外侧 / 上下外侧。
        assertNull(hitTestSource(sourceRects, Offset(10f, 300f)))
        assertNull(hitTestSource(sourceRects, Offset(700f, 450f)))
        assertNull(hitTestSource(sourceRects, Offset(336f, 100f)))
        assertNull(hitTestSource(sourceRects, Offset(336f, 900f)))
    }

    @Test
    fun returnsNullForEmptyRectMap() {
        assertNull(hitTestSource(emptyMap(), Offset(100f, 100f)))
    }

    @Test
    fun firstMatchingRectWinsForOverlappingRects() {
        // 正常布局行矩形互不重叠；若未来出现重叠记录，按 SourceRail 自上而下的
        // Map 插入顺序返回第一个命中（确定性，不抛异常）。
        val overlapping = linkedMapOf(
            "first" to Rect(0f, 0f, 100f, 100f),
            "second" to Rect(50f, 50f, 150f, 150f),
        )
        assertEquals("first", hitTestSource(overlapping, Offset(75f, 75f)))
        assertEquals("second", hitTestSource(overlapping, Offset(120f, 120f)))
    }
}
