package io.github.boulea7.spatialfiles.state

import io.github.boulea7.spatialfiles.core.i18n.CoreI18n
import io.github.boulea7.spatialfiles.core.model.AppLocale
import io.github.boulea7.spatialfiles.core.model.SmbServerConfig
import io.github.boulea7.spatialfiles.core.model.SourceConfig
import io.github.boulea7.spatialfiles.core.model.SourceKind
import io.github.boulea7.spatialfiles.core.preview.PreviewKind
import io.github.boulea7.spatialfiles.i18n.FilesI18n
import io.github.boulea7.spatialfiles.platform.saf.SafPickerUris
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SourceTitles] 双语映射与 SAF tree URI 分类测试（评审 #2 / #5 / #11）：
 * 内置来源在英文 locale 下绝不输出中文硬编码；用户目录本名 / 服务器备注
 * 属于用户数据，允许原样显示。
 */
class SourceTitlesTest {

    private val zh = FilesI18n.ZH_CN
    private val en = FilesI18n.EN

    private fun String.containsCjk(): Boolean = any { ch ->
        ch in '㐀'..'鿿' || ch in '豈'..'﫿'
    }

    @Test
    fun primaryDownloadTreeRecognizesEncodedAndRawColon() {
        val encoded = "content://com.android.externalstorage.documents/tree/primary%3ADownload"
        val raw = "content://com.android.externalstorage.documents/tree/primary:Download"
        val usb = "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3A"
        assertTrue(SourceTitles.isPrimaryDownloadTree(encoded))
        assertTrue(SourceTitles.isPrimaryDownloadTree(raw))
        assertFalse(SourceTitles.isPrimaryDownloadTree(usb))
        assertFalse(SourceTitles.isPrimaryDownloadTree("content://com.android.externalstorage.documents/tree/primary%3AMovies"))
        assertFalse(SourceTitles.isPrimaryDownloadTree("not-a-tree-uri"))
    }

    @Test
    fun safPickerDownloadUriConstantIsRecognizedAsPrimaryDownload() {
        // LaunchActivity.launchSourceTreePicker 把系统选择器初始定位到该常量
        // （与 DocumentsContract.buildTreeDocumentUri 同形）；SourceTitles 必须识别，
        // 授权返回后控制器才会派生 GazeDrop 收件箱来源（首启死路修复）。
        assertEquals(
            "content://com.android.externalstorage.documents/tree/primary:Download",
            SafPickerUris.PRIMARY_DOWNLOAD_TREE_URI,
        )
        assertTrue(SourceTitles.isPrimaryDownloadTree(SafPickerUris.PRIMARY_DOWNLOAD_TREE_URI))
        assertEquals("primary", SourceTitles.volumeIdOfTree(SafPickerUris.PRIMARY_DOWNLOAD_TREE_URI))
    }

    @Test
    fun volumeIdParsesEncodedAndRawDocumentIds() {
        assertEquals("primary", SourceTitles.volumeIdOfTree("content://x/tree/primary%3ADownload"))
        assertEquals("1A2B-3C4D", SourceTitles.volumeIdOfTree("content://x/tree/1A2B-3C4D%3A"))
        assertEquals("1A2B-3C4D", SourceTitles.volumeIdOfTree("content://x/tree/1A2B-3C4D:"))
        assertNull(SourceTitles.volumeIdOfTree("garbage"))
    }

