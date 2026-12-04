package io.github.boulea7.spatialfiles.platform.preview

import androidx.compose.ui.graphics.ImageBitmap
import io.github.boulea7.spatialfiles.core.model.FileEntry

/**
 * 位图加载端口（CompositionLocal seam）：UI 只依赖本接口，生产实现走
 * ContentResolver + BitmapFactory 两遍采样 + LruCache（IO 调度），
 * 截图/单测注入同步返回确定性样图的 fake。
 *
 * 实现必须自身保证线程安全与调度；调用方在 Composable 的 LaunchedEffect 中调用。
 * 解码失败（非图片 URI、损坏文件等）返回 null，由 UI 回退到类型图标底色。
 */
fun interface ImageBitmapLoader {
    suspend fun loadImage(entry: FileEntry, maxLongEdgePx: Int): ImageBitmap?
}
