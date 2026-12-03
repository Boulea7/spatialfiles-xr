package io.github.boulea7.spatialfiles.state

import io.github.boulea7.spatialfiles.core.model.EntryKind
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.model.SourceConfig
import io.github.boulea7.spatialfiles.core.model.SourceAvailability
import io.github.boulea7.spatialfiles.core.model.SourceKind
import io.github.boulea7.spatialfiles.core.model.SourceRuntime
import io.github.boulea7.spatialfiles.core.model.SmbServerConfig
import io.github.boulea7.spatialfiles.core.model.TransferDirection
import io.github.boulea7.spatialfiles.core.model.TransferErrorCode
import io.github.boulea7.spatialfiles.core.model.TransferState
import io.github.boulea7.spatialfiles.core.model.TransferTask
import io.github.boulea7.spatialfiles.core.path.PathUtils
import io.github.boulea7.spatialfiles.core.zip.ZipEntryInfo

/**
 * UI 切片的确定性演示目录（Day3 空间界面切片）。
 *
 * 真实 SAF / USB / SMB `FileSource` 适配器在后续切片接入后，[FileCabinetController]
 * 的浏览/CRUD/传输动作会改走 `FileSource` 接口（SPEC §7 依赖方向）；在此之前，
 * 界面、截图矩阵与交互状态机由本夹具目录驱动，保证 JVM 截图与离线演示有真实的
 * 中文文件名、类型分布与传输状态。所有名称均为原创演示文件，主机使用 `nas.demo`
 * 占位，不含任何真实姓名、联系方式、序列号或内网地址（SPEC §10）。
 */
object CabinetFixtures {

    /** 固定「当前时间」基准：2026-12-04 09:00 UTC（毫秒），保证截图/测试确定。 */
    const val FIXED_NOW_MS: Long = 1_796_341_200_000L

    private fun t(hoursAgo: Long): Long = FIXED_NOW_MS - hoursAgo * 3_600_000L

    fun localTreeUri(): String =
        "content://com.android.externalstorage.documents/tree/primary%3ADownload"

    fun localSourceId(): String = SourceConfig.LocalTree(localTreeUri()).id

    fun gazedropSourceId(): String = SourceConfig.GazeDrop.id

    fun usbSourceId(): String = SourceConfig.UsbVolume("demo-usb-01").id

    fun smbSourceId(): String = SourceConfig.Smb(demoServer()).id

    fun demoServer(): SmbServerConfig = SmbServerConfig(
        id = "demo-nas",
        remark = "家里的 NAS",
        host = "nas.demo",
        port = 445,
        share = "公共",
        username = "demo",
        domain = "",
        encryptedPassword = null,
        createdAtEpochMs = t(24 * 20),
        lastConnectedAtEpochMs = t(2),
    )

    fun smbServers(): List<SmbServerConfig> = listOf(demoServer())

    fun sources(): List<SourceRuntime> {
        val localId = localSourceId()
        val gazeId = gazedropSourceId()
        val usbId = usbSourceId()
        val fs = FixtureFileSystem()
        return listOf(
            SourceRuntime(
                // 标题用提供方文档名（Download）；UI 映射器对规范 Download 树按 locale 显示「下载 / Downloads」。
                config = SourceConfig.LocalTree(localTreeUri(), title = "Download"),
                availability = SourceAvailability.READY,
                fileCount = fs.allEntries(localId).count { !it.isDirectory },
                totalBytes = fs.allEntries(localId).filter { !it.isDirectory }.sumOf { it.sizeBytes },
                detail = "Download",
            ),
            SourceRuntime(
                config = SourceConfig.GazeDrop,
                availability = SourceAvailability.READY,
                fileCount = fs.allEntries(gazeId).size,
                detail = SourceConfig.GazeDrop.PRESET_PATH,
            ),
            SourceRuntime(
                config = SourceConfig.UsbVolume(volumeId = "demo-usb-01", title = "U 盘 / 外接存储", plugged = true),
                availability = SourceAvailability.READY,
                fileCount = fs.allEntries(usbId).count { !it.isDirectory },
                detail = "FAT32",
            ),
            // SMB 演示源已按 docs/SPEC.md §4.2 回退闸门移出 v1.0 默认导航；
            // SMB 表单 / 核心 / 存储代码保留为 v1.1 预研，保存服务器时仍会动态加入 smb:<id> 源。
        )
    }

