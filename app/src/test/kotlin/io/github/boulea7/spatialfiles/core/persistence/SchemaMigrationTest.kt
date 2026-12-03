package io.github.boulea7.spatialfiles.core.persistence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SchemaMigrationTest {

    /** 假迁移：v1 → v2，把旧字段 `oldLang` 搬到 `language` 并打标记。 */
    private val v1ToV2 = object : SchemaMigration {
        override val fromVersion: Int = 1
        override val toVersion: Int = 2
        override fun apply(root: MutableMap<String, Any?>) {
            @Suppress("UNCHECKED_CAST")
            val old = root["oldLang"] as? String
            if (old != null) root["language"] = old
            root["migratedToV2"] = true
        }
    }

    @Test
    fun missingVersionTreatedAsZeroAndPinnedToCurrent() {
        val migrator = SchemaMigrator(emptyList(), currentVersion = 1)
        val root = mutableMapOf<String, Any?>("language" to "en")
        val result = migrator.migrate(root)
        assertEquals(1, result["schemaVersion"])
        assertEquals("en", result["language"])
    }

    @Test
    fun migrationChainRunsInOrderAndBumpsVersion() {
        val migrator = SchemaMigrator(listOf(v1ToV2), currentVersion = 2)
        val root = mutableMapOf<String, Any?>(
            "schemaVersion" to 1,
            "oldLang" to "zh-CN",
        )
        val result = migrator.migrate(root)
        assertEquals(2, result["schemaVersion"])
        assertEquals("zh-CN", result["language"])
        assertEquals(true, result["migratedToV2"])
    }

    @Test
    fun futureVersionThrowsUnsupportedInsteadOfSilentlyDowngrading() {
        val migrator = SchemaMigrator(emptyList(), currentVersion = 1)
        val root = mutableMapOf<String, Any?>("schemaVersion" to 99)
        val ex = assertThrows(UnsupportedSchemaException::class.java) {
            migrator.migrate(root)
        }
        assertEquals(99, ex.foundVersion)
        assertEquals(1, ex.currentVersion)
    }

    @Test
    fun atomicStorePropagatesUnsupportedSchema() {
        // 端到端：高版本主文件不应被当作损坏静默重置，而是上抛 UnsupportedSchemaException。
        val dir = java.io.File(System.getProperty("java.io.tmpdir"), "sf-schema-${System.nanoTime()}")
        dir.mkdirs()
        try {
            val file = java.io.File(dir, "settings.json")
            file.writeText("""{"schemaVersion": 42, "language": "en"}""", Charsets.UTF_8)
            val store = AtomicJsonStore<Map<String, Any?>>(
                file = file,
                migrator = SchemaMigrator(emptyList(), currentVersion = 1),
                decode = { it },
                encode = { it },
                default = { emptyMap() },
            )
            assertThrows(UnsupportedSchemaException::class.java) { store.load() }
            // 文件未被隔离/覆盖。
            assertTrue(file.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
