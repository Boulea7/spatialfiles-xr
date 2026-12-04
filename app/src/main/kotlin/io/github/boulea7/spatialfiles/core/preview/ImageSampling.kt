package io.github.boulea7.spatialfiles.core.preview

/**
 * 位图采样计算（纯 JVM，无 Android 依赖，便于单测锁定 SPEC §5.3/§6.2 的采样规则）。
 *
 * 生产解码链路（[io.github.boulea7.spatialfiles.platform.preview.AndroidImageBitmapLoader]）
 * 两遍解码：先 `inJustDecodeBounds` 取源宽高，再用本对象算出的 2 的幂 `inSampleSize`
 * 解码，使解码后长边落到不超过上限且尽量大的尺寸——预览长边 ≤ [PREVIEW_MAX_LONG_EDGE_PX]
 * （SPEC L53：ImageDecoder 采样长边 ≤4096，本仓 W2 舞台取更保守的 2048），
 * W1 网格/列表缩略图长边 ≤ [THUMBNAIL_LONG_EDGE_PX]（SPEC L168：cache/thumb 320px）。
 */
object ImageSampling {

    /** W2 大图舞台的解码长边上限（px）。 */
    const val PREVIEW_MAX_LONG_EDGE_PX: Int = 2048

    /** W1 网格/列表瓷砖缩略图的解码长边上限（px）。 */
    const val THUMBNAIL_LONG_EDGE_PX: Int = 320

    /**
     * 计算 BitmapFactory 的 `inSampleSize`（2 的幂）。
     *
     * 从 1 起倍增，直到 `max(srcWidth/sample, srcHeight/sample) <= maxLongEdge`；
     * 这样解码后长边不超过上限，且 sample 是满足条件的最小 2 的幂（图像尽量清晰）。
     * 源尺寸或上限非法时返回 1（交给解码器按原尺寸尝试，失败由调用方 runCatching 兜底）。
     */
    fun computeInSampleSize(srcWidth: Int, srcHeight: Int, maxLongEdge: Int): Int {
        if (srcWidth <= 0 || srcHeight <= 0 || maxLongEdge <= 0) return 1
        var sample = 1
        while (maxOf(srcWidth / sample, srcHeight / sample) > maxLongEdge) {
            sample *= 2
        }
        return sample
    }

    /** 按 [computeInSampleSize] 的采样率估算解码后尺寸（宽高均至少 1px）。 */
    fun sampledDimensions(srcWidth: Int, srcHeight: Int, maxLongEdge: Int): Pair<Int, Int> {
        val sample = computeInSampleSize(srcWidth, srcHeight, maxLongEdge)
        return (srcWidth / sample).coerceAtLeast(1) to (srcHeight / sample).coerceAtLeast(1)
    }
}
