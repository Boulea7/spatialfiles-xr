package io.github.boulea7.spatialfiles.core.persistence

import io.github.boulea7.spatialfiles.core.model.SourceConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * [SourceStore] / [SourceCodec] 的 JVM 持久化测试（评审 #11）：
 * SAF 来源记录原子落盘、重启重建为正确的 [SourceConfig] 子类，坏文件隔离回默认。
 */
class SourceStoreTest {

    @get:Rule
    val tempFolder: TemporaryFolder = TemporaryFolder()

    private val primaryDownloadUri: String =
        "content://com.android.externalstorage.documents/tree/primary%3ADownload"
    private val usbUri: String =
        "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3A"

    @Test
    fun savesAndReloadsLocalAndUsbRecordsWithFullUri() {
        val dir = tempFolder.newFolder("sources")
        val records = listOf(
            PersistedSource(
                kind = PersistedSource.KIND_LOCAL,
                id = "local:$primaryDownloadUri",
                title = "Download",
                treeUri = primaryDownloadUri,
            ),
            PersistedSource(
                kind = PersistedSource.KIND_USB,
                id = "usb:1A2B-3C4D",
                title = "USB-A",
                treeUri = usbUri,
                volumeId = "1A2B-3C4D",
            ),
        )

        SourceStore(dir).save(records)
        assertTrue(File(dir, SourceStore.FILE_NAME).exists())

        val loaded = SourceStore(dir).load()
        assertEquals(2, loaded.size)

        val local = loaded.first { it.kind == PersistedSource.KIND_LOCAL }.toConfig()
        assertTrue(local is SourceConfig.LocalTree)
        assertEquals(primaryDownloadUri, (local as SourceConfig.LocalTree).treeUri)

        val usb = loaded.first { it.kind == PersistedSource.KIND_USB }.toConfig()
        assertTrue(usb is SourceConfig.UsbVolume)
        assertEquals("1A2B-3C4D", (usb as SourceConfig.UsbVolume).volumeId)
        assertEquals(usbUri, usb.treeUri)
        assertEquals("USB-A", usb.title)
    }

    @Test
    fun fromConfigMapsOnlyPersistableKinds() {
        val local = SourceConfig.LocalTree(primaryDownloadUri, "下载")
        val usb = SourceConfig.UsbVolume("1A2B-3C4D", title = "USB", treeUri = usbUri)
        assertEquals(PersistedSource.KIND_LOCAL, PersistedSource.from(local)?.kind)
        assertEquals(PersistedSource.KIND_USB, PersistedSource.from(usb)?.kind)
        // GazeDrop 是派生约定来源、SMB 走 servers.json：都不进 sources.json。
        assertEquals(null, PersistedSource.from(SourceConfig.GazeDrop))
        val smb = SourceConfig.Smb(
            io.github.boulea7.spatialfiles.core.model.SmbServerConfig(
                id = "s1", remark = "nas", host = "nas.demo", share = "share",
            ),
        )
        assertEquals(null, PersistedSource.from(smb))
    }

    @Test
    fun corruptSourcesFileFallsBackToEmptyWithoutThrowing() {
        val dir = tempFolder.newFolder("corrupt")
        File(dir, SourceStore.FILE_NAME).writeText("{ this is not valid json !!!")
        val store = SourceStore(dir)
        assertEquals(emptyList<PersistedSource>(), store.load())
        assertEquals(StoreRecovery.RESET_CORRUPT, store.recovery)
        // 坏文件被隔离为 sources.corrupt-<ts>.json，主路径可继续写入新记录。
        assertTrue(dir.listFiles()?.any { it.name.startsWith("sources.corrupt-") && it.name.endsWith(".json") } == true)
        store.save(listOf(PersistedSource(PersistedSource.KIND_LOCAL, "local:x", "Download", "x")))
        assertEquals(1, SourceStore(dir).load().size)
    }

    @Test
    fun missingFileReturnsEmptyAndReportsEmptyRecovery() {
        val dir = tempFolder.newFolder("fresh")
        val store = SourceStore(dir)
        assertEquals(emptyList<PersistedSource>(), store.load())
        assertEquals(StoreRecovery.EMPTY, store.recovery)
    }
}
