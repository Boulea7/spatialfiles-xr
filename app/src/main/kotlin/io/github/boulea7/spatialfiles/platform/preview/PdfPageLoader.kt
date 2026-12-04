package io.github.boulea7.spatialfiles.platform.preview

import androidx.compose.ui.graphics.ImageBitmap
import io.github.boulea7.spatialfiles.core.model.FileEntry

/**
 * PDF 逐页渲染端口（CompositionLocal seam，与 [ImageBitmapLoader] 对称）：
 * UI 只依赖本接口；生产实现走 `ContentResolver.openFileDescriptor` +
 * `android.graphics.pdf.PdfRenderer`（IO 调度、页位图用后回收），
 * 截图/测试注入同步返回高保真 A4 样页的 fake。
 *
 * [pageCount] 返回 null 表示无法打开 / 渲染（损坏或加密），UI 显示既有双语错误态
 * 并提供「用其他应用打开」。[renderPage] 的页码为 1-based，实现内部负责钳制。
 */
interface PdfPageLoader {
    suspend fun pageCount(entry: FileEntry): Int?

    suspend fun renderPage(entry: FileEntry, page1Based: Int, targetWidthPx: Int): ImageBitmap?
}
