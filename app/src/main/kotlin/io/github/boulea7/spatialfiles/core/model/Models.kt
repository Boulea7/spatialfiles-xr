package io.github.boulea7.spatialfiles.core.model

/**
 * 应用语言。默认简体中文（SPEC §9），可即时切 English。
 * 持久化使用 BCP-47 短码 `zh-CN` / `en`（与 settings.json 契约一致）。
 */
enum class AppLocale(val code: String, val nativeName: String) {
    ZH_CN("zh-CN", "简体中文"),
    EN("en", "English"),
    ;

    companion object {
        /** 宽松解析：`zh` / `zh-rCN` / `zh_CN` 等都归到简体中文；无法识别默认中文。 */
        fun fromCode(code: String?): AppLocale = when {
            code == null -> ZH_CN
            code.lowercase().startsWith("en") -> EN
            code.lowercase().startsWith("zh") -> ZH_CN
            else -> ZH_CN
        }
    }
}

/** 文件条目类型（SPEC §7 数据模型 `kind[文件/目录]`）。 */
enum class EntryKind { FILE, DIRECTORY }

/** 源类型：本地 SAF 树 / GazeDrop 收件箱 / U 盘卷 / SMB 服务器（SPEC §6 拓扑）。 */
enum class SourceKind { LOCAL_TREE, GAZEDROP, USB_VOLUME, SMB }

/** 列表排序字段（SPEC §4.1-4：名称 / 修改时间 / 大小）。 */
enum class SortField { NAME, MODIFIED_TIME, SIZE }

enum class SortDirection { ASC, DESC }

/**
 * 排序规则。目录始终排在文件之前（文件柜惯例），组内按 [field] + [direction]，
 * 最后以 id 兜底保证全序与分页稳定。
 */
data class FileSort(
    val field: SortField = SortField.NAME,
    val direction: SortDirection = SortDirection.ASC,
) {
    fun toggledDirection(): FileSort =
        copy(direction = if (direction == SortDirection.ASC) SortDirection.DESC else SortDirection.ASC)

    /** 切换排序字段：新字段使用该字段的默认方向（名称升序，时间/大小降序）。 */
    fun withField(newField: SortField): FileSort =
        if (newField == field) {
            toggledDirection()
        } else {
            copy(field = newField, direction = defaultDirectionFor(newField))
        }

    companion object {
        val DEFAULT: FileSort = FileSort(SortField.NAME, SortDirection.ASC)

        fun defaultDirectionFor(field: SortField): SortDirection = when (field) {
            SortField.NAME -> SortDirection.ASC
            SortField.MODIFIED_TIME, SortField.SIZE -> SortDirection.DESC
        }
    }
}

/** 分页结果（SPEC §4.1-4：每页 ≤ 200）。 */
data class Page<T>(
    val items: List<T>,
    val pageIndex: Int,
    val pageSize: Int,
    val hasMore: Boolean,
    val totalCount: Long? = null,
) {
    val nextPageIndex: Int get() = pageIndex + 1
}

/**
 * 文件条目领域模型（SPEC §7）。UI 只认 [FileEntry] 与 `FileSource`，
 * 不直接碰 DocumentsContract / smbj。
 *
 * @param path 源内相对 POSIX 路径（`/` 分隔），根目录下文件为 `报告.pdf`。
 * @param mimeHint 提供方给出的 MIME（可为空），用于 [io.github.boulea7.spatialfiles.core.preview.TypeRouter]。
 * @param receivedAtEpochMs GazeDrop 落盘接收时间（来源标记与「接收时间」展示）。
 */
data class FileEntry(
    val id: String,
    val name: String,
    val path: String,
    val kind: EntryKind,
    val sizeBytes: Long = 0L,
    val modifiedEpochMs: Long = 0L,
    val mimeHint: String? = null,
    val sourceKind: SourceKind = SourceKind.LOCAL_TREE,
    val canRead: Boolean = true,
    val canWrite: Boolean = false,
    val receivedAtEpochMs: Long? = null,
    /** 图片/视频像素尺寸（真实层由 ImageDecoder/MediaMetadata 填充；夹具给确定值用于元信息行）。 */
    val widthPx: Int = 0,
    val heightPx: Int = 0,
) {
    val isDirectory: Boolean get() = kind == EntryKind.DIRECTORY
    val hasDimensions: Boolean get() = widthPx > 0 && heightPx > 0
}

