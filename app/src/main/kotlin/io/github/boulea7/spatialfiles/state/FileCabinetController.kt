package io.github.boulea7.spatialfiles.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.boulea7.spatialfiles.core.Clock
import io.github.boulea7.spatialfiles.core.SystemClock
import io.github.boulea7.spatialfiles.core.browse.BrowseRules
import io.github.boulea7.spatialfiles.core.browse.FileQuery
import io.github.boulea7.spatialfiles.core.browse.FileSource
import io.github.boulea7.spatialfiles.core.i18n.CoreI18n
import io.github.boulea7.spatialfiles.core.model.AppLocale
import io.github.boulea7.spatialfiles.core.model.AppSettings
import io.github.boulea7.spatialfiles.core.model.EntryKind
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.model.FileSort
import io.github.boulea7.spatialfiles.core.model.FontScale
import io.github.boulea7.spatialfiles.core.model.SourceAvailability
import io.github.boulea7.spatialfiles.core.model.SourceConfig
import io.github.boulea7.spatialfiles.core.model.SourceKind
import io.github.boulea7.spatialfiles.core.model.SourceRuntime
import io.github.boulea7.spatialfiles.core.model.SmbServerConfig
import io.github.boulea7.spatialfiles.core.model.TransferDirection
import io.github.boulea7.spatialfiles.core.model.TransferErrorCode
import io.github.boulea7.spatialfiles.core.model.TransferState
import io.github.boulea7.spatialfiles.core.model.TransferTask
import io.github.boulea7.spatialfiles.core.path.FileNameValidation
import io.github.boulea7.spatialfiles.core.path.PathUtils
import io.github.boulea7.spatialfiles.core.persistence.PersistedSource
import io.github.boulea7.spatialfiles.core.preview.PdfPageLogic
import io.github.boulea7.spatialfiles.core.preview.PreviewKind
import io.github.boulea7.spatialfiles.core.preview.TypeRouter
import io.github.boulea7.spatialfiles.core.smb.FieldIssue
import io.github.boulea7.spatialfiles.core.smb.SmbAdvice
import io.github.boulea7.spatialfiles.core.smb.SmbConnectError
import io.github.boulea7.spatialfiles.core.smb.SmbConnectStage
import io.github.boulea7.spatialfiles.core.smb.SmbForm
import io.github.boulea7.spatialfiles.core.smb.SmbFormValidator
import io.github.boulea7.spatialfiles.core.smb.SmbErrorAdvisor
import io.github.boulea7.spatialfiles.core.transfer.TransferQueue
import io.github.boulea7.spatialfiles.core.zip.ZipTreeBuilder
import io.github.boulea7.spatialfiles.core.zip.ZipTreeBuildResult
import io.github.boulea7.spatialfiles.core.zip.ZipTreeNode
import io.github.boulea7.spatialfiles.i18n.FilesCopy
import io.github.boulea7.spatialfiles.i18n.FilesI18n
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** W1 内 Compose 路由（SPEC §6：SMB 表单 / 设置都是 W1 内路由，不开第三窗口）。 */
enum class CabinetRoute { BROWSE, SMB_FORM, SETTINGS }

/** 文件列表呈现方式（SPEC F2.1：网格 / 列表切换）。 */
enum class ViewMode { GRID, LIST }

/** W1 内模态对话框 / 覆盖层状态（自绘玻璃对话框，JVM 截图可渲染）。 */
sealed interface CabinetDialog {
    data class Rename(val entry: FileEntry) : CabinetDialog
    data class CreateFolder(val parentPath: String) : CabinetDialog
    data class DeleteConfirm(val entry: FileEntry) : CabinetDialog
    data class Info(val entry: FileEntry) : CabinetDialog
    data class CopyMove(val entry: FileEntry, val move: Boolean) : CabinetDialog
    data class SmbDelete(val server: SmbServerConfig) : CabinetDialog
}

/** W2 当前预览会话（与主窗口共享同一控制器，实时同步）。 */
data class PreviewSession(
    val entry: FileEntry,
    val kind: PreviewKind,
    val siblings: List<FileEntry>,
    val index: Int,
)

/**
 * 应用级 `FileCabinetController`（SPEC §2-2 / §6 拓扑）：W1 主窗与固定 id
 * `spatialfiles_preview` 的 W2 独立第二窗只 collect / 读写本控制器状态，
 * 不自建文件状态。持有设置、源运行时、浏览会话、SMB 表单、预览会话与传输队列。
 *
 * UI 切片阶段：文件目录由 [FixtureFileSystem] 驱动、SMB 测试为确定性分步模拟；
 * 后续数据切片把 [loadCurrent] / [runSmbTest] / 传输执行替换为 `FileSource`
 * 适配器与真实 smbj / SAF / 预览管线，UI 与状态机不变。
 *
 * 控制器不持有 Android Context；设置持久化通过 [attachSettingsPersistence]
 * 注入（Application 用 SettingsStore + IO 协程落盘），JVM 测试中为 no-op。
 */