    @Test
    fun builtInSourceNamesAreLocalizedInBothLocales() {
        val primaryUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload"

        assertEquals("下载", SourceTitles.displayName(SourceConfig.LocalTree(primaryUri, "下载"), zh))
        assertEquals("Downloads", SourceTitles.displayName(SourceConfig.LocalTree(primaryUri, "下载"), en))

        assertEquals("GazeDrop 收件箱", SourceTitles.displayName(SourceConfig.GazeDrop, zh))
        assertEquals("GazeDrop Inbox", SourceTitles.displayName(SourceConfig.GazeDrop, en))

        // 旧夹具中文常量标题必须被本地化键替换（评审 #2 的核心回归）。
        val legacyUsb = SourceConfig.UsbVolume("demo-usb-01", SourceTitles.LEGACY_ZH_USB_TITLE)
        assertEquals("U 盘 / 外接存储", SourceTitles.displayName(legacyUsb, zh))
        assertEquals("USB Drive", SourceTitles.displayName(legacyUsb, en))

        val blankUsb = SourceConfig.UsbVolume("1A2B-3C4D", "   ")
        assertEquals("USB Drive", SourceTitles.displayName(blankUsb, en))

        // SMB 行显示服务器备注名；备注为空时回退主机地址（均为用户数据，不翻译）。
        val blankRemarkServer = SourceConfig.Smb(SmbServerConfig(id = "s1", remark = "", host = "nas.demo", share = "share"))
        assertEquals("nas.demo", SourceTitles.displayName(blankRemarkServer, en))
        assertEquals("nas.demo", SourceTitles.displayName(blankRemarkServer, zh))
        // 备注与主机都为空的极端模型才回退双语类型词。
        val unnamedServer = SourceConfig.Smb(SmbServerConfig(id = "s0", remark = "", host = "", share = "share"))
        assertEquals("NAS / SMB", SourceTitles.displayName(unnamedServer, en))
        assertEquals("NAS / SMB", SourceTitles.displayName(unnamedServer, zh))
        val namedServer = SourceConfig.Smb(SmbServerConfig(id = "s2", remark = "Home NAS", host = "nas.demo", share = "share"))
        assertEquals("Home NAS", SourceTitles.displayName(namedServer, en))
    }

    @Test
    fun englishBuiltInLabelsContainNoCjk() {
        val primaryUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload"
        val configs = listOf(
            SourceConfig.LocalTree(primaryUri, "下载"),
            SourceConfig.GazeDrop,
            SourceConfig.UsbVolume("demo-usb-01", SourceTitles.LEGACY_ZH_USB_TITLE),
            SourceConfig.UsbVolume("1A2B-3C4D", ""),
            SourceConfig.Smb(SmbServerConfig(id = "s1", remark = "", host = "nas.demo", share = "share")),
        )
        configs.forEach { config ->
            val name = SourceTitles.displayName(config, en)
            assertFalse("EN display name for $config must not contain CJK: $name", name.containsCjk())
        }
        SourceKind.entries.forEach { kind ->
            val label = SourceTitles.kindLabel(kind, en)
            assertTrue(label.isNotBlank())
            assertFalse("EN kind label for $kind must not contain CJK: $label", label.containsCjk())
        }
        val coreEn = CoreI18n.forLocale(AppLocale.EN)
        PreviewKind.entries.forEach { kind ->
            val label = SourceTitles.previewKindLabel(kind, coreEn)
            assertTrue(label.isNotBlank())
            assertFalse("EN preview kind label for $kind must not contain CJK: $label", label.containsCjk())
        }
    }

    @Test
    fun userProvidedDirectoryNameIsPreservedVerbatim() {
        // 非规范 Download 树：文档名是用户目录本名（可能是中文），不做翻译。
        val custom = SourceConfig.LocalTree(
            treeUri = "content://com.android.externalstorage.documents/tree/primary%3A%E6%96%87%E4%BB%B6",
            title = "文件",
        )
        assertEquals("文件", SourceTitles.displayName(custom, en))
        // 标题缺失时回退双语 Download 键而非空白。
        val missing = SourceConfig.LocalTree(
            treeUri = "content://com.android.externalstorage.documents/tree/primary%3ACustom",
            title = "",
        )
        assertEquals("Downloads", SourceTitles.displayName(missing, en))
    }

    @Test
    fun chineseKindLabelsMatchCopyTable() {
        assertEquals(zh.sourceKindLocal, SourceTitles.kindLabel(SourceKind.LOCAL_TREE, zh))
        assertEquals(zh.sourceKindGazeDrop, SourceTitles.kindLabel(SourceKind.GAZEDROP, zh))
        assertEquals(zh.sourceKindUsb, SourceTitles.kindLabel(SourceKind.USB_VOLUME, zh))
        assertEquals(zh.sourceKindSmb, SourceTitles.kindLabel(SourceKind.SMB, zh))
    }
}
