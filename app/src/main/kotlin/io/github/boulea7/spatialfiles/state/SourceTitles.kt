package io.github.boulea7.spatialfiles.state

import io.github.boulea7.spatialfiles.core.i18n.CoreCopy
import io.github.boulea7.spatialfiles.core.model.SourceConfig
import io.github.boulea7.spatialfiles.core.model.SourceKind
import io.github.boulea7.spatialfiles.core.preview.PreviewKind
import io.github.boulea7.spatialfiles.i18n.FilesCopy
import java.net.URLDecoder

/**
 * 来源 / 类型枚举 → 当前语言显示名的唯一映射点（评审 #2 / #5）。
 *
 * 规则：
 * - 内置约定来源（GazeDrop / 演示 U 盘 / 规范的 primary:Download 树）走 [FilesCopy]
 *   双语键，绝不直接渲染 [SourceConfig.title] 里的中文常量；
 * - 用户授权的真实 SAF 目录优先使用 DocumentFile 查询到的文档名（[SourceConfig.LocalTree.title]），
 *   那是用户数据（目录本名），不做翻译；
 * - SMB 行显示服务器备注名 / 地址（[SourceConfig.Smb.server] 的用户数据），缺省回退双语类型词。
 *
 * 纯 Kotlin，JVM 单测可直接断言英文 locale 下不含 CJK。
 */
object SourceTitles {

    /** 旧夹具 / 模型默认的中文 U 盘标题；遇到它一律改走本地化键。 */
    const val LEGACY_ZH_USB_TITLE: String = "U 盘 / 外接存储"

    fun displayName(config: SourceConfig, copy: FilesCopy): String = when (config) {
        is SourceConfig.LocalTree -> localTreeName(config.treeUri, config.title, copy)
        SourceConfig.GazeDrop -> copy.sourceTitleGazeDrop
        is SourceConfig.UsbVolume ->
            if (config.title.isBlank() || config.title == LEGACY_ZH_USB_TITLE) {
                copy.sourceTitleUsb
            } else {
                config.title
            }
        is SourceConfig.Smb -> config.server.displayName.ifBlank { copy.sourceTitleSmb }
    }

    /** 文件条目的 [SourceKind]（信息对话框「来源」行）本地化。 */
    fun kindLabel(kind: SourceKind, copy: FilesCopy): String = when (kind) {
        SourceKind.LOCAL_TREE -> copy.sourceKindLocal
        SourceKind.GAZEDROP -> copy.sourceKindGazeDrop
        SourceKind.USB_VOLUME -> copy.sourceKindUsb
        SourceKind.SMB -> copy.sourceKindSmb
    }

    /** W2 信息卡「类型」行：复用 CoreCopy 的类型词表（图片 / PDF 文档 / …）。 */
    fun previewKindLabel(kind: PreviewKind, core: CoreCopy): String = when (kind) {
        PreviewKind.IMAGE -> core.kindImage
        PreviewKind.PDF -> core.kindPdf
        PreviewKind.ZIP -> core.kindZip
        PreviewKind.TEXT -> core.kindText
        PreviewKind.VIDEO -> core.kindVideo
        PreviewKind.AUDIO -> core.kindAudio
        PreviewKind.EXTERNAL -> core.kindExternal
    }

    /**
     * LocalTree 显示名：规范的内部存储 Download 树用双语「下载 / Downloads」；
     * 其余授权目录用提供方返回的文档名，缺失时回退双语下载键。
     */
    private fun localTreeName(treeUri: String, title: String, copy: FilesCopy): String {
        if (isPrimaryDownloadTree(treeUri)) return copy.sourceTitleDownload
        return title.takeIf { it.isNotBlank() } ?: copy.sourceTitleDownload
    }

    /**
     * 判断 tree URI 是否指向主存储的 Download 目录。
     * URI 路径段里的 `:` 可能被编码成 `%3A`，先解码再比较 tree document id。
     */
    fun isPrimaryDownloadTree(treeUri: String): Boolean {
        val marker = "/tree/"
        val segment = treeUri.substringAfter(marker, missingDelimiterValue = "")
            .substringBefore('?')
        if (segment.isEmpty()) return false
        val docId = runCatching { URLDecoder.decode(segment, "UTF-8") }.getOrDefault(segment)
        return docId.equals("primary:Download", ignoreCase = true)
    }

    /** 从 SAF tree URI 解析 ExternalStorageProvider 的卷 id（`primary` 或 `XXXX-YYYY`）。 */
    fun volumeIdOfTree(treeUri: String): String? {
        val marker = "/tree/"
        val segment = treeUri.substringAfter(marker, missingDelimiterValue = "")
            .substringBefore('?')
        if (segment.isEmpty()) return null
        val docId = runCatching { URLDecoder.decode(segment, "UTF-8") }.getOrDefault(segment)
        return docId.substringBefore(':', missingDelimiterValue = docId).takeIf { it.isNotBlank() }
    }
}
