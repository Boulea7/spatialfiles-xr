package io.github.boulea7.spatialfiles.screenshot

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.boulea7.spatialfiles.core.i18n.CoreI18n
import io.github.boulea7.spatialfiles.state.FileCabinetController
import io.github.boulea7.spatialfiles.state.NoopFilesActions
import io.github.boulea7.spatialfiles.ui.CabinetScreen
import io.github.boulea7.spatialfiles.ui.FilesTextDensity
import io.github.boulea7.spatialfiles.ui.PreviewWindowContent
import io.github.boulea7.spatialfiles.ui.StageAndResult
import io.github.boulea7.spatialfiles.ui.TransferCard
import io.github.boulea7.spatialfiles.tokens.SpatialTokens
import io.github.boulea7.spatialfiles.tokens.spatialGlassSurface
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream

/**
 * Renders the REAL SpatialFiles Compose window content on the JVM (Robolectric
 * NATIVE graphics + Roborazzi) into `store/screens/real-*.png`:
 *
 * W1 main window (1120x680dp, xhdpi -> 2240x1360px):
 *   real-cabinet-zh.png            source rail + file grid, Chinese default
 *   real-cabinet-en.png            same cabinet in English
 *   real-cabinet-list-zh.png       list view with meta lines
 *   real-cabinet-opaque-large-zh.png  reduce-transparency solid + large type
 *   real-first-run-zh.png          first-run SAF authorization guide (no source selected)
 *   real-empty-zh.png              empty folder state
 *   real-error-zh.png              browse load error state
 *   real-smb-form-zh.png           Chinese SMB form (filled demo values)
 *   real-smb-fullwidth-zh.png      full-width period inline validation + replace
 *   real-smb-advice-zh.png         TCP timeout Chinese actionable advice card (focused)
 *   real-settings-zh.png           settings (language / a11y / feedback / about)
 *   real-settings-en.png           settings in English
 * W2 independent preview/transfer window (920x780dp -> 1840x1560px):
 *   real-preview-image-zh.png      image stage + transfer list
 *   real-preview-pdf-zh.png         PDF page mock + page controls + transfers
 *   real-preview-zip-zh.png        real ZipTreeBuilder hierarchy + transfers
 *   real-transfers-zh.png          full five-state transfer list (focused card)
 *
 * Spatial hosts (DefaultWindowContainer / WindowContainer / navigator / haptic /
 * audio CompositionLocals) are not rendered; the tests target the exact inner
 * content composables with the production controller and deterministic fixtures,
 * and pass [NoopFilesActions] (every action callback is a no-op).
 */