/** SMB 密码的加密形态（Keystore AES-256-GCM：随机 12 字节 IV + 密文，均 Base64）。 */
data class EncryptedSecret(
    val ivBase64: String,
    val ciphertextBase64: String,
)

/**
 * SMB 服务器配置（SPEC §7 `servers.json` 单项）。**只持有加密密码**，
 * 明文密码仅在连接时由 Android 层 KeystoreCipher 解密到内存，不进本模型持久态。
 */
data class SmbServerConfig(
    val id: String,
    val remark: String,
    val host: String,
    val port: Int = 445,
    val share: String,
    val username: String = "",
    val domain: String = "",
    val encryptedPassword: EncryptedSecret? = null,
    val createdAtEpochMs: Long = 0L,
    val lastConnectedAtEpochMs: Long? = null,
) {
    /** 源导航显示名：备注名优先，缺省回退地址。 */
    val displayName: String get() = remark.ifBlank { host }

    /** `host:port`，用于连接分步状态行（日志中也只允许出现这个端点）。 */
    val endpoint: String get() = "$host:$port"
}

/**
 * 源配置密封类型（SPEC §7：LocalTree / GazeDrop / UsbVolume / SmbServer）。
 * 由 SourceRegistry 持有并映射到对应的 `FileSource` 实现。
 */
sealed interface SourceConfig {
    val id: String
    val title: String

    /** SAF 授权树（treeUri 为持久化 content URI 字符串）。 */
    data class LocalTree(
        val treeUri: String,
        override val title: String = "下载",
    ) : SourceConfig {
        override val id: String get() = "local:$treeUri"
    }

    /** GazeDrop 收件箱：固定约定目录 `Download/GazeDrop`（只读承接）。 */
    data object GazeDrop : SourceConfig {
        override val id: String = "gazedrop"
        override val title: String = "GazeDrop 收件箱"
        const val PRESET_PATH: String = "Download/GazeDrop"
    }

    /** U 盘 / 外接存储卷（经 SAF ExternalStorageProvider 卷授权）。 */
    data class UsbVolume(
        val volumeId: String,
        override val title: String = "U 盘 / 外接存储",
        val plugged: Boolean = true,
        /** 授权返回的完整 tree URI（持久化与重启恢复用；可由 volumeId 重建）。 */
        val treeUri: String? = null,
    ) : SourceConfig {
        override val id: String get() = "usb:$volumeId"
    }

    /** SMB 服务器（配置含加密凭据）。 */
    data class Smb(val server: SmbServerConfig) : SourceConfig {
        override val id: String get() = "smb:${server.id}"
        override val title: String get() = server.displayName
    }
}

/** 源运行时可用性（F1 授权失效 / F2 USB 拔出 / SMB 离线等状态条依据）。 */
enum class SourceAvailability {
    READY,
    /** SAF 持久授权被撤销或提供方变化，需要「重新授权」。 */
    AUTHORIZATION_REQUIRED,
    /** USB 卷已拔出（2s 内状态切换并禁用源）。 */
    UNPLUGGED,
    /** 网络不可用 / SMB 主机不可达。 */
    OFFLINE,
    /** Keystore 凭据不可用（设备无 Keystore 或密钥失效），需重新输入密码。 */
    CREDENTIALS_UNAVAILABLE,
    UNAVAILABLE,
}

/** 源的运行时快照（Controller/UI 消费；文件数与容量来自 [io.github.boulea7.spatialfiles.core.stats.StorageAnalyzer]）。 */
data class SourceRuntime(
    val config: SourceConfig,
    val availability: SourceAvailability,
    val fileCount: Int? = null,
    val totalBytes: Long? = null,
    val detail: String? = null,
)

/** 传输方向（W2 传输列表方向标签；复制/移动走 COPY，移动在完成后删源）。 */
enum class TransferDirection { DOWNLOAD, UPLOAD, COPY }

/** 传输任务状态机五态（SPEC §7：排队/进行中/完成/失败/已取消）。 */
enum class TransferState { QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED }

/** 传输失败错误码（与 [io.github.boulea7.spatialfiles.core.smb.SmbConnectError] 可互相映射）。 */
enum class TransferErrorCode {
    NONE,
    NETWORK_UNAVAILABLE,
    TIMEOUT,
    HOST_UNREACHABLE,
    AUTH_FAILED,
    SHARE_NOT_FOUND,
    NEGOTIATION_FAILED,
    IO_ERROR,
    DISK_FULL,
    PERMISSION_DENIED,
    CANCELLED,
}

