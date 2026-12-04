package io.github.boulea7.spatialfiles.platform.saf

/**
 * SAF 目录选择器的初始定位常量（F1 首启授权闭环）。
 *
 * 首启「选择文件夹」直接把系统选择器定位到主存储的 Download 树，避免用户在
 * 多层存储列表里找不到「下载」；URI 形态与
 * `android.provider.DocumentsContract.buildTreeDocumentUri(
 * "com.android.externalstorage.documents", "primary:Download")` 一致。
 *
 * 这里只持有字符串常量，不依赖 Android 框架调用，纯 JVM 单测可直接断言；
 * `:` 被编码成 `%3A` 的差异由 `state.SourceTitles.isPrimaryDownloadTree` 兼容。
 */
object SafPickerUris {
    /** ExternalStorageProvider 的 authority（系统「内部存储」文档提供方）。 */
    const val EXTERNAL_STORAGE_AUTHORITY: String = "com.android.externalstorage.documents"

    /** 主存储 Download 目录的 tree document id。 */
    const val PRIMARY_DOWNLOAD_DOCUMENT_ID: String = "primary:Download"

    /** 规范的主存储 Download tree URI 字符串（原始冒号形态）。 */
    const val PRIMARY_DOWNLOAD_TREE_URI: String =
        "content://$EXTERNAL_STORAGE_AUTHORITY/tree/$PRIMARY_DOWNLOAD_DOCUMENT_ID"
}
