package io.github.boulea7.spatialfiles.screenshot

import android.app.Application
import io.github.boulea7.spatialfiles.core.preview.ImageSampling
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 锁定截图 fake 图片链路：[StorePreviewArt.fakeImageLoader] 在 Robolectric
 * （NATIVE 图形）下能同步产出非空、尺寸为正的确定性位图，覆盖 W2 预览长边
 * 2048（样图内部封顶 1280）与 W1 缩略图长边 320 两档。
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = StoreScreenFixtures.W2_QUALIFIERS, application = Application::class)
class StorePreviewArtTest {

    @Test
    fun fakeImageLoaderReturnsNonEmptyArtworkForPreviewAndThumbnail() = runBlocking {
        val loader = StorePreviewArt.fakeImageLoader()
        val poster = StoreScreenFixtures.cabinet().entries.first { it.name == "海报初稿.png" }

        val preview = loader.loadImage(poster, ImageSampling.PREVIEW_MAX_LONG_EDGE_PX)
        assertNotNull("preview artwork must be produced", preview)
        assertTrue("preview width must be positive", preview!!.width > 0)
        assertTrue("preview height must be positive", preview!!.height > 0)

        val thumbnail = loader.loadImage(poster, ImageSampling.THUMBNAIL_LONG_EDGE_PX)
        assertNotNull("thumbnail artwork must be produced", thumbnail)
        assertTrue("thumbnail width must be positive", thumbnail!!.width > 0)
        assertTrue("thumbnail height must be positive", thumbnail!!.height > 0)

        // 文件名语义样图同样可绘制（GazeDrop 照片 / 线框图表 / 通用渐变）。
        val gaze = StoreScreenFixtures.gazeDropInbox().entries.first { it.name == "GazeDrop-照片-001.jpg" }
        val gazeArt = loader.loadImage(gaze, ImageSampling.THUMBNAIL_LONG_EDGE_PX)
        assertNotNull(gazeArt)
        assertTrue(gazeArt!!.width > 0)
    }
}
