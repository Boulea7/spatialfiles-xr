package io.github.boulea7.spatialfiles.state

import io.github.boulea7.spatialfiles.core.browse.FileSource
import io.github.boulea7.spatialfiles.core.model.AppSettings
import io.github.boulea7.spatialfiles.core.model.EntryKind
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.model.SourceAvailability
import io.github.boulea7.spatialfiles.core.model.SourceConfig
import io.github.boulea7.spatialfiles.core.model.SourceKind
import io.github.boulea7.spatialfiles.core.persistence.PersistedSource
import io.github.boulea7.spatialfiles.core.persistence.SourceStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlinx.coroutines.Dispatchers

/**
 * 真实 SAF 来源接线的 JVM 测试（评审 #10 / #11 / #14）：
 * 通过注入 [FileCabinetController.RealFileSourceFactory] 用假 [FileSource]
 * 替代 Android DocumentFile 层，验证授权结果 upsert / 多卷共存 / 重启恢复 /
 * 授权失效状态机，以及 SMB 测试协程取消后不回填结果。
 */
class SafSourceWiringTest {

    @get:Rule
    val tempFolder: TemporaryFolder = TemporaryFolder()

    private val primaryDownloadUri =
        "content://com.android.externalstorage.documents/tree/primary%3ADownload"
    private val primaryDownloadRawUri =
        "content://com.android.externalstorage.documents/tree/primary:Download"
    private val usbAUri =
        "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3A"
    private val usbBUri =
        "content://com.android.externalstorage.documents/tree/5E6F-7G8H%3A"

    private data class CreateCall(
        val config: SourceConfig,
        val rootSegments: List<String>,
        val source: FakeFileSource,
    )

    /** 记录工厂调用并为每个配置返回可计数的假来源。 */
    private class RecordingFactory : FileCabinetController.RealFileSourceFactory {
        val calls = mutableListOf<CreateCall>()

        override fun create(config: SourceConfig, rootSegments: List<String>): FileSource? {
            val fake = FakeFileSource(config.id)
            calls += CreateCall(config, rootSegments, fake)
            return fake
        }

        fun gazeDerived(): FakeFileSource =
            calls.last { it.rootSegments == listOf("GazeDrop") }.source
    }

    private class FakeFileSource(
        override val sourceId: String,
        private val entries: List<FileEntry> = listOf(
            FileEntry(
                id = "$sourceId::doc-1",
                name = "fake-document.pdf",
                path = "fake-document.pdf",
                kind = EntryKind.FILE,
                sizeBytes = 2048,
                mimeHint = "application/pdf",
                sourceKind = SourceKind.LOCAL_TREE,
            ),
        ),
    ) : FileSource {
        var childrenCalls = 0
        override fun children(path: String): List<FileEntry> {
            childrenCalls++
            return entries
        }
        override fun rename(entry: FileEntry, newName: String): FileEntry? = null
        override fun createFolder(parentPath: String, name: String): FileEntry =
            throw UnsupportedOperationException()
        override fun delete(entry: FileEntry): Boolean = false
        override fun copyTo(
            entry: FileEntry,
            target: FileSource,
            targetPath: String,
            newName: String,
            onProgress: (Long, Long) -> Unit,
        ): Boolean = false
    }

    private class ThrowingFileSource(override val sourceId: String) : FileSource {
        override fun children(path: String): List<FileEntry> = throw SecurityException("permission revoked")
        override fun rename(entry: FileEntry, newName: String): FileEntry? = null
        override fun createFolder(parentPath: String, name: String): FileEntry =
            throw SecurityException("permission revoked")
        override fun delete(entry: FileEntry): Boolean = false
        override fun copyTo(
            entry: FileEntry,
            target: FileSource,
            targetPath: String,
            newName: String,
            onProgress: (Long, Long) -> Unit,
        ): Boolean = false
    }

