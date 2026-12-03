package io.github.boulea7.spatialfiles.core.persistence

import io.github.boulea7.spatialfiles.core.Clock
import io.github.boulea7.spatialfiles.core.SystemClock
import io.github.boulea7.spatialfiles.core.json.MiniJson
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 启动加载恢复状态（Controller 状态条 / 测试断言据此判定）。
 * 语义与 SPEC §7 持久化约定一致：主文件 → `.bak` → 坏文件隔离 `*.corrupt-<ts>`
 * → 默认状态启动，全程不崩溃。
 */
enum class StoreRecovery {
    /** 主文件正常加载。 */
    LOADED_MAIN,
    /** 主文件不存在，从 `.bak` 加载并回写主文件。 */
    LOADED_BACKUP,
    /** 主文件损坏，`.bak` 有效：用备份恢复主文件。 */
    RESTORED_FROM_BACKUP,
    /** 主文件与备份均不可用：损坏主文件已隔离，以默认值启动。 */
    RESET_CORRUPT,
    /** 首次安装、无任何文件：默认值。 */
    EMPTY,
}

/**
 * 通用原子 JSON 文件存储（纯 JVM，可在 `TemporaryFolder` 单测中直接验证）。
 *
 * 写入协议（SPEC §7）：`*.tmp` 写入 + flush + fsync → 上一版主文件复制为
 * `.bak` → 同目录原子 rename（失败退 ATOMIC_MOVE / 复制）。`@Synchronized`
 * 是同一文件多写者的兜底锁；Android 仓库层的单线程 IO 队列是主路径。
 *
 * @param decode JSON 根 Map → 领域模型；结构/字段损坏应抛异常以触发恢复链。
 * @param encode 领域模型 → JSON 根 Map。
 * @param default 主备均不可用时的默认模型。
 * @param migrator 可选 schema 迁移链；[UnsupportedSchemaException] 直接上抛
 *        （新版本回装），不进入备份/隔离流程。
 */
class AtomicJsonStore<T>(
    val file: File,
    private val clock: Clock = SystemClock,
    private val migrator: SchemaMigrator? = null,
    private val decode: (Map<String, Any?>) -> T,
    private val encode: (T) -> Map<String, Any?>,
    private val default: () -> T,
) {
    var recovery: StoreRecovery = StoreRecovery.EMPTY
        private set

    val backupFile: File get() = File(file.parentFile, file.name + ".bak")
    private val tmpFile: File get() = File(file.parentFile, file.name + ".tmp")

    @Synchronized
    fun load(): T {
        if (!file.exists()) {
            val fromBackup = readFile(backupFile)
            if (fromBackup != null) {
                recovery = StoreRecovery.LOADED_BACKUP
                // 直接把有效备份复制回主文件，保留 .bak 本身（不走 save 协议，
                // 否则会把不存在/损坏的主文件先复制覆盖掉好备份）。
                runCatching { backupFile.copyTo(file, overwrite = true) }
                return fromBackup
            }
            recovery = StoreRecovery.EMPTY
            return default()
        }

        readFile(file)?.let {
            recovery = StoreRecovery.LOADED_MAIN
            return it
        }

        val fromBackup = readFile(backupFile)
        if (fromBackup != null) {
            recovery = StoreRecovery.RESTORED_FROM_BACKUP
            runCatching { backupFile.copyTo(file, overwrite = true) }
            return fromBackup
        }

        quarantineCorruptMain()
        recovery = StoreRecovery.RESET_CORRUPT
        return default()
    }

    @Synchronized
    fun save(value: T) {
        writeAtomic(encode(value))
    }

    private fun readFile(f: File): T? = try {
        val root = MiniJson.parseObject(f.readText(StandardCharsets.UTF_8)).toMutableMap()
        val migrated = migrator?.migrate(root) ?: root
        decode(migrated)
    } catch (e: UnsupportedSchemaException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun writeAtomic(root: Map<String, Any?>) {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()

        val json = MiniJson.stringify(root, pretty = true)

        // 1) tmp 写入 + flush + fsync（fsync 在个别沙箱可能被拒，尽力而为；
        //    原子 rename 才是提交点，不会出现半文件主库）。
        FileOutputStream(tmpFile).use { fos ->
            OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                writer.write(json)
                writer.flush()
            }
            runCatching { fos.fd.sync() }
        }

        // 2) 上一版主文件复制为 .bak。
        if (file.exists()) {
            runCatching { file.copyTo(backupFile, overwrite = true) }
        }

        // 3) 原子 rename；失败退 ATOMIC_MOVE，再退复制 + 删 tmp。
        if (!tmpFile.renameTo(file)) {
            try {
                Files.move(
                    tmpFile.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: Exception) {
                try {
                    Files.copy(tmpFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    tmpFile.delete()
                } catch (e: Exception) {
                    throw StorageWriteException("Failed to persist ${file.absolutePath}", e)
                }
            }
        }
    }

    private fun quarantineCorruptMain() {
        if (!file.exists()) return
        val extension = file.extension
        val suffix = if (extension.isEmpty()) "" else ".$extension"
        val quarantine = File(
            file.parentFile,
            "${file.nameWithoutExtension}.corrupt-${clock.nowMillis()}$suffix",
        )
        runCatching {
            if (!file.renameTo(quarantine)) {
                Files.copy(file.toPath(), quarantine.toPath(), StandardCopyOption.REPLACE_EXISTING)
                file.delete()
            }
        }
    }
}

/** 持久化写入失败（调用方捕获后内存态继续可用，不崩溃）。 */
class StorageWriteException(message: String, cause: Throwable? = null) : Exception(message, cause)
