package io.github.boulea7.spatialfiles.screenshot

import io.github.boulea7.spatialfiles.core.model.AppLocale
import io.github.boulea7.spatialfiles.core.model.FontScale
import io.github.boulea7.spatialfiles.core.smb.SmbConnectError
import io.github.boulea7.spatialfiles.state.CabinetFixtures
import io.github.boulea7.spatialfiles.state.FileCabinetController
import io.github.boulea7.spatialfiles.state.ViewMode
import kotlinx.coroutines.Dispatchers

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

    /**
     * detail-3 专用的 ZIP 树焦点窗口：宽度与 W2 一致（xhdpi 下 1840px），
     * 高度加高到 1040dp（2080px），让默认全部展开的 12 个 ZIP 条目
     * （12 行 × 60dp 命中行高 + 标题行/窗口与卡片内边距）在可视范围内
     * 完整排布，不出现半行截断。
     */
    const val W2_ZIP_TREE_QUALIFIERS: String = "w920dp-h1040dp-xhdpi"
    const val W2_ZIP_TREE_WIDTH_PX: Int = 920 * 2
    const val W2_ZIP_TREE_HEIGHT_PX: Int = 1040 * 2

    /**
     * 首启引导特大字号（1.3×）焦点窗口：r3 全量成稿在 XL 字阶下高于标准 680dp
     * W1 视口，加高到 1080dp 让完整引导（标题 / 正文 / 三步 / CTA / 隐私行 / 提示）
     * 无半行裁切地入镜（与 ZIP 树加高帧同一管线约定）。
     */
    const val FIRST_RUN_XL_QUALIFIERS: String = "w1120dp-h1080dp-xhdpi"
    const val FIRST_RUN_XL_WIDTH_PX: Int = 1120 * 2
    const val FIRST_RUN_XL_HEIGHT_PX: Int = 1080 * 2

    /**
     * GazeDrop 收件箱焦点加高帧：glass 升级点② 把网格卡名固定为两行高后，
     * 5 个投递文件排成 4+1 两行；在标准 680dp 视口（配合 12dp 卡内边距）下，
     * 第二行 ZIP 卡的 meta 与下圆角仍落在折叠线以下（像素密度检查实测）。
     * 与 ZIP 树 / 首启 XL 同一管线约定加高到 760dp，让 ZIP 卡 meta + 圆角
     * 完整入镜；生产网格本身可滚动并带底部渐隐，卡密度收口见 FileGridCard。
     */
    const val GAZEDROP_FOCUS_QUALIFIERS: String = "w1120dp-h760dp-xhdpi"
    const val GAZEDROP_FOCUS_WIDTH_PX: Int = 1120 * 2
    const val GAZEDROP_FOCUS_HEIGHT_PX: Int = 760 * 2

    /**
     * 浏览错误页焦点加高帧：错误态含图标 + 两行长文案 + 「重试」主按钮 +
     * 「重新选择文件夹」次按钮（FilesStateView 纵向堆叠），在标准 680dp 视口下
     * 次按钮落在折叠线以下；加高到 760dp 让两个 CTA 同框完整入镜（生产错误态
     * 仍由 StateScrollBox 滚动兜底，首帧主 CTA 始终可见）。
     */
    const val ERROR_FOCUS_QUALIFIERS: String = "w1120dp-h760dp-xhdpi"
    const val ERROR_FOCUS_WIDTH_PX: Int = 1120 * 2
    const val ERROR_FOCUS_HEIGHT_PX: Int = 760 * 2

    /**
     * 截图夹具控制器工厂：浏览取数注入 [Dispatchers.Unconfined]（Item 3），
     * selectSource 在组合前同步完成 entries 加载——Roborazzi 捕获不等待 IO 协程，
     * 否则全部 W1 截图会渲染成空列表。传输协程仍走控制器 IO 作用域。
     */
    private fun newController(): FileCabinetController = FileCabinetController().apply {
        browseDispatcher = Dispatchers.Unconfined
    }

    fun cabinet(
        locale: Locale = Locale.ZH_CN,
        opaque: Boolean = false,
        fontScale: FontScale = FontScale.STANDARD,
        view: ViewMode = ViewMode.GRID,
    ): FileCabinetController {
        val controller = newController()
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

    /** GazeDrop 收件箱焦点画面：选中约定的 GazeDrop 来源，网格展示投递进来的文件。 */
    fun gazeDropInbox(locale: Locale = Locale.ZH_CN): FileCabinetController =
        newController().apply {
            if (locale == Locale.EN) setLocale(AppLocale.EN)
            selectSource(CabinetFixtures.gazedropSourceId())
        }

    fun browseError(): FileCabinetController = cabinet().apply {
        showBrowseError()
    }

    /** 全新安装首启：未选择来源，W1 主区显示 SAF 授权引导（F1）。 */
    fun firstRun(
        locale: Locale = Locale.ZH_CN,
        fontScale: FontScale = FontScale.STANDARD,
    ): FileCabinetController = newController().apply {
        if (locale == Locale.EN) setLocale(AppLocale.EN)
        if (fontScale != FontScale.STANDARD) setFontScale(fontScale)
    }

    /**
     * 真实生产首启状态：[FileCabinetController.hydrateProductionSources] 收到空
     * sources.json —— 源列表为空（不再挂无授权的 GazeDrop 死路来源），
     * SourceRail 只有「文件来源」标题与 SMB v1.1 弱提示（Item 4 起栏底重复设置行
     * 已移除，设置唯一入口是顶栏齿轮），右区是授权引导。
     */
    fun firstRunProd(): FileCabinetController = newController().apply {
        hydrateProductionSources(emptyList())
    }

    /** W2 传输卡焦点画面：五态任务全部入列。 */
    fun transfers(): FileCabinetController = cabinet().apply {
        seedTransfers()
    }

    fun smbFormFilled(locale: Locale = Locale.ZH_CN, opaque: Boolean = false): FileCabinetController =
        newController().apply {
            if (locale == Locale.EN) setLocale(AppLocale.EN)
            if (opaque) setReduceTransparency(true)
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

    fun smbFullWidth(): FileCabinetController = newController().apply {
        openRoute(io.github.boulea7.spatialfiles.state.CabinetRoute.SMB_FORM)
        updateSmbForm { it.copy(host = "nas。demo", share = "公共") }
        showSmbValidation()
    }

    /** SMB 已保存服务器卡焦点画面（默认夹具含一台 demo NAS；再经公开 API 加第二台）。 */
    fun smbSaved(): FileCabinetController = newController().apply {
        updateSmbForm {
            it.copy(
                host = "nas-office.demo",
                portText = "445",
                share = "media",
                username = "alice",
                remark = "办公室 NAS",
            )
        }
        saveSmbServer()
    }

    /** 信息弹窗焦点状态：W1 柜体 + 打开的文件信息对话框（枚举已本地化）。 */
    fun infoDialog(locale: Locale = Locale.ZH_CN): FileCabinetController = cabinet(locale = locale).apply {
        val pdf = entries.first { it.name == "空间文件柜-功能清单.pdf" }
        requestInfo(pdf)
    }

    /**
     * 破坏性删除确认对话框焦点画面（Item 4）：W1 柜体 + 删除确认模态，
     * 「取消」按钮持有 initialFocusRequester（默认焦点在安全动作）。
     * 输出 real-delete-confirm-zh.png（标准 W1 2240×1360 门禁）。
     */
    fun deleteConfirm(): FileCabinetController = cabinet().apply {
        val target = entries.first { it.name == "README.md" }
        requestDeleteConfirm(target)
    }

    fun smbAdvice(error: SmbConnectError = SmbConnectError.TCP_UNREACHABLE_OR_TIMEOUT): FileCabinetController =
        newController().apply {
            updateSmbForm { it.copy(host = "nas-timeout.demo", share = "公共") }
            showSmbAdvicePreview(error)
        }

    fun settings(
        locale: Locale = Locale.ZH_CN,
        opaque: Boolean = false,
        reduceMotion: Boolean = false,
    ): FileCabinetController =
        newController().apply {
            if (locale == Locale.EN) setLocale(AppLocale.EN)
            if (opaque) setReduceTransparency(true)
            // Item 2：减弱动效开关打开（设置页显示为选中态；动效时长映射由
            // MotionPrefsTest 与 FilesOverflowButton 消费 LocalReduceMotion 覆盖）。
            if (reduceMotion) setReduceMotion(true)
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

    /**
     * detail-3 专用 ZIP 树焦点状态：打开 `演示素材.zip`（默认展开前两层目录，
     * 12 个条目全部在树中），但不播种传输任务；测试宿主再隐藏传输卡，
     * 画面只保留标题行（含右侧信息/关闭按钮）与完整 ZIP 树。
     */
    fun zipTree(): FileCabinetController = cabinet().apply {
        val entry = entries.first { it.name == "演示素材.zip" }
        openPreview(entry)
    }

    enum class PreviewKindSample { IMAGE, PDF, ZIP, TEXT, EXTERNAL }
}