    @Test
    fun safGrantUpsertsSameTreeAndDedupsEncodedUriVariant() {
        // Item 3：浏览取数改 IO 协程后，本类的同步 entries / 授权状态断言注入
        // Unconfined，让 onSafTreeResult / selectSource / restoreLastSource 的
        // 加载在调用线程确定性完成（真实生产仍走 Dispatchers.IO）。
        val c = FileCabinetController().apply { browseDispatcher = Dispatchers.Unconfined }
        val factory = RecordingFactory()
        c.attachRealSourceFactory(factory)

        // 首次授权规范 Download（与夹具 LocalTree 同一规范 URI / 同一稳定 id）。
        c.onSafTreeResult(primaryDownloadUri, "Download")
        val localRuntimes = c.sources.filter { it.config is SourceConfig.LocalTree }
        assertEquals(1, localRuntimes.size)
        assertEquals("Download", (localRuntimes.first().config as SourceConfig.LocalTree).title)
        // 规范 Download 的面包屑始终走双语键（中文 locale），不直接用查询名。
        assertEquals("下载", c.crumbs.first().name)
        // 派生 GazeDrop 约定来源恰好一个；派生适配器尚未被选择加载。
        assertEquals(1, c.sources.count { it.config == SourceConfig.GazeDrop })
        assertEquals(0, factory.gazeDerived().childrenCalls)
        assertEquals(listOf("fake-document.pdf"), c.entries.map { it.name })

        // 再次授权同一棵树但 URI 冒号未编码：按规范文档去重，不产生第二个 LocalTree。
        c.onSafTreeResult(primaryDownloadRawUri, "Download")
        val localsAfter = c.sources.filter { it.config is SourceConfig.LocalTree }
        assertEquals(1, localsAfter.size)
        assertEquals(primaryDownloadRawUri, (localsAfter.first().config as SourceConfig.LocalTree).treeUri)
        assertEquals(1, c.sources.count { it.config == SourceConfig.GazeDrop })
        assertEquals("local:$primaryDownloadRawUri", c.activeSourceId)
        assertEquals(listOf("fake-document.pdf"), c.entries.map { it.name })
    }

    @Test
    fun distinctUsbVolumesCoexistAndArePersisted() {
        // Item 3：浏览取数改 IO 协程后，本类的同步 entries / 授权状态断言注入
        // Unconfined，让 onSafTreeResult / selectSource / restoreLastSource 的
        // 加载在调用线程确定性完成（真实生产仍走 Dispatchers.IO）。
        val c = FileCabinetController().apply { browseDispatcher = Dispatchers.Unconfined }
        c.attachRealSourceFactory(RecordingFactory())
        val persisted = mutableListOf<List<PersistedSource>>()
        c.attachSourcePersistence { records -> persisted += records }

        c.onSafTreeResult(usbAUri, "USB-A")
        c.onSafTreeResult(usbBUri, "USB-B")

        val usbIds = c.sources.filter { it.config is SourceConfig.UsbVolume }
            .map { (it.config as SourceConfig.UsbVolume).volumeId }
        assertTrue("both real volumes plus fixture demo volume expected: $usbIds",
            usbIds.containsAll(listOf("1A2B-3C4D", "5E6F-7G8H", "demo-usb-01")))

        val lastRecords = persisted.last()
        val usbRecords = lastRecords.filter { it.kind == PersistedSource.KIND_USB }
        assertTrue(usbRecords.any { it.treeUri == usbAUri })
        assertTrue(usbRecords.any { it.treeUri == usbBUri })

        // 选择第二个 U 盘加载其假条目。
        c.selectSource("usb:5E6F-7G8H")
        assertEquals("usb:5E6F-7G8H", c.activeSourceId)
        assertEquals(listOf("fake-document.pdf"), c.entries.map { it.name })
    }

    @Test
    fun hydrateRebuildsPersistedSourcesAndDerivesGazeDrop() {
        // Item 3：浏览取数改 IO 协程后，本类的同步 entries / 授权状态断言注入
        // Unconfined，让 onSafTreeResult / selectSource / restoreLastSource 的
        // 加载在调用线程确定性完成（真实生产仍走 Dispatchers.IO）。
        val c = FileCabinetController().apply { browseDispatcher = Dispatchers.Unconfined }
        val factory = RecordingFactory()
        c.attachRealSourceFactory(factory)

        val records = listOf(
            PersistedSource(PersistedSource.KIND_LOCAL, "local:$primaryDownloadUri", "Download", primaryDownloadUri),
            PersistedSource(PersistedSource.KIND_USB, "usb:1A2B-3C4D", "USB-A", usbAUri, "1A2B-3C4D"),
        )
        c.hydrateProductionSources(records)

        // 两条持久化来源 + 派生 GazeDrop；默认夹具宇宙被整体替换。
        assertEquals(3, c.sources.size)
        assertTrue(c.sources.any { it.config is SourceConfig.LocalTree })
        assertTrue(c.sources.any { it.config is SourceConfig.UsbVolume })
        assertTrue(c.sources.any { it.config == SourceConfig.GazeDrop })

        // Download 授权派生的 GazeDrop 适配器带 ["GazeDrop"] 根段。
        assertTrue(factory.calls.any { it.rootSegments == listOf("GazeDrop") })
        assertEquals(0, factory.gazeDerived().childrenCalls)

        c.selectSource("gazedrop")
        assertEquals(listOf("fake-document.pdf"), c.entries.map { it.name })
        assertEquals(1, factory.gazeDerived().childrenCalls)
    }

