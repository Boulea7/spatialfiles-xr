package io.github.boulea7.spatialfiles.state

import io.github.boulea7.spatialfiles.core.browse.FileSource
import io.github.boulea7.spatialfiles.core.model.FileEntry

/**
 * 把确定性 [FixtureFileSystem] 适配为 [FileSource]：JVM 截图矩阵与控制器状态机测试
 * 继续使用同一套中文演示树；生产 SAF 来源由 `platform/saf/SafFileSource` 实现。
 */
class FixtureFileSource(
    override val sourceId: String,
    private val fileSystem: FixtureFileSystem,
) : FileSource {

    override fun children(path: String): List<FileEntry> = fileSystem.children(sourceId, path)

    override fun rename(entry: FileEntry, newName: String): FileEntry? =
        fileSystem.rename(sourceId, entry, newName)

    override fun createFolder(parentPath: String, name: String): FileEntry =
        fileSystem.createFolder(sourceId, parentPath, name)

    override fun delete(entry: FileEntry): Boolean = fileSystem.delete(sourceId, entry) > 0

    override fun copyTo(
        entry: FileEntry,
        target: FileSource,
        targetPath: String,
        newName: String,
        onProgress: (Long, Long) -> Unit,
    ): Boolean {
        // 夹具宇宙共享同一个 FixtureFileSystem；目标也是夹具适配器时做内存树复制。
        val targetFixture = target as? FixtureFileSource ?: return false
        val copied = fileSystem.copyEntry(sourceId, entry, targetFixture.sourceId, targetPath, newName)
        if (copied == null) return false
        onProgress(entry.sizeBytes.coerceAtLeast(1L), entry.sizeBytes.coerceAtLeast(1L))
        return true
    }
}
