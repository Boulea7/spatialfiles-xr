package io.github.boulea7.spatialfiles.screenshot

import io.github.boulea7.spatialfiles.core.model.AppLocale
import io.github.boulea7.spatialfiles.core.model.FontScale
import io.github.boulea7.spatialfiles.core.smb.SmbConnectError
import io.github.boulea7.spatialfiles.state.CabinetFixtures
import io.github.boulea7.spatialfiles.state.FileCabinetController
import io.github.boulea7.spatialfiles.state.ViewMode

/**
 * JVM 商店截图的样例状态构建器（沿用模板管线约定）：每个画面都通过
 * [FileCabinetController] 的公开 API / 预览 seam 排列真实状态，控制器不依赖
 * Android Context 或 SharedPreferences；UI 动作回调在测试宿主中传空 / Noop。
 */
object StoreScreenFixtures {

    enum class Locale { ZH_CN, EN }

    const val MAIN_QUALIFIERS: String = "w1120dp-h680dp-xhdpi"
    const val W2_QUALIFIERS: String = "w920dp-h780dp-xhdpi"

    const val MAIN_WIDTH_PX: Int = 1120 * 2
    const val MAIN_HEIGHT_PX: Int = 680 * 2
    const val W2_WIDTH_PX: Int = 920 * 2
    const val W2_HEIGHT_PX: Int = 780 * 2

    fun cabinet(
        locale: Locale = Locale.ZH_CN,
        opaque: Boolean = false,
        fontScale: FontScale = FontScale.STANDARD,
        view: ViewMode = ViewMode.GRID,
    ): FileCabinetController {
        val controller = FileCabinetController()
        if (locale == Locale.EN) controller.setLocale(AppLocale.EN)
        if (opaque) controller.setReduceTransparency(true)
        if (fontScale != FontScale.STANDARD) controller.setFontScale(fontScale)
        controller.viewMode = view
        controller.selectSource(CabinetFixtures.localSourceId())
        return controller
    }

    fun emptyFolder(): FileCabinetController = cabinet().apply {
        val empty = entries.first { it.name == "空文件夹" }
        enterEntry(empty)
    }

    fun browseError(): FileCabinetController = cabinet().apply {
        showBrowseError()
    }

    /** 全新安装首启：未选择来源，W1 主区显示 SAF 授权引导（F1）。 */
    fun firstRun(): FileCabinetController = FileCabinetController()

    /** W2 传输卡焦点画面：五态任务全部入列。 */
    fun transfers(): FileCabinetController = cabinet().apply {
        seedTransfers()
    }

    fun smbFormFilled(locale: Locale = Locale.ZH_CN): FileCabinetController =
        FileCabinetController().apply {
            if (locale == Locale.EN) setLocale(AppLocale.EN)
            openRoute(io.github.boulea7.spatialfiles.state.CabinetRoute.SMB_FORM)
            updateSmbForm {
                it.copy(
                    host = "nas.demo",
                    portText = "445",
                    share = "公共",
                    username = "demo",
                    remark = "家里的 NAS",
                )
            }
        }

    fun smbFullWidth(): FileCabinetController = FileCabinetController().apply {
        openRoute(io.github.boulea7.spatialfiles.state.CabinetRoute.SMB_FORM)
        updateSmbForm { it.copy(host = "nas。demo", share = "公共") }
        showSmbValidation()
    }

    fun smbAdvice(error: SmbConnectError = SmbConnectError.TCP_UNREACHABLE_OR_TIMEOUT): FileCabinetController =
        FileCabinetController().apply {
            updateSmbForm { it.copy(host = "nas-timeout.demo", share = "公共") }
            showSmbAdvicePreview(error)
        }

    fun settings(locale: Locale = Locale.ZH_CN, opaque: Boolean = false): FileCabinetController =
        FileCabinetController().apply {
            if (locale == Locale.EN) setLocale(AppLocale.EN)
            if (opaque) setReduceTransparency(true)
            showSettings()
        }

    /** W2 预览窗：选定类型的代表文件 + 五态传输列表。 */
    fun preview(kind: PreviewKindSample): FileCabinetController = cabinet().apply {
        seedTransfers()
        val targetName = when (kind) {
            PreviewKindSample.IMAGE -> "海报初稿.png"
            PreviewKindSample.PDF -> "空间文件柜-功能清单.pdf"
            PreviewKindSample.ZIP -> "演示素材.zip"
            PreviewKindSample.TEXT -> "会议纪要-1204.txt"
            PreviewKindSample.EXTERNAL -> "产品演示.mp4"
        }
        val entry = entries.first { it.name == targetName }
        openPreview(entry)
    }

    enum class PreviewKindSample { IMAGE, PDF, ZIP, TEXT, EXTERNAL }
}
