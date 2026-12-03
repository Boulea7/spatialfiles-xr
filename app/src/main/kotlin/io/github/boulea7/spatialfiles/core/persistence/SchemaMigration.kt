package io.github.boulea7.spatialfiles.core.persistence

/** 数据文件 schemaVersion 高于当前实现（新版本回装）：不覆盖、由上层进入只读/默认态。 */
class UnsupportedSchemaException(
    val foundVersion: Int,
    val currentVersion: Int,
) : RuntimeException("Unsupported schemaVersion $foundVersion (current $currentVersion)")

/**
 * Schema 迁移步骤（SPEC §7：`schemaVersion` 预留迁移链并有 JVM 测试）。
 * 迁移直接原地修改 JSON 根 Map，版本号由 [SchemaMigrator] 统一推进。
 */
interface SchemaMigration {
    val fromVersion: Int
    val toVersion: Int
    fun apply(root: MutableMap<String, Any?>)
}

/**
 * 按版本顺序执行迁移链。缺失 `schemaVersion` 视为 0（首版之前的早期文件）。
 * 迁移后版本仍高于 [currentVersion] 时抛 [UnsupportedSchemaException]。
 */
class SchemaMigrator(
    private val migrations: List<SchemaMigration>,
    private val currentVersion: Int,
) {
    fun migrate(root: MutableMap<String, Any?>): Map<String, Any?> {
        var version = (root["schemaVersion"] as? Number)?.toInt() ?: 0
        for (migration in migrations.sortedBy { it.fromVersion }) {
            if (version == migration.fromVersion) {
                migration.apply(root)
                version = migration.toVersion
                root["schemaVersion"] = version
            }
        }
        if (version > currentVersion) {
            throw UnsupportedSchemaException(version, currentVersion)
        }
        root["schemaVersion"] = currentVersion
        return root
    }
}
