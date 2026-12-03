package io.github.boulea7.spatialfiles.platform.saf

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import io.github.boulea7.spatialfiles.core.browse.FileSource
import io.github.boulea7.spatialfiles.core.model.EntryKind
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.model.SourceConfig
import io.github.boulea7.spatialfiles.core.model.SourceKind
import io.github.boulea7.spatialfiles.core.path.PathUtils

/**
 * 基于 SAF `DocumentFile` / `DocumentsContract` 的真实本地 / U 盘来源适配器（SPEC §7 `SafSource`）。
 *
 * - 浏览：从授权 tree URI 根按源内相对路径逐段 `findFile`，`listFiles` 分页由提供方游标承担；
 * - 增删改：`createDirectory` / `renameTo` / `delete` 全部落到 DocumentsProvider；
 * - 复制：content 流 64KB 缓冲字节拷贝 + 进度回调；
 * - 授权失效（持久权限被撤销 / 提供方变化）时 DocumentFile 调用抛 [SecurityException]，
 *   由 `FileCabinetController.loadCurrent` 捕获并切换到 AUTHORIZATION_REQUIRED 重授横幅。
 *
 * 本类只在 Android 生产路径实例化；JVM 单测通过控制器的假 [FileSource] 工厂覆盖状态机。
 *
 * @param treeUri 授权的目录树 URI；GazeDrop 无独立授权时可为 null（访问即抛 SecurityException）。
 * @param rootSegments 树根本身之下的固定前缀段（如主存储 Download 树派生 GazeDrop 时为 `["GazeDrop"]`）。
 */
class SafFileSource(
    private val appContext: Context,
    private val treeUri: Uri?,
    private val rootSegments: List<String>,
    override val sourceId: String,
    private val kind: SourceKind,
) : FileSource {

    private val resolver get() = appContext.contentResolver

    private fun rootDocument(): DocumentFile? =
        treeUri?.let { DocumentFile.fromTreeUri(appContext, it) }

    /** 解析源内相对路径对应的目录 DocumentFile；任一段不存在返回 null。 */
    private fun resolveDirectory(path: String): DocumentFile? {
        var dir = rootDocument() ?: return null
        val segments = rootSegments + path.split('/').filter { it.isNotBlank() }
        for (segment in segments) {
            val next = dir.findFile(segment) ?: return null
            if (!next.isDirectory) return null
            dir = next
        }
        return dir
    }

    override fun children(path: String): List<FileEntry> {
        if (treeUri == null) throw SecurityException("SAF tree not granted for $sourceId")
        val dir = resolveDirectory(path) ?: return emptyList()
        return dir.listFiles().mapNotNull { doc ->
            val name = doc.name ?: return@mapNotNull null
            val relativePath = if (path.isEmpty()) name else "$path/$name"
            FileEntry(
                id = doc.uri.toString(),
                name = name,
                path = relativePath,
                kind = if (doc.isDirectory) EntryKind.DIRECTORY else EntryKind.FILE,
                sizeBytes = runCatching { doc.length() }.getOrDefault(0L),
                modifiedEpochMs = runCatching { doc.lastModified() }.getOrDefault(0L),
                mimeHint = doc.type,
                sourceKind = kind,
                canRead = true,
                canWrite = runCatching { doc.canWrite() }.getOrDefault(false),
            )
        }
    }

    override fun rename(entry: FileEntry, newName: String): FileEntry? {
        val doc = DocumentFile.fromSingleUri(appContext, Uri.parse(entry.id)) ?: return null
        val ok = runCatching { doc.renameTo(newName) }.getOrDefault(false)
        if (!ok) return null
        val parent = PathUtils.parentPath(entry.path).orEmpty()
        val newPath = if (parent.isEmpty()) newName else "$parent/$newName"
        return entry.copy(name = newName, path = newPath)
    }

    override fun createFolder(parentPath: String, name: String): FileEntry {
        val parent = resolveDirectory(parentPath)
            ?: throw IllegalStateException("Parent folder not found: $parentPath")
        val doc = parent.createDirectory(name)
            ?: throw IllegalStateException("createDirectory returned null: $name")
        val relativePath = if (parentPath.isEmpty()) name else "$parentPath/$name"
        return FileEntry(
            id = doc.uri.toString(),
            name = name,
            path = relativePath,
            kind = EntryKind.DIRECTORY,
            sourceKind = kind,
            canRead = true,
            canWrite = true,
            modifiedEpochMs = System.currentTimeMillis(),
        )
    }

    override fun delete(entry: FileEntry): Boolean {
        val doc = DocumentFile.fromSingleUri(appContext, Uri.parse(entry.id)) ?: return false
        return runCatching { doc.delete() }.getOrDefault(false)
    }

    override fun copyTo(
        entry: FileEntry,
        target: FileSource,
        targetPath: String,
        newName: String,
        onProgress: (Long, Long) -> Unit,
    ): Boolean {
        val targetSaf = target as? SafFileSource ?: return false
        val srcDoc = DocumentFile.fromSingleUri(appContext, Uri.parse(entry.id)) ?: return false
        val targetDir = targetSaf.resolveDirectory(targetPath) ?: return false
        val mime = entry.mimeHint ?: srcDoc.type ?: "application/octet-stream"
        val dstDoc = targetDir.createFile(mime, newName) ?: return false
        val input = resolver.openInputStream(srcDoc.uri) ?: return false
        val output = resolver.openOutputStream(dstDoc.uri, "wt") ?: return false
        val total = entry.sizeBytes.coerceAtLeast(1L)
        input.use { ins ->
            output.use { out ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val read = ins.read(buffer)
                    if (read == -1) break
                    out.write(buffer, 0, read)
                    done += read
                    onProgress(done, total)
                }
                out.flush()
            }
        }
        onProgress(entry.sizeBytes.coerceAtLeast(1L), total)
        return true
    }

    companion object {
        /**
         * 控制器 [io.github.boulea7.spatialfiles.state.FileCabinetController.RealFileSourceFactory]
         * 的 Android 实现：按 [SourceConfig] 构造适配器；SMB 不由本层处理（v1.1）。
         */
        fun create(context: Context, config: SourceConfig, rootSegments: List<String>): SafFileSource? =
            when (config) {
                is SourceConfig.LocalTree -> SafFileSource(
                    appContext = context.applicationContext,
                    treeUri = Uri.parse(config.treeUri),
                    rootSegments = rootSegments,
                    sourceId = config.id,
                    kind = SourceKind.LOCAL_TREE,
                )
                is SourceConfig.UsbVolume -> {
                    val uri = config.treeUri?.let { Uri.parse(it) }
                        ?: Uri.parse(
                            "content://com.android.externalstorage.documents/tree/" +
                                Uri.encode("${config.volumeId}:"),
                        )
                    SafFileSource(
                        appContext = context.applicationContext,
                        treeUri = uri,
                        rootSegments = rootSegments,
                        sourceId = config.id,
                        kind = SourceKind.USB_VOLUME,
                    )
                }
                SourceConfig.GazeDrop -> SafFileSource(
                    appContext = context.applicationContext,
                    treeUri = null,
                    rootSegments = rootSegments,
                    sourceId = config.id,
                    kind = SourceKind.GAZEDROP,
                )
                is SourceConfig.Smb -> null
            }

        /** 查询授权 tree 根文档的显示名（如 `Download` / 卷标）；失败返回 null。 */
        fun queryTreeDisplayName(context: Context, treeUri: Uri): String? = runCatching {
            val treeDocumentId = DocumentsContract.getTreeDocumentId(treeUri)
            val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocumentId)
            context.contentResolver.query(
                documentUri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