/**
 * 传输任务（SPEC §7）。MVP 不做断点续传：失败/取消后重试整文件重传，
 * 由 [io.github.boulea7.spatialfiles.core.transfer.TransferQueue.retry] 把进度清零并回到 QUEUED。
 *
 * @param serialGroup 串行组键（SMB 为 `smb:<serverId>`：同一服务器单连接串行）；
 *                    null 表示不受单组串行限制，只受全局并发上限约束。
 */
data class TransferTask(
    val id: String,
    val direction: TransferDirection,
    val sourceRef: String,
    val targetRef: String,
    val bytesTotal: Long = 0L,
    val bytesDone: Long = 0L,
    val speedBps: Long = 0L,
    val state: TransferState = TransferState.QUEUED,
    val errorCode: TransferErrorCode = TransferErrorCode.NONE,
    val serialGroup: String? = null,
    val sourceName: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long = createdAtEpochMs,
    val startedAtEpochMs: Long? = null,
    val finishedAtEpochMs: Long? = null,
    /** COPY 方向下移动语义：完成后删除源（复制为 false）。 */
    val deleteSourceAfterComplete: Boolean = false,
) {
    val progressFraction: Float
        get() = if (bytesTotal <= 0L) 0f
        else (bytesDone.toDouble() / bytesTotal.toDouble()).toFloat().coerceIn(0f, 1f)

    val isTerminal: Boolean
        get() = state == TransferState.COMPLETED ||
            state == TransferState.FAILED ||
            state == TransferState.CANCELLED
}

/** 字号档位（SPEC §9：标准 / 大 1.15× / 特大 1.3×）。 */
enum class FontScale(val key: String, val factor: Float) {
    STANDARD("standard", 1.0f),
    LARGE("large", 1.15f),
    XLARGE("xlarge", 1.3f),
    ;

    companion object {
        fun fromKey(key: String?): FontScale =
            entries.firstOrNull { it.key == key } ?: STANDARD
    }
}

/** 窗口尺寸/位置记忆（settings.json；位置可为 null 表示由系统摆放）。 */
data class WindowGeometry(
    val widthDp: Int,
    val heightDp: Int,
    val xDp: Int? = null,
    val yDp: Int? = null,
) {
    fun normalized(): WindowGeometry = copy(
        widthDp = widthDp.coerceIn(MIN_DP, MAX_DP),
        heightDp = heightDp.coerceIn(MIN_DP, MAX_DP),
    )

    companion object {
        /** 脚手架 Manifest 当前 W1 默认 1120×680；SPEC 目标 1280×800，真机联调后回写。 */
        val DEFAULT_W1: WindowGeometry = WindowGeometry(1120, 680)

        /** W2 预览/传输窗默认 920×780，最小 560×560。 */
        val DEFAULT_W2: WindowGeometry = WindowGeometry(920, 780)

        const val MIN_DP: Int = 480
        const val MAX_DP: Int = 4096
    }
}

/**
 * 应用设置（`settings.json`，schemaVersion=1）。
 * 传输并发上限按 SPEC 固定为 2（全局），字段保留持久化与钳制。
 */
data class AppSettings(
    val schemaVersion: Int = SCHEMA_VERSION,
    val language: AppLocale = AppLocale.ZH_CN,
    val w1: WindowGeometry = WindowGeometry.DEFAULT_W1,
    val w2: WindowGeometry = WindowGeometry.DEFAULT_W2,
    val reduceTransparency: Boolean = false,
    val fontScale: FontScale = FontScale.STANDARD,
    val reduceMotion: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val audioEnabled: Boolean = true,
    val transferConcurrency: Int = MAX_TRANSFER_CONCURRENCY,
    val onboardingCompleted: Boolean = false,
    val lastSourceId: String? = null,
) {
    /** 读出/写入前的归一化：版本钉到当前、几何与并发钳到合法区间。 */
    fun normalized(): AppSettings = copy(
        schemaVersion = SCHEMA_VERSION,
        w1 = w1.normalized(),
        w2 = w2.normalized(),
        transferConcurrency = transferConcurrency.coerceIn(1, MAX_TRANSFER_CONCURRENCY),
    )

    companion object {
        const val SCHEMA_VERSION: Int = 1
        const val MAX_TRANSFER_CONCURRENCY: Int = 2

        val DEFAULT: AppSettings = AppSettings()
    }
}
