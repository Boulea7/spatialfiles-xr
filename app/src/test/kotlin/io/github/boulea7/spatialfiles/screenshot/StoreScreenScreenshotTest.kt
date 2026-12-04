package io.github.boulea7.spatialfiles.screenshot

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.boulea7.spatialfiles.core.i18n.CoreI18n
import io.github.boulea7.spatialfiles.state.FileCabinetController
import io.github.boulea7.spatialfiles.state.NoopFilesActions
import io.github.boulea7.spatialfiles.ui.CabinetScreen
import io.github.boulea7.spatialfiles.ui.FilesTextDensity
import io.github.boulea7.spatialfiles.ui.FormCard
import io.github.boulea7.spatialfiles.ui.LocalImageBitmapLoader
import io.github.boulea7.spatialfiles.ui.LocalPdfPageLoader
import io.github.boulea7.spatialfiles.ui.PreviewWindowContent
import io.github.boulea7.spatialfiles.ui.SavedServersCard
import io.github.boulea7.spatialfiles.ui.SettingsScreen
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
 *   real-cabinet-zh.png            source rail (localized names) + file grid, Chinese default
 *   real-cabinet-en.png            same cabinet in English (source names localized)
 *   real-cabinet-list-zh.png       list view with meta lines
 *   real-cabinet-opaque-large-zh.png  reduce-transparency solid + large type
 *   real-first-run-zh.png          first-run SAF authorization guide (no source selected, r3 copy)
 *   real-first-run-en.png          same first-run guide in English with the full finalized copy
 *   real-first-run-zh-xl.png       first-run guide at extra-large font scale (1.3x) in a taller
 *                                  1120x1080dp focus window -> 2240x2160px so the full copy fits
 *   real-first-run-prod-zh.png     production hydrateProductionSources(emptyList()): empty rail
 *                                   (title + SMB v1.1 coming hint + settings) and the guide only
 *   real-gazedrop-inbox-zh.png     GazeDrop 收件箱来源选中：投递文件网格 + 接收时间
 *   real-empty-zh.png              empty folder state
 *   real-error-zh.png              browse load error state
 *   real-info-dialog-zh.png        file info dialog with localized source/type labels
 *   real-settings-zh.png / -en.png settings scrolled to feedback + about sections
 *   real-settings-display-zh.png settings scrolled to the display/a11y section
 *                                (reduce transparency / font size / reduce motion)
 *   real-settings-opaque-zh.png    settings with reduce-transparency solid surfaces
 *   real-smb-form-zh.png           SMB form card focus: every field incl. password + CTA row
 *   real-smb-form-opaque-zh.png    SMB form with opaque surfaces
 *   real-smb-fullwidth-zh.png      full-width period inline validation + replace
 *   real-smb-advice-zh.png         TCP timeout Chinese actionable advice (code collapsed)
 *   real-smb-saved-zh.png          saved server card with connect/edit/delete
 * W2 independent preview/transfer window (920x780dp -> 1840x1560px):
 *   real-preview-image-zh.png      image stage (natural meta, transform on image layer) + transfers
 *   real-preview-image-opaque-zh.png  image stage with opaque glass surfaces
 *   real-preview-pdf-zh.png         真实 PdfRenderer 风格 A4 第 1 页（JVM 确定性夹具）+ 页码/缩放控件 + transfers
 *   real-preview-pdf-page2-zh.png   A4 第 2 页（续页内容，页码 2/12）+ 页码/缩放控件 + transfers
 *   real-preview-zip-zh.png        real ZipTreeBuilder hierarchy + entry actions + transfers
 *   real-preview-zip-tree-zh.png   detail-3 focus: full expanded ZIP tree only, taller
 *                                  920x1040dp -> 1840x2080px, transfer card hidden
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
    fun realFirstRunEnglish() {
        captureMain("real-first-run-en.png", StoreScreenFixtures.firstRun(locale = StoreScreenFixtures.Locale.EN))
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.FIRST_RUN_XL_QUALIFIERS, application = Application::class)
    fun realFirstRunZhExtraLarge() {
        // 特大字号（1.3x）压测 r3 全量成稿文案；加高窗口完整呈现可滚动引导，
        // 避免标准 680dp 视口底边把隐私行切成半行。
        val controller = StoreScreenFixtures.firstRun(
            fontScale = io.github.boulea7.spatialfiles.core.model.FontScale.XLARGE,
        )
        captureStorePng(
            fileName = "real-first-run-zh-xl.png",
            expectedWidthPx = StoreScreenFixtures.FIRST_RUN_XL_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.FIRST_RUN_XL_HEIGHT_PX,
        ) {
            MainHost(controller)
        }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realFirstRunProdChinese() {
        // 生产 hydrate(emptyList())：无源死路，SourceRail 仅标题 + SMB v1.1 弱提示 + 设置。
        captureMain("real-first-run-prod-zh.png", StoreScreenFixtures.firstRunProd())
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realGazeDropInboxChinese() {
        captureMain("real-gazedrop-inbox-zh.png", StoreScreenFixtures.gazeDropInbox())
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
    fun realInfoDialogChinese() {
        captureMain("real-info-dialog-zh.png", StoreScreenFixtures.infoDialog())
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realSettingsChinese() {
        // 滚动到显示「减弱动效 / 触觉 / 音效 / 关于 / 隐私」的下半区（评审截图覆盖 #9）。
        captureSettings("real-settings-zh.png", StoreScreenFixtures.settings(), scrollPx = SETTINGS_BOTTOM_SCROLL_PX)
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realSettingsEnglish() {
        captureSettings(
            "real-settings-en.png",
            StoreScreenFixtures.settings(locale = StoreScreenFixtures.Locale.EN),
            scrollPx = SETTINGS_BOTTOM_SCROLL_PX_EN,
        )
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realSettingsDisplayChinese() {
        // 显示与无障碍整段：降低透明度 / 字号三档 / 减弱动效（评审 #3 的 reduceMotion 入口）。
        captureSettings(
            "real-settings-display-zh.png",
            StoreScreenFixtures.settings(),
            scrollPx = SETTINGS_DISPLAY_SCROLL_PX,
        )
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realSettingsOpaqueChinese() {
        captureSettings(
            "real-settings-opaque-zh.png",
            StoreScreenFixtures.settings(opaque = true),
            scrollPx = 0,
        )
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realSmbFormChinese() {
        // 专用 FormCard 焦点捕获：密码字段与「测试连接 / 保存服务器」按钮行完整入镜。
        val controller = StoreScreenFixtures.smbFormFilled()
        captureStorePng(
            fileName = "real-smb-form-zh.png",
            expectedWidthPx = StoreScreenFixtures.MAIN_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.MAIN_HEIGHT_PX,
        ) {
            SmbFormCardHost(controller)
        }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realSmbFormOpaqueChinese() {
        val controller = StoreScreenFixtures.smbFormFilled(opaque = true)
        captureStorePng(
            fileName = "real-smb-form-opaque-zh.png",
            expectedWidthPx = StoreScreenFixtures.MAIN_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.MAIN_HEIGHT_PX,
        ) {
            SmbFormCardHost(controller)
        }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realSmbFullWidthChinese() {
        val controller = StoreScreenFixtures.smbFullWidth()
        captureStorePng(
            fileName = "real-smb-fullwidth-zh.png",
            expectedWidthPx = StoreScreenFixtures.MAIN_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.MAIN_HEIGHT_PX,
        ) {
            SmbFormCardHost(controller)
        }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realSmbAdviceChinese() {
        // 建议卡位于长表单下方；这里以真实 StageAndResult 卡片为焦点渲染，
        // 保证四类中文建议（标题/编号步骤/诊断详情/重试与 NetSight）完整入镜，裸错误码默认收起。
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
    fun realSmbSavedChinese() {
        val controller = StoreScreenFixtures.smbSaved()
        captureStorePng(
            fileName = "real-smb-saved-zh.png",
            expectedWidthPx = StoreScreenFixtures.MAIN_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.MAIN_HEIGHT_PX,
        ) {
            SmbSavedFocusHost(controller)
        }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.W2_QUALIFIERS, application = Application::class)
    fun realPreviewImageChinese() {
        captureW2("real-preview-image-zh.png", StoreScreenFixtures.preview(StoreScreenFixtures.PreviewKindSample.IMAGE))
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.W2_QUALIFIERS, application = Application::class)
    fun realPreviewImageOpaqueChinese() {
        val controller = StoreScreenFixtures.preview(StoreScreenFixtures.PreviewKindSample.IMAGE).apply {
            setReduceTransparency(true)
        }
        captureW2("real-preview-image-opaque-zh.png", controller)
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.W2_QUALIFIERS, application = Application::class)
    fun realPreviewPdfChinese() {
        captureW2("real-preview-pdf-zh.png", StoreScreenFixtures.preview(StoreScreenFixtures.PreviewKindSample.PDF))
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.W2_QUALIFIERS, application = Application::class)
    fun realPreviewPdfPageTwoChinese() {
        // 控制器初始页数为 1（硬编码 12/30 已删除）：先由测试回填 12 再翻到第 2 页，
        // 否则 pdfNextPage 在 pdfPageCount=1 的守卫下不动；组合后 fake 的 pageCount
        // effect 会再次回填 12 并渲染第 2 页样图。
        val controller = StoreScreenFixtures.preview(StoreScreenFixtures.PreviewKindSample.PDF)
        controller.applyPdfPageCount(12)
        controller.pdfNextPage()
        captureW2("real-preview-pdf-page2-zh.png", controller)
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.W2_QUALIFIERS, application = Application::class)
    fun realPreviewZipChinese() {
        captureW2("real-preview-zip-zh.png", StoreScreenFixtures.preview(StoreScreenFixtures.PreviewKindSample.ZIP))
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.W2_ZIP_TREE_QUALIFIERS, application = Application::class)
    fun realPreviewZipTreeChinese() {
        // detail-3 专用干净场景：W2 只展示 ZIP 内容——默认展开的 12 个条目
        // （含三层目录）在加高窗口内完整排布、不截断半行；传输任务区不渲染，
        // 标题行右侧带真实的信息 / 关闭按钮。
        captureStorePng(
            fileName = "real-preview-zip-tree-zh.png",
            expectedWidthPx = StoreScreenFixtures.W2_ZIP_TREE_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.W2_ZIP_TREE_HEIGHT_PX,
        ) {
            ZipTreeFocusHost(StoreScreenFixtures.zipTree())
        }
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

    private fun captureMain(fileName: String, controller: FileCabinetController) {
        captureStorePng(
            fileName = fileName,
            expectedWidthPx = StoreScreenFixtures.MAIN_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.MAIN_HEIGHT_PX,
        ) {
            MainHost(controller)
        }
    }

    private fun captureSettings(fileName: String, controller: FileCabinetController, scrollPx: Int) {
        captureStorePng(
            fileName = fileName,
            expectedWidthPx = StoreScreenFixtures.MAIN_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.MAIN_HEIGHT_PX,
        ) {
            SettingsHost(controller, scrollPx)
        }
    }

    private fun captureW2(fileName: String, controller: FileCabinetController) {
        captureStorePng(
            fileName = fileName,
            expectedWidthPx = StoreScreenFixtures.W2_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.W2_HEIGHT_PX,
        ) {
            W2Host(controller)
        }
    }

    @Composable
    private fun MainHost(controller: FileCabinetController) {
        FilesTextDensity(controller) {
            // 截图 seam：图片瓷砖注入确定性 Canvas 样图（生产由 Main 根提供真实加载器）。
            CompositionLocalProvider(LocalImageBitmapLoader provides StorePreviewArt.fakeImageLoader()) {
                Box(modifier = Modifier.fillMaxSize().background(CaptureBackdrop)) {
                    CabinetScreen(controller = controller, actions = NoopFilesActions)
                }
            }
        }
    }

    @Composable
    private fun SettingsHost(controller: FileCabinetController, scrollPx: Int) {
        FilesTextDensity(controller) {
            Box(modifier = Modifier.fillMaxSize().background(CaptureBackdrop)) {
                GlassWindowFrame(controller) {
                    SettingsScreen(controller = controller, actions = NoopFilesActions, initialScroll = scrollPx)
                }
            }
        }
    }

    @Composable
    private fun W2Host(controller: FileCabinetController) {
        FilesTextDensity(controller) {
            // W2 图片舞台注入确定性样图；PDF 舞台注入高保真 A4 样页 fake。
            CompositionLocalProvider(
                LocalImageBitmapLoader provides StorePreviewArt.fakeImageLoader(),
                LocalPdfPageLoader provides StorePreviewPdfArt.fakePdfPageLoader(),
            ) {
                Box(modifier = Modifier.fillMaxSize().background(CaptureBackdrop)) {
                    PreviewWindowContent(controller = controller, actions = NoopFilesActions, onClose = { })
                }
            }
        }
    }

    /** detail-3 焦点宿主：真实 W2 内容树，但隐藏传输卡，ZIP 树占满加高窗口。 */
    @Composable
    private fun ZipTreeFocusHost(controller: FileCabinetController) {
        FilesTextDensity(controller) {
            Box(modifier = Modifier.fillMaxSize().background(CaptureBackdrop)) {
                PreviewWindowContent(
                    controller = controller,
                    actions = NoopFilesActions,
                    onClose = { },
                    showTransferCard = false,
                )
            }
        }
    }

    @Composable
    private fun AdviceFocusHost(controller: FileCabinetController) {
        FilesTextDensity(controller) {
            Box(modifier = Modifier.fillMaxSize().background(CaptureBackdrop)) {
                GlassWindowFrame(controller) {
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
    private fun SmbFormCardHost(controller: FileCabinetController) {
        FilesTextDensity(controller) {
            Box(modifier = Modifier.fillMaxSize().background(CaptureBackdrop)) {
                GlassWindowFrame(controller) {
                    // 与生产 SmbFormScreen 一致使用纵向滚动：最高的全角校验态（错误文案 +
                    // 替换按钮）高于 680dp 视口时，内容按自然高度测量、视口边缘裁剪，
                    // 避免固定高度约束下溢出的 CTA 被压缩成残条。
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        FormCard(
                            controller = controller,
                            actions = NoopFilesActions,
                            core = CoreI18n.forLocale(controller.locale),
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun SmbSavedFocusHost(controller: FileCabinetController) {
        FilesTextDensity(controller) {
            Box(modifier = Modifier.fillMaxSize().background(CaptureBackdrop)) {
                GlassWindowFrame(controller) {
                    SavedServersCard(controller = controller, actions = NoopFilesActions)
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

    /** 复刻 CabinetScreen / SmbFormScreen 外层的双层 24dp 玻璃窗口框，保证焦点卡与真实路由同尺寸。 */
    @Composable
    private fun GlassWindowFrame(controller: FileCabinetController, content: @Composable () -> Unit) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .spatialGlassSurface(
                    shape = RoundedCornerShape(SpatialTokens.RadiusWindow),
                    fill = SpatialTokens.GlassWindow,
                    opaque = controller.opaqueSurfaces,
                )
                .padding(24.dp),
        ) {
            content()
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

        // xhdpi (density 2.0): ~800dp / ~860dp initial scroll in pixels for the settings
        // bottom sections (reduce motion / haptics / sound / about / privacy). Tuned against
        // the rendered PNGs after :app:recordStoreScreens.
        const val SETTINGS_BOTTOM_SCROLL_PX: Int = 1600
        const val SETTINGS_BOTTOM_SCROLL_PX_EN: Int = 1720
        // 显示与无障碍卡片顶部约在内容 y≈726px（xhdpi）；留 26px 上边距。
        const val SETTINGS_DISPLAY_SCROLL_PX: Int = 700
    }
}
