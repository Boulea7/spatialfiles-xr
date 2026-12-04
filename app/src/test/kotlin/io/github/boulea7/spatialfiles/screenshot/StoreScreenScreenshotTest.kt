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
import io.github.boulea7.spatialfiles.tokens.LocalGlassCaptureSafe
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
 *   real-gazedrop-inbox-zh.png     GazeDrop 收件箱来源选中：投递文件网格 + 接收时间；
 *                                   加高 1120x760dp 焦点帧 -> 2240x1520，第二行 ZIP 卡
 *                                   meta + 下圆角完整入镜（detail-4 源图）
 *   real-empty-zh.png              empty folder state
 *   real-error-zh.png              browse load error state with retry + reselect CTAs;
 *                                  taller 1120x760dp focus frame -> 2240x1520 so both buttons fit
 *   real-info-dialog-zh.png        file info dialog with localized source/type labels
 *   real-delete-confirm-zh.png     destructive delete confirm modal; default focus on Cancel
 *                                  (initialFocusRequester; PICO Compose fork has no focusGroup)
 *   real-settings-zh.png / -en.png settings scrolled to feedback + about sections
 *   real-settings-display-zh.png settings scrolled to the display/a11y section
 *                                (reduce transparency / font size / reduce motion)
 *   real-settings-display-reduced-zh.png  same display section with the reduce-motion
 *                                switch ON (Item 2 wiring evidence; default frames stay off)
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
        val out = captureMain("real-cabinet-zh.png", StoreScreenFixtures.cabinet())
        // glass 残影像素守卫（glass 问题 4）：选中来源行间隙的 Roborazzi 半透明叠层
        // 胶囊不得回归（详见 assertNoGlassGhostResidual）。
        assertNoGlassGhostResidual(out)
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
    @Config(qualifiers = StoreScreenFixtures.GAZEDROP_FOCUS_QUALIFIERS, application = Application::class)
    fun realFirstRunChinese() {
        // 中文成稿比英文多一行：标准 680dp 视口会把末行 GazeDrop 提示切成半行，
        // 改用 760dp 加高窗口（2240x1520）完整入镜。
        captureStorePng(
            fileName = "real-first-run-zh.png",
            expectedWidthPx = StoreScreenFixtures.GAZEDROP_FOCUS_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.GAZEDROP_FOCUS_HEIGHT_PX,
        ) {
            MainHost(StoreScreenFixtures.firstRun())
        }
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
    @Config(qualifiers = StoreScreenFixtures.GAZEDROP_FOCUS_QUALIFIERS, application = Application::class)
    fun realFirstRunProdChinese() {
        // 生产 hydrate(emptyList())：无源死路，SourceRail 仅标题 + SMB v1.1 弱提示
        // （Item 4 起重复的栏底设置行已删除，设置唯一入口是顶栏齿轮），右区是引导。
        captureStorePng(
            fileName = "real-first-run-prod-zh.png",
            expectedWidthPx = StoreScreenFixtures.GAZEDROP_FOCUS_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.GAZEDROP_FOCUS_HEIGHT_PX,
        ) {
            MainHost(StoreScreenFixtures.firstRunProd())
        }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.GAZEDROP_FOCUS_QUALIFIERS, application = Application::class)
    fun realGazeDropInboxChinese() {
        // 加高焦点帧（1120x760dp -> 2240x1520）：完整呈现 4+1 两行网格，
        // 第二行 ZIP 卡的 meta 与下圆角不被折叠线裁切（密度检查 + 人工评审）。
        captureStorePng(
            fileName = "real-gazedrop-inbox-zh.png",
            expectedWidthPx = StoreScreenFixtures.GAZEDROP_FOCUS_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.GAZEDROP_FOCUS_HEIGHT_PX,
        ) {
            MainHost(StoreScreenFixtures.gazeDropInbox())
        }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realEmptyFolderChinese() {
        captureMain("real-empty-zh.png", StoreScreenFixtures.emptyFolder())
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.ERROR_FOCUS_QUALIFIERS, application = Application::class)
    fun realBrowseErrorChinese() {
        // 加高焦点帧（1120x760dp -> 2240x1520）：重试 + 重新选择文件夹两个 CTA
        // 与完整错误文案同框，不被 680dp 折叠线裁切。
        captureStorePng(
            fileName = "real-error-zh.png",
            expectedWidthPx = StoreScreenFixtures.ERROR_FOCUS_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.ERROR_FOCUS_HEIGHT_PX,
        ) {
            MainHost(StoreScreenFixtures.browseError())
        }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realInfoDialogChinese() {
        captureMain("real-info-dialog-zh.png", StoreScreenFixtures.infoDialog())
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realDeleteConfirmChinese() {
        // Item 4：破坏性删除确认模态——标题 / 正文（含文件名）/ 取消（默认焦点）/
        // 红色删除确认同框；标准 W1 2240x1360 尺寸门禁由 captureMain 断言。
        captureMain("real-delete-confirm-zh.png", StoreScreenFixtures.deleteConfirm())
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
    fun realSettingsDisplayReducedChinese() {
        // Item 2：显示与无障碍段，且「减弱动效」开关为打开态——证明开关已接入可达
        // 界面并持久化到控制器（动效归零逻辑见 MotionPrefsTest / LocalReduceMotion）。
        captureSettings(
            "real-settings-display-reduced-zh.png",
            StoreScreenFixtures.settings(reduceMotion = true),
            scrollPx = SETTINGS_DISPLAY_SCROLL_PX,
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

    private fun captureMain(fileName: String, controller: FileCabinetController): File =
        captureStorePng(
            fileName = fileName,
            expectedWidthPx = StoreScreenFixtures.MAIN_WIDTH_PX,
            expectedHeightPx = StoreScreenFixtures.MAIN_HEIGHT_PX,
        ) {
            MainHost(controller)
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
    ): File {
        val dir = File(System.getProperty("store.screens.dir") ?: "build/store-screens")
        dir.mkdirs()
        val out = File(dir, fileName)
        // 所有截图统一在捕获宿主内打开 LocalGlassCaptureSafe：Roborazzi/Robolectric
        // NATIVE 下 Modifier.shadow 的 elevation 层与半透明玻璃叠层会产生确定性残影
        // （见 assertNoGlassGhostResidual）；仅截图路径跳过阴影层，生产组合不受影响。
        captureRoboImage(out.absolutePath) {
            CompositionLocalProvider(LocalGlassCaptureSafe provides true) {
                content()
            }
        }

        assertTrue("screenshot was not written: ${out.absolutePath}", out.exists())
        assertTrue("screenshot too small: ${out.absolutePath} (${out.length()} bytes)", out.length() > 30_000)
        val (width, height) = readPngDimensions(out)
        assertTrue("screenshot has no decodable dimensions: ${out.absolutePath}", width > 0 && height > 0)
        assertTrue(
            "unexpected size for $fileName: ${width}x$height, expected ${expectedWidthPx}x$expectedHeightPx",
            width == expectedWidthPx && height == expectedHeightPx,
        )
        println("STORE_SCREEN $fileName ${width}x${height} ${out.length()}B -> ${out.absolutePath}")
        return out
    }

    /**
     * glass 残影像素守卫（glass 升级点② / 问题 4）。
     *
     * 取证：旧渲染的 `real-cabinet-zh.png` 在原生像素矩形 x=350..410 / y=405..430
     * 内，选中来源行（AccentSoft 合成色）的名称与状态行间隙残留一个约 29x7px 的
     * 实心胶囊，核心色 (228,234,255)、200 个 4 连通像素；SourceRow 中没有任何
     * 对应元素（Roborazzi 半透明玻璃 + elevation 阴影层的 JVM 叠层残留，opaque
     * 帧无此条）。这里用 ImageIO 解码刚捕获的 PNG，对与目标色容差 3 的像素做
     * 4 连通域扫描，断言不存在 [GHOST_MIN_COMPONENT_PX, GHOST_MAX_COMPONENT_PX]
     * 区间的紧凑残影域。
     *
     * 上界必要性：该扫描矩形同时压在选中来源行自身的 AccentSoft 填充上。捕获安全
     * 模式（[LocalGlassCaptureSafe] 跳过 shadow 层）下整段间隙呈现连续的合法
     * 选中色场（61x26=1586px 单个连通域）；JVM 残影是其中约 200px 的紧凑错位
     * 胶囊。故超大连通域视为行底色场放行，8..600px 的紧凑域才是残影签名
     * （取证胶囊 200px，回归时会被立即捕获）。
     */
    private fun assertNoGlassGhostResidual(png: File) {
        // 单元测试编译类路径以 Android android.jar 为引导，不含 java.desktop 的
        // javax.imageio；测试 JVM（JDK 21 完整运行时）具备 ImageIO，故经反射调用
        // ImageIO 解码（任务指定的像素解码方式），避免引入 BitmapFactory 的
        // Robolectric FileDescriptor 拦截问题。
        val readMethod = Class.forName("javax.imageio.ImageIO")
            .getMethod("read", File::class.java)
        val image = readMethod.invoke(null, png)
            ?: error("ImageIO could not decode screenshot: ${png.absolutePath}")
        val getRgbMethod = image.javaClass.getMethod(
            "getRGB",
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
        )
        fun rgbAt(x: Int, y: Int): Int = getRgbMethod.invoke(image, x, y) as Int

        val target = intArrayOf(228, 234, 255)
        val tolerance = 3
        val x0 = GHOST_SCAN_X0
        val x1 = GHOST_SCAN_X1
        val y0 = GHOST_SCAN_Y0
        val y1 = GHOST_SCAN_Y1

        fun matchesTarget(x: Int, y: Int): Boolean {
            val rgb = rgbAt(x, y)
            val r = (rgb ushr 16) and 0xFF
            val g = (rgb ushr 8) and 0xFF
            val b = rgb and 0xFF
            return kotlin.math.abs(r - target[0]) <= tolerance &&
                kotlin.math.abs(g - target[1]) <= tolerance &&
                kotlin.math.abs(b - target[2]) <= tolerance
        }

        val visited = HashSet<Long>()
        val ghostSizes = mutableListOf<Int>()
        val fieldSizes = mutableListOf<Int>()
        for (y in y0..y1) {
            for (x in x0..x1) {
                val startKey = ghostPixelKey(x, y)
                if (startKey in visited || !matchesTarget(x, y)) continue
                val queue = ArrayDeque<Pair<Int, Int>>()
                queue.addLast(x to y)
                visited.add(startKey)
                var componentSize = 0
                while (queue.isNotEmpty()) {
                    val (cx, cy) = queue.removeFirst()
                    componentSize += 1
                    val neighbors = listOf(cx + 1 to cy, cx - 1 to cy, cx to cy + 1, cx to cy - 1)
                    for ((nx, ny) in neighbors) {
                        if (nx !in x0..x1 || ny !in y0..y1) continue
                        val key = ghostPixelKey(nx, ny)
                        if (key in visited || !matchesTarget(nx, ny)) continue
                        visited.add(key)
                        queue.addLast(nx to ny)
                    }
                }
                when {
                    componentSize in GHOST_MIN_COMPONENT_PX..GHOST_MAX_COMPONENT_PX -> ghostSizes += componentSize
                    componentSize > GHOST_MAX_COMPONENT_PX -> fieldSizes += componentSize
                }
            }
        }
        assertTrue(
            "glass ghost residual in ${png.name} scan rect ($x0..$x1,$y0..$y1): " +
                "compact components in [$GHOST_MIN_COMPONENT_PX,$GHOST_MAX_COMPONENT_PX] px = $ghostSizes " +
                "(large row-tint fields = $fieldSizes)",
            ghostSizes.isEmpty(),
        )
    }

    private fun ghostPixelKey(x: Int, y: Int): Long = y.toLong() * GHOST_KEY_STRIDE + x.toLong()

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

        // glass 残影守卫取证矩形 / 阈值（2240x1360 原生像素，见 assertNoGlassGhostResidual）。
        const val GHOST_SCAN_X0: Int = 350
        const val GHOST_SCAN_X1: Int = 410
        const val GHOST_SCAN_Y0: Int = 405
        const val GHOST_SCAN_Y1: Int = 430
        const val GHOST_MIN_COMPONENT_PX: Int = 8
        // 取证残影胶囊为 200px；矩形总面积 1586px，捕获安全路径下整段选中色场
        // 是单个 ~1586px 连通域。上界取 600：捕获紧凑胶囊签名，放行连续行底色场。
        const val GHOST_MAX_COMPONENT_PX: Int = 600
        const val GHOST_KEY_STRIDE: Long = 100_000L
    }
}
