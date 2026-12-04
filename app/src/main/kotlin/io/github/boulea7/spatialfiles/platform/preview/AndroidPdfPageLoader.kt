package io.github.boulea7.spatialfiles.platform.preview

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.preview.PdfPageLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 生产 PDF 加载器（SPEC §5.4/§8/§9）：
 * - 打开 / 页数 / 逐页渲染全部在 [Dispatchers.IO]；
 * - `contentResolver.openFileDescriptor(uri, "r")` 得到 ParcelFileDescriptor，
 *   再构造 [PdfRenderer]；pfd 与 renderer 均用 `use` 关闭释放（SPEC L112）；
 * - 页位图按 [PdfPageLogic.RENDER_TARGET_WIDTH_PX] 宽度等比建 ARGB_8888 位图，
 *   `RENDER_MODE_FOR_DISPLAY` 渲染；不缓存页位图，翻页旧位图由 UI 层
 *   DisposableEffect 回收（30 页连翻内存边界留给真机稳定性矩阵验收）；
 * - 任何失败（夹具伪 id、损坏 / 加密 PDF）返回 null，由 PdfStage 显示
 *   「无法渲染此 PDF」双语错误态 + 用其他应用打开。
 */
class AndroidPdfPageLoader(private val context: Context) : PdfPageLoader {

    override suspend fun pageCount(entry: FileEntry): Int? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openFileDescriptor(Uri.parse(entry.id), MODE_READ)?.use { pfd ->
                PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            }
        }.getOrNull()
    }

    override suspend fun renderPage(
        entry: FileEntry,
        page1Based: Int,
        targetWidthPx: Int,
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openFileDescriptor(Uri.parse(entry.id), MODE_READ)?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val index = PdfPageLogic.clampPage(page1Based, renderer.pageCount) - 1
                    renderer.openPage(index).use { page ->
                        val heightPx = PdfPageLogic.scaledHeightPx(page.width, page.height, targetWidthPx)
                        val bitmap = Bitmap.createBitmap(targetWidthPx, heightPx, Bitmap.Config.ARGB_8888)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap.asImageBitmap()
                    }
                }
            }
        }.getOrNull()
    }

    private companion object {
        const val MODE_READ = "r"
    }
}
