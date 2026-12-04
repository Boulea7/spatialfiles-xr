package io.github.boulea7.spatialfiles.platform.preview

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.asImageBitmap
import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.preview.ImageSampling
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 生产位图加载器（SPEC §5.3/§6.2/§8）：
 * - 全部磁盘/解码工作在 [Dispatchers.IO]；
 * - ContentResolver 按条目 id（真实 SAF 条目即 content URI）打开流，
 *   两遍 [BitmapFactory]：先 `inJustDecodeBounds` 取尺寸，再按
 *   [ImageSampling.computeInSampleSize] 的 2 的幂采样解码（ARGB_8888）；
 * - 32 MiB [LruCache] 按 bitmap 字节数计，key 含条目 id 与长边上限，
 *   缩略图与预览图分别缓存；缓存位图不主动 recycle（淘汰交给 GC，避免
 *   仍被 Compose 引用的位图被回收导致 use-after-recycle）；
 * - 任何失败（夹具伪 id、非图片、损坏数据）返回 null，UI 回退类型图标。
 */
class AndroidImageBitmapLoader(private val context: Context) : ImageBitmapLoader {

    private val cache = object : LruCache<String, Bitmap>(CACHE_MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    override suspend fun loadImage(entry: FileEntry, maxLongEdgePx: Int) =
        withContext(Dispatchers.IO) {
            val key = cacheKey(entry.id, maxLongEdgePx)
            cache.get(key)?.let { return@withContext it.asImageBitmap() }
            val bitmap = decodeSampled(entry.id, maxLongEdgePx) ?: return@withContext null
            cache.put(key, bitmap)
            bitmap.asImageBitmap()
        }

    private fun decodeSampled(uriText: String, maxLongEdgePx: Int): Bitmap? = runCatching {
        val resolver = context.contentResolver
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(Uri.parse(uriText))?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOptions)
        }
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return@runCatching null

        val sampleSize = ImageSampling.computeInSampleSize(
            boundsOptions.outWidth,
            boundsOptions.outHeight,
            maxLongEdgePx,
        )
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        resolver.openInputStream(Uri.parse(uriText))?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOptions)
        }
    }.getOrNull()

    private fun cacheKey(entryId: String, maxLongEdgePx: Int): String =
        "$entryId#$maxLongEdgePx"

    private companion object {
        const val CACHE_MAX_BYTES: Int = 32 * 1024 * 1024
    }
}