    /** 各来源的完整条目树（控制器的可变文件系统以此为种子）。 */
    fun seedEntries(): Map<String, List<FileEntry>> = FixtureFileSystem().seedMap()

    // ------------------------------------------------------------------
    // 条目构造助手
    // ------------------------------------------------------------------

    internal fun file(
        sourceId: String,
        parent: String,
        name: String,
        size: Long,
        hoursAgo: Long,
        mime: String? = null,
        kind: SourceKind,
        receivedHoursAgo: Long? = null,
        canWrite: Boolean = true,
        widthPx: Int = 0,
        heightPx: Int = 0,
    ): FileEntry {
        val path = if (parent.isEmpty()) name else "$parent/$name"
        return FileEntry(
            id = "$sourceId::$path",
            name = name,
            path = path,
            kind = EntryKind.FILE,
            sizeBytes = size,
            modifiedEpochMs = t(hoursAgo),
            mimeHint = mime,
            sourceKind = kind,
            canRead = true,
            canWrite = canWrite,
            receivedAtEpochMs = receivedHoursAgo?.let { t(it) },
            widthPx = widthPx,
            heightPx = heightPx,
        )
    }

    internal fun dir(
        sourceId: String,
        parent: String,
        name: String,
        hoursAgo: Long,
        kind: SourceKind,
    ): FileEntry {
        val path = if (parent.isEmpty()) name else "$parent/$name"
        return FileEntry(
            id = "$sourceId::$path",
            name = name,
            path = path,
            kind = EntryKind.DIRECTORY,
            sizeBytes = 0L,
            modifiedEpochMs = t(hoursAgo),
            mimeHint = null,
            sourceKind = kind,
            canRead = true,
            canWrite = true,
        )
    }

    /** 演示 ZIP（`演示素材.zip`）的中文条目，供 ZipTreeBuilder 构建真实树。 */
    fun zipEntriesFor(zipName: String): List<ZipEntryInfo> = when (zipName) {
        "资料打包.zip" -> listOf(
            ZipEntryInfo("归档资料/", isDirectory = true),
            ZipEntryInfo("归档资料/2025-年报.pdf", sizeBytes = 3_200_000),
            ZipEntryInfo("归档资料/合同扫描件/", isDirectory = true),
            ZipEntryInfo("归档资料/合同扫描件/首页.jpg", sizeBytes = 1_800_000),
            ZipEntryInfo("归档资料/清单.txt", sizeBytes = 2_400),
        )
        else -> listOf(
            ZipEntryInfo("演示素材/", isDirectory = true),
            ZipEntryInfo("演示素材/图片/", isDirectory = true),
            ZipEntryInfo("演示素材/图片/架构图.png", sizeBytes = 3_100_000),
            ZipEntryInfo("演示素材/图片/流程图.png", sizeBytes = 2_800_000),
            ZipEntryInfo("演示素材/文档/", isDirectory = true),
            ZipEntryInfo("演示素材/文档/开题报告.pdf", sizeBytes = 2_400_000),
            ZipEntryInfo("演示素材/文档/会议纪要.txt", sizeBytes = 18_420),
            ZipEntryInfo("演示素材/视频/", isDirectory = true),
            ZipEntryInfo("演示素材/视频/演示片段.mp4", sizeBytes = 24_000_000),
            ZipEntryInfo("演示素材/说明.txt", sizeBytes = 1_200),
            ZipEntryInfo("中文文件名-测试/", isDirectory = true),
            ZipEntryInfo("中文文件名-测试/名单.csv", sizeBytes = 86_000),
        )
    }

    /** 文本预览的演示内容（按文件名给一段原创中文样例；来源标签由 UI 按 locale 映射后传入）。 */
    fun sampleText(entry: FileEntry, sourceLabel: String): String {
        val title = entry.name
        return buildString {
            appendLine("SpatialFiles 文本预览 · $title")
            appendLine("=".repeat(28))
            appendLine()
            appendLine("这是 UI 切片内置的演示文本，用于验证 W2 文本预览的排版、")
            appendLine("中文断行与滚动。后续数据切片会通过 FileSource.openRead()")
            appendLine("读取 SAF / SMB / ZIP 内的真实内容。")
            appendLine()
            appendLine("要点：")
            appendLine("1. 默认简体中文，可在设置中即时切换 English；")
            appendLine("2. 白色液态玻璃令牌统一取自 tokens/SpatialTokens.kt；")
            appendLine("3. 所有提交动作才有触觉与音效，hover 零反馈；")
            appendLine("4. 可点区域不小于 60dp，破坏性操作间隔不小于 24dp。")
            appendLine()
            appendLine("修改时间：${entry.modifiedEpochMs}")
            appendLine("来源：$sourceLabel")
        }
    }

