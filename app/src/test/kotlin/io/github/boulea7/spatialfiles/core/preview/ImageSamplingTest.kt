package io.github.boulea7.spatialfiles.core.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ImageSampling] 采样规则锁定：2 的幂 inSampleSize，解码后长边落到上限内且尽量大。
 * 用例数值来自任务核实的真实夹具尺寸（4032×3024 照片、2560×1440 截图、100×100 小图）。
 */
class ImageSamplingTest {

    @Test
    fun sampleSizeFor4032x3024PreviewLongEdge2048IsTwo() {
        assertEquals(2, ImageSampling.computeInSampleSize(4032, 3024, ImageSampling.PREVIEW_MAX_LONG_EDGE_PX))
    }

    @Test
    fun sampleSizeFor2560x1440PreviewLongEdge2048IsTwo() {
        assertEquals(2, ImageSampling.computeInSampleSize(2560, 1440, ImageSampling.PREVIEW_MAX_LONG_EDGE_PX))
    }

    @Test
    fun sampleSizeFor4032x3024ThumbnailLongEdge320IsSixteen() {
        assertEquals(16, ImageSampling.computeInSampleSize(4032, 3024, ImageSampling.THUMBNAIL_LONG_EDGE_PX))
        val (w, h) = ImageSampling.sampledDimensions(4032, 3024, ImageSampling.THUMBNAIL_LONG_EDGE_PX)
        assertEquals(252, w)
        assertEquals(189, h)
    }

    @Test
    fun sampleSizeForSmall100x100ThumbnailIsOne() {
        assertEquals(1, ImageSampling.computeInSampleSize(100, 100, ImageSampling.THUMBNAIL_LONG_EDGE_PX))
    }

    @Test
    fun sampleSizeFor2560x1440ThumbnailIsEight() {
        // 2560/8=320、1440/8=180，长边恰好 320。
        assertEquals(8, ImageSampling.computeInSampleSize(2560, 1440, ImageSampling.THUMBNAIL_LONG_EDGE_PX))
    }

    @Test
    fun illegalSourceDimensionsReturnOne() {
        assertEquals(1, ImageSampling.computeInSampleSize(0, 3024, 320))
        assertEquals(1, ImageSampling.computeInSampleSize(4032, -1, 320))
        assertEquals(1, ImageSampling.computeInSampleSize(-1, -1, 2048))
        assertEquals(1, ImageSampling.computeInSampleSize(4032, 3024, 0))
    }

    @Test
    fun sampledDimensionsAreAlwaysPositiveAndMatchSample() {
        val (w, h) = ImageSampling.sampledDimensions(1, 1, 320)
        assertTrue(w > 0)
        assertTrue(h > 0)
        // 2560×1440 @2048：sample=2 → 1280×720。
        val (w2, h2) = ImageSampling.sampledDimensions(2560, 1440, ImageSampling.PREVIEW_MAX_LONG_EDGE_PX)
        assertEquals(1280, w2)
        assertEquals(720, h2)
        // 极端上限 1px 时采样率取到 2 的幂使解码尺寸至少 1px，不返回 0。
        val (w3, h3) = ImageSampling.sampledDimensions(4032, 3024, 1)
        assertTrue(w3 >= 1)
        assertTrue(h3 >= 1)
    }
}
