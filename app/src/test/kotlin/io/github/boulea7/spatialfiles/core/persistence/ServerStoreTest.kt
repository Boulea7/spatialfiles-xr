package io.github.boulea7.spatialfiles.core.persistence

import io.github.boulea7.spatialfiles.core.Clock
import io.github.boulea7.spatialfiles.core.model.SmbServerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ServerStoreTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private val fixedNow = 1_733_300_000_000L
    private val fixedClock: Clock = object : Clock {
        override fun nowMillis(): Long = fixedNow
    }
    private val cipher = TestCredentialCipher()

    private fun dir(): File = tempFolder.newFolder("spatialfiles-servers")

    private fun server(
        id: String = "srv-1",
        remark: String = "家里的 NAS",
        host: String = "192.168.1.20",
        share: String = "公共",
        password: String? = "P@ss 中文 2026!",
        createdAt: Long = fixedNow - 86_400_000L,
    ): SmbServerConfig {
        val encrypted = password?.let { cipher.encrypt(it) }
        return SmbServerConfig(
            id = id,
            remark = remark,
            host = host,
            port = 445,
            share = share,
            username = "demo",
            domain = "HOME",
            encryptedPassword = encrypted,
            createdAtEpochMs = createdAt,
            lastConnectedAtEpochMs = fixedNow - 3_600_000L,
        )
    }

    @Test
    fun roundTripsServersAndDecryptsPasswordViaCipher() {
        val dir = dir()
        val store = ServerStore(dir, cipher, fixedClock)
        val s1 = server()
        val s2 = server(id = "srv-2", remark = "路由器共享", host = "nas.local", share = "share", password = null)

        store.save(listOf(s1, s2))

        val reader = ServerStore(dir, cipher, fixedClock)
        val loaded = reader.load()
        assertEquals(2, loaded.size)
        val first = loaded.first { it.id == "srv-1" }
        assertEquals("家里的 NAS", first.remark)
        assertEquals("192.168.1.20", first.host)
        assertEquals(445, first.port)
        assertEquals("公共", first.share)
        assertEquals("demo", first.username)
        assertEquals("HOME", first.domain)
        assertNotNull(first.encryptedPassword)
        // 连接时经存储端口在内存解密，往返后得到原明文（含中文与特殊字符）。
        assertEquals("P@ss 中文 2026!", reader.decryptPassword(first))
        assertNull(reader.decryptPassword(loaded.first { it.id == "srv-2" }))

        val second = loaded.first { it.id == "srv-2" }
        assertNull(second.encryptedPassword)
        assertEquals("路由器共享", second.displayName)
        assertEquals("nas.local:445", second.endpoint)
    }

    @Test
    fun persistedJsonNeverContainsPlaintextPassword() {
        val dir = dir()
        val store = ServerStore(dir, cipher, fixedClock)
        val plain = "TopSecret#密码-99"
        store.save(listOf(server(password = plain)))

        val raw = File(dir, "servers.json").readText(Charsets.UTF_8)
        // 明文（ASCII 片段与中文）都不得出现在私有存储文件中。
        assertFalse("plaintext password leaked into servers.json", raw.contains(plain))
        assertFalse(raw.contains("TopSecret"))
        assertFalse(raw.contains("密码-99"))
        // 契约字段存在。
        assertTrue(raw.contains("\"ivBase64\""))
        assertTrue(raw.contains("\"ciphertextBase64\""))
        assertTrue(raw.contains("\"schemaVersion\": 1"))
        assertTrue(raw.contains("\"servers\""))
    }

    @Test
    fun upsertInsertUpdateAndRemove() {
        val dir = dir()
        val store = ServerStore(dir, cipher, fixedClock)

        val afterInsert = store.upsert(server(id = "a"))
        assertEquals(1, afterInsert.size)
        assertEquals("a", store.find("a")?.id)

        val updated = server(id = "a", remark = "改名后的 NAS", host = "10.0.0.9")
        val afterUpdate = store.upsert(updated)
        assertEquals(1, afterUpdate.size)
        assertEquals("改名后的 NAS", store.find("a")?.remark)
        assertEquals("10.0.0.9", store.find("a")?.host)

        store.upsert(server(id = "b", host = "10.0.0.10"))
        assertEquals(2, store.load().size)

        val afterRemove = store.remove("a")
        assertEquals(listOf("b"), afterRemove.map { it.id })
        assertNull(store.find("a"))
        assertEquals(StoreRecovery.LOADED_MAIN, store.recovery)
    }

    @Test
    fun corruptMainFallsBackToBackupServers() {
        val dir = dir()
        val writer = ServerStore(dir, cipher, fixedClock)
        writer.save(listOf(server(id = "good")))
        writer.save(listOf(server(id = "good"), server(id = "second"))) // .bak = 单服务器版本
        File(dir, "servers.json").writeText("{{broken servers", Charsets.UTF_8)

        val reader = ServerStore(dir, cipher, fixedClock)
        val loaded = reader.load()
        // 主文件损坏 → .bak（第一次保存后的单服务器列表）恢复。
        assertEquals(listOf("good"), loaded.map { it.id })
        assertEquals(StoreRecovery.RESTORED_FROM_BACKUP, reader.recovery)
    }

    @Test
    fun corruptMainAndBackupQuarantineAndStartEmpty() {
        val dir = dir()
        File(dir, "servers.json").writeText("garbage", Charsets.UTF_8)
        File(dir, "servers.json.bak").writeText("garbage2", Charsets.UTF_8)

        val store = ServerStore(dir, cipher, fixedClock)
        assertEquals(emptyList<String>(), store.load())
        assertEquals(StoreRecovery.RESET_CORRUPT, store.recovery)
        assertTrue(File(dir, "servers.corrupt-$fixedNow.json").exists())
    }

    @Test
    fun malformedServerEntryDoesNotCrashDecoding() {
        val dir = dir()
        // 一条缺 id/host 且端口越界的记录 + 一条正常记录。
        val raw = """
            {"schemaVersion":1,"servers":[
              {"remark":"broken","port":99999,"encryptedPassword":null},
              {"id":"ok","remark":"OK","host":"1.2.3.4","port":445,"share":"s","username":"u","domain":"","encryptedPassword":null,"createdAtEpochMs":1,"lastConnectedAtEpochMs":null}
            ]}
        """.trimIndent()
        File(dir, "servers.json").writeText(raw, Charsets.UTF_8)

        val loaded = ServerStore(dir, cipher, fixedClock).load()
        // 坏记录宽松解码为默认值（id/host 空串、端口钳到 65535），好记录保留。
        assertEquals(2, loaded.size)
        val broken = loaded.first { it.id.isEmpty() }
        assertEquals(65535, broken.port)
        val ok = loaded.first { it.id == "ok" }
        assertEquals("ok", ok.id)
        assertEquals("s", ok.share)
    }
}