class FileCabinetController(
    /**
     * 可注入时钟：任务 id / 时间戳 / SMB 服务器时间一律走它，生产用 [SystemClock]，
     * 浸泡测试注入固定假时钟保证 45 分钟模拟确定性（core/Clock 接缝）。
     */
    private val clock: Clock = SystemClock,
) {

    /** 复制 / 移动任务 id 的进程内单调序列：与时钟组合保证同毫秒、同条目连续确认也不撞 id。 */
    private val transferIdSeq = AtomicLong(0)

    // ------------------------------------------------------------------
    // 设置（settings.json 契约 AppSettings；语言即时切换不重建 Activity）
    // ------------------------------------------------------------------
    var settings by mutableStateOf(AppSettings.DEFAULT)
        private set

    private var settingsSink: ((AppSettings) -> Unit)? = null

    fun attachSettingsPersistence(sink: (AppSettings) -> Unit) {
        settingsSink = sink
    }

    /** Application 从 SettingsStore 载入后调用。 */
    fun loadSettings(loaded: AppSettings) {
        settings = loaded
    }

    private fun mutateSettings(block: (AppSettings) -> AppSettings) {
        settings = block(settings).normalized()
        runCatching { settingsSink?.invoke(settings) }
    }

    val locale: AppLocale get() = settings.language
    val copy: FilesCopy get() = FilesI18n.forLocale(settings.language)
    val opaqueSurfaces: Boolean get() = settings.reduceTransparency
    val fontScaleFactor: Float get() = settings.fontScale.factor
    val reduceMotion: Boolean get() = settings.reduceMotion
    val hapticsEnabled: Boolean get() = settings.hapticsEnabled
    val audioEnabled: Boolean get() = settings.audioEnabled

    fun setLocale(locale: AppLocale) = mutateSettings { it.copy(language = locale) }
    fun toggleLocale() = setLocale(
        if (settings.language == AppLocale.ZH_CN) AppLocale.EN else AppLocale.ZH_CN,
    )
    fun setReduceTransparency(enabled: Boolean) =
        mutateSettings { it.copy(reduceTransparency = enabled) }
    fun setFontScale(scale: FontScale) = mutateSettings { it.copy(fontScale = scale) }
    fun setReduceMotion(enabled: Boolean) = mutateSettings { it.copy(reduceMotion = enabled) }
    fun setHapticsEnabled(enabled: Boolean) = mutateSettings { it.copy(hapticsEnabled = enabled) }
    fun setAudioEnabled(enabled: Boolean) = mutateSettings { it.copy(audioEnabled = enabled) }

    // ------------------------------------------------------------------
    // W1 路由栈
    // ------------------------------------------------------------------
    var routeStack by mutableStateOf(listOf(CabinetRoute.BROWSE))
        private set
    val route: CabinetRoute get() = routeStack.last()

    fun openRoute(route: CabinetRoute) {
        if (routeStack.last() != route) routeStack = routeStack + route
    }

    fun popRoute(): Boolean {
        if (routeStack.size > 1) {
            // 离开 SMB 表单路由时取消在途测试协程，避免旧协程回填新表单 / 并发写状态（评审 #10）。
            if (routeStack.last() == CabinetRoute.SMB_FORM) cancelSmbTest()
            routeStack = routeStack.dropLast(1)
            return true
        }
        return false
    }

    fun backToBrowse() {
        if (routeStack.last() == CabinetRoute.SMB_FORM) cancelSmbTest()
        routeStack = listOf(CabinetRoute.BROWSE)
    }

    // ------------------------------------------------------------------
    // 源导航
    // ------------------------------------------------------------------
    /**
     * 源运行时列表。默认是确定性夹具宇宙（JVM 截图 / 状态机测试与离线演示）；
     * 生产 [hydrateProductionSources] 在 Application IO 加载 sources.json 后用真实
     * SAF 来源整体替换；用户每次授权经 [onSafTreeResult] 按类型替换。
     */
    var sources by mutableStateOf(CabinetFixtures.sources())
        private set

    /** null = 首启授权引导（F1），尚未选择任何来源。 */
    var activeSourceId by mutableStateOf<String?>(null)
        private set

    val activeSource: SourceRuntime? get() = sources.firstOrNull { it.config.id == activeSourceId }

    /**
     * 首启引导的「取消选择」行内提示标记：[onSafTreeResult] 收到 null/空 URI 时置 true，
     * 成功授权或用户再次点「选择文件夹」（[clearGuideCancelled]）时清除。
     */
    var guideCancelled by mutableStateOf(false)
        private set

    fun clearGuideCancelled() {
        guideCancelled = false
    }

    private val fileSystem = FixtureFileSystem()

    /** 夹具来源 → 内存文件系统适配器（截图 / JVM 测试 / 离线演示）。 */
    private val fixtureSourceAdapters: Map<String, FileSource> = listOf(
        CabinetFixtures.localSourceId(),
        CabinetFixtures.gazedropSourceId(),
        CabinetFixtures.usbSourceId(),
        CabinetFixtures.smbSourceId(),
    ).associateWith { FixtureFileSource(it, fileSystem) }

    /** 真实 SAF 来源适配器（生产由 `platform/saf/SafFileSource` 工厂创建）。 */
    private val realSources = LinkedHashMap<String, FileSource>()

    /** 生产 / 测试注入的真实来源工厂；null 时 [onSafTreeResult] 只更新配置不挂适配器。 */
    fun interface RealFileSourceFactory {
        fun create(config: SourceConfig, rootSegments: List<String>): FileSource?
    }

    private var realSourceFactory: RealFileSourceFactory? = null

    fun attachRealSourceFactory(factory: RealFileSourceFactory) {
        realSourceFactory = factory
    }

    /** sources.json 落盘 sink（Application 注入原子写；JVM 测试为 no-op）。 */
    private var sourcePersistenceSink: ((List<PersistedSource>) -> Unit)? = null

    fun attachSourcePersistence(sink: (List<PersistedSource>) -> Unit) {
        sourcePersistenceSink = sink
    }

    private fun persistSources() {
        val records = sources.mapNotNull { PersistedSource.from(it.config) }
        runCatching { sourcePersistenceSink?.invoke(records) }
    }

    /** 解析某来源 id 对应的 FileSource：真实 SAF 优先，其次夹具适配器。 */
    private fun sourceFor(sourceId: String?): FileSource? {
        if (sourceId == null) return null
        realSources[sourceId]?.let { return it }
        return fixtureSourceAdapters[sourceId]
    }

    fun isSourceSelectable(runtime: SourceRuntime): Boolean =
        runtime.availability != SourceAvailability.UNPLUGGED

    /** 选择来源并把浏览会话重置到根；同时记忆 lastSourceId / onboarding。 */
    fun selectSource(sourceId: String) {
        val runtime = sources.firstOrNull { it.config.id == sourceId } ?: return
        if (!isSourceSelectable(runtime)) return
        activeSourceId = sourceId
        crumbs = listOf(CrumbState(id = "root", name = SourceTitles.displayName(runtime.config, copy), path = ""))
        currentPath = ""
        searchQuery = ""
        browseError = null
        contextMenuEntry = null
        loadCurrent()
        mutateSettings { it.copy(lastSourceId = sourceId, onboardingCompleted = true) }
    }

    /** Application 载入设置后恢复上次来源（夹具 / 持久化真实源均可匹配）。 */
    fun restoreLastSource() {
        val last = settings.lastSourceId ?: return
        if (sources.any { it.config.id == last && isSourceSelectable(it) }) selectSource(last)
    }

    /**
     * 生产启动恢复（SPEC §7 / 评审 #11）：用 sources.json 重建真实 SAF 来源，
     * 并从主存储 Download 树授权派生固定 GazeDrop 收件箱（`Download/GazeDrop` 子目录）。
     * 与默认夹具宇宙互斥；JVM 测试注入假 [RealFileSourceFactory] 后可断言重建结果。
     *
     * 首启死路修复（onboarding 问题 1/2/3/5）：没有 Download 授权时**不再**挂
     * treeUri=null 的 GazeDrop 来源——该来源在访问时必然抛 SecurityException，
     * 把首启用户带进「错误页 + 重授」死循环；GazeDrop 适配器与运行时行只在
     * [primaryDownloadUri] 存在时创建，未授权时 W1 只显示首启引导（选择文件夹 /
     * 系统分享兜底），授权 Download 后由 [onSafTreeResult] 自动追加 GazeDrop 行。
     */
    fun hydrateProductionSources(persisted: List<PersistedSource>) {
        realSources.clear()
        val runtimes = ArrayList<SourceRuntime>()
        var primaryDownloadUri: String? = null
        persisted.forEach { record ->
            val config = record.toConfig()
            realSourceFactory?.create(config, emptyList())?.let { realSources[config.id] = it }
            runtimes += SourceRuntime(config, SourceAvailability.READY)
            if (config is SourceConfig.LocalTree && SourceTitles.isPrimaryDownloadTree(config.treeUri)) {
                primaryDownloadUri = config.treeUri
            }
        }
        val gazeConfig = SourceConfig.GazeDrop
        if (primaryDownloadUri != null) {
            val downloadConfig = SourceConfig.LocalTree(
                treeUri = primaryDownloadUri,
                title = copy.sourceTitleDownload,
            )
            // 授权树根就是 Download；GazeDrop 是其下的 GazeDrop 子目录。
            realSourceFactory?.create(downloadConfig, listOf("GazeDrop"))
                ?.let { realSources[gazeConfig.id] = it }
            runtimes += SourceRuntime(gazeConfig, SourceAvailability.READY)
        }
        sources = runtimes
    }

    /**
     * SAF 目录树授权返回（LaunchActivity 已 takePersistableUriPermission 并解析文档名）。
     *
     * 按 tree document id 分类：`primary:*` 归 LocalTree（规范 Download 树走双语名），
     * 其余卷 id（如 `1A2B-3C4D:`）归 UsbVolume。按稳定 [SourceConfig.id] upsert：
     * 同一 tree 重复授权只更新一行；规范 Download 树的 URI 可能有编码差异
     * （`primary:Download` vs `primary%3ADownload`），此时把同为规范 Download 的
     * 旧 LocalTree 一并去重，避免旧「下载」源残留、新源在旧文件系统中无树而永久空白
     * （评审 #11 确定性缺陷）。不同 U 盘卷 id 各自保留，sources.json 不丢其他卷。
     */
    fun onSafTreeResult(treeUri: String?, displayTitle: String? = null) {
        if (treeUri.isNullOrBlank()) {
            // 用户在系统选择器取消：首启引导显示行内恢复提示（仍有 toast 轻反馈），
            // 不把用户带进无来源的死路；再次点「选择文件夹」时先清本标记。
            guideCancelled = true
            showToast(copy.statusSafCancelled)
            return
        }
        guideCancelled = false
        val volumeId = SourceTitles.volumeIdOfTree(treeUri)
        val isPrimaryDownload = SourceTitles.isPrimaryDownloadTree(treeUri)
        val config: SourceConfig = if (isPrimaryDownload || volumeId == "primary") {
            SourceConfig.LocalTree(
                treeUri = treeUri,
                title = displayTitle?.takeIf { it.isNotBlank() } ?: copy.sourceTitleDownload,
            )
        } else {
            SourceConfig.UsbVolume(
                volumeId = volumeId?.takeIf { it.isNotBlank() } ?: treeUri.hashCode().toString(),
                title = displayTitle?.takeIf { it.isNotBlank() } ?: copy.sourceTitleUsb,
                treeUri = treeUri,
            )
        }
        realSourceFactory?.create(config, emptyList())?.let { realSources[config.id] = it }
        val staleIds = sources.filter { existing ->
            existing.config.id == config.id ||
                (config is SourceConfig.LocalTree &&
                    existing.config is SourceConfig.LocalTree &&
                    SourceTitles.isPrimaryDownloadTree(config.treeUri) &&
                    SourceTitles.isPrimaryDownloadTree((existing.config as SourceConfig.LocalTree).treeUri))
        }.map { it.config.id }.toSet()
        sources = sources.filterNot { it.config.id in staleIds } +
            SourceRuntime(config, SourceAvailability.READY)

        if (config is SourceConfig.LocalTree && isPrimaryDownload) {
            val gaze = SourceConfig.GazeDrop
            realSourceFactory?.create(config, listOf("GazeDrop"))?.let { realSources[gaze.id] = it }
            if (sources.none { it.config.id == gaze.id }) {
                sources = sources + SourceRuntime(gaze, SourceAvailability.READY)
            }
        }

        activeSourceId = config.id
        crumbs = listOf(CrumbState(id = "root", name = SourceTitles.displayName(config, copy), path = ""))
        currentPath = ""
        searchQuery = ""
        browseError = null
        contextMenuEntry = null
        loadCurrent()
        persistSources()
        mutateSettings { it.copy(lastSourceId = config.id, onboardingCompleted = true) }
        showToast(copy.statusSafGranted)
    }

    /** 把当前活动来源的可用性写回运行时（授权失效 / 恢复）。 */
    private fun setActiveAvailability(availability: SourceAvailability) {
        val id = activeSourceId ?: return
        sources = sources.map { if (it.config.id == id) it.copy(availability = availability) else it }
    }

    // ------------------------------------------------------------------
    // 浏览会话：面包屑 / 目录栈 / 搜索 / 排序 / 视图
    // ------------------------------------------------------------------
    data class CrumbState(val id: String, val name: String, val path: String)

    var crumbs by mutableStateOf(listOf(CrumbState("root", "SpatialFiles", "")))
        private set
    var currentPath by mutableStateOf("")
        private set
    var entries by mutableStateOf<List<FileEntry>>(emptyList())
        private set
    var searchQuery by mutableStateOf("")
        private set
    var sort by mutableStateOf(FileSort.DEFAULT)
        private set
    var viewMode by mutableStateOf(ViewMode.GRID)
    var browseError by mutableStateOf<String?>(null)
        private set

    /** 过滤 + 排序后的可见条目（目录优先；纯函数规则在 core 已测）。 */
    val visibleEntries: List<FileEntry>
        get() = BrowseRules.apply(
            entries,
            FileQuery(
                search = searchQuery,
                sort = sort,
            ),
        )

    val isSearching: Boolean get() = searchQuery.isNotBlank()

    /**
     * 浏览取数调度器（Item 3 / Q4 主线程 SAF IPC ANR）：生产为 [Dispatchers.IO]，
     * 把 [FileSource.children] 的阻塞 DocumentFile / 文件系统 IPC 移出主线程；
     * JVM 状态机测试与 Roborazzi 截图夹具注入 [Dispatchers.Unconfined]，使
     * `selectSource` 后的 entries 同步断言与首帧渲染确定性就绪。
     */
    internal var browseDispatcher: CoroutineDispatcher = Dispatchers.IO

    /** 浏览代际令牌：每次 [loadCurrent] 递增；旧协程回填时代际不匹配即丢弃结果。 */
    private var browseGeneration = 0

    /**
     * 加载当前活动来源 / 目录的直接子条目。
     *
     * 每次调用先递增 [browseGeneration] 并捕获本次 `activeSourceId`；在
     * [browseDispatcher] 上执行阻塞 `source.children(currentPath)`，回填前校验
     * 代际与活动来源——快速切目录 / 切来源时旧请求的结果一律丢弃，杜绝串目录。
     * 错误映射保持原语义：[SecurityException] → AUTHORIZATION_REQUIRED +
     * [copy.errorLoadBody]；其他异常 → 空列表 + [copy.errorLoadBody]。
     * 所有调用点（selectSource / enterEntry / jumpCrumb / browseBack /
     * retryBrowse / onSafTreeResult）签名不变。
     */
    fun loadCurrent() {
        val generation = ++browseGeneration
        val sourceId = activeSourceId ?: return
        browseError = null
        val source = sourceFor(sourceId)
        if (source == null) {
            entries = emptyList()
            return
        }
        ioScope.launch(browseDispatcher) {
            val result = runCatching { source.children(currentPath) }
            // 代际或活动来源已变化：本次结果属于过期加载，直接丢弃。
            if (generation != browseGeneration || activeSourceId != sourceId) return@launch
            result.onSuccess { loaded ->
                entries = loaded
                setActiveAvailability(SourceAvailability.READY)
            }.onFailure { e ->
                entries = emptyList()
                if (e is SecurityException) {
                    // SAF 持久授权被撤销 / 提供方变化：中文重授横幅 + 错误态，不崩溃、不影响其他源（F1-4）。
                    setActiveAvailability(SourceAvailability.AUTHORIZATION_REQUIRED)
                }
                browseError = copy.errorLoadBody
            }
        }
    }

    fun setSearch(query: String) {
        searchQuery = query
    }

    fun setSortField(field: io.github.boulea7.spatialfiles.core.model.SortField) {
        sort = sort.withField(field)
    }

    fun toggleSortDirection() {
        sort = sort.toggledDirection()
    }

    fun retryBrowse() {
        browseError = null
        loadCurrent()
    }

    /** 截图 / 错误态预览：直接呈现浏览加载失败状态（真实层由 FileSource 异常驱动）。 */
    fun showBrowseError() {
        browseError = copy.errorLoadBody
    }

    /** 截图 / 表单预览：按当前表单计算并展示字段校验错误。 */
    fun showSmbValidation() {
        smbIssues = SmbFormValidator.validate(smbForm)
        smbValidateOnChange = true
    }

    /** 截图 / 诊断建议预览：直接展示某类 SMB 错误的本地化建议卡。 */
    fun showSmbAdvicePreview(error: SmbConnectError) {
        routeStack = listOf(CabinetRoute.SMB_FORM)
        smbBusy = false
        smbStage = null
        smbSuccessShares = null
        smbAdvice = SmbErrorAdvisor.advise(error, locale)
    }

    /** 截图 / 成功态预览：展示连接成功与共享勾选。 */
    fun showSmbSuccessPreview() {
        routeStack = listOf(CabinetRoute.SMB_FORM)
        smbBusy = false
        smbStage = null
        smbAdvice = null
        smbSuccessShares = listOf("公共", "share", "media")
        smbShareChoice = "公共"
    }

    /** 截图 / 设置预览：进入设置路由。 */
    fun showSettings() {
        routeStack = listOf(CabinetRoute.SETTINGS)
    }

    /** 某来源根目录下的文件夹路径（复制/移动目标选择器；真实层走对应 FileSource）。 */
    fun rootFolderPaths(sourceId: String): List<String> =
        sourceFor(sourceId)?.children("")?.filter { it.isDirectory }?.map { it.path }.orEmpty()

    /** 进入目录或打开文件（文件路由到预览 / 外部转交由 UI 层配合 actions）。 */
    fun enterEntry(entry: FileEntry) {
        if (entry.isDirectory) {
            crumbs = crumbs + CrumbState(entry.id, entry.name, entry.path)
            currentPath = entry.path
            searchQuery = ""
            loadCurrent()
        } else {
            openPreview(entry)
        }
    }

    fun jumpCrumb(index: Int) {
        if (index !in crumbs.indices) return
        crumbs = crumbs.take(index + 1)
        currentPath = crumbs[index].path
        searchQuery = ""
        loadCurrent()
    }

    /** 系统返回 / Esc 的目录回退；根目录返回 false。 */
    fun browseBack(): Boolean {
        if (crumbs.size <= 1) return false
        crumbs = crumbs.dropLast(1)
        currentPath = crumbs.last().path
        searchQuery = ""
        loadCurrent()
        return true
    }

    // ------------------------------------------------------------------
    // 上下文菜单与对话框
    // ------------------------------------------------------------------
    var contextMenuEntry by mutableStateOf<FileEntry?>(null)
        private set
    var dialog by mutableStateOf<CabinetDialog?>(null)
        private set
    var toast by mutableStateOf<String?>(null)
        private set

    /**
     * W1 键盘焦点所在条目 id（Item 4）：FileRow / FileGridCard 获得焦点时上报，
     * F2 / Delete 在没有打开的上下文菜单时作用于该条目。纯状态，不影响渲染。
     */
    var keyboardFocusEntryId by mutableStateOf<String?>(null)
        private set

    fun setKeyboardFocusEntry(id: String?) {
        keyboardFocusEntryId = id
    }

    fun showContextMenu(entry: FileEntry) {
        contextMenuEntry = entry
    }

    fun dismissContextMenu() {
        contextMenuEntry = null
    }

    fun dismissDialog() {
        dialog = null
    }

    fun showToast(message: String) {
        toast = message
    }

    fun dismissToast() {
        toast = null
    }

    fun requestRename(entry: FileEntry) {
        contextMenuEntry = null
        dialog = CabinetDialog.Rename(entry)
    }

    fun requestCreateFolder() {
        dialog = CabinetDialog.CreateFolder(currentPath)
    }

    fun requestDeleteConfirm(entry: FileEntry) {
        contextMenuEntry = null
        dialog = CabinetDialog.DeleteConfirm(entry)
    }

    fun requestInfo(entry: FileEntry) {
        contextMenuEntry = null
        dialog = CabinetDialog.Info(entry)
    }

    fun requestCopyMove(entry: FileEntry, move: Boolean) {
        contextMenuEntry = null
        dialog = CabinetDialog.CopyMove(entry, move)
    }

    /** 重命名提交：返回领域校验结果；Valid 时已通过活动 FileSource 更新并刷新列表。 */
    fun submitRename(entry: FileEntry, rawName: String): FileNameValidation {
        val validation = PathUtils.validateFileName(rawName)
        if (validation !is FileNameValidation.Valid) return validation
        val sourceId = activeSourceId ?: return validation
        val source = sourceFor(sourceId) ?: return validation
        val newName = rawName.trim()
        val succeeded = runCatching { source.rename(entry, newName) != null }.getOrDefault(false)
        if (!succeeded) {
            showToast(FilesI18n.format(copy.statusRenameFailedPattern, entry.name))
            return validation
        }
        loadCurrent()
        dialog = null
        showToast(copy.statusRenamed)
        return FileNameValidation.Valid
    }

    /** 新建文件夹提交。 */
    fun submitCreateFolder(parentPath: String, rawName: String): FileNameValidation {
        val validation = PathUtils.validateFileName(rawName)
        if (validation !is FileNameValidation.Valid) return validation
        val sourceId = activeSourceId ?: return validation
        val source = sourceFor(sourceId) ?: return validation
        val name = rawName.trim()
        val created = runCatching { source.createFolder(parentPath, name) }.getOrNull()
        if (created == null) {
            showToast(FilesI18n.format(copy.statusCreateFailedPattern, name))
            return validation
        }
        loadCurrent()
        dialog = null
        showToast(copy.statusFolderCreated)
        return FileNameValidation.Valid
    }

    /** 删除确认提交（UI 层在调用前播放破坏性触觉）。 */
    fun confirmDelete(entry: FileEntry) {
        val sourceId = activeSourceId ?: return
        val source = sourceFor(sourceId) ?: return
        val removed = runCatching { source.delete(entry) }.getOrDefault(false)
        if (!removed) {
            showToast(FilesI18n.format(copy.statusDeleteFailedPattern, entry.name))
            return
        }
        loadCurrent()
        dialog = null
        showToast(copy.statusDeleted)
    }

    /**
     * 复制 / 移动确认：建传输任务进 W2 列表，并在应用级 IO 协程中经活动 [FileSource]
     * 执行真实字节 / 文档操作（SAF 间走 DocumentFile 流复制；夹具宇宙走内存树复制），
     * 进度经 [TransferQueue] 驱动 W2。任务不再由 UI 演示节拍自动完成（评审 Main.kt:111）。
     */
    fun confirmCopyMove(
        entry: FileEntry,
        move: Boolean,
        targetSourceId: String,
        targetPath: String,
        policy: NamePolicy,
    ): TransferTask {
        val targetName = resolveTargetName(entry, policy)
        val targetRef = if (targetPath.isEmpty()) "$targetSourceId/$targetName"
        else "$targetSourceId/$targetPath/$targetName"
        val now = clock.nowMillis()
        val task = TransferTask(
            // 时钟 + 单调序列双重唯一：旧实现 currentTimeMillis + entry.id.hashCode()
            // 在同毫秒重复复制同一条目时会生成相同 id，TransferQueue 覆盖旧任务、
            // 两个执行协程互相串状态（浸泡测试 burst 用例回归）。
            id = "tr-cm-${now}-${transferIdSeq.incrementAndGet()}",
            direction = TransferDirection.COPY,
            sourceRef = entry.path,
            targetRef = targetRef,
            bytesTotal = entry.sizeBytes.coerceAtLeast(1L),
            bytesDone = 0L,
            state = TransferState.QUEUED,
            sourceName = entry.name,
            createdAtEpochMs = now,
            deleteSourceAfterComplete = move,
        )
        transferQueue.enqueue(task)
        refreshTransfers()
        dialog = null
        showToast(if (move) copy.statusMoveQueued else copy.statusCopyQueued)
        // 记录操作快照：取消后重试（FAILED/CANCELLED → QUEUED）用同一 op 整文件重跑
        // 真实复制链路；种子演示任务没有 op，retry 只重置队列状态由演示节拍推进。
        copyOps[task.id] = CopyMoveOp(
            entry = entry,
            move = move,
            targetSourceId = targetSourceId,
            targetPath = targetPath,
            policy = policy,
        )
        executeCopyMove(task, entry, move, targetSourceId, targetPath, targetName, policy)
        return task
    }

    private fun resolveTargetName(entry: FileEntry, policy: NamePolicy): String = when (policy) {
        NamePolicy.RENAME -> PathUtils.fileNameWithoutExtension(entry.name) + "-copy" +
            PathUtils.extensionOf(entry.name).takeIf { it.isNotEmpty() }?.let { ".$it" }.orEmpty()
        else -> entry.name
    }

    /**
     * 执行一次复制 / 移动：QUEUED → RUNNING → COMPLETED/FAILED/CANCELLED 全部经过
     * [TransferQueue] 状态机；取消由 W2 取消按钮先把任务置 CANCELLED，再 cancel 本
     * Job（[cancelTransfer]）。复制进度回调内 `ensureActive()` 让 SafFileSource 的
     * 64KB 循环在每个块边界协作中止（Q6 数据安全）：
     * - 取消异常单独捕获并重新抛出，不映射 FAILED；
     * - 复制成功后、移动删源 / complete 前再检查 Job 活跃与队列状态，取消先到时
     *   绝不删源、绝不把 CANCELLED 覆盖成 COMPLETED（移动取消不删源）。
     */
    private fun executeCopyMove(
        task: TransferTask,
        entry: FileEntry,
        move: Boolean,
        targetSourceId: String,
        targetPath: String,
        targetName: String,
        policy: NamePolicy,
    ) {
        val job = ioScope.launch {
            val jobContext = coroutineContext
            // 全局并发闸门与 TransferQueue.maxConcurrent / AppSettings 上限一致（=2）：
            // 每个确认都启动一个 IO 协程，不闸门时快速连续确认会让多个任务同时
            // RUNNING，绕过队列 claim 调度的全局并发上限（SoakSimulationTest burst 回归）。
            copyConcurrencyGate.withPermit {
                val now = clock.nowMillis()
                transferQueue.beginTask(task.id, now)
                refreshTransfers()
                try {
                    val source = sourceFor(activeSourceId)
                    val target = sourceFor(targetSourceId)
                    if (source == null || target == null) {
                        transferQueue.fail(task.id, TransferErrorCode.IO_ERROR, clock.nowMillis())
                        refreshTransfers()
                        return@withPermit
                    }
                    val targetRelative = if (targetPath.isEmpty()) targetName else "$targetPath/$targetName"
                    // 同名策略（夹具宇宙可直接判重；SAF 提供方的重名行为由适配器处理）。
                    if (target is FixtureFileSource) {
                        val existing = fileSystem.findByPath(targetSourceId, targetRelative)
                        if (existing != null) {
                            when (policy) {
                                NamePolicy.SKIP -> {
                                    transferQueue.complete(task.id, clock.nowMillis())
                                    refreshTransfers()
                                    return@withPermit
                                }
                                NamePolicy.OVERWRITE -> fileSystem.delete(targetSourceId, existing)
                                NamePolicy.RENAME -> Unit // 目标名已带 -copy 后缀
                            }
                        }
                    }
                    val copied = source.copyTo(entry, target, targetPath, targetName) { done, total ->
                        // 协作取消探针：Job 被 cancel 后下一个进度块即抛 CancellationException，
                        // 沿 SafFileSource 64KB 拷贝循环向外传播，中断复制流。
                        jobContext.ensureActive()
                        transferQueue.recordProgress(
                            task.id,
                            done.coerceAtMost(total.coerceAtLeast(1L)),
                            clock.nowMillis(),
                        )
                        refreshTransfers()
                    }
                    if (!copied) {
                        transferQueue.fail(task.id, TransferErrorCode.IO_ERROR, clock.nowMillis())
                        refreshTransfers()
                        return@withPermit
                    }
                    // 取消竞态守卫：复制字节已写完但取消先到达（队列已是 CANCELLED 或
                    // Job 已不活跃）时，移动不得删源，complete 也不得覆盖 CANCELLED。
                    val queueState = transferQueue.get(task.id)?.state
                    if (!jobContext.isActive || queueState == TransferState.CANCELLED) {
                        refreshTransfers()
                        return@withPermit
                    }
                    if (move) source.delete(entry)
                    transferQueue.complete(task.id, clock.nowMillis())
                    refreshTransfers()
                } catch (e: CancellationException) {
                    // 协作取消：cancelTransfer 已把队列置 CANCELLED；这里不 fail、不删源，
                    // 重新抛出以结束协程（SupervisorJob 下不影响其他传输）。
                    throw e
                } catch (e: SecurityException) {
                    transferQueue.fail(task.id, TransferErrorCode.PERMISSION_DENIED, clock.nowMillis())
                    refreshTransfers()
                    setActiveAvailability(SourceAvailability.AUTHORIZATION_REQUIRED)
                } catch (e: Exception) {
                    transferQueue.fail(task.id, TransferErrorCode.IO_ERROR, clock.nowMillis())
                    refreshTransfers()
                }
            }
        }
        // 记录在途 Job 供 cancelTransfer 中断；完成 / 取消后移除。重试会用同一 task.id
        // 启动新 Job，invokeOnCompletion 里按身份移除，避免旧 Job 收尾时删掉新 Job 引用。
        transferJobs[task.id] = job
        job.invokeOnCompletion {
            if (transferJobs[task.id] === job) transferJobs.remove(task.id)
        }
    }

    enum class NamePolicy { RENAME, OVERWRITE, SKIP }

    /**
     * 一次复制 / 移动确认的完整参数快照（Item 2）：任务 id 是 TransferQueue 的键，
     * 重试时 [retryTransfer] 取出 op 用同一参数重新执行 [executeCopyMove]（整文件重传）。
     */
    internal data class CopyMoveOp(
        val entry: FileEntry,
        val move: Boolean,
        val targetSourceId: String,
        val targetPath: String,
        val policy: NamePolicy,
    )

    // ------------------------------------------------------------------
    // SMB 中文表单（F3）
    // ------------------------------------------------------------------
    var smbForm by mutableStateOf(SmbForm(portText = SmbFormValidator.DEFAULT_PORT.toString()))
        private set
    var smbEditingId by mutableStateOf<String?>(null)
        private set
    var smbBusy by mutableStateOf(false)
        private set
    var smbStage by mutableStateOf<SmbConnectStage?>(null)
        private set
    var smbIssues by mutableStateOf<List<FieldIssue>>(emptyList())
        private set
    var smbValidateOnChange by mutableStateOf(false)
        private set
    var smbAdvice by mutableStateOf<SmbAdvice?>(null)
        private set
    var smbSuccessShares by mutableStateOf<List<String>?>(null)
        private set
    var smbShareChoice by mutableStateOf<String?>(null)
        private set
    var smbSavedServers by mutableStateOf(CabinetFixtures.smbServers())
        private set

    private var smbTestJob: Job? = null
    private val controllerScope = CoroutineScope(SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
    /** 真实文件复制 / 移动等阻塞 IO 任务的应用级作用域（传输语义跨路由存活，F7）。 */
    private val ioScope = CoroutineScope(SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    /**
     * 复制 / 移动字节执行的全局并发闸门，容量固定为 [AppSettings.MAX_TRANSFER_CONCURRENCY]
     * （=2，与 [TransferQueue] 调度上限一致）。见 [executeCopyMove]。
     */
    private val copyConcurrencyGate = Semaphore(AppSettings.MAX_TRANSFER_CONCURRENCY)

    /**
     * 释放本控制器实例持有的协程作用域与在途 SMB 测试 Job。
     *
     * 生产中 [companion] 的 `shared` 是进程级单例，两个 Scope 与 Application 同寿，
     * 生产路径不调用本方法；JVM 浸泡 / 状态机测试为每个用例构造独立实例，结束时调用，
     * 避免 `delay(420)` 的 SMB 探针与复制协程跨测试残留、回填已丢弃的控制器状态。
     */
    fun shutdown() {
        cancelSmbTestJob()
        // 显式取消全部在途复制 / 移动 Job（协作中断复制流）；ioScope.cancel 也会
        // 取消其子协程，这里先按任务引用取消并让 invokeOnCompletion 清理映射。
        // transferJobs 是 ConcurrentHashMap：IO 完成回调会并发 remove 条目，其弱一致
        // 遍历不会抛 CME。这里直接 forEach（hasNext/next 配对）；不要改成
        // values.toList()——Kotlin toList 的 size==1 快路径会无条件 iterator().next()，
        // size 与迭代之间最后一个条目被移除时会抛 NoSuchElementException（burst 浸泡竞态）。
        transferJobs.values.forEach { it.cancel() }
        controllerScope.cancel()
        ioScope.cancel()
    }

    /** 测试 / 浸泡断言用：两个调度作用域是否仍活跃（[shutdown] 后应为 false）。 */
    internal fun scopesActiveForTest(): Boolean = controllerScope.isActive && ioScope.isActive

    fun updateSmbForm(transform: (SmbForm) -> SmbForm) {
        smbForm = transform(smbForm)
        // 表单改动后清掉上一次结果卡片；已进入校验态则实时刷新字段错误。
        smbAdvice = null
        smbSuccessShares = null
        if (smbValidateOnChange) smbIssues = SmbFormValidator.validate(smbForm)
    }

    /** 全角句点一键替换（SPEC F3.2）。 */
    fun replaceFullWidthPeriod() {
        smbForm = smbForm.copy(host = SmbFormValidator.halfWidthHost(smbForm))
        if (smbValidateOnChange) smbIssues = SmbFormValidator.validate(smbForm)
    }

    /**
     * 测试连接：先跑真实 [SmbFormValidator]；通过后按四步分步状态做确定性模拟，
     * 失败经真实 [SmbErrorAdvisor] 映射为当前语言建议。UI 切片的模拟探针在 Day5
     * 由 smbj 真实连接器替换（分类规则与 [SmbErrorClassifier] 对齐）。
     *
     * @return 表单是否通过校验并开始测试
     */
    fun startSmbTest(): Boolean {
        if (smbBusy) return false
        val issues = SmbFormValidator.validate(smbForm)
        smbIssues = issues
        smbValidateOnChange = true
        if (issues.isNotEmpty()) {
            smbAdvice = null
            smbSuccessShares = null
            return false
        }
        smbBusy = true
        smbAdvice = null
        smbSuccessShares = null
        // 快照本次表单：协程结尾的结果探针 / 共享列表不得读取用户离开后重置的当前表单（评审 #10）。
        val formSnapshot = smbForm
        smbTestJob = controllerScope.launch {
            val endpoint = "${formSnapshot.host.trim()}:${SmbFormValidator.effectivePort(formSnapshot)}"
            smbStage = SmbConnectStage.TCP_CONNECT
            delay(420)
            smbStage = SmbConnectStage.NEGOTIATE
            delay(420)
            smbStage = SmbConnectStage.AUTHENTICATE
            delay(420)
            smbStage = SmbConnectStage.LIST_SHARES
            delay(420)
            val error = simulateSmbOutcome(formSnapshot)
            if (error != null) {
                smbAdvice = SmbErrorAdvisor.advise(error, locale)
                smbSuccessShares = null
            } else {
                val shares = listOf(
                    formSnapshot.share.trim().ifBlank { "share" },
                    "公共",
                    "media",
                ).distinct()
                smbSuccessShares = shares
                smbShareChoice = shares.firstOrNull()
            }
            smbStage = null
            smbBusy = false
        }
        return true
    }

    /** 仅取消在途测试协程并清 Job 引用（路由离开 / 表单重置时调用）。 */
    private fun cancelSmbTestJob() {
        smbTestJob?.cancel()
        smbTestJob = null
    }

    fun cancelSmbTest() {
        cancelSmbTestJob()
        smbBusy = false
        smbStage = null
    }

    /**
     * UI 切片确定性结果探针：用表单关键字演示四类错误建议（评审离线可复现，
     * SPEC §2）。真实数据层按 TCP/协商/认证/列共享的异常信号分类。
     */
    internal fun simulateSmbOutcome(form: SmbForm): SmbConnectError? {
        val host = form.host.trim().lowercase()
        val user = form.username.trim().lowercase()
        val share = form.share.trim().lowercase()
        return when {
            host.contains("no-net") -> SmbConnectError.NETWORK_UNAVAILABLE
            host.contains("timeout") || host.contains("off") || host.contains("关机") ->
                SmbConnectError.TCP_UNREACHABLE_OR_TIMEOUT
            host.contains("smb1") -> SmbConnectError.NEGOTIATION_FAILED
            user == "wrong" || form.password == "wrong" -> SmbConnectError.AUTH_FAILED
            share.contains("missing") || share.contains("notfound") -> SmbConnectError.SHARE_NOT_FOUND
            else -> null
        }
    }

    fun chooseSmbShare(share: String) {
        smbShareChoice = share
    }

    /** 保存（新增或更新）服务器配置；UI 切片不持久化明文/密文密码（Day5 Keystore 接入）。 */
    fun saveSmbServer(): SmbServerConfig? {
        if (SmbFormValidator.validate(smbForm).isNotEmpty()) return null
        val now = clock.nowMillis()
        val existingId = smbEditingId
        val config = SmbServerConfig(
            id = existingId ?: "smb-${now}",
            remark = smbForm.remark.trim().ifBlank { smbForm.host.trim() },
            host = smbForm.host.trim(),
            port = SmbFormValidator.effectivePort(smbForm),
            share = smbForm.share.trim(),
            username = smbForm.username.trim(),
            domain = smbForm.domain.trim(),
            encryptedPassword = smbSavedServers.firstOrNull { it.id == existingId }?.encryptedPassword,
            createdAtEpochMs = smbSavedServers.firstOrNull { it.id == existingId }?.createdAtEpochMs ?: now,
            lastConnectedAtEpochMs = now,
        )
        smbSavedServers = if (existingId != null) {
            smbSavedServers.map { if (it.id == existingId) config else it }
        } else {
            smbSavedServers + config
        }
        upsertSmbSource(config)
        resetSmbForm()
        routeStack = listOf(CabinetRoute.BROWSE)
        selectSource("smb:${config.id}")
        return config
    }

    private fun upsertSmbSource(server: SmbServerConfig) {
        val id = "smb:${server.id}"
        val runtime = SourceRuntime(
            config = io.github.boulea7.spatialfiles.core.model.SourceConfig.Smb(server),
            availability = SourceAvailability.READY,
            detail = server.endpoint,
        )
        sources = sources.filterNot { it.config.id == id } + runtime
    }

    fun openSmbFormForAdd() {
        resetSmbForm()
        openRoute(CabinetRoute.SMB_FORM)
    }

    fun editSmbServer(server: SmbServerConfig) {
        smbEditingId = server.id
        smbForm = SmbForm(
            host = server.host,
            portText = server.port.toString(),
            share = server.share,
            username = server.username,
            password = "",
            domain = server.domain,
            remark = server.remark,
        )
        smbIssues = emptyList()
        smbValidateOnChange = false
        smbAdvice = null
        smbSuccessShares = null
        openRoute(CabinetRoute.SMB_FORM)
    }

    private fun resetSmbForm() {
        // 重置 / 重新添加时取消旧测试协程，避免旧结果写入新表单（评审 #10）。
        cancelSmbTestJob()
        smbEditingId = null
        smbForm = SmbForm(portText = SmbFormValidator.DEFAULT_PORT.toString())
        smbIssues = emptyList()
        smbValidateOnChange = false
        smbAdvice = null
        smbSuccessShares = null
        smbShareChoice = null
        smbBusy = false
        smbStage = null
    }

    fun requestDeleteSmbServer(server: SmbServerConfig) {
        dialog = CabinetDialog.SmbDelete(server)
    }

    fun confirmDeleteSmbServer(server: SmbServerConfig) {
        smbSavedServers = smbSavedServers.filterNot { it.id == server.id }
        val sourceId = "smb:${server.id}"
        sources = sources.filterNot { it.config.id == sourceId }
        if (activeSourceId == sourceId) activeSourceId = null
        dialog = null
    }

    /** 点按已保存服务器即后台直连（UI 切片进入其夹具目录）。 */
    fun connectSavedServer(server: SmbServerConfig) {
        selectSource("smb:${server.id}")
    }

    // ------------------------------------------------------------------
    // W2 预览会话（F4）
    // ------------------------------------------------------------------
    var preview by mutableStateOf<PreviewSession?>(null)
        private set
    var previewWindowOpen by mutableStateOf(false)
        private set
    /** 外部 Intent（GazeDrop / 分享面板）请求打开 W2 的计数；W1 根组合观察后调 navigator。 */
    var openWindowTick by mutableIntStateOf(0)
        private set
    var imageZoom by mutableFloatStateOf(1f)
    var imageRotationDegrees by mutableIntStateOf(0)
        private set
    /** 图片内容层平移（像素）；只作用于图片层，文件名 / 信息行不随手势变换（评审 PreviewWindow）。 */
    var imagePanX by mutableFloatStateOf(0f)
        private set
    var imagePanY by mutableFloatStateOf(0f)
        private set
    var pdfPage by mutableIntStateOf(1)
        private set
    // 初始 1 页：真实页数由 PdfStage 的 PdfPageLoader.pageCount 经 applyPdfPageCount 回填
    // （SPEC §5.4）；不再按文件名是否含「30」硬编码 12/30。
    var pdfPageCount by mutableIntStateOf(1)
        private set
    var pdfZoom by mutableFloatStateOf(1f)
        private set
    var previewError by mutableStateOf<String?>(null)
        private set
    var previewInfoOpen by mutableStateOf(false)
    var zipResult by mutableStateOf<ZipTreeBuildResult?>(null)
        private set
    var zipExpanded by mutableStateOf<Set<String>>(emptySet())
        private set

    /** 生产 Main 根注册：系统返回时经 SpatialNavigator 关闭固定 id W2。 */
    var previewWindowCloser: (() -> Unit)? = null

    fun previewableSiblings(): List<FileEntry> =
        entries.filter { TypeRouter.isBuiltInPreview(it.name, it.mimeHint) }

    fun openPreview(entry: FileEntry, siblings: List<FileEntry> = previewableSiblings()) {
        val kind = TypeRouter.route(entry.name, entry.mimeHint)
        val list = siblings.ifEmpty { listOf(entry) }
        val index = list.indexOfFirst { it.id == entry.id }.coerceAtLeast(0)
        preview = PreviewSession(entry, kind, list, index)
        previewWindowOpen = true
        imageZoom = 1f
        imageRotationDegrees = 0
        imagePanX = 0f
        imagePanY = 0f
        pdfZoom = 1f
        pdfPage = 1
        pdfPageCount = 1
        previewError = null
        previewInfoOpen = false
        val builtZip = if (kind == PreviewKind.ZIP) {
            ZipTreeBuilder.build(CabinetFixtures.zipEntriesFor(entry.name))
        } else null
        zipResult = builtZip
        // 打开压缩包默认展开前两层目录，让中文层级与条目直接可见（用户可折叠）。
        zipExpanded = builtZip?.let { defaultExpandedZipPaths(it.root) }.orEmpty()
    }

    /** 收集 ZIP 树前两层目录节点的路径（合成根不计数）。 */
    private fun defaultExpandedZipPaths(root: ZipTreeNode): Set<String> {
        val paths = mutableSetOf<String>()
        fun walk(node: ZipTreeNode, depth: Int) {
            if (node.name.isEmpty()) {
                node.children.forEach { walk(it, 0) }
            } else if (node.isDirectory && depth <= 1) {
                paths += node.path
                node.children.forEach { walk(it, depth + 1) }
            }
        }
        walk(root, 0)
        return paths
    }

    /** W2 关闭按钮 / 容器销毁：清预览资源与焦点状态，控制器与传输保留。 */
    fun closePreview() {
        preview = null
        previewWindowOpen = false
        previewError = null
        previewInfoOpen = false
        zipResult = null
        zipExpanded = emptySet()
        imageZoom = 1f
        imageRotationDegrees = 0
        imagePanX = 0f
        imagePanY = 0f
        pdfPage = 1
        pdfZoom = 1f
    }

    /** WindowContainer onDispose 同步窗口标志（不重复清内容）。 */
    fun markPreviewWindowClosed() {
        previewWindowOpen = false
    }

    fun previewStep(delta: Int) {
        val session = preview ?: return
        if (session.siblings.size <= 1) return
        val next = (session.index + delta).let {
            if (it < 0) session.siblings.size - 1 else if (it >= session.siblings.size) 0 else it
        }
        val entry = session.siblings[next]
        openPreview(entry, session.siblings)
    }

    fun zoomImageBy(factor: Float) {
        imageZoom = (imageZoom * factor).coerceIn(0.5f, 4f)
    }

    /** 手势拖拽累加平移（像素，仅图片内容层使用）。 */
    fun panImageBy(dxPx: Float, dyPx: Float) {
        imagePanX += dxPx
        imagePanY += dyPx
    }

    /** 工具栏「复位」：缩放 / 旋转 / 平移全部归零（评审 minor：平移此前不复位）。 */
    fun resetImageView() {
        imageZoom = 1f
        imageRotationDegrees = 0
        imagePanX = 0f
        imagePanY = 0f
    }

    fun rotateImage() {
        imageRotationDegrees = (imageRotationDegrees + 90) % 360
    }

    fun pdfPrevPage() {
        if (pdfPage > 1) pdfPage--
    }

    fun pdfNextPage() {
        if (pdfPage < pdfPageCount) pdfPage++
    }

    /**
     * PDF 渲染器回填真实页数（SPEC §5.4）：打开预览时页数先为 1，
     * PdfStage 调 PdfPageLoader.pageCount 成功后回本方法；回填后把当前页
     * 钳到合法区间（例如用户已翻到第 2 页而真实文档只有 1 页）。
     */
    fun applyPdfPageCount(count: Int) {
        pdfPageCount = count.coerceAtLeast(1)
        pdfPage = PdfPageLogic.clampPage(pdfPage, pdfPageCount)
    }

    fun zoomPdfBy(factor: Float) {
        pdfZoom = (pdfZoom * factor).coerceIn(1f, 2.5f)
    }

    fun resetPdfZoom() {
        pdfZoom = 1f
    }

    fun toggleZipNode(path: String) {
        zipExpanded = if (path in zipExpanded) zipExpanded - path else zipExpanded + path
    }

    /**
     * ZIP 文件节点整行 / 「预览」动作（评审 PreviewWindow #8）：把条目合成 [FileEntry]
     * 走统一类型路由在 W2 内打开（图片 / PDF / 文本内置舞台）。真实 ZIP 字节读取与
     * 「提取到 cache/zip 后预览」由 Commons Compress 数据切片接入；当前树来自确定性夹具。
     */
    fun previewZipEntry(node: ZipTreeNode) {
        val info = node.entry ?: return
        val entry = FileEntry(
            id = "zip-entry::${node.path}",
            name = node.name,
            path = node.path,
            kind = EntryKind.FILE,
            sizeBytes = info.sizeBytes,
            mimeHint = null,
            sourceKind = SourceKind.LOCAL_TREE,
        )
        openPreview(entry, siblings = listOf(entry))
    }

    /** ZIP 文件节点「提取」动作：单条目提取并给出反馈（真实解压在数据切片执行）。 */
    fun extractZipEntry(node: ZipTreeNode) {
        if (node.entry == null) return
        showToast(FilesI18n.format(copy.zipEntryExtractedPattern, node.name))
    }

    /**
     * 外部 VIEW / SEND Intent 解析出的 content URI（GazeDrop / 系统分享「用空间文件柜打开」，
     * SPEC F5 路径 B / 评审 Manifest #15）：登记为一次性预览会话并请求打开 W2。
     * URI 的临时读授权由系统 Intent 授予；冷 / 热启动都经本入口。
     */
    fun openIncomingUri(uriString: String, displayName: String?, sizeBytes: Long, mime: String?) {
        val fallbackName = uriString.substringAfterLast('/').substringAfterLast(':').takeLast(48)
        val name = displayName?.takeIf { it.isNotBlank() } ?: fallbackName.ifBlank { "shared-file" }
        val entry = FileEntry(
            id = uriString,
            name = name,
            path = name,
            kind = EntryKind.FILE,
            sizeBytes = sizeBytes.coerceAtLeast(0L),
            mimeHint = mime,
            sourceKind = SourceKind.GAZEDROP,
        )
        openPreview(entry, siblings = listOf(entry))
        openWindowTick += 1
    }

    /** ZIP「全部解压到…」SAF 目标选择返回（真实解压在 Day7 数据切片执行）。 */
    fun onZipTargetPicked(treeUri: String?) {
        if (!treeUri.isNullOrBlank()) showToast(copy.zipTargetChosen)
    }

    /** 损坏 PDF 错误态（截图/后续 PdfRenderer 失败时设置）。 */
    fun showPreviewError(message: String? = null) {
        previewError = message ?: CoreI18n.forLocale(locale).let { it.zipEncryptedUnsupported }
    }

    // ------------------------------------------------------------------
    // 传输队列（W2 下半部；复用 core TransferQueue 状态机）
    // ------------------------------------------------------------------
    private val transferQueue = TransferQueue()
    var transfers by mutableStateOf<List<TransferTask>>(emptyList())
        private set

    /**
     * 每个复制 / 移动任务当前在途的执行 Job（key = [TransferTask.id]）。
     * [cancelTransfer] 在队列置 CANCELLED 后 cancel 对应 Job，配合进度回调的
     * ensureActive 协作中断 64KB 复制循环；Job 结束时按身份移除。internal 供
     * TransferCancellationTest 断言协程终止。
     */
    internal val transferJobs: MutableMap<String, Job> = ConcurrentHashMap()

    /** 任务 id → 复制 / 移动操作快照；仅 confirmCopyMove 产生的真实任务有 op。 */
    private val copyOps = mutableMapOf<String, CopyMoveOp>()

    fun seedTransfers() {
        CabinetFixtures.transferTasks().forEach { transferQueue.enqueue(it) }
        refreshTransfers()
    }

    private fun refreshTransfers() {
        transfers = transferQueue.snapshot()
    }

    fun cancelTransfer(id: String) {
        // 先落队列状态（RUNNING/QUEUED → CANCELLED，状态机校验），再中断执行协程：
        // 复制协程在进度探针 / 取消守卫处看到 CANCELLED 后不会删源或覆盖终态。
        transferQueue.cancel(id, clock.nowMillis())
        refreshTransfers()
        transferJobs[id]?.cancel()
        showToast(copy.statusTransferCancelled)
    }

    fun retryTransfer(id: String) {
        val reset = transferQueue.retry(id, clock.nowMillis())
        refreshTransfers()
        showToast(copy.statusTransferRetried)
        // 真实复制 / 移动任务：队列已把 FAILED/CANCELLED 重置为 QUEUED、进度清零，
        // 用同一 CopyMoveOp 重新执行整文件复制（TransferQueue.beginTask 允许
        // QUEUED → RUNNING）。无 op 的种子演示任务保持仅重置，由 advanceDemoTransfers 推进。
        val op = copyOps[id]
        if (op != null && reset?.state == TransferState.QUEUED) {
            val targetName = resolveTargetName(op.entry, op.policy)
            executeCopyMove(
                task = transferQueue.get(id) ?: reset,
                entry = op.entry,
                move = op.move,
                targetSourceId = op.targetSourceId,
                targetPath = op.targetPath,
                targetName = targetName,
                policy = op.policy,
            )
        }
    }

    /**
     * UI 切片演示节拍：推进 RUNNING 任务并领取排队任务（生产由真实 IO 进度回调驱动）。
     * 由 W2 的 LaunchedEffect 定时调用；截图测试不启动节拍。[nowMs] 缺省走注入时钟，
     * 浸泡测试传假时钟值以保持确定性。
     */
    fun advanceDemoTransfers(nowMs: Long? = null) {
        val now = nowMs ?: clock.nowMillis()
        transferQueue.claimAvailable(now)
        transferQueue.snapshot().filter { it.state == TransferState.RUNNING }.forEach { task ->
            val chunk = when (task.id) {
                "tr-dl-pdf" -> 1_600_000L
                "tr-up-png" -> 700_000L
                else -> 6_000_000L
            }
            val done = (task.bytesDone + chunk).coerceAtMost(task.bytesTotal.coerceAtLeast(1L))
            transferQueue.recordProgress(task.id, done, now)
            if (done >= task.bytesTotal) transferQueue.complete(task.id, now)
        }
        refreshTransfers()
    }

    // ------------------------------------------------------------------
    // Android 13+ / 手柄 B-Y / Esc 统一返回（LaunchActivity 回调调用）
    // ------------------------------------------------------------------
    /**
     * @return true 表示已在应用内处理；false 表示处于根页，Activity 应 finish。
     * 优先级：模态对话框 → 上下文菜单 → W2 第二窗 → W1 子路由 → 目录返回栈 → 退出。
     */
    fun handleSpatialBack(): Boolean {
        dialog?.let {
            dialog = null
            return true
        }
        contextMenuEntry?.let {
            contextMenuEntry = null
            return true
        }
        // W2 信息卡是盖在预览窗上的二级浮层：返回先关信息卡，再按一次才关 W2
        // （interaction Q20 / glass 问题 17），避免一次返回把两层一起关掉。
        if (previewInfoOpen) {
            previewInfoOpen = false
            return true
        }
        if (previewWindowOpen) {
            val closer = previewWindowCloser
            if (closer != null) closer.invoke() else closePreview()
            return true
        }
        if (routeStack.size > 1) {
            popRoute()
            return true
        }
        if (activeSourceId != null && browseBack()) return true
        return false
    }

    companion object {
        /** W2 固定窗口 id（SPEC §4.1-2：禁止每次点击 new 容器）。 */
        const val PREVIEW_WINDOW_ID: String = "spatialfiles_preview"

        val shared: FileCabinetController = FileCabinetController()
    }
}

/**
 * UI 动作端口：把 Spatial SDK 相关能力（触觉 / 音效 / 窗口导航 / 外部 Intent）
 * 与纯 Compose 屏幕解耦。生产实现由 Main 根组合提供（按设置开关门控）；
 * JVM 截图测试传 [NoopFilesActions]，与模板/WordSpace 的管线约定一致。
 *
 * 所有反馈方法只允许在刻意捏合 / 点击提交的回调中调用，hover 路径不得调用。
 */
interface FilesActions {
    /** 主提交：打开文件、确认对话框、测试连接、保存等（18ms/180Hz + 确认音）。 */
    fun commit()

    /** 普通选择：切换来源 / 路由 / 开关 / 标签（14ms/220Hz + 选择音）。 */
    fun select()

    /** 破坏性确认：删除永久确认（28ms/120Hz 更强短脉冲）。 */
    fun destructive()

    /** 关闭 / 取消 / 返回。 */
    fun close()

    /** 幂等打开固定 id W2。 */
    fun openPreviewWindow()

    /** 关闭 W2 并释放预览资源。 */
    fun closePreviewWindow()

    /**
     * 视频 / 音频 / 其他类型交外部应用（数据切片接 FileProvider + ACTION_VIEW）。
     * @return true 表示已成功发起系统选择器 / Intent；false 表示无法解析可授予读权限
     *  的 URI 或启动失败（调用方据此提示「没有可用的应用」，不得再显示假成功 toast）。
     */
    fun openExternal(entry: FileEntry): Boolean

    /** NetSight 诊断跳转（未安装时 UI 给自查清单）。 */
    fun diagnoseNetSight()
}

/** JVM 截图 / 测试用空实现。 */
object NoopFilesActions : FilesActions {
    override fun commit() = Unit
    override fun select() = Unit
    override fun destructive() = Unit
    override fun close() = Unit
    override fun openPreviewWindow() = Unit
    override fun closePreviewWindow() = Unit
    override fun openExternal(entry: FileEntry): Boolean = true
    override fun diagnoseNetSight() = Unit
}
