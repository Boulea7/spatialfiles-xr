package io.github.boulea7.spatialfiles.core.zip

/**
 * ZIP 条目扁平信息（由 Apache Commons Compress 适配层填充；核心不依赖压缩库）。
 *
 * @param name 条目全名（`/` 分隔，目录条目通常以 `/` 结尾）。
 * @param encrypted 通用位标志 bit 0（加密）；加密 ZIP 整包提示不支持。
 */
data class ZipEntryInfo(
    val name: String,
    val isDirectory: Boolean = false,
    val sizeBytes: Long = 0L,
    val compressedSize: Long = 0L,
    val crc32: Long = 0L,
    val utf8Flag: Boolean = true,
    val encrypted: Boolean = false,
)

/** ZIP 目录树节点（文件夹可展开；文件节点携带 [entry]）。 */
data class ZipTreeNode(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val entry: ZipEntryInfo? = null,
    val children: MutableList<ZipTreeNode> = mutableListOf(),
) {
    val isLeaf: Boolean get() = children.isEmpty()

    fun findChild(childName: String): ZipTreeNode? =
        children.firstOrNull { it.name == childName }
}

/** 构建结果：树 + 统计 + 被拒绝的不安全条目名。 */
data class ZipTreeBuildResult(
    val root: ZipTreeNode,
    val acceptedEntries: Int,
    val fileCount: Int,
    val directoryCount: Int,
    val encryptedCount: Int,
    val rejectedUnsafe: List<String>,
) {
    val tree: ZipTreeNode get() = root
}

/** ZIP 列表汇总（加密检测、条目计数、不安全条目）。 */
data class ZipListingSummary(
    val totalEntries: Int,
    val fileCount: Int,
    val directoryCount: Int,
    val encryptedCount: Int,
    val unsafeNames: List<String>,
) {
    /** SPEC §4.1-11：加密 ZIP 明确提示「加密压缩包暂不支持」。 */
    val hasEncrypted: Boolean get() = encryptedCount > 0
    val hasUnsafe: Boolean get() = unsafeNames.isNotEmpty()
}

/**
 * 把扁平 ZIP 条目构建为可展开目录树（SPEC §4.1-11：目录层级浏览）。
 * 纯 Kotlin；500+ 中文条目下为线性/对数级构建。
 */
object ZipTreeBuilder {

    fun summarize(entries: List<ZipEntryInfo>): ZipListingSummary {
        var files = 0
        var dirs = 0
        var encrypted = 0
        val unsafe = ArrayList<String>()
        for (entry in entries) {
            if (entry.encrypted) encrypted++
            if (entry.isDirectory || entry.name.endsWith('/')) dirs++ else files++
            if (ZipNameCodec.isUnsafeEntryName(entry.name)) unsafe += entry.name
        }
        return ZipListingSummary(
            totalEntries = entries.size,
            fileCount = files,
            directoryCount = dirs,
            encryptedCount = encrypted,
            unsafeNames = unsafe,
        )
    }

    /**
     * 构建目录树。默认 [rejectUnsafe] = true：含 `..`/绝对路径/盘符的条目
     * 不进入树，名字记入 [ZipTreeBuildResult.rejectedUnsafe]（UI 标记但不中断整包）。
     */
    fun build(entries: List<ZipEntryInfo>, rejectUnsafe: Boolean = true): ZipTreeBuildResult {
        val root = ZipTreeNode(name = "", path = "", isDirectory = true)
        val rejected = ArrayList<String>()
        var accepted = 0
        var files = 0
        var dirs = 0
        var encrypted = 0

        for (entry in entries) {
            if (entry.encrypted) encrypted++
            if (ZipNameCodec.isUnsafeEntryName(entry.name)) {
                rejected += entry.name
                if (rejectUnsafe) continue
            }
            accepted++
            val looksLikeDir = entry.isDirectory || entry.name.endsWith('/')
            if (looksLikeDir) dirs++ else files++
            insert(root, entry, looksLikeDir)
        }

        sortTree(root)
        return ZipTreeBuildResult(
            root = root,
            acceptedEntries = accepted,
            fileCount = files,
            directoryCount = dirs,
            encryptedCount = encrypted,
            rejectedUnsafe = rejected,
        )
    }

    private fun insert(root: ZipTreeNode, entry: ZipEntryInfo, looksLikeDir: Boolean) {
        val normalized = entry.name.replace('\\', '/').trimEnd('/')
        val segments = normalized.split('/').filter { it.isNotEmpty() }
        if (segments.isEmpty()) return

        var current = root
        val builtPath = StringBuilder()
        for (depth in segments.indices) {
            val segment = segments[depth]
            if (builtPath.isNotEmpty()) builtPath.append('/')
            builtPath.append(segment)
            val isLast = depth == segments.lastIndex
            val nodeIsDir = if (isLast) looksLikeDir else true

            val existing = current.findChild(segment)
            if (existing != null) {
                current = existing
                continue
            }
            val node = ZipTreeNode(
                name = segment,
                path = builtPath.toString(),
                isDirectory = nodeIsDir,
                entry = if (isLast && !nodeIsDir) entry else null,
            )
            current.children += node
            current = node
        }
    }

    /** 文件夹在前、文件在后，组内按名称大小写不敏感排序（中文按 Unicode 序，稳定）。 */
    private fun sortTree(node: ZipTreeNode) {
        node.children.sortWith(
            compareByDescending<ZipTreeNode> { it.isDirectory }
                .thenBy { it.name.lowercase() },
        )
        node.children.forEach { sortTree(it) }
    }

    /** 深度优先展开全部节点（测试与「全部解压」规划用）。 */
    fun flatten(node: ZipTreeNode): List<ZipTreeNode> {
        val out = ArrayList<ZipTreeNode>()
        fun walk(n: ZipTreeNode) {
            if (n !== node) out += n
            n.children.forEach { walk(it) }
        }
        walk(node)
        return out
    }
}