    /** W2 传输列表演示任务（五态齐全）。 */
    fun transferTasks(): List<TransferTask> {
        val now = FIXED_NOW_MS
        return listOf(
            TransferTask(
                id = "tr-dl-pdf",
                direction = TransferDirection.DOWNLOAD,
                sourceRef = "smb:demo-nas/公共/共享文档.pdf",
                targetRef = "files/spatialfiles/transfers/共享文档.pdf",
                bytesTotal = 8_452_000L,
                bytesDone = 5_210_000L,
                speedBps = 4_200_000L,
                state = TransferState.RUNNING,
                serialGroup = "smb:demo-nas",
                sourceName = "共享文档.pdf",
                createdAtEpochMs = now - 12_000,
                updatedAtEpochMs = now - 400,
                startedAtEpochMs = now - 11_000,
            ),
            TransferTask(
                id = "tr-dl-zip",
                direction = TransferDirection.DOWNLOAD,
                sourceRef = "smb:demo-nas/share/软件/工具包.zip",
                targetRef = "files/spatialfiles/transfers/工具包.zip",
                bytesTotal = 128_000_000L,
                bytesDone = 128_000_000L,
                speedBps = 0L,
                state = TransferState.COMPLETED,
                serialGroup = "smb:demo-nas",
                sourceName = "工具包.zip",
                createdAtEpochMs = now - 180_000,
                updatedAtEpochMs = now - 20_000,
                startedAtEpochMs = now - 170_000,
                finishedAtEpochMs = now - 20_000,
            ),
            TransferTask(
                id = "tr-up-png",
                direction = TransferDirection.UPLOAD,
                sourceRef = "local:download/项目截图/架构图.png",
                targetRef = "smb:demo-nas/公共/架构图.png",
                bytesTotal = 3_100_000L,
                bytesDone = 980_000L,
                speedBps = 1_650_000L,
                state = TransferState.RUNNING,
                serialGroup = "smb:demo-nas",
                sourceName = "架构图.png",
                createdAtEpochMs = now - 6_000,
                updatedAtEpochMs = now - 300,
                startedAtEpochMs = now - 5_000,
            ),
            TransferTask(
                id = "tr-copy-pdf",
                direction = TransferDirection.COPY,
                sourceRef = "local:download/毕设资料/开题报告.pdf",
                targetRef = "local:download/毕设资料/数据/开题报告.pdf",
                bytesTotal = 2_400_000L,
                bytesDone = 0L,
                speedBps = 0L,
                state = TransferState.FAILED,
                errorCode = TransferErrorCode.PERMISSION_DENIED,
                sourceName = "开题报告.pdf",
                createdAtEpochMs = now - 40_000,
                updatedAtEpochMs = now - 30_000,
                startedAtEpochMs = now - 39_000,
                finishedAtEpochMs = now - 30_000,
            ),
            TransferTask(
                id = "tr-dl-mp4",
                direction = TransferDirection.DOWNLOAD,
                sourceRef = "smb:demo-nas/share/movies/演示影片.mp4",
                targetRef = "files/spatialfiles/transfers/演示影片.mp4",
                bytesTotal = 248_000_000L,
                bytesDone = 0L,
                speedBps = 0L,
                state = TransferState.QUEUED,
                serialGroup = "smb:demo-nas",
                sourceName = "演示影片.mp4",
                createdAtEpochMs = now - 2_000,
                updatedAtEpochMs = now - 2_000,
            ),
        )
    }
}

/**
 * 可变夹具文件系统：按来源持有全部条目，支持 UI 切片的新建 / 重命名 / 删除
 * 即时刷新与路径前缀改写；真实 `FileSource` 接入后本类仅用于截图与测试。
 */
class FixtureFileSystem {

    private val trees: MutableMap<String, MutableList<FileEntry>> = mutableMapOf()
    private var newFolderSeq: Int = 0