@RunWith(RobolectricTestRunner::class)
class StoreScreenScreenshotTest {

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realCabinetChinese() {
        captureMain("real-cabinet-zh.png", StoreScreenFixtures.cabinet())
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realCabinetEnglish() {
        captureMain("real-cabinet-en.png", StoreScreenFixtures.cabinet(locale = StoreScreenFixtures.Locale.EN))
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realCabinetListChinese() {
        captureMain(
            "real-cabinet-list-zh.png",
            StoreScreenFixtures.cabinet(view = io.github.boulea7.spatialfiles.state.ViewMode.LIST),
        )
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realCabinetOpaqueLargeChinese() {
        captureMain(
            "real-cabinet-opaque-large-zh.png",
            StoreScreenFixtures.cabinet(
                opaque = true,
                fontScale = io.github.boulea7.spatialfiles.core.model.FontScale.LARGE,
            ),
        )
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realFirstRunChinese() {
        captureMain("real-first-run-zh.png", StoreScreenFixtures.firstRun())
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realEmptyFolderChinese() {
        captureMain("real-empty-zh.png", StoreScreenFixtures.emptyFolder())
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realBrowseErrorChinese() {
        captureMain("real-error-zh.png", StoreScreenFixtures.browseError())
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realSmbFormChinese() {
        captureMain("real-smb-form-zh.png", StoreScreenFixtures.smbFormFilled())
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realSmbFullWidthChinese() {
        captureMain("real-smb-fullwidth-zh.png", StoreScreenFixtures.smbFullWidth())
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realSmbAdviceChinese() {
        // 建议卡位于长表单下方；这里以真实 StageAndResult 卡片为焦点渲染，
        // 保证四类中文建议（标题/错误码/编号步骤/重试与 NetSight）完整入镜。
        val controller = StoreScreenFixtures.smbAdvice()
        captureStorePng(
            fileName = "real-smb-advice-zh.png",
            expectedWidthPx = StoreScreenFixtures.MAIN_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.MAIN_HEIGHT_PX,
        ) {
            AdviceFocusHost(controller)
        }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realSettingsChinese() {
        captureMain("real-settings-zh.png", StoreScreenFixtures.settings())
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realSettingsEnglish() {
        captureMain("real-settings-en.png", StoreScreenFixtures.settings(locale = StoreScreenFixtures.Locale.EN))
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.W2_QUALIFIERS, application = Application::class)
    fun realPreviewImageChinese() {
        captureW2("real-preview-image-zh.png", StoreScreenFixtures.preview(StoreScreenFixtures.PreviewKindSample.IMAGE))
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.W2_QUALIFIERS, application = Application::class)
    fun realPreviewPdfChinese() {
        captureW2("real-preview-pdf-zh.png", StoreScreenFixtures.preview(StoreScreenFixtures.PreviewKindSample.PDF))
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.W2_QUALIFIERS, application = Application::class)
    fun realPreviewZipChinese() {
        captureW2("real-preview-zip-zh.png", StoreScreenFixtures.preview(StoreScreenFixtures.PreviewKindSample.ZIP))
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.W2_QUALIFIERS, application = Application::class)
    fun realTransfersChinese() {
        // 独立焦点卡：五态传输任务（进行/完成/失败/取消/排队 + 上传/复制方向）全部入镜。
        val controller = StoreScreenFixtures.transfers()
        captureStorePng(
            fileName = "real-transfers-zh.png",
            expectedWidthPx = StoreScreenFixtures.W2_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.W2_HEIGHT_PX,
        ) {
            TransfersFocusHost(controller)
        }
    }

    private fun captureMain(fileName: String, controller: io.github.boulea7.spatialfiles.state.FileCabinetController) {
        captureStorePng(
            fileName = fileName,
            expectedWidthPx = StoreScreenFixtures.MAIN_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.MAIN_HEIGHT_PX,
        ) {
            MainHost(controller)
        }
    }

    private fun captureW2(fileName: String, controller: io.github.boulea7.spatialfiles.state.FileCabinetController) {
        captureStorePng(
            fileName = fileName,
            expectedWidthPx = StoreScreenFixtures.W2_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.W2_HEIGHT_PX,
        ) {
            W2Host(controller)
        }
    }

    @Composable
    private fun MainHost(controller: io.github.boulea7.spatialfiles.state.FileCabinetController) {
        FilesTextDensity(controller) {
            Box(modifier = Modifier.fillMaxSize().background(CaptureBackdrop)) {
                CabinetScreen(controller = controller, actions = NoopFilesActions)
            }
        }
    }

    @Composable
    private fun W2Host(controller: io.github.boulea7.spatialfiles.state.FileCabinetController) {
        FilesTextDensity(controller) {
            Box(modifier = Modifier.fillMaxSize().background(CaptureBackdrop)) {
                PreviewWindowContent(controller = controller, actions = NoopFilesActions, onClose = { })
            }
        }
    }

    @Composable
    private fun AdviceFocusHost(controller: FileCabinetController) {
        FilesTextDensity(controller) {
            Box(modifier = Modifier.fillMaxSize().background(CaptureBackdrop)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                        .spatialGlassSurface(
                            shape = RoundedCornerShape(SpatialTokens.RadiusWindow),
                            fill = SpatialTokens.GlassWindow,
                        )
                        .padding(24.dp),
                ) {
                    StageAndResult(
                        controller = controller,
                        actions = NoopFilesActions,
                        core = CoreI18n.forLocale(controller.locale),
                    )
                }
            }
        }
    }

    @Composable
    private fun TransfersFocusHost(controller: FileCabinetController) {
        FilesTextDensity(controller) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CaptureBackdrop)
                    .padding(24.dp),
            ) {
                TransferCard(
                    controller = controller,
                    actions = NoopFilesActions,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    private fun captureStorePng(
        fileName: String,
        expectedWidthPx: Int,
        expectedHeightPx: Int,
        content: @Composable () -> Unit,
    ) {
        val dir = File(System.getProperty("store.screens.dir") ?: "build/store-screens")
        dir.mkdirs()
        val out = File(dir, fileName)
        captureRoboImage(out.absolutePath) { content() }

        assertTrue("screenshot was not written: ${out.absolutePath}", out.exists())
        assertTrue("screenshot too small: ${out.absolutePath} (${out.length()} bytes)", out.length() > 30_000)
        val (width, height) = readPngDimensions(out)
        assertTrue("screenshot has no decodable dimensions: ${out.absolutePath}", width > 0 && height > 0)
        assertTrue(
            "unexpected size for $fileName: ${width}x$height, expected ${expectedWidthPx}x$expectedHeightPx",
            width == expectedWidthPx && height == expectedHeightPx,
        )
        println("STORE_SCREEN $fileName ${width}x${height} ${out.length()}B -> ${out.absolutePath}")
    }

    /** Parses the PNG IHDR width/height (big-endian uint32 at bytes 16..23). */
    private fun readPngDimensions(png: File): Pair<Int, Int> {
        DataInputStream(FileInputStream(png)).use { input ->
            val signature = ByteArray(8)
            input.readFully(signature)
            check(signature.contentEquals(
                byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A),
            )) { "not a PNG: ${png.absolutePath}" }
            input.readInt()
            val type = ByteArray(4)
            input.readFully(type)
            check(type.contentEquals("IHDR".toByteArray())) { "missing IHDR: ${png.absolutePath}" }
            val width = input.readInt()
            val height = input.readInt()
            return width to height
        }
    }

    private companion object {
        // Cool near-white window-material backdrop matching the white liquid-glass family.
        val CaptureBackdrop = Color(0xFFE9F0FF)
    }
}
