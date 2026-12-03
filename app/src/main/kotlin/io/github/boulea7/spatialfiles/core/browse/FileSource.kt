package io.github.boulea7.spatialfiles.core.browse

import io.github.boulea7.spatialfiles.core.model.FileEntry

/**
 * 文件来源端口（SPEC §7）：UI 与 [io.github.boulea7.spatialfiles.state.FileCabinetController]
 * 只依赖本接口；生产实现为 Android 层 `SafFileSource`（DocumentFile/DocumentsContract），
 * JVM 截图 / 测试使用 [FixtureFileSource]。
 *
 * 所有方法都是阻塞 IO 语义：生产调用方应在 `Dispatchers.IO` 执行；当前控制器的
 * 浏览/CRUD 同步路径与既有 JVM 状态机测试共用同一调用形状。授权失效（SecurityException）
 * 由控制器捕获并把来源置为 AUTHORIZATION_REQUIRED。
 *
 * @param sourceId 与 `SourceConfig.id` 一致的稳定来源 id。
 */
interface FileSource {
    val sourceId: String

    /** 源内相对 POSIX 路径（根目录为 `""`）的直接子条目；不递归。 */
    fun children(path: String): List<FileEntry>

    /** 重命名条目（目录需连带后代路径语义由实现保证）；失败返回 null。 */
    fun rename(entry: FileEntry, newName: String): FileEntry?

    /** 在 [parentPath] 下新建文件夹并返回新条目。 */
    fun createFolder(parentPath: String, name: String): FileEntry

    /** 删除条目（目录含全部后代）；成功返回 true。 */
    fun delete(entry: FileEntry): Boolean

    /**
     * 把本来源的 [entry] 复制到 [target] 来源的 `[targetPath]/[newName]`；
     * [onProgress] 回报 `(bytesDone, bytesTotal)`。成功返回 true；
     * 跨实现 / 不支持的组合返回 false（控制器据此把任务置失败）。
     */
    fun copyTo(
        entry: FileEntry,
        target: FileSource,
        targetPath: String,
        newName: String,
        onProgress: (Long, Long) -> Unit,
    ): Boolean
}