    init {
        seedMap().forEach { (sourceId, entries) -> trees[sourceId] = entries.toMutableList() }
    }

    fun seedMap(): Map<String, List<FileEntry>> {
        val local = CabinetFixtures.localSourceId()
        val gaze = CabinetFixtures.gazedropSourceId()
        val usb = CabinetFixtures.usbSourceId()
        val smb = CabinetFixtures.smbSourceId()
        return mapOf(
            local to localEntries(local),
            gaze to gazeEntries(gaze),
            usb to usbEntries(usb),
            smb to smbEntries(smb),
        )
    }

    fun allEntries(sourceId: String): List<FileEntry> = trees[sourceId].orEmpty()

    /** 当前目录（path 为源内相对路径，根为 ""）的直接子条目。 */
    fun children(sourceId: String, path: String): List<FileEntry> =
        trees[sourceId].orEmpty().filter { PathUtils.parentPath(it.path).orEmpty() == path }

    fun find(sourceId: String, entryId: String): FileEntry? =
        trees[sourceId]?.firstOrNull { it.id == entryId }

    /** 重命名：更新条目并改写其全部后代路径前缀；返回更新后的条目。 */
    fun rename(sourceId: String, entry: FileEntry, newName: String): FileEntry? {
        val list = trees[sourceId] ?: return null
        val index = list.indexOfFirst { it.id == entry.id }
        if (index < 0) return null
        val parent = PathUtils.parentPath(entry.path).orEmpty()
        val newPath = if (parent.isEmpty()) newName else "$parent/$newName"
        val oldPrefix = entry.path
        val updated = entry.copy(name = newName, path = newPath)
        list[index] = updated
        // 后代路径前缀同步（目录重命名）。
        if (entry.isDirectory) {
            list.replaceAll { e ->
                if (e.id == entry.id) updated
                else if (e.path.startsWith("$oldPrefix/")) {
                    e.copy(path = newPath + e.path.substring(oldPrefix.length))
                } else e
            }
        }
        return updated
    }

    fun createFolder(sourceId: String, parentPath: String, name: String): FileEntry {
        newFolderSeq += 1
        val path = if (parentPath.isEmpty()) name else "$parentPath/$name"
        val entry = FileEntry(
            id = "$sourceId::new-$newFolderSeq-$path",
            name = name,
            path = path,
            kind = EntryKind.DIRECTORY,
            sourceKind = sourceKindOf(sourceId),
            canRead = true,
            canWrite = true,
            modifiedEpochMs = CabinetFixtures.FIXED_NOW_MS,
        )
        trees.getOrPut(sourceId) { mutableListOf() }.add(entry)
        return entry
    }

    /** 删除条目及其全部后代；返回被删除数量。 */
    fun delete(sourceId: String, entry: FileEntry): Int {
        val list = trees[sourceId] ?: return 0
        val prefix = entry.path
        val removed = list.count { it.id == entry.id || it.path.startsWith("$prefix/") }
        list.removeAll { it.id == entry.id || it.path.startsWith("$prefix/") }
        return removed
    }

    /** 按源内相对路径查找条目（复制目标同名判断用）。 */
    fun findByPath(sourceId: String, path: String): FileEntry? =
        trees[sourceId]?.firstOrNull { it.path == path }

    /**
     * 把 [entry]（目录含全部后代）复制到 [targetSourceId] 的 [targetParentPath] 下，
     * 新根名为 [targetName]；返回新根条目。夹具层的真实字节复制语义由控制器传输协程调用。
     */
    fun copyEntry(
        sourceId: String,
        entry: FileEntry,
        targetSourceId: String,
        targetParentPath: String,
        targetName: String,
    ): FileEntry? {
        val sourceList = trees[sourceId] ?: return null
        val rootPrefix = entry.path
        val copies = sourceList
            .filter { it.id == entry.id || it.path.startsWith("$rootPrefix/") }
            .sortedBy { e -> e.path.count { it == '/' } }
        if (copies.isEmpty()) return null
        val newRootPath = if (targetParentPath.isEmpty()) targetName else "$targetParentPath/$targetName"
        val targetList = trees.getOrPut(targetSourceId) { mutableListOf() }
        var seq = 0
        var newRoot: FileEntry? = null
        copies.forEach { e ->
            val relative = if (e.id == entry.id) "" else e.path.substring(rootPrefix.length).trimStart('/')
            val newPath = if (relative.isEmpty()) newRootPath else "$newRootPath/$relative"
            seq += 1
            val copied = e.copy(
                id = "$targetSourceId::copy-$seq-${newPath.hashCode()}",
                name = if (relative.isEmpty()) targetName else e.name,
                path = newPath,
                sourceKind = sourceKindOf(targetSourceId),
                modifiedEpochMs = CabinetFixtures.FIXED_NOW_MS,
            )
            targetList.add(copied)
            if (e.id == entry.id) newRoot = copied
        }
        return newRoot
    }