    @Test
    fun restartRecoversSourcesFromSourcesJsonAndRestoresLastSource() {
        val dir = tempFolder.newFolder("app-data")
        val records = listOf(
            PersistedSource(PersistedSource.KIND_LOCAL, "local:$primaryDownloadUri", "Download", primaryDownloadUri),
            PersistedSource(PersistedSource.KIND_USB, "usb:1A2B-3C4D", "USB-A", usbAUri, "1A2B-3C4D"),
        )
        SourceStore(dir).save(records)

        // 模拟 Application 重启：新控制器 + 新工厂 + 从磁盘加载。
        val reloaded = SourceStore(dir).load()
        // Item 3：浏览取数改 IO 协程后，本类的同步 entries / 授权状态断言注入
        // Unconfined，让 onSafTreeResult / selectSource / restoreLastSource 的
        // 加载在调用线程确定性完成（真实生产仍走 Dispatchers.IO）。
        val c = FileCabinetController().apply { browseDispatcher = Dispatchers.Unconfined }
        c.attachRealSourceFactory(RecordingFactory())
        c.loadSettings(AppSettings.DEFAULT.copy(lastSourceId = "usb:1A2B-3C4D"))
        c.hydrateProductionSources(reloaded)
        c.restoreLastSource()

        assertEquals("usb:1A2B-3C4D", c.activeSourceId)
        assertEquals(1, c.entries.size)
        assertEquals("fake-document.pdf", c.entries.first().name)
    }

    @Test
    fun revokedPermissionMarksAuthorizationRequiredAndShowsError() {
        // Item 3：浏览取数改 IO 协程后，本类的同步 entries / 授权状态断言注入
        // Unconfined，让 onSafTreeResult / selectSource / restoreLastSource 的
        // 加载在调用线程确定性完成（真实生产仍走 Dispatchers.IO）。
        val c = FileCabinetController().apply { browseDispatcher = Dispatchers.Unconfined }
        c.attachRealSourceFactory { _, _ -> ThrowingFileSource("usb:1A2B-3C4D") }

        c.onSafTreeResult(usbAUri, "USB-A")

        val runtime = c.activeSource
        assertNotNull(runtime)
        assertEquals(SourceAvailability.AUTHORIZATION_REQUIRED, runtime!!.availability)
        assertTrue(c.browseError != null)
        assertTrue(c.entries.isEmpty())
    }

    @Test
    fun cancelledSmbTestNeverPublishesLateAdviceOrShares() {
        // Item 3：浏览取数改 IO 协程后，本类的同步 entries / 授权状态断言注入
        // Unconfined，让 onSafTreeResult / selectSource / restoreLastSource 的
        // 加载在调用线程确定性完成（真实生产仍走 Dispatchers.IO）。
        val c = FileCabinetController().apply { browseDispatcher = Dispatchers.Unconfined }
        c.openRoute(CabinetRoute.SMB_FORM)
        c.updateSmbForm { it.copy(host = "timeout.demo", share = "公共") }
        assertTrue(c.startSmbTest())
        assertTrue(c.smbBusy)

        c.cancelSmbTest()
        assertFalse(c.smbBusy)
        assertNull(c.smbStage)

        // 协程四步延迟共约 1680ms；等待超过总时长，确认取消后无迟到结果回填（评审 #10）。
        Thread.sleep(2500)
        assertNull("cancelled test must not publish advice", c.smbAdvice)
        assertNull("cancelled test must not publish shares", c.smbSuccessShares)
    }

    @Test
    fun leavingSmbRouteCancelsInFlightTest() {
        // Item 3：浏览取数改 IO 协程后，本类的同步 entries / 授权状态断言注入
        // Unconfined，让 onSafTreeResult / selectSource / restoreLastSource 的
        // 加载在调用线程确定性完成（真实生产仍走 Dispatchers.IO）。
        val c = FileCabinetController().apply { browseDispatcher = Dispatchers.Unconfined }
        c.openRoute(CabinetRoute.SMB_FORM)
        c.updateSmbForm { it.copy(host = "timeout.demo", share = "公共") }
        assertTrue(c.startSmbTest())

        assertTrue(c.popRoute())
        assertEquals(CabinetRoute.BROWSE, c.route)

        Thread.sleep(2500)
        assertNull(c.smbAdvice)
        assertNull(c.smbSuccessShares)
    }

    @Test
    fun completedSmbTestPublishesAdviceFromFormSnapshot() {
        // Item 3：浏览取数改 IO 协程后，本类的同步 entries / 授权状态断言注入
        // Unconfined，让 onSafTreeResult / selectSource / restoreLastSource 的
        // 加载在调用线程确定性完成（真实生产仍走 Dispatchers.IO）。
        val c = FileCabinetController().apply { browseDispatcher = Dispatchers.Unconfined }
        c.updateSmbForm { it.copy(host = "timeout.demo", share = "公共") }
        assertTrue(c.startSmbTest())
        Thread.sleep(2500)
        assertFalse(c.smbBusy)
        assertNotNull("timeout host should produce localized advice", c.smbAdvice)
        assertNull(c.smbSuccessShares)
        assertNull(c.smbStage)
    }
}
