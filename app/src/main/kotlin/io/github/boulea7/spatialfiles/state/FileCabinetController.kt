package io.github.boulea7.spatialfiles.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.boulea7.spatialfiles.core.browse.BrowseRules
import io.github.boulea7.spatialfiles.core.browse.FileQuery
import io.github.boulea7.spatialfiles.core.i18n.CoreI18n
import io.github.boulea7.spatialfiles.core.model.AppLocale
import io.github.boulea7.spatialfiles.core.model.AppSettings
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.model.FileSort
import io.github.boulea7.spatialfiles.core.model.FontScale
import io.github.boulea7.spatialfiles.core.model.SourceAvailability
import io.github.boulea7.spatialfiles.core.model.SourceRuntime
import io.github.boulea7.spatialfiles.core.model.SmbServerConfig
import io.github.boulea7.spatialfiles.core.model.TransferDirection
import io.github.boulea7.spatialfiles.core.model.TransferState
import io.github.boulea7.spatialfiles.core.model.TransferTask
import io.github.boulea7.spatialfiles.core.path.FileNameValidation
import io.github.boulea7.spatialfiles.core.path.PathUtils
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
class FileCabinetController {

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
            routeStack = routeStack.dropLast(1)
            return true
        }
        return false
    }

    fun backToBrowse() {
        routeStack = listOf(CabinetRoute.BROWSE)
    }

    // ------------------------------------------------------------------
    // 源导航
    // ------------------------------------------------------------------
    var sources by mutableStateOf(CabinetFixtures.sources())
        private set

    /** null = 首启授权引导（F1），尚未选择任何来源。 */
    var activeSourceId by mutableStateOf<String?>(null)
        private set

    val activeSource: SourceRuntime? get() = sources.firstOrNull { it.config.id == activeSourceId }

    private val fileSystem = FixtureFileSystem()

    fun isSourceSelectable(runtime: SourceRuntime): Boolean =
        runtime.availability != SourceAvailability.UNPLUGGED

    /** 选择来源并把浏览会话重置到根；同时记忆 lastSourceId / onboarding。 */
    fun selectSource(sourceId: String) {
        val runtime = sources.firstOrNull { it.config.id == sourceId } ?: return
        if (!isSourceSelectable(runtime)) return
        activeSourceId = sourceId
        crumbs = listOf(CrumbState(id = "root", name = runtime.config.title, path = ""))
        currentPath = ""
        searchQuery = ""
        browseError = null
        contextMenuEntry = null
        loadCurrent()
        mutateSettings { it.copy(lastSourceId = sourceId, onboardingCompleted = true) }
    }

    /** Application 载入设置后恢复上次来源（夹具来源仍在）。 */
    fun restoreLastSource() {
        val last = settings.lastSourceId ?: return
        if (sources.any { it.config.id == last && isSourceSelectable(it) }) selectSource(last)
    }

    /** SAF 选择器返回（UI 切片：更新本地源配置并进入；真实列表由 SafSource 接入）。 */
    fun onSafTreeResult(treeUri: String?) {
        if (treeUri.isNullOrBlank()) {
            showToast(copy.statusSafCancelled)
            return
        }
        val local = sources.firstOrNull { it.config is io.github.boulea7.spatialfiles.core.model.SourceConfig.LocalTree }
        val updated = if (local != null) {
            local.copy(
                config = io.github.boulea7.spatialfiles.core.model.SourceConfig.LocalTree(
                    treeUri = treeUri,
                    title = "下载",
                ),
                availability = SourceAvailability.READY,
            )
        } else {
            SourceRuntime(
                config = io.github.boulea7.spatialfiles.core.model.SourceConfig.LocalTree(treeUri, "下载"),
                availability = SourceAvailability.READY,
            )
        }
        sources = sources.filterNot { it.config.id == updated.config.id } + updated
        activeSourceId = updated.config.id
        crumbs = listOf(CrumbState("root", updated.config.title, ""))
        currentPath = ""
        searchQuery = ""
        browseError = null
        loadCurrent()
        mutateSettings { it.copy(lastSourceId = updated.config.id, onboardingCompleted = true) }
        showToast(copy.statusSafGranted)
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

    fun loadCurrent() {
        val sourceId = activeSourceId ?: return
        entries = fileSystem.children(sourceId, currentPath)
        browseError = null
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

    /** 某来源根目录下的文件夹路径（复制/移动目标选择器；真实层改走 FileSource）。 */
    fun rootFolderPaths(sourceId: String): List<String> =
        fileSystem.children(sourceId, "").filter { it.isDirectory }.map { it.path }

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

    /** 重命名提交：返回领域校验结果；Valid 时已更新夹具树并刷新列表。 */
    fun submitRename(entry: FileEntry, rawName: String): FileNameValidation {
        val validation = PathUtils.validateFileName(rawName)
        if (validation !is FileNameValidation.Valid) return validation
        val sourceId = activeSourceId ?: return validation
        val newName = rawName.trim()
        fileSystem.rename(sourceId, entry, newName)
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
        fileSystem.createFolder(sourceId, parentPath, rawName.trim())
        loadCurrent()
        dialog = null
        showToast(copy.statusFolderCreated)
        return FileNameValidation.Valid
    }

    /** 删除确认提交（UI 层在调用前播放破坏性触觉）。 */
    fun confirmDelete(entry: FileEntry) {
        val sourceId = activeSourceId ?: return
        fileSystem.delete(sourceId, entry)
        loadCurrent()
        dialog = null
        showToast(copy.statusDeleted)
    }

    /** 复制 / 移动确认：建传输任务进 W2 列表（真实字节流由数据切片执行）。 */
    fun confirmCopyMove(
        entry: FileEntry,
        move: Boolean,
        targetSourceId: String,
        targetPath: String,
        policy: NamePolicy,
    ): TransferTask {
        val targetName = when (policy) {
            NamePolicy.RENAME -> PathUtils.fileNameWithoutExtension(entry.name) + "-copy" +
                PathUtils.extensionOf(entry.name).takeIf { it.isNotEmpty() }?.let { ".$it" }.orEmpty()
            else -> entry.name
        }
        val targetRef = if (targetPath.isEmpty()) "$targetSourceId/$targetName"
        else "$targetSourceId/$targetPath/$targetName"
        val task = TransferTask(
            id = "tr-cm-${System.currentTimeMillis()}-${entry.id.hashCode()}",
            direction = TransferDirection.COPY,
            sourceRef = entry.path,
            targetRef = targetRef,
            bytesTotal = entry.sizeBytes.coerceAtLeast(1L),
            bytesDone = 0L,
            state = TransferState.QUEUED,
            sourceName = entry.name,
            createdAtEpochMs = System.currentTimeMillis(),
            deleteSourceAfterComplete = move,
        )
        transferQueue.enqueue(task)
        refreshTransfers()
        dialog = null
        showToast(if (move) copy.statusMoveQueued else copy.statusCopyQueued)
        return task
    }

    enum class NamePolicy { RENAME, OVERWRITE, SKIP }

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
        smbTestJob = controllerScope.launch {
            val endpoint = "${smbForm.host.trim()}:${SmbFormValidator.effectivePort(smbForm)}"
            smbStage = SmbConnectStage.TCP_CONNECT
            delay(420)
            smbStage = SmbConnectStage.NEGOTIATE
            delay(420)
            smbStage = SmbConnectStage.AUTHENTICATE
            delay(420)
            smbStage = SmbConnectStage.LIST_SHARES
            delay(420)
            val error = simulateSmbOutcome(smbForm)
            if (error != null) {
                smbAdvice = SmbErrorAdvisor.advise(error, locale)
                smbSuccessShares = null
            } else {
                val shares = listOf(
                    smbForm.share.trim().ifBlank { "share" },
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

    fun cancelSmbTest() {
        smbTestJob?.cancel()
        smbTestJob = null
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
        val now = System.currentTimeMillis()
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
    var imageZoom by mutableFloatStateOf(1f)
    var imageRotationDegrees by mutableIntStateOf(0)
        private set
    var pdfPage by mutableIntStateOf(1)
        private set
    var pdfPageCount by mutableIntStateOf(12)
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
        pdfZoom = 1f
        pdfPage = 1
        pdfPageCount = if (entry.name.contains("30")) 30 else 12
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

    fun resetImageView() {
        imageZoom = 1f
        imageRotationDegrees = 0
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

    fun zoomPdfBy(factor: Float) {
        pdfZoom = (pdfZoom * factor).coerceIn(1f, 2.5f)
    }

    fun resetPdfZoom() {
        pdfZoom = 1f
    }

    fun toggleZipNode(path: String) {
        zipExpanded = if (path in zipExpanded) zipExpanded - path else zipExpanded + path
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

    fun seedTransfers() {
        CabinetFixtures.transferTasks().forEach { transferQueue.enqueue(it) }
        refreshTransfers()
    }

    private fun refreshTransfers() {
        transfers = transferQueue.snapshot()
    }

    fun cancelTransfer(id: String) {
        transferQueue.cancel(id, System.currentTimeMillis())
        refreshTransfers()
        showToast(copy.statusTransferCancelled)
    }

    fun retryTransfer(id: String) {
        transferQueue.retry(id, System.currentTimeMillis())
        refreshTransfers()
        showToast(copy.statusTransferRetried)
    }

    /**
     * UI 切片演示节拍：推进 RUNNING 任务并领取排队任务（生产由真实 IO 进度回调驱动）。
     * 由 W2 的 LaunchedEffect 定时调用；截图测试不启动节拍。
     */
    fun advanceDemoTransfers(nowMs: Long = System.currentTimeMillis()) {
        transferQueue.claimAvailable(nowMs)
        transferQueue.snapshot().filter { it.state == TransferState.RUNNING }.forEach { task ->
            val chunk = when (task.id) {
                "tr-dl-pdf" -> 1_600_000L
                "tr-up-png" -> 700_000L
                else -> 6_000_000L
            }
            val done = (task.bytesDone + chunk).coerceAtMost(task.bytesTotal.coerceAtLeast(1L))
            transferQueue.recordProgress(task.id, done, nowMs)
            if (done >= task.bytesTotal) transferQueue.complete(task.id, nowMs)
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

    /** 视频 / 音频 / 其他类型交外部应用（数据切片接 FileProvider + ACTION_VIEW）。 */
    fun openExternal(entry: FileEntry)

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
    override fun openExternal(entry: FileEntry) = Unit
    override fun diagnoseNetSight() = Unit
}