    private fun sourceKindOf(sourceId: String): SourceKind = when {
        sourceId.startsWith("gazedrop") -> SourceKind.GAZEDROP
        sourceId.startsWith("usb:") -> SourceKind.USB_VOLUME
        sourceId.startsWith("smb:") -> SourceKind.SMB
        else -> SourceKind.LOCAL_TREE
    }

    // ------------------------------------------------------------------
    // 各种源的种子树
    // ------------------------------------------------------------------

    private fun localEntries(id: String): List<FileEntry> = buildList {
        val k = SourceKind.LOCAL_TREE
        add(CabinetFixtures.dir(id, "", "毕设资料", 30, k))
        add(CabinetFixtures.dir(id, "", "项目截图", 50, k))
        add(CabinetFixtures.dir(id, "", "归档", 200, k))
        add(CabinetFixtures.dir(id, "", "空文件夹", 100, k))
        add(CabinetFixtures.file(id, "", "空间文件柜-功能清单.pdf", 1_842_000, 5, "application/pdf", k))
        add(CabinetFixtures.file(id, "", "海报初稿.png", 4_210_000, 9, "image/png", k, widthPx = 2560, heightPx = 1440))
        add(CabinetFixtures.file(id, "", "会议纪要-1204.txt", 18_420, 26, "text/plain", k))
        add(CabinetFixtures.file(id, "", "演示素材.zip", 128_400_000, 30, "application/zip", k))
        add(CabinetFixtures.file(id, "", "产品演示.mp4", 248_000_000, 70, "video/mp4", k))
        add(CabinetFixtures.file(id, "", "背景音乐.mp3", 8_400_000, 120, "audio/mpeg", k))
        add(CabinetFixtures.file(id, "", "README.md", 2_100, 200, "text/markdown", k))

        add(CabinetFixtures.dir(id, "毕设资料", "数据", 28, k))
        add(CabinetFixtures.file(id, "毕设资料", "开题报告.pdf", 2_400_000, 20, "application/pdf", k))
        add(CabinetFixtures.file(id, "毕设资料", "文献综述.docx", 96_000, 40,
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document", k))
        add(CabinetFixtures.file(id, "毕设资料", "答辩PPT.pptx", 12_000_000, 60,
            "application/vnd.openxmlformats-officedocument.presentationml.presentation", k))
        add(CabinetFixtures.file(id, "毕设资料/数据", "实验记录.txt", 24_000, 10, "text/plain", k))
        add(CabinetFixtures.file(id, "毕设资料/数据", "样本数据.csv", 1_200_000, 12, "text/csv", k))
        add(CabinetFixtures.file(id, "毕设资料/数据", "统计结果.json", 86_000, 14, "application/json", k))

        add(CabinetFixtures.file(id, "项目截图", "架构图.png", 3_100_000, 8, "image/png", k, widthPx = 1920, heightPx = 1080))
        add(CabinetFixtures.file(id, "项目截图", "流程图.png", 2_800_000, 9, "image/png", k, widthPx = 1920, heightPx = 1080))
        add(CabinetFixtures.file(id, "项目截图", "界面稿-01.jpg", 1_900_000, 11, "image/jpeg", k, widthPx = 1440, heightPx = 2560))
        add(CabinetFixtures.file(id, "项目截图", "界面稿-02.jpg", 2_100_000, 11, "image/jpeg", k, widthPx = 1440, heightPx = 2560))

        add(CabinetFixtures.file(id, "归档", "资料打包.zip", 46_000_000, 190, "application/zip", k))
        add(CabinetFixtures.file(id, "归档", "说明.txt", 1_200, 190, "text/plain", k))
        add(CabinetFixtures.dir(id, "归档", "旧版备份", 300, k))
        add(CabinetFixtures.file(id, "归档/旧版备份", "旧稿.pdf", 1_100_000, 300, "application/pdf", k))
    }

    private fun gazeEntries(id: String): List<FileEntry> = buildList {
        val k = SourceKind.GAZEDROP
        add(CabinetFixtures.file(id, "", "GazeDrop-照片-001.jpg", 5_600_000, 1, "image/jpeg", k, receivedHoursAgo = 3, widthPx = 4032, heightPx = 3024))
        add(CabinetFixtures.file(id, "", "GazeDrop-文档.pdf", 1_200_000, 1, "application/pdf", k, receivedHoursAgo = 3))
        add(CabinetFixtures.file(id, "", "GazeDrop-资料.zip", 24_000_000, 2, "application/zip", k, receivedHoursAgo = 5))
        add(CabinetFixtures.file(id, "", "GazeDrop-截图.png", 2_400_000, 3, "image/png", k, receivedHoursAgo = 8, widthPx = 2560, heightPx = 1440))
        add(CabinetFixtures.file(id, "", "GazeDrop-笔记.txt", 4_000, 5, "text/plain", k, receivedHoursAgo = 20))
    }

    private fun usbEntries(id: String): List<FileEntry> = buildList {
        val k = SourceKind.USB_VOLUME
        add(CabinetFixtures.file(id, "", "FAT32-说明.txt", 800, 500, "text/plain", k))
        add(CabinetFixtures.dir(id, "", "旅行照片", 400, k))
        add(CabinetFixtures.dir(id, "", "安装包", 300, k))
        add(CabinetFixtures.file(id, "旅行照片", "IMG_0001.jpg", 4_200_000, 400, "image/jpeg", k))
        add(CabinetFixtures.file(id, "旅行照片", "IMG_0002.jpg", 4_500_000, 400, "image/jpeg", k))
        add(CabinetFixtures.file(id, "旅行照片", "IMG_0003.jpg", 3_900_000, 399, "image/jpeg", k))
        add(CabinetFixtures.file(id, "旅行照片", "IMG_0004.png", 5_100_000, 398, "image/png", k))
        add(CabinetFixtures.file(id, "安装包", "spatialfiles-1.0.0-debug.apk", 31_457_280, 26,
            "application/vnd.android.package-archive", k))
        add(CabinetFixtures.file(id, "安装包", "使用说明.pdf", 640_000, 26, "application/pdf", k))
        add(CabinetFixtures.file(id, "", "备份.zip", 96_000_000, 250, "application/zip", k))
    }

    private fun smbEntries(id: String): List<FileEntry> = buildList {
        val k = SourceKind.SMB
        add(CabinetFixtures.dir(id, "", "公共", 2, k))
        add(CabinetFixtures.dir(id, "", "share", 2, k))
        add(CabinetFixtures.dir(id, "", "备份", 20, k))
        add(CabinetFixtures.file(id, "公共", "共享文档.pdf", 8_452_000, 2, "application/pdf", k))
        add(CabinetFixtures.file(id, "公共", "通知.txt", 900, 2, "text/plain", k))
        add(CabinetFixtures.dir(id, "公共", "家庭照片", 3, k))
        add(CabinetFixtures.file(id, "公共/家庭照片", "全家福.jpg", 6_200_000, 3, "image/jpeg", k))
        add(CabinetFixtures.file(id, "公共/家庭照片", "生日.png", 4_800_000, 4, "image/png", k))
        add(CabinetFixtures.dir(id, "share", "movies", 10, k))
        add(CabinetFixtures.file(id, "share/movies", "演示影片.mp4", 248_000_000, 10, "video/mp4", k))
        add(CabinetFixtures.file(id, "share/movies", "预告片.mkv", 180_000_000, 12, "video/x-matroska", k))
        add(CabinetFixtures.dir(id, "share", "软件", 15, k))
        add(CabinetFixtures.file(id, "share/软件", "工具包.zip", 128_000_000, 15, "application/zip", k))
        add(CabinetFixtures.dir(id, "备份", "2026-11", 20, k))
        add(CabinetFixtures.file(id, "备份/2026-11", "照片备份.zip", 512_000_000, 20, "application/zip", k))
    }
}
